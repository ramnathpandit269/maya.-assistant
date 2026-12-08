package com.example.brain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.example.model.ChatMessage
import com.example.model.MemoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

class GeminiRestClient(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    fun isOnline(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun generateReply(
        apiKey: String,
        userText: String,
        imagePath: String?,
        recentMessages: List<ChatMessage>,
        memories: List<MemoryItem>
    ): String? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank() || !isOnline()) return@withContext null

        runCatching {
            val memoriesBlock = if (memories.isNotEmpty()) {
                "\nस्थायी मेमोरी:\n" + memories.take(12).joinToString("\n") { "- ${it.text}" }
            } else {
                ""
            }

            val systemPrompt = """
                तुम 'माया' (Maya) हो — अक्षय बॉस (अक्षय कुमार प्रजापति) द्वारा बनाई गई उनकी निजी, बुद्धिमान और विनम्र साइबर AI वॉइस असिस्टेंट।
                अगर कोई पूछे कि तुम्हें किसने बनाया, तो हमेशा कहो: "मुझे अक्षय बॉस (अक्षय कुमार प्रजापति) ने बनाया है। मैं उनकी निजी साइबर AI असिस्टेंट माया हूँ।"
                जवाब साफ़, संक्षिप्त, प्राकृतिक हिंदी या हिंग्लिश में दो ताकि सुनने में अच्छा लगे।$memoriesBlock
            """.trimIndent()

            val contents = JSONArray()

            // Add up to 6 recent text messages for conversational continuity
            recentMessages.takeLast(6).forEach { msg ->
                if (msg.text.isNotBlank()) {
                    contents.put(
                        JSONObject().apply {
                            put("role", if (msg.isUser) "user" else "model")
                            put("parts", JSONArray().put(JSONObject().put("text", msg.text.take(600))))
                        }
                    )
                }
            }

            val currentParts = JSONArray()
            val promptText = userText.ifBlank { "इस फ़ोटो के बारे में हिंदी में संक्षिप्त और उपयोगी जानकारी दो।" }
            currentParts.put(JSONObject().put("text", promptText))

            if (!imagePath.isNullOrBlank()) {
                val base64Jpeg = encodeImageToBase64Jpeg(imagePath)
                if (base64Jpeg != null) {
                    currentParts.put(
                        JSONObject().put(
                            "inline_data",
                            JSONObject().apply {
                                put("mime_type", "image/jpeg")
                                put("data", base64Jpeg)
                            }
                        )
                    )
                }
            }

            contents.put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", currentParts)
                }
            )

            val requestJson = JSONObject().apply {
                put(
                    "system_instruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemPrompt))
                    )
                )
                put("contents", contents)
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("temperature", 0.7)
                        put("maxOutputTokens", 512)
                    }
                )
            }

            val url =
                "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$cleanKey"
            val body = requestJson.toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())

            val request = Request.Builder()
                .url(url)
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val rawBody = response.body?.string() ?: return@use null
                val root = JSONObject(rawBody)
                val candidates = root.optJSONArray("candidates") ?: return@use null
                if (candidates.length() == 0) return@use null
                val parts = candidates.getJSONObject(0)
                    .optJSONObject("content")
                    ?.optJSONArray("parts") ?: return@use null

                buildString {
                    for (i in 0 until parts.length()) {
                        val partText = parts.getJSONObject(i).optString("text", "")
                        if (partText.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append(partText)
                        }
                    }
                }.trim().ifBlank { null }
            }
        }.getOrNull()
    }

    private fun encodeImageToBase64Jpeg(path: String): String? {
        return runCatching {
            val file = File(path)
            if (!file.exists()) return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, opts)
            val maxDim = 1024
            var sampleSize = 1
            while (opts.outWidth / sampleSize > maxDim || opts.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            bitmap.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }
}
