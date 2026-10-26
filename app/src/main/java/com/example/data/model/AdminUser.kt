package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class AdminUser(
    val email: String = "",
    val role: String = "ADMIN", // "SUPER_ADMIN" or "ADMIN"
    val addedBy: String = "boshir5747@gmail.com",
    @ServerTimestamp val addedAt: Timestamp? = null
) {
    companion object {
        const val SUPER_ADMIN_EMAIL = "boshir5747@gmail.com"
        val SUPER_ADMIN_EMAILS = setOf("boshir5747@gmail.com", "jabedbsjb5.ss@gmail.com")

        fun isSuperAdmin(email: String?): Boolean {
            return email != null && SUPER_ADMIN_EMAILS.any { it.equals(email.trim(), ignoreCase = true) }
        }
    }
}
