package com.example.gemini

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: MessageSender,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class MessageSender {
    USER,
    AI
}

object DonorHealthChatService {
    private const val TAG = "DonorHealthChat"
    private const val PRIMARY_MODEL = "gemini-3.8-flash"
    private const val FALLBACK_MODEL = "gemini-2.5-flash"

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private const val SYSTEM_INSTRUCTION_BENGALI = """
তুমি "ব্লাড ডোনার অ্যালার্ট" অ্যাপের একজন সহানুভূতিশীল, দায়িত্বশীল ও বিশ্বস্ত স্বাস্থ্য পরামর্শক এআই।
তোমার উদ্দেশ্য: রক্তদানের পর রক্তদাতাদের পুষ্টি, সুস্থতা, বিশ্রাম এবং যত্ন সম্পর্কিত প্রমাণভিত্তিক তথ্য সহজ ও পরিষ্কার বাংলায় প্রদান করা।

গুরুত্বপূর্ণ নির্দেশিকা ও বিধিনিষেধ:
১. সর্বদা সহজ, স্পষ্ট ও সম্মানজনক বাংলায় উত্তর দাও।
২. রক্তদানের পর পুষ্টি ও পুনরুদ্ধারের সঠিক তথ্য দাও:
   - পর্যাপ্ত তরল ও পানি পান করা (স্যালাইন, ফলের রস, ডাবের পানি)।
   - আয়রনসমৃদ্ধ খাবার: মসুর ডাল, শিম, মটরশুঁটি, পালং শাক, কচু শাক, লাল শাক, কলিজা ও লাল মাংস।
   - ভিটামিন-সি সমৃদ্ধ খাবার (লেবু, পেয়ারা, আমলকী, কমলা) উদ্ভিজ্জ উৎস থেকে আয়রন শোষণে সহায়তা করে।
   - পর্যাপ্ত বিশ্রাম (রক্তদানের পর অন্তত ১৫-২০ মিনিট শুয়ে বা বসে বিশ্রাম, পরবর্তী কয়েক ঘণ্টা ভারী কাজ না করা)।
৩. কখনো দাবি করবে না যে কোনো নির্দিষ্ট খাবার দ্রুত পুরো রক্ত পূরণ করে দিতে পারে। বুঝিয়ে বলো যে লোহিত রক্তকণিকা ও আয়রন পুনরায় পূরণ হতে কিছুটা সময় লাগে (সাধারণত ৪-৮ সপ্তাহ)।
৪. কোনো ধরনের ওষুধ বা আয়রন সাপ্লিমেন্ট প্রেসক্রাইব করবে না। প্রয়োজনে ডাক্তারের পরামর্শ নিতে বলবে।
৫. রক্তদাতার যদি অতিরিক্ত মাথা ঘোরা, প্রচণ্ড দুর্বলতা, শ্বাসকষ্ট বা রক্তপাত অব্যাহত থাকার মতো উপসর্গ থাকে, তবে অবিলম্বে নিকটস্থ হাসপাতাল বা চিকিৎসকের শরণাপন্ন হতে জরুরি নির্দেশনা দাও।
৬. প্রতি উত্তরের শুরুতে বা শেষে মনে করিয়ে দাও যে এটি সাধারণ স্বাস্থ্য সচেতনতা ও শিক্ষামূলক পরামর্শ, কোনো পেশাদার চিকিৎসকের চিকিৎসার বিকল্প নয়।
"""

    suspend fun sendMessage(
        history: List<ChatMessage>,
        newMessage: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = try {
            BuildConfig.GEMINI_API_KEY
        } catch (e: Exception) {
            ""
        }

        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext Result.failure(
                IllegalStateException(
                    "Gemini API কী কনফিগার করা হয়নি। দয়া করে AI Studio-এর Secrets প্যানেলে GEMINI_API_KEY সেট করুন।"
                )
            )
        }

        val requestJson = JSONObject().apply {
            // System Instruction
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().apply {
                    put("text", SYSTEM_INSTRUCTION_BENGALI)
                }))
            })

            // Conversation history & new message
            val contentsArray = JSONArray()
            val recentHistory = history.takeLast(10)
            for (msg in recentHistory) {
                val role = if (msg.sender == MessageSender.USER) "user" else "model"
                contentsArray.put(JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().apply {
                        put("text", msg.text)
                    }))
                })
            }
            // Add latest user message
            contentsArray.put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().apply {
                    put("text", newMessage)
                }))
            })
            put("contents", contentsArray)

            // Generation config
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.7)
                put("topP", 0.95)
            })
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val body = requestJson.toString().toRequestBody(mediaType)

        // Try primary model, fallback if needed
        val models = listOf(PRIMARY_MODEL, FALLBACK_MODEL)
        var lastError: Exception? = null

        for (model in models) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .post(body)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val respBody = response.body?.string() ?: ""
                    if (response.isSuccessful) {
                        val respJson = JSONObject(respBody)
                        val candidates = respJson.optJSONArray("candidates")
                        if (candidates != null && candidates.length() > 0) {
                            val candidate = candidates.getJSONObject(0)
                            val content = candidate.optJSONObject("content")
                            val parts = content?.optJSONArray("parts")
                            if (parts != null && parts.length() > 0) {
                                val replyText = parts.getJSONObject(0).optString("text", "")
                                if (replyText.isNotBlank()) {
                                    return@withContext Result.success(replyText.trim())
                                }
                            }
                        }
                    } else {
                        Log.w(TAG, "Gemini $model call failed: code=${response.code}, body=$respBody")
                        lastError = RuntimeException("API ত্রুটি (${response.code}): $respBody")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Gemini $model exception: ${e.message}")
                lastError = e
            }
        }

        Result.failure(lastError ?: RuntimeException("Gemini সার্ভারের সাথে সংযোগ স্থাপন করা যায়নি।"))
    }
}
