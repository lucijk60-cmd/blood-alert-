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
import com.example.util.GeoUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class BloodAlertForegroundService : Service() {

    private var firestoreListener: ListenerRegistration? = null
    private val PREFS_NAME = "blood_alert_service_prefs"
    private val KEY_NOTIFIED_IDS = "notified_req_ids"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createServiceNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildServiceNotification()
        startForeground(SERVICE_NOTIFICATION_ID, notification)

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
                description = "সার্বক্ষণিক জরুরি রক্তের আবেদন পর্যবেক্ষণ ও অ্যালার্ট সেবা।"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildServiceNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("ব্লাড ডোনার অ্যালার্ট সার্ভিস সক্রিয় 🩸")
            .setContentText("জরুরি রক্তের অ্যালার্ট আসলে সরাসরি আপনার মোবাইলের স্ক্রিনে বাজবে।")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun startFirestoreRealtimeListener() {
        if (firestoreListener != null) return

        try {
            val db = FirebaseFirestore.getInstance()
            val currentUid = FirebaseAuth.getInstance().currentUser?.uid

            // Listen to active emergency blood requests 24/7
            firestoreListener = db.collection("requests")
                .whereEqualTo("status", "ACTIVE")
                .addSnapshotListener { snapshots, error ->
                    if (error != null) {
                        Log.w(TAG, "Firestore listener error in background service: ${error.message}")
                        return@addSnapshotListener
                    }

                    if (snapshots != null) {
                        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        val notifiedIds = prefs.getStringSet(KEY_NOTIFIED_IDS, mutableSetOf())?.toMutableSet() ?: mutableSetOf()

                        for (dc in snapshots.documentChanges) {
                            if (dc.type == DocumentChange.Type.ADDED || dc.type == DocumentChange.Type.MODIFIED) {
                                val req = dc.document.toObject(BloodRequest::class.java).copy(requestId = dc.document.id)

                                // Don't notify own request or previously notified request
                                if (req.requestId.isNotBlank() && !notifiedIds.contains(req.requestId)) {
                                    if (currentUid == null || req.userId != currentUid) {
                                        notifiedIds.add(req.requestId)
                                        prefs.edit().putStringSet(KEY_NOTIFIED_IDS, notifiedIds).apply()

                                        Log.i(TAG, "New blood alert detected in background: ${req.bloodGroup} for ${req.patientName}")

                                        // 1. Play Emergency Alarm Tone & Vibration
                                        EmergencySoundHelper.playEmergencyAlarm(applicationContext)

                                        // 2. Send Heads-Up & Full-Screen Intent Notification
                                        EmergencyNotificationHelper.sendEmergencyAlertNotification(
                                            context = applicationContext,
                                            request = req,
                                            distanceKm = null
                                        )

                                        // 3. Launch the full-screen alert dialog over any running app or lockscreen
                                        EmergencyAlertActivity.launchAlert(
                                            context = applicationContext,
                                            request = req,
                                            distanceKm = null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Firestore listener: ${e.message}")
        }
    }

    override fun onDestroy() {
        firestoreListener?.remove()
        firestoreListener = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "BloodAlertService"
        private const val SERVICE_NOTIFICATION_ID = 9001
        private const val SERVICE_CHANNEL_ID = "blood_alert_background_service_channel"

        fun startService(context: Context) {
            try {
                val intent = Intent(context, BloodAlertForegroundService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Cannot start foreground service: ${e.message}")
            }
        }
    }
}
