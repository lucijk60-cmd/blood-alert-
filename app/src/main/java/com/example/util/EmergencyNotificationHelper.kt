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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.data.model.BloodRequest
import com.example.ui.alert.EmergencyAlertActivity
import java.net.URLEncoder

object EmergencyNotificationHelper {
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
        // 1. Wake device screen and CPU
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                "BloodAlert:EmergencyNotificationWakeLock"
            )
            wakeLock?.acquire(8000L)
        } catch (e: Exception) {
            Log.w("EmergencyNotificationHelper", "WakeLock acquire failed: ${e.message}")
        }

        // 2. Play emergency alarm tone and buzzer
        EmergencySoundHelper.playEmergencyAlarm(context)

        val distanceInfo = if (distanceKm != null) " (${GeoUtils.formatDistanceBengali(distanceKm)} দূরে)" else ""
        val bagsText = GeoUtils.toBengaliNumber(request.bagsCount)
        val title = "🚨 জরুরি সতর্কবার্তা! রক্তের প্রয়োজন [${request.bloodGroup}]"
        val contentText = "${request.patientName} এর জন্য $bagsText ব্যাগ ${request.bloodGroup} রক্ত প্রয়োজন$distanceInfo।"

        // Full-screen Intent: immediately displays the Emergency Alert Dialog over whatever app the user is in
        val alertScreenIntent = Intent(context, EmergencyAlertActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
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

        // Action Intent: Open WhatsApp
        val cleanedNumber = WhatsAppHelper.cleanPhoneNumber(request.whatsappNumber)
        val waMessage = "আসসালামু আলাইকুম, আমি 'ব্লাড ডোনার অ্যালার্ট' অ্যাপে ${request.patientName} এর জন্য ${request.bloodGroup} রক্তের জরুরি আবেদন দেখেছি।"
        val encodedMessage = URLEncoder.encode(waMessage, "UTF-8")
        val waUri = Uri.parse("https://wa.me/$cleanedNumber?text=$encodedMessage")
        val waIntent = Intent(Intent.ACTION_VIEW, waUri)
        val waPendingIntent = PendingIntent.getActivity(
            context,
            request.requestId.hashCode() + 1,
            waIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$contentText\n${request.locationName?.takeIf { it.isNotBlank() }?.let { "স্থান/হাসপাতাল: $it\n" } ?: ""}${request.reason?.takeIf { it.isNotBlank() }?.let { "জরুরি কারণ: $it\n" } ?: ""}📞 যোগাযোগ: ${request.whatsappNumber}")
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPendingIntent)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .addAction(
                android.R.drawable.ic_menu_send,
                "WhatsApp-এ যোগাযোগ",
                waPendingIntent
            )
            .build()

        // Post notification if permission granted
        var canPost = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                canPost = false
            }
        }

        if (canPost) {
            try {
                NotificationManagerCompat.from(context).notify(
                    request.requestId.hashCode(),
                    notification
                )
            } catch (e: Exception) {
                Log.w("EmergencyNotificationHelper", "Notification post failed: ${e.message}")
            }
        }

        // 3. Directly launch the screen alert window over any app
        EmergencyAlertActivity.launchAlert(context, request, distanceKm)
    }
}
