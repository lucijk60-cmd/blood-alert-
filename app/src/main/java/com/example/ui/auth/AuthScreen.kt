package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.UserProfile
import com.example.data.repository.getAppFirestore
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val credentialManager = remember { CredentialManager.create(context) }
    val auth = remember { FirebaseAuth.getInstance() }

    // 0 = Login with Gmail/Password, 1 = Create New Account with Gmail
    var authMode by remember { mutableIntStateOf(0) }

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var selectedBloodGroup by remember { mutableStateOf("O+") }
    var isBloodDropdownExpanded by remember { mutableStateOf(false) }

    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    val bloodGroups = listOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFBFBFB))
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // App Logo Badge
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFEBEE)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.blood_donor_icon_1791988947838),
                        contentDescription = "ব্লাড ডোনার অ্যালার্ট লোগো",
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "ব্লাড ডোনার অ্যালার্ট",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFC62828),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (authMode == 0) "আপনার জিমেইল ও পাসওয়ার্ড দিয়ে লগইন করুন" else "নতুন রক্তদাতা হিসেবে একাউন্ট খুলুন",
                    fontSize = 13.sp,
                    color = Color(0xFF666666),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
                )

                // Mode Switch Tabs (লগইন / নতুন একাউন্ট)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF1F5F9))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (authMode == 0) Color.White else Color.Transparent)
                            .clickable {
                                authMode = 0
                                errorMessage = null
                                successMessage = null
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "লগইন করুন",
                            fontSize = 14.sp,
                            fontWeight = if (authMode == 0) FontWeight.Bold else FontWeight.Medium,
                            color = if (authMode == 0) Color(0xFFC62828) else Color(0xFF64748B)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (authMode == 1) Color.White else Color.Transparent)
                            .clickable {
                                authMode = 1
                                errorMessage = null
                                successMessage = null
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "নতুন একাউন্ট",
                            fontSize = 14.sp,
                            fontWeight = if (authMode == 1) FontWeight.Bold else FontWeight.Medium,
                            color = if (authMode == 1) Color(0xFFC62828) else Color(0xFF64748B)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Error / Success feedback banners
                if (errorMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFFEBEE))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "⚠️ ${errorMessage ?: ""}",
                            color = Color(0xFFC62828),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (successMessage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFE8F5E9))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "✅ ${successMessage ?: ""}",
                            color = Color(0xFF2E7D32),
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // If in Register mode, show Name, Blood Group, and Phone fields
                if (authMode == 1) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("আপনার পুরো নাম") },
                        placeholder = { Text("যেমন: মোঃ রাশেদুল ইসলাম") },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFFC62828))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFC62828),
                            focusedLabelColor = Color(0xFFC62828)
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Blood Group Selector
                    ExposedDropdownMenuBox(
                        expanded = isBloodDropdownExpanded,
                        onExpandedChange = { isBloodDropdownExpanded = !isBloodDropdownExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedBloodGroup,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("রক্তের গ্রুপ") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isBloodDropdownExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFFC62828),
                                focusedLabelColor = Color(0xFFC62828)
                            )
                        )
                        ExposedDropdownMenu(
                            expanded = isBloodDropdownExpanded,
                            onDismissRequest = { isBloodDropdownExpanded = false }
                        ) {
                            bloodGroups.forEach { group ->
                                DropdownMenuItem(
                                    text = { Text(group, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        selectedBloodGroup = group
                                        isBloodDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = phoneNumber,
                        onValueChange = { phoneNumber = it },
                        label = { Text("ফোন / হোয়াটসঅ্যাপ নম্বর") },
                        placeholder = { Text("যেমন: 01700000000") },
                        leadingIcon = {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = Color(0xFFC62828))
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        modifier = Modifier.fillMaxWidth().testTag("auth_phone_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFC62828),
                            focusedLabelColor = Color(0xFFC62828)
                        )
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Gmail / Email Input Field
                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        errorMessage = null
                    },
                    label = { Text("জিমেইল / ইমেইল ঠিকানা") },
                    placeholder = { Text("যেমন: yourname@gmail.com") },
                    leadingIcon = {
                        Icon(Icons.Default.Email, contentDescription = null, tint = Color(0xFFC62828))
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFC62828),
                        focusedLabelColor = Color(0xFFC62828)
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Password Input Field
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = { Text("পাসওয়ার্ড") },
                    placeholder = { Text(if (authMode == 1) "কমপক্ষে ৬ ডিজিটের পাসওয়ার্ড দিন" else "আপনার পাসওয়ার্ড") },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFC62828))
                    },
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "পাসওয়ার্ড লুকান" else "পাসওয়ার্ড দেখুন"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (authMode == 1) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        onDone = { focusManager.clearFocus() }
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFC62828),
                        focusedLabelColor = Color(0xFFC62828)
                    )
                )

                // Password confirmation in Register mode
                if (authMode == 1) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            errorMessage = null
                        },
                        label = { Text("পাসওয়ার্ড নিশ্চিত করুন") },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().testTag("auth_confirm_password_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFFC62828),
                            focusedLabelColor = Color(0xFFC62828)
                        )
                    )
                }

                // Forgot Password link for Login mode
                if (authMode == 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                val cleanEmail = email.trim()
                                if (cleanEmail.isBlank()) {
                                    errorMessage = "পাসওয়ার্ড রিসেট করতে আগে আপনার জিমেইল ঠিকানা লিখুন।"
                                    return@TextButton
                                }
                                isLoading = true
                                auth.sendPasswordResetEmail(cleanEmail)
                                    .addOnSuccessListener {
                                        isLoading = false
                                        successMessage = "আপনার জিমেইলে (${cleanEmail}) পাসওয়ার্ড রিসেটের লিংক পাঠানো হয়েছে। ইনবক্স চেক করুন।"
                                    }
                                    .addOnFailureListener { e ->
                                        isLoading = false
                                        errorMessage = translateAuthError(e)
                                    }
                            }
                        ) {
                            Text("পাসওয়ার্ড ভুলে গেছেন?", fontSize = 12.sp, color = Color(0xFFC62828))
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(18.dp))
                }

                // Main Action Button (লগইন করুন / একাউন্ট খুলুন)
                Button(
                    onClick = {
                        val cleanEmail = email.trim()
                        val cleanPassword = password.trim()

                        if (cleanEmail.isBlank()) {
                            errorMessage = "দয়া করে আপনার জিমেইল / ইমেইল ঠিকানা লিখুন।"
                            return@Button
                        }
                        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
                            errorMessage = "সঠিক জিমেইল ঠিকানা লিখুন (যেমন: name@gmail.com)।"
                            return@Button
                        }
                        if (cleanPassword.isBlank()) {
                            errorMessage = "পাসওয়ার্ড লিখুন।"
                            return@Button
                        }
                        if (cleanPassword.length < 6) {
                            errorMessage = "পাসওয়ার্ড অন্তত ৬ অক্ষরের হতে হবে।"
                            return@Button
                        }

                        if (authMode == 1) {
                            // Register Validation
                            if (fullName.trim().isBlank()) {
                                errorMessage = "আপনার নাম লিখুন।"
                                return@Button
                            }
                            if (cleanPassword != confirmPassword.trim()) {
                                errorMessage = "দুটি পাসওয়ার্ড মেলেনি! একই পাসওয়ার্ড দিন।"
                                return@Button
                            }

                            isLoading = true
                            errorMessage = null
                            successMessage = null

                            scope.launch {
                                try {
                                    val authResult = auth.createUserWithEmailAndPassword(cleanEmail, cleanPassword).await()
                                    val user = authResult.user
                                    if (user != null) {
                                        // Auto-create UserProfile document in Firestore
                                        val initialProfile = UserProfile(
                                            userId = user.uid,
                                            name = fullName.trim(),
                                            bloodGroup = selectedBloodGroup,
                                            phone = phoneNumber.trim(),
                                            isAvailableDonor = true,
                                            notificationsEnabled = true,
                                            createdAt = Timestamp.now(),
                                            updatedAt = Timestamp.now()
                                        )
                                        getAppFirestore(context).collection("users")
                                            .document(user.uid)
                                            .set(initialProfile.toMap())
                                            .await()

                                        Toast.makeText(context, "একাউন্ট সফলভাবে তৈরি হয়েছে!", Toast.LENGTH_SHORT).show()
                                        onAuthSuccess()
                                    }
                                } catch (e: Exception) {
                                    isLoading = false
                                    errorMessage = translateAuthError(e)
                                }
                            }
                        } else {
                            // Login Execution
                            isLoading = true
                            errorMessage = null
                            successMessage = null

                            scope.launch {
                                try {
                                    auth.signInWithEmailAndPassword(cleanEmail, cleanPassword).await()
                                    Toast.makeText(context, "লগইন সফল হয়েছে!", Toast.LENGTH_SHORT).show()
                                    onAuthSuccess()
                                } catch (e: Exception) {
                                    isLoading = false
                                    errorMessage = translateAuthError(e)
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("auth_submit_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFC62828),
                        contentColor = Color.White
                    ),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (authMode == 0) "জিমেইল দিয়ে লগইন করুন" else "নতুন একাউন্ট তৈরি করুন",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Divider: অথবা Google এক ক্লিকে
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE2E8F0))
                    Text(
                        text = " অথবা ",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = Color(0xFFE2E8F0))
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Google One-Tap Sign In Button
                Button(
                    onClick = {
                        isLoading = true
                        errorMessage = null
                        signInWithGoogle(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onError = { err ->
                                isLoading = false
                                errorMessage = "Google সাইন-ইন ব্যাহত হয়েছে: $err। আপনি চাইলে উপরের ফর্মে আপনার Gmail ও যেকোনো পাসওয়ার্ড দিয়ে সরাসরি নতুন একাউন্ট তৈরি বা লগইন করতে পারেন।"
                            },
                            onCancelled = {
                                isLoading = false
                            }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF8FAFC),
                        contentColor = Color(0xFF1E293B)
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    enabled = !isLoading
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "🌐 Google দিয়ে এক-ক্লিক সাইন ইন",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF334155)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "রক্তদান করুন, মানুষের অমূল্য জীবন বাঁচান।",
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun translateAuthError(e: Exception): String {
    return when (e) {
        is FirebaseAuthUserCollisionException -> "এই জিমেইল ঠিকানা দিয়ে ইতিমধ্যে একটি একাউন্ট খোলা আছে। অনুগ্রহ করে 'লগইন করুন' ট্যাবে গিয়ে লগইন করুন।"
        is FirebaseAuthInvalidCredentialsException -> "ভুল পাসওয়ার্ড বা জিমেইল ঠিকানা দেওয়া হয়েছে। দয়া করে সঠিক তথ্য দিন।"
        else -> {
            val msg = e.localizedMessage ?: e.message ?: ""
            if (msg.contains("password", ignoreCase = true)) {
                "পাসওয়ার্ড অন্তত ৬ অক্ষরের হতে হবে।"
            } else if (msg.contains("email", ignoreCase = true) && msg.contains("badly formatted", ignoreCase = true)) {
                "সঠিক ফরম্যাটে জিমেইল ঠিকানা দিন (যেমন: name@gmail.com)।"
            } else if (msg.contains("network", ignoreCase = true) || msg.contains("timeout", ignoreCase = true)) {
                "ইন্টারনেট সংযোগ পাওয়া যায়নি। অনুগ্রহ করে আপনার ডাটা বা ওয়াইফাই চেক করুন।"
            } else {
                "লগইন ব্যর্থ হয়েছে: $msg"
            }
        }
    }
}

private fun signInWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onCancelled: () -> Unit
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (e: Exception) {
        onError("Google Client ID অনুপস্থিত।")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(context as Activity, request)
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                FirebaseAuth.getInstance().signInWithCredential(authCredential).await()
                onSuccess()
            } else {
                onError("অপ্রত্যাশিত ক্রেডেনশিয়াল পাওয়া গেছে।")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled: ${e.message}", e)
            onCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onError(e.localizedMessage ?: "সাইন ইন সম্পন্ন হয়নি।")
        }
    }
}
