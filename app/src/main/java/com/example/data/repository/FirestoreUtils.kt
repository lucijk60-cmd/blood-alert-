package com.example.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Exception, operationType: OperationType, path: String?): String {
    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", exception.message ?: exception.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Returns the unified FirebaseFirestore instance configured for this applet.
 * Ensures Background Services, FCM, and UI repositories always query the exact same database.
 */
fun getAppFirestore(context: android.content.Context): com.google.firebase.firestore.FirebaseFirestore {
    val dbId = try {
        context.applicationContext.getString(com.example.R.string.firestore_database_id)
    } catch (_: Exception) {
        ""
    }
    return if (dbId.isNotBlank() && dbId != "(default)") {
        com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
    } else {
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
    }
}
