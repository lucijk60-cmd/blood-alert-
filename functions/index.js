/**
 * Firebase Cloud Functions v2 for Blood Donor Alert (30km Radius Filtering)
 *
 * Responsibilities:
 * 1. Triggers on new emergency blood request creation (`requests/{requestId}`).
 * 2. Validates coordinates (no Null Island / invalid values). Accepts numbers,
 *    numeric strings and Firestore GeoPoint-like objects.
 * 3. Excludes the author/creator of the request.
 * 4. Filters eligible donors within a strict 30 km radius (Haversine).
 * 5. Filters donors by clinical blood compatibility.
 *    - Missing/invalid blood group on the request  -> abort (no default group).
 *    - Missing/invalid blood group on the donor    -> donor is skipped.
 * 6. Sends a high-priority FCM data message per donor (includes distanceKm).
 * 7. Prunes unregistered or invalid FCM tokens.
 */

const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onRequest } = require("firebase-functions/v2/https");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

const ALERT_RADIUS_KM = 30.0;
const EARTH_RADIUS_KM = 6371.0;
const VALID_GROUPS = ["A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"];

/**
 * Great-circle distance between two GPS coordinates in kilometers.
 */
function calculateDistanceKm(lat1, lon1, lat2, lon2) {
  const dLat = (lat2 - lat1) * (Math.PI / 180);
  const dLon = (lon2 - lon1) * (Math.PI / 180);
  const rLat1 = lat1 * (Math.PI / 180);
  const rLat2 = lat2 * (Math.PI / 180);

  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(rLat1) * Math.cos(rLat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return EARTH_RADIUS_KM * c;
}

/**
 * Converts a value (number or numeric string) to a finite number, else null.
 */
function toNumber(value) {
  if (typeof value === "number") return isFinite(value) ? value : null;
  if (typeof value === "string" && value.trim() !== "") {
    const n = Number(value.trim());
    return isFinite(n) ? n : null;
  }
  return null;
}

/**
 * Reads latitude/longitude from a document. Supports:
 * - latitude / longitude fields (number or numeric string)
 * - a Firestore GeoPoint stored in `location`
 * Returns { lat, lon } or null if invalid.
 */
function extractCoordinates(data) {
  if (!data) return null;

  let lat = toNumber(data.latitude);
  let lon = toNumber(data.longitude);

  if ((lat === null || lon === null) && data.location) {
    const gLat = toNumber(data.location.latitude ?? data.location._latitude);
    const gLon = toNumber(data.location.longitude ?? data.location._longitude);
    if (gLat !== null && gLon !== null) {
      lat = gLat;
      lon = gLon;
    }
  }

  if (!isValidCoordinate(lat, lon)) return null;
  return { lat, lon };
}

/**
 * Excludes Null Island (0, 0), NaNs and out-of-range values.
 */
function isValidCoordinate(lat, lon) {
  if (typeof lat !== "number" || typeof lon !== "number") return false;
  if (!isFinite(lat) || !isFinite(lon)) return false;
  if (lat === 0.0 && lon === 0.0) return false;
  return lat >= -90.0 && lat <= 90.0 && lon >= -180.0 && lon <= 180.0;
}

/**
 * Normalizes a blood group string. Returns e.g. "AB-" or null if invalid.
 */
function normalizeBloodGroup(value) {
  if (typeof value !== "string") return null;
  const g = value.trim().toUpperCase().replace(/\s+/g, "");
  return VALID_GROUPS.includes(g) ? g : null;
}

/**
 * Clinical blood compatibility (donor -> patient).
 * Both groups must be valid; otherwise returns false.
 */
function isBloodCompatible(donorGroup, patientGroup) {
  const d = normalizeBloodGroup(donorGroup);
  const p = normalizeBloodGroup(patientGroup);
  if (!d || !p) return false;

  if (d === p) return true;

  switch (d) {
    case "O-":
      return true;
    case "O+":
      return ["O+", "A+", "B+", "AB+"].includes(p);
    case "A-":
      return ["A-", "A+", "AB-", "AB+"].includes(p);
    case "A+":
      return ["A+", "AB+"].includes(p);
    case "B-":
      return ["B-", "B+", "AB-", "AB+"].includes(p);
    case "B+":
      return ["B+", "AB+"].includes(p);
    case "AB-":
      return ["AB-", "AB+"].includes(p);
    case "AB+":
      return p === "AB+";
    default:
      return false;
  }
}

/**
 * Primary Trigger: 30km radius high-priority FCM alerts when an emergency
 * blood request document is created.
 */
exports.onEmergencyBloodRequestCreated = onDocumentCreated(
  {
    document: "requests/{requestId}",
    region: "europe-west1",
  },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      logger.info("No data associated with the event");
      return;
    }

    const request = snapshot.data();
    const requestId = event.params.requestId;

    // Case-insensitive status check
    const status = String(request?.status || "").trim().toUpperCase();
    if (!request || status !== "ACTIVE") {
      logger.info(`Request ${requestId} is not ACTIVE (status: ${request?.status}). Skipping alert.`);
      return;
    }

    // Blood group is REQUIRED. No default: a wrong group could harm the patient.
    const patientGroup = normalizeBloodGroup(request.bloodGroup);
    if (!patientGroup) {
      logger.error(
        `Request ${requestId} has missing/invalid bloodGroup (${request.bloodGroup}). Aborting FCM broadcast.`
      );
      return;
    }

    // Coordinate validation. Never blast users without a verified location.
    const patientCoords = extractCoordinates(request);
    if (!patientCoords) {
      logger.warn(
        `Invalid or missing patient coordinates for request ${requestId}. Aborting FCM broadcast.`
      );
      return;
    }
    const { lat: patientLat, lon: patientLon } = patientCoords;
    const creatorUid = request.userId;

    logger.info(
      `Processing 30km emergency alert for request ${requestId} (${patientGroup}) at (${patientLat}, ${patientLon})`
    );

    const donorsSnapshot = await db
      .collection("users")
      .where("isAvailableDonor", "==", true)
      .where("notificationsEnabled", "==", true)
      .get();

    if (donorsSnapshot.empty) {
      logger.info("No available donors registered with notifications enabled.");
      return;
    }

    // token -> { distanceKm, userIds[] }  (dedupes tokens shared by several users)
    const tokenInfo = new Map();

    donorsSnapshot.forEach((doc) => {
      const donor = doc.data();

      // Exclude the request creator
      if (donor.userId === creatorUid || doc.id === creatorUid) return;

      // Donor must have a valid blood group and be compatible
      if (!isBloodCompatible(donor.bloodGroup, patientGroup)) return;

      // Donor must have valid coordinates
      const donorCoords = extractCoordinates(donor);
      if (!donorCoords) return;

      const distance = calculateDistanceKm(
        patientLat,
        patientLon,
        donorCoords.lat,
        donorCoords.lon
      );
      if (distance > ALERT_RADIUS_KM) return;

      // Valid FCM token
      if (
        typeof donor.fcmToken === "string" &&
        donor.fcmToken.trim().length > 10
      ) {
        const token = donor.fcmToken.trim();
        const existing = tokenInfo.get(token);
        if (existing) {
          existing.userIds.push(doc.id);
          existing.distanceKm = Math.min(existing.distanceKm, distance);
        } else {
          tokenInfo.set(token, { distanceKm: distance, userIds: [doc.id] });
        }
      }
    });

    if (tokenInfo.size === 0) {
      logger.info(`No eligible donors found within 30km with valid FCM tokens for ${requestId}.`);
      return;
    }

    logger.info(
      `Found ${tokenInfo.size} eligible devices within 30km for request ${requestId}. Preparing FCM dispatch...`
    );

    const baseData = {
      requestId: String(requestId),
      patientName: String(request.patientName || "জরুরি রোগী"),
      bloodGroup: patientGroup,
      bagsCount: String(request.bagsCount || 1),
      locationName: String(request.locationName || "জরুরি বিভাগ / হাসপাতাল"),
      whatsappNumber: String(request.whatsappNumber || ""),
      reason: String(request.reason || ""),
      latitude: String(patientLat),
      longitude: String(patientLon),
      alertType: "EMERGENCY_BLOOD_ALERT",
      timestamp: String(Date.now()),
    };

    // One message per device so each donor gets their own distance.
    // sendEach supports up to 500 messages per call.
    const entries = Array.from(tokenInfo.entries());
    const chunkSize = 500;

    for (let i = 0; i < entries.length; i += chunkSize) {
      const chunk = entries.slice(i, i + chunkSize);

      const messages = chunk.map(([token, info]) => ({
        token,
        data: {
          ...baseData,
          distanceKm: info.distanceKm.toFixed(1),
        },
        android: {
          priority: "high",
          ttl: 3600 * 1000, // 1 hour (milliseconds in Admin SDK)
        },
      }));

      try {
        const response = await admin.messaging().sendEach(messages);
        logger.info(
          `FCM batch dispatch result: ${response.successCount} succeeded, ${response.failureCount} failed.`
        );

        // Prune dead/invalid tokens
        if (response.failureCount > 0) {
          const batch = db.batch();
          let pruned = 0;

          response.responses.forEach((resp, idx) => {
            if (resp.success) return;
            const errorCode = resp.error?.code;
            if (
              errorCode === "messaging/invalid-registration-token" ||
              errorCode === "messaging/registration-token-not-registered"
            ) {
              const [, info] = chunk[idx];
              info.userIds.forEach((userId) => {
                batch.update(db.collection("users").doc(userId), {
                  fcmToken: admin.firestore.FieldValue.delete(),
                });
                pruned++;
              });
            }
          });

          if (pruned > 0) {
            await batch.commit();
            logger.info(`Pruned ${pruned} expired FCM registration tokens.`);
          }
        }
      } catch (err) {
        logger.error("Error sending FCM batch:", err);
      }
    }
  }
);

/**
 * Health check & diagnostic endpoint.
 */
exports.healthCheck = onRequest({ region: "europe-west1" }, (req, res) => {
  res.json({
    status: "online",
    service: "blood-donor-alert-fcm-server",
    radiusKm: ALERT_RADIUS_KM,
    timestamp: new Date().toISOString(),
  });
});
