package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.filled.AdminPanelSettings
import com.example.BuildConfig
import com.example.data.model.AdminUser
import com.example.data.model.BloodRequest
import com.example.data.model.UserProfile
import com.example.data.repository.BloodAlertRepository
import android.os.Build
import com.example.ui.admin.AdminControlScreen
import com.example.ui.alert.EmergencyAlertPopupDialog
import com.example.ui.auth.AuthScreen
import com.example.ui.chat.DonorHealthChatScreen
import com.example.ui.home.HomeScreen
import com.example.ui.profile.DonorProfileDialog
import com.example.ui.request.BloodRequestScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.update.InAppUpdateDialog
import com.example.util.EmergencyNotificationHelper
import com.example.util.GeoUtils
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EmergencyNotificationHelper.createNotificationChannel(this)

        // Start 24/7 background blood alert listener service
        com.example.service.BloodAlertForegroundService.startService(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        enableEdgeToEdge()

        setContent {
            MyApplicationTheme {
                MainApp()
            }
        }
    }
}

@Composable
fun MainApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { FirebaseAuth.getInstance() }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { currentAuth ->
            currentUser = currentAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    if (currentUser == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = auth.currentUser
            }
        )
    } else {
        val uid = currentUser!!.uid
        val currentEmail = currentUser!!.email
        val isSuperAdmin = AdminUser.isSuperAdmin(currentEmail)
        val repository = remember(context) { BloodAlertRepository(context) }

        val adminsList by repository.observeAdmins().collectAsState(initial = emptyList())
        val isAdmin = isSuperAdmin || adminsList.any { it.email.equals(currentEmail, ignoreCase = true) }

        // In-App Update state
        val updateConfig by repository.observeAppUpdateConfig().collectAsState(initial = null)
        var dismissedUpdateVersionCode by remember { mutableStateOf<Long?>(null) }

        // Navigation state: 0 = Home, 1 = Blood Request Form, 2 = Donor Health Chat, 3 = Admin
        var selectedTab by remember { mutableIntStateOf(0) }
        var showProfileDialog by remember { mutableStateOf(false) }

        // Mobile Screen Emergency Alert Dialog state (like Screenshot_20261013-224331)
        var activeEmergencyAlert by remember { mutableStateOf<BloodRequest?>(null) }
        var alertDistanceKm by remember { mutableStateOf<Double?>(null) }

        // GPS coordinates
        var userLat by remember { mutableStateOf<Double?>(null) }
        var userLon by remember { mutableStateOf<Double?>(null) }

        // Location permission launcher
        val locationLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (granted) {
                fetchLocation(context) { lat, lon ->
                    userLat = lat
                    userLon = lon
                }
            }
        }

        LaunchedEffect(Unit) {
            val hasLocation = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (hasLocation) {
                fetchLocation(context) { lat, lon ->
                    userLat = lat
                    userLon = lon
                }
            }
        }

        // Realtime data from Firestore
        val profile by repository.observeUserProfile(uid).collectAsState(initial = null)
        val activeRequests by repository.observeActiveRequests().collectAsState(initial = emptyList())

        // Cache donor profile so background service can check blood compatibility
        LaunchedEffect(profile) {
            profile?.let { p ->
                com.example.service.BloodAlertForegroundService.saveDonorProfileCache(
                    context,
                    p.bloodGroup,
                    p.isAvailableDonor
                )
            }
        }

        // 30-km Emergency Notification Trigger (prevents duplicate alerts & excludes own requests)
        LaunchedEffect(activeRequests, userLat, userLon, profile) {
            val donorLat = userLat
            val donorLon = userLon
            val notificationsOn = profile?.notificationsEnabled ?: true
            val isAvailable = profile?.isAvailableDonor ?: true

            val servicePrefs = context.getSharedPreferences("blood_alert_service_prefs", Context.MODE_PRIVATE)
            val ownCreatedIds = servicePrefs.getStringSet("own_created_req_ids", emptySet()) ?: emptySet()

            if (donorLat != null && donorLon != null && notificationsOn && isAvailable) {
                for (req in activeRequests) {
                    val isOwnRequest = req.userId == uid ||
                            (currentEmail != null && req.userId.equals(currentEmail, ignoreCase = true)) ||
                            ownCreatedIds.contains(req.requestId)

                    if (!isOwnRequest) {
                        val isDonorLocValid = com.example.service.BloodAlertForegroundService.isValidCoordinate(donorLat, donorLon)
                        val isPatientLocValid = com.example.service.BloodAlertForegroundService.isValidCoordinate(req.latitude, req.longitude)

                        if (isDonorLocValid && isPatientLocValid) {
                            val dist = GeoUtils.calculateDistanceKm(
                                donorLat, donorLon, req.latitude!!, req.longitude!!
                            )
                            if (dist <= GeoUtils.ALERT_RADIUS_KM) {
                                val myBloodGroup = profile?.bloodGroup ?: "O+"
                                if (GeoUtils.isBloodCompatible(myBloodGroup, req.bloodGroup)) {
                                    if (com.example.service.BloodAlertForegroundService.claimAlertNotification(context, req.requestId)) {
                                        EmergencyNotificationHelper.sendEmergencyAlertNotification(
                                            context = context,
                                            request = req,
                                            distanceKm = dist
                                        )
                                        activeEmergencyAlert = req
                                        alertDistanceKm = dist
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // BackHandler for sub-tabs
        BackHandler(enabled = selectedTab != 0) {
            selectedTab = 0
        }

        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = Color.White,
                    tonalElevation = 8.dp
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Home,
                                contentDescription = "মূল পাতা",
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = { Text("মূল পাতা", fontSize = 11.sp, fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFFC62828),
                            selectedTextColor = Color(0xFFC62828),
                            indicatorColor = Color(0xFFFFEBEE)
                        ),
                        modifier = Modifier.testTag("nav_item_home")
                    )

                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Emergency,
                                contentDescription = "রক্তের আবেদন",
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = { Text("রক্তের আবেদন", fontSize = 11.sp, fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFFC62828),
                            selectedTextColor = Color(0xFFC62828),
                            indicatorColor = Color(0xFFFFEBEE)
                        ),
                        modifier = Modifier.testTag("nav_item_request")
                    )

                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = "স্বাস্থ্য পরামর্শ",
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = { Text("স্বাস্থ্য পরামর্শ", fontSize = 11.sp, fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFFC62828),
                            selectedTextColor = Color(0xFFC62828),
                            indicatorColor = Color(0xFFFFEBEE)
                        ),
                        modifier = Modifier.testTag("nav_item_health_chat")
                    )

                    if (isAdmin) {
                        NavigationBarItem(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = "অ্যাডমিন",
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            label = { Text(if (isSuperAdmin) "সুপার অ্যাডমিন" else "অ্যাডমিন", fontSize = 10.sp, fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color(0xFFC62828),
                                selectedTextColor = Color(0xFFC62828),
                                indicatorColor = Color(0xFFFFEBEE)
                            ),
                            modifier = Modifier.testTag("nav_item_admin")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> HomeScreen(
                        currentUserId = uid,
                        userProfile = profile,
                        requests = activeRequests,
                        userLat = userLat,
                        userLon = userLon,
                        repository = repository,
                        isAdmin = isAdmin,
                        isSuperAdmin = isSuperAdmin,
                        onOpenAdmin = { selectedTab = 3 },
                        onNavigateToCreateRequest = { selectedTab = 1 },
                        onOpenProfile = { showProfileDialog = true },
                        onEnableLocationClicked = {
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        onTriggerTestAlert = {
                            // Triggers realistic mobile screen alert (matching Screenshot_20261013-224331)
                            val testAlert = BloodRequest(
                                requestId = "test_alert_${System.currentTimeMillis()}",
                                userId = "test_alert_system",
                                patientName = "হাসান মাহমুদ (আইসিইউ রোগী)",
                                bloodGroup = profile?.bloodGroup ?: "O+",
                                bagsCount = 2L,
                                locationName = "ঢাকা মেডিকেল কলেজ হাসপাতাল (জরুরি সার্জারি ব্লক)",
                                latitude = (userLat ?: 23.726) + 0.015,
                                longitude = (userLon ?: 90.397) + 0.015,
                                whatsappNumber = "01700000000",
                                reason = "জরুরি ওপেন হার্ট সার্জারি ও তীব্র রক্তক্ষরণ"
                            )
                            EmergencyNotificationHelper.sendEmergencyAlertNotification(
                                context = context,
                                request = testAlert,
                                distanceKm = 2.4
                            )
                            activeEmergencyAlert = testAlert
                            alertDistanceKm = 2.4
                        }
                    )
                    1 -> BloodRequestScreen(
                        currentUserId = uid,
                        repository = repository,
                        userLat = userLat,
                        userLon = userLon,
                        onRequestSubmitted = { selectedTab = 0 }
                    )
                    2 -> DonorHealthChatScreen()
                    3 -> AdminControlScreen(
                        repository = repository,
                        onBack = { selectedTab = 0 }
                    )
                }
            }

            if (showProfileDialog) {
                DonorProfileDialog(
                    currentProfile = profile,
                    onSaveProfile = { updated ->
                        scope.launch {
                            repository.saveUserProfile(updated)
                        }
                    },
                    onSignOut = {
                        auth.signOut()
                    },
                    onDismiss = { showProfileDialog = false }
                )
            }

            // Mobile Screen Emergency Alert Dialog Popup (matching Screenshot_20261013-224331)
            activeEmergencyAlert?.let { alertReq ->
                EmergencyAlertPopupDialog(
                    request = alertReq,
                    distanceKm = alertDistanceKm,
                    onDismiss = { activeEmergencyAlert = null }
                )
            }

            // In-App Direct APK Update Dialog
            updateConfig?.let { cfg ->
                if (cfg.latestVersionCode > BuildConfig.VERSION_CODE && dismissedUpdateVersionCode != cfg.latestVersionCode) {
                    InAppUpdateDialog(
                        config = cfg,
                        onDismiss = { dismissedUpdateVersionCode = cfg.latestVersionCode }
                    )
                }
            }
        }
    }
}

private fun fetchLocation(context: Context, onLocation: (Double, Double) -> Unit) {
    try {
        val client = LocationServices.getFusedLocationProviderClient(context)
        client.lastLocation.addOnSuccessListener { loc: Location? ->
            if (loc != null && com.example.service.BloodAlertForegroundService.isValidCoordinate(loc.latitude, loc.longitude)) {
                onLocation(loc.latitude, loc.longitude)
                com.example.service.BloodAlertForegroundService.saveUserLocation(context, loc.latitude, loc.longitude)
            } else {
                client.getCurrentLocation(com.google.android.gms.location.Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                    .addOnSuccessListener { curLoc: Location? ->
                        if (curLoc != null && com.example.service.BloodAlertForegroundService.isValidCoordinate(curLoc.latitude, curLoc.longitude)) {
                            onLocation(curLoc.latitude, curLoc.longitude)
                            com.example.service.BloodAlertForegroundService.saveUserLocation(context, curLoc.latitude, curLoc.longitude)
                        }
                    }
            }
        }
    } catch (e: SecurityException) {
        // Ignored
    }
}
