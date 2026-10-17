package com.example.ui.alert

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.data.model.BloodRequest
import com.example.ui.theme.MyApplicationTheme
import com.example.util.EmergencySoundHelper

class EmergencyAlertActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ensure activity wakes up device and displays over lock screen / other apps
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        val reqId = intent.getStringExtra("EXTRA_REQ_ID") ?: "alert_${System.currentTimeMillis()}"
        val patientName = intent.getStringExtra("EXTRA_PATIENT_NAME") ?: "রোগী"
        val bloodGroup = intent.getStringExtra("EXTRA_BLOOD_GROUP") ?: "O+"
        val bagsCount = intent.getLongExtra("EXTRA_BAGS_COUNT", 1L)
        val locationName = intent.getStringExtra("EXTRA_LOCATION_NAME") ?: "জরুরি বিভাগ"
        val whatsappNumber = intent.getStringExtra("EXTRA_WHATSAPP") ?: ""
        val reason = intent.getStringExtra("EXTRA_REASON")
        val distanceKm = if (intent.hasExtra("EXTRA_DISTANCE_KM")) intent.getDoubleExtra("EXTRA_DISTANCE_KM", 0.0) else null

        val bloodRequest = BloodRequest(
            requestId = reqId,
            patientName = patientName,
            bloodGroup = bloodGroup,
            bagsCount = bagsCount,
            locationName = locationName,
            whatsappNumber = whatsappNumber,
            reason = reason
        )

        // Trigger alarm siren and vibration
        EmergencySoundHelper.playEmergencyAlarm(this)

        setContent {
            MyApplicationTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x99000000))
                ) {
                    EmergencyAlertPopupDialog(
                        request = bloodRequest,
                        distanceKm = distanceKm,
                        onDismiss = {
                            finish()
                        }
                    )
                }
            }
        }
    }

    companion object {
        fun launchAlert(
            context: Context,
            request: BloodRequest,
            distanceKm: Double? = null
        ) {
            val intent = Intent(context, EmergencyAlertActivity::class.java).apply {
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
            try {
                context.startActivity(intent)
            } catch (e: Exception) {
                // If direct activity launch from background is restricted by Android OS version,
                // the full-screen intent in notification handles it automatically!
            }
        }
    }
}
