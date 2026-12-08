package com.example.model

import java.util.UUID

enum class MayaOrbState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING
}

enum class VoiceEngineMode(val labelHi: String, val shortLabel: String) {
    AUTO("Auto (ElevenLabs → Mobile TTS)", "Auto"),
    ELEVENLABS_ONLY("ElevenLabs Only", "ElevenLabs"),
    MOBILE_TTS_ONLY("Mobile TTS Only", "Mobile TTS")
}

data class MayaSettings(
    val assistantName: String = "Maya",
    val geminiApiKey: String = "",
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = "21m00Tcm4TlvDq8ikWAM",
    val voiceEngineMode: VoiceEngineMode = VoiceEngineMode.AUTO,
    val customAvatarPath: String = ""
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val imagePath: String? = null,
    val scheduledTaskId: String? = null,
    val badge: String? = null
)

data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "नई बातचीत",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

enum class ScheduledActionType {
    CALL,
    REMINDER
}

data class ScheduledTask(
    val id: String = UUID.randomUUID().toString(),
    val requestCode: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
    val title: String,
    val targetName: String = "",
    val phoneNumber: String = "",
    val triggerAtMillis: Long,
    val actionType: ScheduledActionType = ScheduledActionType.CALL,
    val isCompleted: Boolean = false,
    val isCancelled: Boolean = false
)

data class MemoryItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)
