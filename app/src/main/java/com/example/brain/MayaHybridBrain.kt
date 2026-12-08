package com.example.brain

import com.example.model.ChatMessage
import com.example.model.MayaSettings
import com.example.model.MemoryItem
import com.example.model.ScheduledTask

data class BrainReply(
    val text: String,
    val badge: String,
    val newMemoryText: String? = null,
    val createdTask: ScheduledTask? = null,
    val needsContactsPermission: Boolean = false
)

class MayaHybridBrain(
    private val offlineEngine: OfflineCommandEngine,
    private val geminiClient: GeminiRestClient
) {

    suspend fun process(
        userText: String,
        imagePath: String?,
        settings: MayaSettings,
        recentMessages: List<ChatMessage>,
        memories: List<MemoryItem>
    ): BrainReply {
        // Step 1: Strictly offline-first creator identity & local device commands
        val offlineHandled = offlineEngine.tryHandle(
            userText = userText,
            memories = memories,
            hasImage = !imagePath.isNullOrBlank()
        )
        if (offlineHandled != null) {
            return BrainReply(
                text = offlineHandled.replyText,
                badge = offlineHandled.badge,
                newMemoryText = offlineHandled.newMemoryText,
                createdTask = offlineHandled.createdTask,
                needsContactsPermission = offlineHandled.needsContactsPermission
            )
        }

        // Step 2: Only call Gemini REST API (gemini-2.5-flash) if a valid key is saved & online
        if (settings.geminiApiKey.isNotBlank() && geminiClient.isOnline()) {
            val geminiReply = geminiClient.generateReply(
                apiKey = settings.geminiApiKey,
                userText = userText,
                imagePath = imagePath,
                recentMessages = recentMessages,
                memories = memories
            )
            if (!geminiReply.isNullOrBlank()) {
                return BrainReply(
                    text = geminiReply,
                    badge = "Gemini 2.5 Flash"
                )
            }
        }

        // Step 3: Seamless offline fallback — NEVER expose raw HTTP 400 or error codes
        val fallback = offlineEngine.buildSmartOfflineFallback(
            userText = userText,
            memories = memories,
            hasImage = !imagePath.isNullOrBlank()
        )
        return BrainReply(
            text = fallback.replyText,
            badge = fallback.badge
        )
    }
}
