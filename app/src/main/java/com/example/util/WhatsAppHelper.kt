package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.net.URLEncoder

object WhatsAppHelper {

    /**
     * Normalizes Bangladesh or international phone number for WhatsApp URL.
     * E.g. "01711223344" -> "8801711223344"
     * "+8801711223344" -> "8801711223344"
     */
    fun cleanPhoneNumber(raw: String): String {
        val digitsOnly = raw.filter { it.isDigit() }
        return when {
            digitsOnly.startsWith("880") -> digitsOnly
            digitsOnly.startsWith("0") -> "88$digitsOnly"
            else -> digitsOnly
        }
    }

    /**
     * Builds and launches WhatsApp chat with prefilled Bengali message.
     */
    fun openWhatsAppChat(
        context: Context,
        rawNumber: String,
        patientName: String,
        bloodGroup: String,
        bagsCount: Long
    ) {
        val cleaned = cleanPhoneNumber(rawNumber)
        if (cleaned.length < 10) {
            Toast.makeText(context, "ফোন নম্বরটি সঠিক নয়।", Toast.LENGTH_SHORT).show()
            return
        }

        val bagsStr = GeoUtils.toBengaliNumber(bagsCount)
        val message = "আসসালামু আলাইকুম, আমি 'ব্লাড ডোনার অ্যালার্ট' অ্যাপে রোগী $patientName এর জন্য $bloodGroup রক্তের $bagsStr ব্যাগ জরুরি আবেদন দেখেছি। আমি রক্তদানে সহায়তা করতে আগ্রহী।"

        try {
            val encodedMessage = URLEncoder.encode(message, "UTF-8")
            val url = "https://wa.me/$cleaned?text=$encodedMessage"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "হোয়াটসঅ্যাপ ওপেন করা সম্ভব হয়নি: ${e.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
