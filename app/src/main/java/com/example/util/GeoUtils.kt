package com.example.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_KM = 6371.0
    const val ALERT_RADIUS_KM = 30.0

    /**
     * Haversine formula to calculate great-circle distance between two GPS coordinates in kilometers.
     */
    fun calculateDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)

        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(rLat1) * cos(rLat2) *
                sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))

        return EARTH_RADIUS_KM * c
    }

    /**
     * Checks clinical blood compatibility for transfusion:
     * - O- can donate to everyone
     * - O+ can donate to O+, A+, B+, AB+
     * - A- can donate to A-, A+, AB-, AB+
     * - A+ can donate to A+, AB+
     * - B- can donate to B-, B+, AB-, AB+
     * - B+ can donate to B+, AB+
     * - AB- can donate to AB-, AB+
     * - AB+ can only donate to AB+
     */
    fun isBloodCompatible(donorGroup: String, patientGroup: String): Boolean {
        val d = donorGroup.trim().uppercase()
        val p = patientGroup.trim().uppercase()

        if (d == p) return true

        return when (d) {
            "O-" -> true
            "O+" -> p in listOf("O+", "A+", "B+", "AB+")
            "A-" -> p in listOf("A-", "A+", "AB-", "AB+")
            "A+" -> p in listOf("A+", "AB+")
            "B-" -> p in listOf("B-", "B+", "AB-", "AB+")
            "B+" -> p in listOf("B+", "AB+")
            "AB-" -> p in listOf("AB-", "AB+")
            "AB+" -> p == "AB+"
            else -> false
        }
    }

    /**
     * Convert English digits to Bengali digits.
     */
    fun toBengaliNumber(number: Any): String {
        val bengaliDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
        val str = number.toString()
        val sb = StringBuilder()
        for (ch in str) {
            if (ch in '0'..'9') {
                sb.append(bengaliDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Format distance in Bengali with 1 decimal place.
     */
    fun formatDistanceBengali(km: Double): String {
        val rounded = String.format(java.util.Locale.US, "%.1f", km)
        return "${toBengaliNumber(rounded)} কিমি"
    }
}
