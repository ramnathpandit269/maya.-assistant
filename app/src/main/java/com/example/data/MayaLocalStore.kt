package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.MayaSettings
import com.example.model.MemoryItem
import com.example.model.ScheduledActionType
import com.example.model.ScheduledTask
import com.example.model.VoiceEngineMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MayaLocalStore(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): MayaSettings {
        val modeName = prefs.getString(KEY_VOICE_MODE, VoiceEngineMode.AUTO.name)
            ?: VoiceEngineMode.AUTO.name
        val mode = runCatching { VoiceEngineMode.valueOf(modeName) }
            .getOrDefault(VoiceEngineMode.AUTO)
        return MayaSettings(
            assistantName = prefs.getString(KEY_ASSISTANT_NAME, "Maya")?.ifBlank { "Maya" } ?: "Maya",
            geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "") ?: "",
            elevenLabsApiKey = prefs.getString(KEY_ELEVENLABS_API_KEY, "") ?: "",
            elevenLabsVoiceId = prefs.getString(KEY_ELEVENLABS_VOICE_ID, DEFAULT_VOICE_ID)
                ?.ifBlank { DEFAULT_VOICE_ID } ?: DEFAULT_VOICE_ID,
            voiceEngineMode = mode,
            customAvatarPath = prefs.getString(KEY_CUSTOM_AVATAR_PATH, "") ?: ""
        )
    }

    fun saveSettings(settings: MayaSettings) {
        prefs.edit()
            .putString(KEY_ASSISTANT_NAME, settings.assistantName.trim().ifBlank { "Maya" })
            .putString(KEY_GEMINI_API_KEY, settings.geminiApiKey.trim())
            .putString(KEY_ELEVENLABS_API_KEY, settings.elevenLabsApiKey.trim())
            .putString(
                KEY_ELEVENLABS_VOICE_ID,
                settings.elevenLabsVoiceId.trim().ifBlank { DEFAULT_VOICE_ID }
            )
            .putString(KEY_VOICE_MODE, settings.voiceEngineMode.name)
            .putString(KEY_CUSTOM_AVATAR_PATH, settings.customAvatarPath)
            .apply()
    }

    fun loadSessions(): List<ChatSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val msgArr = obj.optJSONArray("messages") ?: JSONArray()
                    val messages = buildList {
                        for (j in 0 until msgArr.length()) {
                            val m = msgArr.getJSONObject(j)
                            add(
                                ChatMessage(
                                    id = m.optString("id", UUID.randomUUID().toString()),
                                    isUser = m.optBoolean("isUser", false),
                                    text = m.optString("text", ""),
                                    timestamp = m.optLong("timestamp", System.currentTimeMillis()),
                                    imagePath = m.optString("imagePath", "").ifBlank { null },
                                    scheduledTaskId = m.optString("scheduledTaskId", "").ifBlank { null },
                                    badge = m.optString("badge", "").ifBlank { null }
                                )
                            )
                        }
                    }
                    add(
                        ChatSession(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            title = obj.optString("title", "नई बातचीत"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                            messages = messages
                        )
                    )
                }
            }.sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }

    fun saveSessions(sessions: List<ChatSession>) {
        val arr = JSONArray()
        sessions.take(MAX_SESSIONS).forEach { session ->
            val obj = JSONObject()
            obj.put("id", session.id)
            obj.put("title", session.title)
            obj.put("createdAt", session.createdAt)
            obj.put("updatedAt", session.updatedAt)
            val msgArr = JSONArray()
            session.messages.takeLast(MAX_MESSAGES_PER_SESSION).forEach { msg ->
                val m = JSONObject()
                m.put("id", msg.id)
                m.put("isUser", msg.isUser)
                m.put("text", msg.text)
                m.put("timestamp", msg.timestamp)
                m.put("imagePath", msg.imagePath ?: "")
                m.put("scheduledTaskId", msg.scheduledTaskId ?: "")
                m.put("badge", msg.badge ?: "")
                msgArr.put(m)
            }
            obj.put("messages", msgArr)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
    }

    fun loadMemories(): List<MemoryItem> {
        val raw = prefs.getString(KEY_MEMORIES, null) ?: return defaultMemories()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        MemoryItem(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            text = obj.optString("text", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(defaultMemories())
    }

    fun saveMemories(memories: List<MemoryItem>) {
        val arr = JSONArray()
        memories.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("text", item.text)
            obj.put("createdAt", item.createdAt)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_MEMORIES, arr.toString()).apply()
    }

    fun loadTasks(): List<ScheduledTask> {
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val actionStr = obj.optString("actionType", ScheduledActionType.CALL.name)
                    val action = runCatching { ScheduledActionType.valueOf(actionStr) }
                        .getOrDefault(ScheduledActionType.CALL)
                    add(
                        ScheduledTask(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            requestCode = obj.optInt("requestCode", i + 1000),
                            title = obj.optString("title", "शेड्यूल्ड टास्क"),
                            targetName = obj.optString("targetName", ""),
                            phoneNumber = obj.optString("phoneNumber", ""),
                            triggerAtMillis = obj.optLong("triggerAtMillis", 0L),
                            actionType = action,
                            isCompleted = obj.optBoolean("isCompleted", false),
                            isCancelled = obj.optBoolean("isCancelled", false)
                        )
                    )
                }
            }.sortedBy { it.triggerAtMillis }
        }.getOrDefault(emptyList())
    }

    fun saveTasks(tasks: List<ScheduledTask>) {
        val arr = JSONArray()
        tasks.takeLast(50).forEach { task ->
            val obj = JSONObject()
            obj.put("id", task.id)
            obj.put("requestCode", task.requestCode)
            obj.put("title", task.title)
            obj.put("targetName", task.targetName)
            obj.put("phoneNumber", task.phoneNumber)
            obj.put("triggerAtMillis", task.triggerAtMillis)
            obj.put("actionType", task.actionType.name)
            obj.put("isCompleted", task.isCompleted)
            obj.put("isCancelled", task.isCancelled)
            arr.put(obj)
        }
        prefs.edit().putString(KEY_TASKS, arr.toString()).apply()
    }

    fun markTaskCompleted(taskId: String) {
        val updated = loadTasks().map {
            if (it.id == taskId) it.copy(isCompleted = true) else it
        }
        saveTasks(updated)
    }

    fun copyUriToInternalFile(uri: Uri, subDir: String, fileName: String): String? {
        return runCatching {
            val dir = File(context.filesDir, subDir).apply { if (!exists()) mkdirs() }
            val dest = File(dir, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            dest.absolutePath
        }.getOrNull()
    }

    private fun defaultMemories(): List<MemoryItem> = listOf(
        MemoryItem(
            id = "creator_core_memory",
            text = "मुझे अक्षय बॉस (अक्षय कुमार प्रजापति) ने बनाया है। मैं उनकी निजी साइबर AI असिस्टेंट माया हूँ।"
        )
    )

    companion object {
        private const val PREFS_NAME = "maya_local_vault"
        private const val KEY_ASSISTANT_NAME = "assistant_name"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_ELEVENLABS_API_KEY = "elevenlabs_api_key"
        private const val KEY_ELEVENLABS_VOICE_ID = "elevenlabs_voice_id"
        private const val KEY_VOICE_MODE = "voice_engine_mode"
        private const val KEY_CUSTOM_AVATAR_PATH = "custom_avatar_path"
        private const val KEY_SESSIONS = "chat_sessions_json"
        private const val KEY_MEMORIES = "saved_memories_json"
        private const val KEY_TASKS = "scheduled_tasks_json"
        const val DEFAULT_VOICE_ID = "21m00Tcm4TlvDq8ikWAM"
        private const val MAX_SESSIONS = 40
        private const val MAX_MESSAGES_PER_SESSION = 120
    }
}
