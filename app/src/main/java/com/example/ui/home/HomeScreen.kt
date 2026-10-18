package com.example.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.BloodRequest
import com.example.data.model.UserProfile
import com.example.data.repository.BloodAlertRepository
import com.example.util.GeoUtils
import com.example.util.WhatsAppHelper
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    currentUserId: String,
    userProfile: UserProfile?,
    requests: List<BloodRequest>,
    userLat: Double?,
    userLon: Double?,
    repository: BloodAlertRepository,
    onNavigateToCreateRequest: () -> Unit,
    onOpenProfile: () -> Unit,
    onEnableLocationClicked: () -> Unit,
    onTriggerTestAlert: () -> Unit = {},
    isAdmin: Boolean = false,
    isSuperAdmin: Boolean = false,
    onOpenAdmin: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedFilterIndex by remember { mutableStateOf(0) }
    val filterTabs = listOf("সকল সক্রিয় আবেদন", "৩০ কিমি এর মধ্যে", "আমার রক্তের গ্রুপ")

    // Check notification permission state
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    var canDrawOverlays by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(context)
            } else {
                true
            }
        )
    }

    // Filtered requests list
    val filteredRequests = remember(requests, selectedFilterIndex, userLat, userLon, userProfile) {
        when (selectedFilterIndex) {
            1 -> {
                // Within 30 km
                if (userLat != null && userLon != null) {
                    requests.filter { req ->
                        if (req.latitude != null && req.longitude != null) {
                            val dist = GeoUtils.calculateDistanceKm(
                                userLat, userLon, req.latitude, req.longitude
                            )
                            dist <= GeoUtils.ALERT_RADIUS_KM
                        } else false
                    }
                } else requests
            }
            2 -> {
                // Matching donor blood group
                val myGroup = userProfile?.bloodGroup ?: "O+"
                requests.filter { req ->
                    GeoUtils.isBloodCompatible(myGroup, req.bloodGroup)
                }
            }
            else -> requests
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFBFBFB)),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // App Header Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFEBEE)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.blood_donor_icon_1791988947838),
                            contentDescription = "ব্লাড ডোনার অ্যালার্ট",
                            modifier = Modifier.size(32.dp).clip(CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "ব্লাড ডোনার অ্যালার্ট",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC62828)
                        )
                        Text(
                            text = if (userProfile?.isAvailableDonor == true) "রক্তদাতা সক্রিয় [${userProfile.bloodGroup}]" else "জরুরি রক্তের সেবা",
                            fontSize = 11.sp,
                            color = Color(0xFF666666)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isAdmin) {
                        IconButton(
                            onClick = onOpenAdmin,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (isSuperAdmin) Color(0xFFE8F5E9) else Color(0xFFFFEBEE))
                                .testTag("open_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = "অ্যাডমিন প্যানেল",
                                tint = if (isSuperAdmin) Color(0xFF2E7D32) else Color(0xFFC62828)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    // Profile button
                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF5F5F5))
                            .testTag("open_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "প্রোফাইল",
                            tint = Color(0xFFC62828)
                        )
                    }
                }
            }
            HorizontalDivider(color = Color(0xFFEEEEEE), thickness = 1.dp)
        }

        // Admin Quick Banner (If Admin / Super Admin)
        if (isAdmin) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { onOpenAdmin() },
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSuperAdmin) Color(0xFFE8F5E9) else Color(0xFFEDE7F6)
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isSuperAdmin) Color(0xFFA5D6A7) else Color(0xFFD1C4E9)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = if (isSuperAdmin) Color(0xFF2E7D32) else Color(0xFF512DA8),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isSuperAdmin) "👑 সুপার অ্যাডমিন কন্ট্রোল ও আপডেট পাবলিশার" else "🛡️ অ্যাডমিন ড্যাশবোর্ড ও আপডেট",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSuperAdmin) Color(0xFF1B5E20) else Color(0xFF311B92)
                            )
                        }
                        Text(
                            text = "প্রবেশ ➔",
                            fontSize = 12.sp,
                            color = if (isSuperAdmin) Color(0xFF2E7D32) else Color(0xFF512DA8),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 1. One Prominent Button: “জরুরি রক্তের আবেদন করুন”
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Button(
                    onClick = onNavigateToCreateRequest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .testTag("prominent_request_blood_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFC62828),
                        contentColor = Color.White
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Emergency,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "জরুরি রক্তের আবেদন করুন",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Notification & Location Permission Status Banner
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Direct Screen Overlay Alert Permission Status
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (canDrawOverlays) Color(0xFFF0FDF4) else Color(0xFFFEF2F2)
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (canDrawOverlays) Color(0xFFBBF7D0) else Color(0xFFFECACA)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (canDrawOverlays) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (canDrawOverlays) Color(0xFF16A34A) else Color(0xFFDC2626),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (canDrawOverlays) "সরাসরি ফুল-স্ক্রিন অ্যালার্ট চালু আছে 📱" else "সরাসরি ফুল-স্ক্রিন অ্যালার্ট অনুমতি প্রয়োজন",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (canDrawOverlays) Color(0xFF15803D) else Color(0xFF991B1B)
                                )
                                Text(
                                    text = if (canDrawOverlays) "টিকটক বা অন্য অ্যাপ চালানো কিংবা লক স্ক্রিনে সরাসরি অ্যালার্ট ভেসে উঠবে" else "অন্য অ্যাপ ব্যবহারের সময় বা ফোন লক থাকলে সরাসরি ভেসে ওঠার অনুমতি দিন",
                                    fontSize = 11.sp,
                                    color = if (canDrawOverlays) Color(0xFF166534) else Color(0xFF7F1D1D)
                                )
                            }
                        }

                        if (!canDrawOverlays && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            Button(
                                onClick = {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    context.startActivity(intent)
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("অনুমতি দিন", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Notification status
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (hasNotificationPermission) Color(0xFFE8F5E9) else Color(0xFFFFF3E0)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (hasNotificationPermission) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                                contentDescription = null,
                                tint = if (hasNotificationPermission) Color(0xFF2E7D32) else Color(0xFFE65100),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (hasNotificationPermission) "জরুরি নোটিফিকেশন চালু আছে" else "নোটিফিকেশন বন্ধ আছে",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (hasNotificationPermission) Color(0xFF1B5E20) else Color(0xFFBF360C)
                                )
                                Text(
                                    text = if (hasNotificationPermission) "জরুরি রক্তের অ্যালার্ট সাথে সাথে পাবেন" else "৩০ কিমি এর অ্যালার্ট পেতে অনুমতি দিন",
                                    fontSize = 11.sp,
                                    color = Color(0xFF555555)
                                )
                            }
                        }

                        if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("অনুমতি দিন", fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Location status banner
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (userLat != null) Color(0xFFF1F8E9) else Color(0xFFFAFAFA)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (userLat != null) Icons.Default.LocationOn else Icons.Default.LocationOff,
                                contentDescription = null,
                                tint = if (userLat != null) Color(0xFF2E7D32) else Color(0xFF757575),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (userLat != null) "আপনার অবস্থান: ৩০ কিমি অ্যালার্ট রেঞ্জ প্রস্তুত" else "অবস্থান নির্ণয় করা হয়নি",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (userLat != null) Color(0xFF1B5E20) else Color(0xFF424242)
                                )
                                Text(
                                    text = if (userLat != null) "নিকটস্থ রক্তদানের অনুরোধগুলো চিহ্নিত করা হবে" else "সঠিক দূরত্বের অ্যালার্টের জন্য লোকেশন চালু করুন",
                                    fontSize = 11.sp,
                                    color = Color(0xFF666666)
                                )
                            }
                        }

                        if (userLat == null) {
                            Button(
                                onClick = onEnableLocationClicked,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("লোকেশন চালু", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Emergency Screen Alert Demonstration & Test Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1F23)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF374151))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3E2723)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "জরুরি মোবাইল স্ক্রিন অ্যালার্ট সিস্টেম",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "মোবাইলের স্ক্রিনে সরাসরি ফুল-স্ক্রিন পপআপ সতর্কতা",
                                fontSize = 11.sp,
                                color = Color(0xFF9CA3AF)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "রক্তের জরুরি আবেদনের সময় আপনার ফোনের স্ক্রিনে সাইরেন, ভাইব্রেশন ও ফুল-স্ক্রিন পপআপ অ্যালার্ট আসবে। এখনই টেস্ট করতে বাটনে চাপুন:",
                        fontSize = 12.sp,
                        color = Color(0xFFD1D5DB),
                        lineHeight = 17.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onTriggerTestAlert,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("test_emergency_alert_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "🚨 টেস্ট স্ক্রিন অ্যালার্ট চালু করুন (পরীক্ষা)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Section Title & Filter Tabs
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "সক্রিয় রক্তের আবেদন (${GeoUtils.toBengaliNumber(filteredRequests.size)})",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF222222)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filterTabs.indices.toList()) { index ->
                        val isSelected = selectedFilterIndex == index
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isSelected) Color(0xFFC62828) else Color(0xFFEEEEEE))
                                .clickable { selectedFilterIndex = index }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = filterTabs[index],
                                color = if (isSelected) Color.White else Color(0xFF444444),
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }

        // Requests List Items
        if (filteredRequests.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 40.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFEEEEEE)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF9E9E9E),
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "বর্তমানে কোনো সক্রিয় আবেদন নেই।",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF666666),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "জরুরি রক্তের প্রয়োজন হলে উপরের লাল বাটনে ট্যাপ করে নতুন আবেদন তৈরি করুন।",
                            fontSize = 12.sp,
                            color = Color(0xFF888888),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        } else {
            items(filteredRequests, key = { it.requestId }) { request ->
                val distanceKm = remember(userLat, userLon, request.latitude, request.longitude) {
                    if (userLat != null && userLon != null && request.latitude != null && request.longitude != null) {
                        GeoUtils.calculateDistanceKm(
                            userLat, userLon, request.latitude, request.longitude
                        )
                    } else null
                }

                BloodRequestCard(
                    request = request,
                    distanceKm = distanceKm,
                    isCreator = request.userId == currentUserId,
                    onWhatsAppClick = {
                        WhatsAppHelper.openWhatsAppChat(
                            context = context,
                            rawNumber = request.whatsappNumber,
                            patientName = request.patientName,
                            bloodGroup = request.bloodGroup,
                            bagsCount = request.bagsCount
                        )
                    },
                    onMarkFulfilled = {
                        scope.launch {
                            repository.updateRequestStatus(request.requestId, "FULFILLED")
                        }
                    },
                    onCancelRequest = {
                        scope.launch {
                            repository.updateRequestStatus(request.requestId, "CANCELLED")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun BloodRequestCard(
    request: BloodRequest,
    distanceKm: Double?,
    isCreator: Boolean,
    onWhatsAppClick: () -> Unit,
    onMarkFulfilled: () -> Unit,
    onCancelRequest: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Blood Group Badge
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFC62828)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = request.bloodGroup,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = request.patientName,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E1E1E)
                        )
                        Text(
                            text = "${GeoUtils.toBengaliNumber(request.bagsCount)} ব্যাগ রক্ত প্রয়োজন",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFC62828)
                        )
                    }
                }

                // Distance Badge
                if (distanceKm != null) {
                    val isWithin30 = distanceKm <= GeoUtils.ALERT_RADIUS_KM
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isWithin30) Color(0xFFE8F5E9) else Color(0xFFF5F5F5))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = GeoUtils.formatDistanceBengali(distanceKm),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isWithin30) Color(0xFF2E7D32) else Color(0xFF666666)
                        )
                    }
                }
            }

            if (!request.reason.isNullOrBlank() || !request.locationName.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF9F9F9), RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    if (!request.locationName.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = Color(0xFF757575),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = request.locationName,
                                fontSize = 12.sp,
                                color = Color(0xFF444444)
                            )
                        }
                    }
                    if (!request.reason.isNullOrBlank()) {
                        Text(
                            text = "কারণ: ${request.reason}",
                            fontSize = 12.sp,
                            color = Color(0xFF666666),
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 7. WhatsApp Contact Button
                Button(
                    onClick = onWhatsAppClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("whatsapp_button_${request.requestId}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF25D366),
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "WhatsApp-এ যোগাযোগ",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // If user is creator: mark fulfilled or cancel
                if (isCreator) {
                    OutlinedButton(
                        onClick = onMarkFulfilled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text("সম্পন্ন", fontSize = 12.sp, color = Color(0xFF2E7D32))
                    }
                    OutlinedButton(
                        onClick = onCancelRequest,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Text("বাতিল", fontSize = 12.sp, color = Color(0xFFC62828))
                    }
                }
            }
        }
    }
}
