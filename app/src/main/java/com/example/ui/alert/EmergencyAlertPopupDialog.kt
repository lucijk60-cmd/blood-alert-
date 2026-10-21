package com.example.ui.alert

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BloodRequest
import com.example.util.EmergencySoundHelper
import com.example.util.GeoUtils
import com.example.util.WhatsAppHelper

/**
 * Emergency Alert Popup Dialog for in-app display.
 */
@Composable
fun EmergencyAlertPopupDialog(
    request: BloodRequest,
    distanceKm: Double? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    LaunchedEffect(request.requestId) {
        EmergencySoundHelper.playEmergencyAlarm(context)
    }

    DisposableEffect(Unit) {
        onDispose {
            EmergencySoundHelper.stopEmergencyAlarm()
        }
    }

    Dialog(
        onDismissRequest = {
            EmergencySoundHelper.stopEmergencyAlarm()
            onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        EmergencyAlertCard(
            request = request,
            distanceKm = distanceKm,
            onDismiss = {
                EmergencySoundHelper.stopEmergencyAlarm()
                onDismiss()
            }
        )
    }
}

/**
 * Shared Emergency Alert Card styled exactly like Screenshot_20261013-224331.
 * Used both in in-app dialog and in EmergencyAlertActivity.
 */
@Composable
fun EmergencyAlertCard(
    request: BloodRequest,
    distanceKm: Double? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF1E1F23))
            .border(1.5.dp, Color(0xFF3B3D44), RoundedCornerShape(24.dp))
            .padding(22.dp)
            .clickable(enabled = false) {} // Prevent click-through
            .testTag("emergency_alert_popup_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            // Glowing Urgent Warning Icon
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF4A1515)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "সতর্কবার্তা",
                    tint = Color(0xFFFF5252),
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Multi-language Alert Title matching the system screenshot
            Text(
                text = "الرسائل التحذيرية الطارئة\nজরুরি সতর্কবার্তা | Emergency Alert",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                lineHeight = 23.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Subtitle
            Text(
                text = "সতর্কতা / Warning",
                color = Color(0xFFFF8A80),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Urgent Message Body (Bengali)
            val bagsBengali = GeoUtils.toBengaliNumber(request.bagsCount)
            val distanceText = if (distanceKm != null) " (আপনার থেকে ${GeoUtils.formatDistanceBengali(distanceKm)} দূরে)" else ""
            val locationInfo = request.locationName?.takeIf { it.isNotBlank() } ?: "নিকটস্থ হাসপাতাল / এলাকা"

            Text(
                text = "রোগী ${request.patientName}-এর জন্য জরুরি ভিত্তিতে ${request.bloodGroup} রক্তের $bagsBengali ব্যাগ প্রয়োজন$distanceText।\n\nস্থান/হাসপাতাল: $locationInfo${request.reason?.takeIf { it.isNotBlank() }?.let { "\nজরুরি কারণ: $it" } ?: ""}\n\nনিকটস্থ ৩০ কিমি সীমার উপযুক্ত রক্তদাতাদের দ্রুত যোগাযোগ করে জীবন বাঁচাতে এগিয়ে আসার অনুরোধ করা হচ্ছে।",
                color = Color(0xFFE2E8F0),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Urgent Message Body (English)
            Text(
                text = "Urgent: ${request.bloodGroup} blood required for ${request.patientName} at $locationInfo. If you are an eligible donor nearby, please respond immediately.",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Action Buttons: Call & WhatsApp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Call Direct Button
                Button(
                    onClick = {
                        EmergencySoundHelper.stopEmergencyAlarm()
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${request.whatsappNumber}"))
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("কল দিন", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }

                // WhatsApp Button
                Button(
                    onClick = {
                        EmergencySoundHelper.stopEmergencyAlarm()
                        WhatsAppHelper.openWhatsAppChat(
                            context = context,
                            rawNumber = request.whatsappNumber,
                            patientName = request.patientName,
                            bloodGroup = request.bloodGroup,
                            bagsCount = request.bagsCount
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("WhatsApp", fontSize = 13.sp, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            // Google Maps Directions Button (if coordinates present)
            if (request.latitude != null && request.longitude != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        EmergencySoundHelper.stopEmergencyAlarm()
                        com.example.util.GeoUtils.openGoogleMapsDirections(
                            context = context,
                            lat = request.latitude,
                            lon = request.longitude,
                            label = "${request.patientName} (${request.bloodGroup} রক্ত প্রয়োজন)"
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF60A5FA)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3B82F6)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Directions,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = Color(0xFF60A5FA)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "📍 গুগল ম্যাপে অবস্থান ও দিকনির্দেশনা দেখুন",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF60A5FA)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Big Centered Green OK Button (matching Screenshot_20261013-224331)
            Button(
                onClick = {
                    EmergencySoundHelper.stopEmergencyAlarm()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF15803D)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("emergency_alert_ok_button")
            ) {
                Text(
                    text = "ঠিক আছে (OK)",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
