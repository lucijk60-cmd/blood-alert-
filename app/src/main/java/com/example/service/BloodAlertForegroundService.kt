package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.BloodRequest
import com.example.ui.alert.EmergencyAlertActivity
import com.example.util.EmergencyNotificationHelper
import com.example.util.EmergencySoundHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class BloodAlertForegroundService : Service() {

    private var firestoreListener: ListenerRegistration? = null

    private val prefsName = "blood_alert_service_prefs"
    private val keyNotifiedIds = "notified_req_ids"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createServiceNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {
        startForeground(
            SERVICE_NOTIFICATION_ID,
            buildServiceNotification()
        )

        startFirestoreRealtimeListener()

        return START_STICKY
    }

    private fun createServiceNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "ব্লাড ডোনার অ্যালার্ট মনিটর",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description =
                    "জরুরি রক্তের আবেদন পর্যবেক্ষণ ও অ্যালার্ট সেবা।"
                setShowBadge(false)
            }

            val manager =
                getSystemService(Context.NOTIFICATION_SERVICE)
                        as NotificationManager

            manager.createNotificationChannel(channel)
        }
    }

    private fun buildServiceNotification(): Notification {
        val openAppIntent = Intent(
            this,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(
            this,
            SERVICE_CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("ব্লাড ডোনার অ্যালার্ট সার্ভিস সক্রিয় 🩸")
            .setContentText(
                "জরুরি রক্তের আবেদনের জন্য পর্যবেক্ষণ চলছে।"
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun startFirestoreRealtimeListener() {
        if (firestoreListener != null) return

        val currentUid =
            FirebaseAuth.getInstance().currentUser?.uid

        if (currentUid == null) {
            Log.w(TAG, "ব্যবহারকারী লগইন করা নেই।")
            stopSelf()
            return
        }

        try {
            val db = FirebaseFirestore.getInstance()

            firestoreListener = db.collection("requests")
                .whereEqualTo("status", "ACTIVE")
                .addSnapshotListener { snapshots, error ->

                    if (error != null) {
                        Log.e(
                            TAG,
                            "Firestore listener error",
                            error
                        )
                        return@addSnapshotListener
                    }

                    if (snapshots == null) return@addSnapshotListener

                    for (dc in snapshots.documentChanges) {

                        // Only process newly added documents.
                        // Existing documents and edits won't trigger
                        // another emergency alarm.
                        if (dc.type != DocumentChange.Type.ADDED) {
                            continue
                        }

                        try {
                            val req = dc.document
                                .toObject(BloodRequest::class.java)
                                .copy(requestId = dc.document.id)

                            // Ignore invalid IDs and own requests
                            if (req.requestId.isBlank()) continue
                            if (req.userId == currentUid) continue

                            val ownCreatedIds = getSharedPreferences(prefsName, Context.MODE_PRIVATE)
                                .getStringSet("own_created_req_ids", emptySet()) ?: emptySet()
                            if (req.requestId in ownCreatedIds) continue

                            // 30 km radius check
                            val locPrefs = getSharedPreferences("user_location_prefs", Context.MODE_PRIVATE)
                            val savedLat = if (locPrefs.contains("last_lat")) locPrefs.getFloat("last_lat", 0f).toDouble() else null
                            val savedLon = if (locPrefs.contains("last_lon")) locPrefs.getFloat("last_lon", 0f).toDouble() else null
                            var calculatedDist: Double? = null
                            if (savedLat != null && savedLon != null && req.latitude != null && req.longitude != null) {
                                calculatedDist = com.example.util.GeoUtils.calculateDistanceKm(savedLat, savedLon, req.latitude, req.longitude)
                                if (calculatedDist > com.example.util.GeoUtils.ALERT_RADIUS_KM) {
                                    Log.i(TAG, "Request is ${calculatedDist}km away (>30km). Alert skipped.")
                                    continue
                                }
                            }

                            // Atomically reserve this ID locally before displaying the alert
                            if (!markRequestAsNotified(req.requestId)) {
                                continue
                            }

                            Log.i(
                                TAG,
                                "New blood request within range: ${req.bloodGroup} for ${req.patientName}, dist: $calculatedDist km"
                            )

                            EmergencySoundHelper.playEmergencyAlarm(
                                applicationContext
                            )

                            EmergencyNotificationHelper
                                .sendEmergencyAlertNotification(
                                    context = applicationContext,
                                    request = req,
                                    distanceKm = calculatedDist
                                )

                            EmergencyAlertActivity.launchAlert(
                                context = applicationContext,
                                request = req,
                                distanceKm = calculatedDist
                            )

                        } catch (e: Exception) {
                            Log.e(
                                TAG,
                                "Failed to process blood request",
                                e
                            )
                        }
                    }
                }

        } catch (e: Exception) {
            Log.e(
                TAG,
                "Failed to start Firestore listener",
                e
            )
        }
    }

    @Synchronized
    private fun markRequestAsNotified(
        requestId: String
    ): Boolean {
        if (requestId.isBlank()) return false

        val prefs = getSharedPreferences(
            prefsName,
            Context.MODE_PRIVATE
        )

        val ids = prefs.getStringSet(
            keyNotifiedIds,
            emptySet()
        )?.toMutableSet() ?: mutableSetOf()

        if (requestId in ids) return false

        ids.add(requestId)

        // Keep the most recent 500 IDs to avoid unlimited growth.
        val limitedIds = ids.toList()
            .takeLast(MAX_NOTIFIED_IDS)
            .toSet()

        // Commit synchronously before showing the alert.
        return prefs.edit()
            .putStringSet(keyNotifiedIds, limitedIds)
            .commit()
    }

    override fun onDestroy() {
        firestoreListener?.remove()
        firestoreListener = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BloodAlertService"

        private const val SERVICE_NOTIFICATION_ID = 9001

        private const val SERVICE_CHANNEL_ID =
            "blood_alert_background_service_channel"

        private const val MAX_NOTIFIED_IDS = 500

        fun recordOwnCreatedRequest(context: Context, requestId: String) {
            try {
                val prefs = context.getSharedPreferences("blood_alert_service_prefs", Context.MODE_PRIVATE)
                val ownSet = prefs.getStringSet("own_created_req_ids", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
                ownSet.add(requestId)

                val notifiedSet = prefs.getStringSet("notified_req_ids", mutableSetOf())?.toMutableSet() ?: mutableSetOf()
                notifiedSet.add(requestId)

                prefs.edit()
                    .putStringSet("own_created_req_ids", ownSet)
                    .putStringSet("notified_req_ids", notifiedSet)
                    .apply()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to record own created request: ${e.message}")
            }
        }

        fun saveUserLocation(context: Context, lat: Double, lon: Double) {
            try {
                val prefs = context.getSharedPreferences("user_location_prefs", Context.MODE_PRIVATE)
                prefs.edit()
                    .putFloat("last_lat", lat.toFloat())
                    .putFloat("last_lon", lon.toFloat())
                    .putLong("last_time", System.currentTimeMillis())
                    .apply()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save user location: ${e.message}")
            }
        }

        fun startService(context: Context) {
            try {
                val intent = Intent(
                    context,
                    BloodAlertForegroundService::class.java
                )

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }

            } catch (e: Exception) {
                Log.e(
                    TAG,
                    "Cannot start foreground service",
                    e
                )
            }
        }
    }
}
