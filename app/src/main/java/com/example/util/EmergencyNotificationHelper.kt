package com.example.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.model.BloodRequest
import com.example.ui.alert.EmergencyAlertActivity
import java.net.URLEncoder

/**
 * Reliable Emergency Notification and Full-Screen Alert Helper.
 * Strictly adheres to Android 10+ background activity launch restrictions,
 * Android 13+ notification permissions, and Android 14+ full-screen intent rules.
 */
object EmergencyNotificationHelper {
    private const val TAG = "EmergencyNotification"
    const val CHANNEL_ID = "blood_emergency_alerts_channel"
    private const val CHANNEL_NAME = "জরুরি রক্তের অ্যালার্ট"
    private const val CHANNEL_DESC = "৩০ কিলোমিটার এলাকার মধ্যে জরুরি রক্তের প্রয়োজন হলে তাৎক্ষণিক নোটিফিকেশন।"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
                enableLights(true)
                lightColor = android.graphics.Color.RED
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 250, 600, 250, 900)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                // Avoid channel audio conflict since EmergencySoundHelper coordinates sound
                setSound(null, null)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun sendEmergencyAlertNotification(
        context: Context,
        request: BloodRequest,
        distanceKm: Double? = null
    ) {
        // 1. Wake device screen and CPU so user sees alert immediately
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                "BloodAlert:EmergencyNotificationWakeLock"
            )
            wakeLock?.acquire(10000L) // 10 seconds
        } catch (e: Exception) {
            Log.w(TAG, "WakeLock acquire failed: ${e.message}")
        }

        // 2. Play coordinated emergency alarm tone and buzzer
        EmergencySoundHelper.playEmergencyAlarm(context)

        val distanceInfo = if (distanceKm != null) " (${GeoUtils.formatDistanceBengali(distanceKm)} দূরে)" else ""
        val bagsText = GeoUtils.toBengaliNumber(request.bagsCount)
        val title = "🚨 জরুরি সতর্কবার্তা! রক্তের প্রয়োজন [${request.bloodGroup}]"
        val contentText = "${request.patientName} এর জন্য $bagsText ব্যাগ ${request.bloodGroup} রক্ত প্রয়োজন$distanceInfo।"

        // 3. Full-screen Intent: displays EmergencyAlertActivity on lock screen or as Heads-Up Notification
        val alertScreenIntent = Intent(context, EmergencyAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("EXTRA_REQ_ID", request.requestId)
            putExtra("EXTRA_PATIENT_NAME", request.patientName)
            putExtra("EXTRA_BLOOD_GROUP", request.bloodGroup)
            putExtra("EXTRA_BAGS_COUNT", request.bagsCount)
            putExtra("EXTRA_LOCATION_NAME", request.locationName)
            putExtra("EXTRA_WHATSAPP", request.whatsappNumber)
            putExtra("EXTRA_REASON", request.reason)
            distanceKm?.let { putExtra("EXTRA_DISTANCE_KM", it) }
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            request.requestId.hashCode(),
            alertScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 4. Action Intent: Open WhatsApp
        val cleanedNumber = WhatsAppHelper.cleanPhoneNumber(request.whatsappNumber)
        val waMessage = "আসসালামু আলাইকুম, আমি 'ব্লাড ডোনার অ্যালার্ট' অ্যাপে ${request.patientName} এর জন্য ${request.bloodGroup} রক্তের জরুরি আবেদন দেখেছি।"
        val encodedMessage = try { URLEncoder.encode(waMessage, "UTF-8") } catch (_: Exception) { "" }
        val waUri = Uri.parse("https://wa.me/$cleanedNumber?text=$encodedMessage")
        val waIntent = Intent(Intent.ACTION_VIEW, waUri)
        val waPendingIntent = PendingIntent.getActivity(
            context,
            request.requestId.hashCode() + 1,
            waIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 5. Action Intent: Direct Dial Phone
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${request.whatsappNumber}")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val dialPendingIntent = PendingIntent.getActivity(
            context,
            request.requestId.hashCode() + 2,
            dialIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Android 14+ Full-Screen Intent permission check
        val canUseFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.canUseFullScreenIntent() ?: true
        } else {
            true
        }

        val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$contentText\n${request.locationName?.takeIf { it.isNotBlank() }?.let { "স্থান/হাসপাতাল: $it\n" } ?: ""}${request.reason?.takeIf { it.isNotBlank() }?.let { "জরুরি কারণ: $it\n" } ?: ""}📞 যোগাযোগ: ${request.whatsappNumber}")
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPendingIntent)
            .setAutoCancel(true)
            .setOngoing(false)
            .setSound(null) // Avoid duplicate sound; EmergencySoundHelper handles siren
            .addAction(
                android.R.drawable.ic_menu_call,
                "কল দিন",
                dialPendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_send,
                "WhatsApp",
                waPendingIntent
            )

        if (canUseFullScreen) {
            notificationBuilder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        val notification = notificationBuilder.build()

        // 6. Post notification if permission granted (Android 13+ check)
        var canPost = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                canPost = false
                Log.w(TAG, "POST_NOTIFICATIONS permission not granted. Notification display skipped.")
            }
        }

        if (canPost) {
            try {
                NotificationManagerCompat.from(context).notify(
                    request.requestId.hashCode(),
                    notification
                )
            } catch (e: Exception) {
                Log.w(TAG, "Notification post failed: ${e.message}")
            }
        }

        // 7. Directly launch activity ONLY if Display over other apps (Overlay) is granted,
        // respecting Android 10+ background activity launch restrictions.
        // If not granted, the system fullScreenIntent and Heads-Up Notification handle display safely.
        val canDrawOverOtherApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }

        if (canDrawOverOtherApps) {
            try {
                context.startActivity(alertScreenIntent)
            } catch (e: Exception) {
                Log.w(TAG, "Direct activity launch failed: ${e.message}")
            }
        } else {
            Log.d(TAG, "Display over other apps not granted; falling back to FullScreenIntent Heads-Up notification.")
        }
    }
}
