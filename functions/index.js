/**
 * Firebase Cloud Functions v2 for Blood Donor Alert (30km Radius Filtering)
 *
 * Responsibilities:
 * 1. Automatically triggers on new emergency blood request creation (`requests/{requestId}`).
 * 2. Validates coordinates to prevent Null Island or invalid alerts.
 * 3. Excludes the author/creator of the request.
 * 4. Filters eligible donors within strict 30 km radius using Haversine calculation.
 * 5. Filters donors by clinical blood compatibility (e.g. O+ recipient gets O+ or O- donors).
 * 6. Dispatches high-priority FCM data payload for direct full-screen screen popup and alarm.
 * 7. Automatically prunes unregistered or invalid FCM tokens.
 */

const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onRequest } = require("firebase-functions/v2/https");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

const ALERT_RADIUS_KM = 30.0;
const EARTH_RADIUS_KM = 6371.0;

/**
 * Calculates great-circle distance between two GPS coordinates in kilometers.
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
 * Validates GPS coordinates to ensure they are real geographical coordinates.
 * Excludes Null Island (0.0, 0.0), NaNs, and out-of-range values.
 */
function isValidCoordinate(lat, lon) {
  if (lat == null || lon == null) return false;
  if (typeof lat !== "number" || typeof lon !== "number") return false;
  if (isNaN(lat) || isNaN(lon) || !isFinite(lat) || !isFinite(lon)) return false;
  if (lat === 0.0 && lon === 0.0) return false;
  return lat >= -90.0 && lat <= 90.0 && lon >= -180.0 && lon <= 180.0;
}

/**
 * Checks clinical blood compatibility for transfusion:
 * - O- can donate to everyone
 * - O+ can donate to O+, A+, B+, AB+
 * - A- can donate to A-, A+, AB-, AB+
 * - A+ can donate to A+, AB+
 * - B- can donate to B-, B+, AB-, AB+
 * - B+ can donate to B+, AB+
 * - AB- can donate to AB-, AB+
 * - AB+ can only donate to AB+
 */
function isBloodCompatible(donorGroup, patientGroup) {
  if (!donorGroup || !patientGroup) return true;
  const d = donorGroup.trim().toUpperCase();
  const p = patientGroup.trim().toUpperCase();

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
 * Primary Trigger: Sends 30km radius high-priority FCM notifications
 * when an emergency blood request document is created.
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

    if (!request || request.status !== "ACTIVE") {
      logger.info(`Request ${requestId} is not ACTIVE. Skipping alert.`);
      return;
    }

    const patientLat = request.latitude;
    const patientLon = request.longitude;
    const creatorUid = request.userId;
    const patientGroup = request.bloodGroup || "O+";

    // Priority 2: Coordinate validation. Never blast all users without location verification!
    if (!isValidCoordinate(patientLat, patientLon)) {
      logger.warn(
        `Invalid or missing patient coordinates for request ${requestId} (${patientLat}, ${patientLon}). Aborting FCM broadcast.`
      );
      return;
    }

    logger.info(
      `Processing 30km emergency alert for request ${requestId} (${patientGroup}) at (${patientLat}, ${patientLon})`
    );

    // Fetch active available donors who have notifications enabled
    const donorsSnapshot = await db
      .collection("users")
      .where("isAvailableDonor", "==", true)
      .where("notificationsEnabled", "==", true)
      .get();

    if (donorsSnapshot.empty) {
      logger.info("No available donors registered with notifications enabled.");
      return;
    }

    const matchedTokens = [];
    const tokenToUserMap = new Map();

    donorsSnapshot.forEach((doc) => {
      const donor = doc.data();

      // Priority 4: Exclude the creator from getting an alert on their own phone
      if (donor.userId === creatorUid || doc.id === creatorUid) {
        return;
      }

      // Verify donor has valid coordinates
      if (!isValidCoordinate(donor.latitude, donor.longitude)) {
        return;
      }

      // Check 30 km radius
      const distance = calculateDistanceKm(
        patientLat,
        patientLon,
        donor.latitude,
        donor.longitude
      );

      if (distance > ALERT_RADIUS_KM) {
        return;
      }

      // Check blood compatibility
      if (donor.bloodGroup && !isBloodCompatible(donor.bloodGroup, patientGroup)) {
        return;
      }

      // Validate FCM token
      if (donor.fcmToken && typeof donor.fcmToken === "string" && donor.fcmToken.trim().length > 10) {
        const token = donor.fcmToken.trim();
        matchedTokens.push({
          token: token,
          distanceKm: distance,
        });
        tokenToUserMap.set(token, doc.id);
      }
    });

    if (matchedTokens.length === 0) {
      logger.info(`No eligible donors found within 30km with valid FCM tokens for ${requestId}.`);
      return;
    }

    logger.info(
      `Found ${matchedTokens.length} eligible donors within 30km for request ${requestId}. Preparing FCM dispatch...`
    );

    // Send in chunks of 500 (FCM sendEachForMulticast maximum limit)
    const chunkSize = 500;
    const tokensOnly = matchedTokens.map((item) => item.token);

    for (let i = 0; i < tokensOnly.length; i += chunkSize) {
      const batchTokens = tokensOnly.slice(i, i + chunkSize);

      const message = {
        data: {
          requestId: String(requestId),
          patientName: String(request.patientName || "জরুরি রোগী"),
          bloodGroup: String(request.bloodGroup || "O+"),
          bagsCount: String(request.bagsCount || 1),
          locationName: String(request.locationName || "জরুরি বিভাগ / হাসপাতাল"),
          whatsappNumber: String(request.whatsappNumber || ""),
          reason: String(request.reason || ""),
          latitude: String(patientLat),
          longitude: String(patientLon),
          alertType: "EMERGENCY_BLOOD_ALERT",
          timestamp: String(Date.now()),
        },
        android: {
          priority: "high",
          ttl: 3600, // 1 hour
        },
        tokens: batchTokens,
      };

      try {
        const response = await admin.messaging().sendEachForMulticast(message);
        logger.info(
          `FCM batch dispatch result: ${response.successCount} succeeded, ${response.failureCount} failed.`
        );

        // Cleanup dead/invalid tokens
        if (response.failureCount > 0) {
          const deadTokens = [];
          response.responses.forEach((resp, idx) => {
            if (!resp.success) {
              const errorCode = resp.error?.code;
              if (
                errorCode === "messaging/invalid-registration-token" ||
                errorCode === "messaging/registration-token-not-registered"
              ) {
                deadTokens.push(batchTokens[idx]);
              }
            }
          });

          if (deadTokens.length > 0) {
            const batch = db.batch();
            deadTokens.forEach((token) => {
              const userId = tokenToUserMap.get(token);
              if (userId) {
                batch.update(db.collection("users").doc(userId), {
                  fcmToken: admin.firestore.FieldValue.delete(),
                });
              }
            });
            await batch.commit();
            logger.info(`Pruned ${deadTokens.length} expired FCM registration tokens.`);
          }
        }
      } catch (err) {
        logger.error(`Error sending FCM batch:`, err);
      }
    }
  }
);

/**
 * Health check & diagnostic endpoint for testing Server-Side FCM configuration.
 */
exports.healthCheck = onRequest(
  { region: "europe-west1" },
  (req, res) => {
    res.json({
      status: "online",
      service: "blood-donor-alert-fcm-server",
      radiusKm: ALERT_RADIUS_KM,
      timestamp: new Date().toISOString(),
    });
  }
);
