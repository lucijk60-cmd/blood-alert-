package com.example.ui.alert

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.data.model.BloodRequest
import com.example.ui.theme.MyApplicationTheme
import com.example.util.EmergencySoundHelper

/**
 * Full-screen Emergency Alert Activity displayed directly over lock screen or other apps.
 * Utilizes WindowManager flags and KeyguardManager dismiss for maximum urgency.
 */
class EmergencyAlertActivity : ComponentActivity() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var currentRequest by mutableStateOf<BloodRequest?>(null)
    private var currentDistanceKm by mutableStateOf<Double?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. Wake up device screen from sleep / lock
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            wakeLock = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                "BloodAlert:EmergencyWakeLock"
            )?.apply {
                acquire(15000L) // 15 seconds
            }
        } catch (e: Exception) {
            Log.w("EmergencyAlertActivity", "WakeLock acquire failed: ${e.message}")
        }

        // 2. Ensure activity displays over lock screen & turns screen on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
        }

        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        parseIntent(intent)

        // 3. Play emergency sound if not already playing
        if (!EmergencySoundHelper.isAlarmPlaying()) {
            EmergencySoundHelper.playEmergencyAlarm(this)
        }

        setContent {
            MyApplicationTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xCC000000))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .clickable {
                            EmergencySoundHelper.stopEmergencyAlarm()
                            finish()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    currentRequest?.let { req ->
                        EmergencyAlertCard(
                            request = req,
                            distanceKm = currentDistanceKm,
                            onDismiss = {
                                EmergencySoundHelper.stopEmergencyAlarm()
                                finish()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIntent(intent)
    }

    private fun parseIntent(intent: Intent) {
        val reqId = intent.getStringExtra("EXTRA_REQ_ID") ?: "alert_${System.currentTimeMillis()}"
        val patientName = intent.getStringExtra("EXTRA_PATIENT_NAME") ?: "জরুরি রোগী"
        val bloodGroup = intent.getStringExtra("EXTRA_BLOOD_GROUP") ?: "O+"
        val bagsCount = intent.getLongExtra("EXTRA_BAGS_COUNT", 1L)
        val locationName = intent.getStringExtra("EXTRA_LOCATION_NAME") ?: "জরুরি বিভাগ / হাসপাতাল"
        val whatsappNumber = intent.getStringExtra("EXTRA_WHATSAPP") ?: ""
        val reason = intent.getStringExtra("EXTRA_REASON")
        val dist = if (intent.hasExtra("EXTRA_DISTANCE_KM")) intent.getDoubleExtra("EXTRA_DISTANCE_KM", 0.0) else null

        currentRequest = BloodRequest(
            requestId = reqId,
            patientName = patientName,
            bloodGroup = bloodGroup,
            bagsCount = bagsCount,
            locationName = locationName,
            whatsappNumber = whatsappNumber,
            reason = reason
        )
        currentDistanceKm = dist
    }

    override fun onDestroy() {
        EmergencySoundHelper.stopEmergencyAlarm()
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (e: Exception) {
            Log.w("EmergencyAlertActivity", "WakeLock release error: ${e.message}")
        }
        super.onDestroy()
    }
}
