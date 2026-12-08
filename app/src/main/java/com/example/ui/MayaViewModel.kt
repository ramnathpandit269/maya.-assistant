package com.example.ui

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.brain.GeminiRestClient
import com.example.brain.MayaHybridBrain
import com.example.brain.OfflineCommandEngine
import com.example.data.MayaLocalStore
import com.example.model.ChatMessage
import com.example.model.ChatSession
import com.example.model.MayaOrbState
import com.example.model.MayaSettings
import com.example.model.MemoryItem
import com.example.model.ScheduledTask
import com.example.model.VoiceEngineMode
import com.example.overlay.MayaOverlayService
import com.example.scheduler.TaskScheduler
import com.example.voice.MayaRuntimeState
import com.example.voice.MayaSpeechController
import com.example.voice.MayaVoiceEngine
import com.example.voice.MayaWakeService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class MayaUiState(
    val sessions: List<ChatSession> = emptyList(),
    val activeSessionId: String = "",
    val settings: MayaSettings = MayaSettings(),
    val memories: List<MemoryItem> = emptyList(),
    val tasks: List<ScheduledTask> = emptyList(),
    val orbState: MayaOrbState = MayaOrbState.IDLE,
    val audioLevel: Float = 0f,
    val isLiveMode: Boolean = false,
    val partialTranscript: String = "",
    val pendingImagePath: String? = null,
    val speakingMessageId: String? = null,
    val statusNotice: String? = null,
    val isOverlayRunning: Boolean = false,
    val requestContactsPermission: Boolean = false,
    val currentTimeMillis: Long = System.currentTimeMillis()
) {
    val activeSession: ChatSession?
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()

    val messages: List<ChatMessage>
        get() = activeSession?.messages.orEmpty()

    val activeTasks: List<ScheduledTask>
        get() = tasks.filter { !it.isCompleted && !it.isCancelled && it.triggerAtMillis > currentTimeMillis - 5_000L }
}

class MayaViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val localStore = MayaLocalStore(appContext)
    private val scheduler = TaskScheduler(appContext)
    private val voiceEngine = MayaVoiceEngine(appContext)
    private val offlineEngine = OfflineCommandEngine(appContext, scheduler)
    private val geminiClient = GeminiRestClient(appContext)
    private val hybridBrain = MayaHybridBrain(offlineEngine, geminiClient)

    private val speechController = MayaSpeechController(
        context = appContext,
        onWakeWordOnlyDetected = {
            handleWakeWordOnly()
        },
        onWakeWordWithCommand = {
            playWakeChime()
        },
        onFinalTranscript = { spoken ->
            if (spoken.isNotBlank()) {
                sendMessage(spoken)
            }
        },
        onStatusError = { errorMsg ->
            showNotice(errorMsg)
        }
    )

    private val _isProcessing = MutableStateFlow(false)
    private val _uiState = MutableStateFlow(MayaUiState())
    val uiState: StateFlow<MayaUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
        observeSignals()
        startClockTicker()
    }

    private fun loadInitialData() {
        val savedSettings = localStore.loadSettings()
        val savedMemories = localStore.loadMemories()
        val savedTasks = localStore.loadTasks()
        val loadedSessions = localStore.loadSessions()

        val initialSessions = if (loadedSessions.isEmpty()) {
            listOf(createWelcomeSession())
        } else {
            loadedSessions
        }
        if (loadedSessions.isEmpty()) {
            localStore.saveSessions(initialSessions)
        }

        speechController.setAssistantName(savedSettings.assistantName)

        _uiState.update {
            it.copy(
                sessions = initialSessions,
                activeSessionId = initialSessions.first().id,
                settings = savedSettings,
                memories = savedMemories,
                tasks = savedTasks,
                isOverlayRunning = MayaOverlayService.isRunning.value
            )
        }
    }

    private fun createWelcomeSession(): ChatSession {
        val welcomeMsg = ChatMessage(
            isUser = false,
            text = "नमस्ते अक्षय बॉस! मैं माया हूँ — आपकी निजी साइबर AI वॉइस असिस्टेंट। आप मुझसे बोलकर या लिखकर कुछ भी पूछ सकते हैं, कॉल शेड्यूल कर सकते हैं, या Live मोड शुरू कर सकते हैं।",
            badge = "माया ऑनलाइन"
        )
        return ChatSession(
            title = "माया से बातचीत",
            messages = listOf(welcomeMsg)
        )
    }

    private fun observeSignals() {
        viewModelScope.launch {
            combine(
                speechController.isListening,
                _isProcessing,
                voiceEngine.isSpeaking,
                speechController.rmsLevel,
                voiceEngine.audioLevel
            ) { listening, processing, speaking, rms, ttsWave ->
                val state = when {
                    processing -> MayaOrbState.PROCESSING
                    speaking -> MayaOrbState.SPEAKING
                    listening -> MayaOrbState.LISTENING
                    else -> MayaOrbState.IDLE
                }
                val level = when (state) {
                    MayaOrbState.LISTENING -> rms
                    MayaOrbState.SPEAKING -> ttsWave
                    MayaOrbState.PROCESSING -> 0.55f
                    MayaOrbState.IDLE -> 0f
                }
                Pair(state, level)
            }.collect { (orbState, level) ->
                _uiState.update {
                    MayaRuntimeState.update(
                        orbState = orbState,
                        isLiveMode = it.isLiveMode,
                        audioLevel = level
                    )
                    it.copy(orbState = orbState, audioLevel = level)
                }
            }
        }

        viewModelScope.launch {
            speechController.partialTranscript.collect { partial ->
                _uiState.update { it.copy(partialTranscript = partial) }
            }
        }

        viewModelScope.launch {
            voiceEngine.speakingMessageId.collect { msgId ->
                _uiState.update { it.copy(speakingMessageId = msgId) }
            }
        }

        viewModelScope.launch {
            MayaOverlayService.isRunning.collect { running ->
                _uiState.update { it.copy(isOverlayRunning = running) }
            }
        }
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                _uiState.update { it.copy(currentTimeMillis = System.currentTimeMillis()) }
                delay(1_000L)
            }
        }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        val imagePath = _uiState.value.pendingImagePath
        if (text.isBlank() && imagePath.isNullOrBlank()) return

        voiceEngine.stop()
        if (_uiState.value.isLiveMode) {
            speechController.pauseForAssistantSpeech()
        }

        val userMsg = ChatMessage(
            isUser = true,
            text = text.ifBlank { "फ़ोटो भेजी गई" },
            imagePath = imagePath
        )
        appendMessageToActiveSession(userMsg, updateTitleIfDefault = true)
        _uiState.update { it.copy(pendingImagePath = null) }

        viewModelScope.launch {
            _isProcessing.value = true
            val currentState = _uiState.value
            val recent = currentState.messages.dropLast(1)

            val reply = hybridBrain.process(
                userText = text,
                imagePath = imagePath,
                settings = currentState.settings,
                recentMessages = recent,
                memories = currentState.memories
            )

            // Persist any newly learned memory
            if (!reply.newMemoryText.isNullOrBlank()) {
                addMemory(reply.newMemoryText, silent = true)
            }

            // Persist any newly scheduled task
            if (reply.createdTask != null) {
                val updatedTasks = (_uiState.value.tasks + reply.createdTask).sortedBy { it.triggerAtMillis }
                localStore.saveTasks(updatedTasks)
                _uiState.update { it.copy(tasks = updatedTasks) }
            }

            if (reply.needsContactsPermission) {
                _uiState.update { it.copy(requestContactsPermission = true) }
            }

            val assistantMsg = ChatMessage(
                isUser = false,
                text = reply.text,
                scheduledTaskId = reply.createdTask?.id,
                badge = reply.badge
            )
            appendMessageToActiveSession(assistantMsg, updateTitleIfDefault = false)
            _isProcessing.value = false

            speakText(
                text = reply.text,
                messageId = assistantMsg.id,
                resumeLiveAfter = _uiState.value.isLiveMode
            )
        }
    }

    private fun appendMessageToActiveSession(
        message: ChatMessage,
        updateTitleIfDefault: Boolean
    ) {
        _uiState.update { state ->
            val activeId = state.activeSessionId
            val updatedSessions = state.sessions.map { session ->
                if (session.id == activeId) {
                    val newTitle = if (
                        updateTitleIfDefault &&
                        (session.title == "नई बातचीत" || session.title == "माया से बातचीत") &&
                        message.text.isNotBlank()
                    ) {
                        message.text.take(28)
                    } else {
                        session.title
                    }
                    session.copy(
                        title = newTitle,
                        updatedAt = System.currentTimeMillis(),
                        messages = session.messages + message
                    )
                } else {
                    session
                }
            }.sortedByDescending { it.updatedAt }
            localStore.saveSessions(updatedSessions)
            state.copy(sessions = updatedSessions)
        }
    }

    fun startNewChat() {
        voiceEngine.stop()
        val session = ChatSession(
            id = UUID.randomUUID().toString(),
            title = "नई बातचीत",
            messages = listOf(
                ChatMessage(
                    isUser = false,
                    text = "नई बातचीत शुरू हो गई है बॉस। बताइए माया आपकी क्या सहायता करे?",
                    badge = "माया ऑनलाइन"
                )
            )
        )
        _uiState.update { state ->
            val updated = listOf(session) + state.sessions
            localStore.saveSessions(updated)
            state.copy(
                sessions = updated,
                activeSessionId = session.id,
                pendingImagePath = null
            )
        }
    }

    fun selectSession(sessionId: String) {
        voiceEngine.stop()
        _uiState.update { it.copy(activeSessionId = sessionId) }
    }

    fun deleteSession(sessionId: String) {
        _uiState.update { state ->
            val remaining = state.sessions.filterNot { it.id == sessionId }
            val finalSessions = remaining.ifEmpty { listOf(createWelcomeSession()) }
            localStore.saveSessions(finalSessions)
            val newActive = if (state.activeSessionId == sessionId) {
                finalSessions.first().id
            } else {
                state.activeSessionId
            }
            state.copy(sessions = finalSessions, activeSessionId = newActive)
        }
    }

    fun toggleMicListening() {
        if (_uiState.value.orbState == MayaOrbState.SPEAKING) {
            voiceEngine.stop()
        }
        if (speechController.isListening.value && !_uiState.value.isLiveMode) {
            speechController.stopAll()
        } else {
            MayaWakeService.stop(appContext)
            _uiState.update {
                MayaRuntimeState.update(it.orbState, false, it.audioLevel)
                it.copy(isLiveMode = false)
            }
            speechController.startSingleListening()
        }
    }

    fun toggleLiveMode() {
        val nextLive = !_uiState.value.isLiveMode
        if (nextLive) {
            voiceEngine.stop()
            MayaWakeService.start(appContext)
            playWakeChime()
            _uiState.update {
                MayaRuntimeState.update(it.orbState, true, it.audioLevel)
                it.copy(isLiveMode = true)
            }
            showNotice("Live मोड शुरू — अब आप 'माया' या 'हे माया' बोलकर लगातार बात कर सकते हैं।")
            speechController.startLiveMode()
        } else {
            MayaWakeService.stop(appContext)
            _uiState.update {
                MayaRuntimeState.update(MayaOrbState.IDLE, false, 0f)
                it.copy(isLiveMode = false)
            }
            speechController.stopAll()
            voiceEngine.stop()
            showNotice("Live मोड बंद किया गया।")
        }
    }

    private fun handleWakeWordOnly() {
        playWakeChime()
        _uiState.update {
            MayaRuntimeState.update(MayaOrbState.SPEAKING, it.isLiveMode, 0.85f)
            it
        }
        showNotice("माया सक्रिय • जी बॉस, सुन रही हूँ!")
        voiceEngine.speak(
            text = "जी बॉस, सुन रही हूँ। बताइए क्या आदेश है?",
            settings = _uiState.value.settings,
            messageId = null,
            onStatusNotice = { notice -> showNotice(notice) },
            onComplete = {
                if (_uiState.value.isLiveMode) {
                    speechController.resumeLiveModeIfActive()
                } else {
                    speechController.startSingleListening()
                }
            }
        )
    }

    private fun playWakeChime() {
        runCatching {
            val toneGen = ToneGenerator(AudioManager.STREAM_MUSIC, 78)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 170)
            viewModelScope.launch {
                delay(240L)
                runCatching { toneGen.release() }
            }
        }
    }

    fun onOrbTapped() {
        when (_uiState.value.orbState) {
            MayaOrbState.SPEAKING -> voiceEngine.stop()
            MayaOrbState.LISTENING -> {
                if (_uiState.value.isLiveMode) {
                    toggleLiveMode()
                } else {
                    speechController.stopAll()
                }
            }
            MayaOrbState.PROCESSING -> Unit
            MayaOrbState.IDLE -> toggleMicListening()
        }
    }

    fun toggleReplayMessage(message: ChatMessage) {
        if (_uiState.value.speakingMessageId == message.id && voiceEngine.isSpeaking.value) {
            voiceEngine.stop()
        } else {
            speakText(
                text = message.text,
                messageId = message.id,
                resumeLiveAfter = false
            )
        }
    }

    fun testVoiceSample() {
        speakText(
            text = "नमस्ते अक्षय बॉस! मैं माया हूँ। मेरी आवाज़ बिल्कुल स्पष्ट और तैयार है।",
            messageId = null,
            resumeLiveAfter = false
        )
    }

    private fun speakText(text: String, messageId: String?, resumeLiveAfter: Boolean) {
        voiceEngine.speak(
            text = text,
            settings = _uiState.value.settings,
            messageId = messageId,
            onStatusNotice = { notice -> showNotice(notice) },
            onComplete = {
                if (resumeLiveAfter && _uiState.value.isLiveMode) {
                    speechController.resumeLiveModeIfActive()
                }
            }
        )
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val savedPath = localStore.copyUriToInternalFile(
                uri = uri,
                subDir = "chat_images",
                fileName = "img_${System.currentTimeMillis()}.jpg"
            )
            if (savedPath != null) {
                _uiState.update { it.copy(pendingImagePath = savedPath) }
            } else {
                showNotice("फ़ोटो लोड नहीं हो सकी।")
            }
        }
    }

    fun attachImageFromFilePath(path: String) {
        _uiState.update { it.copy(pendingImagePath = path) }
    }

    fun clearPendingImage() {
        _uiState.update { it.copy(pendingImagePath = null) }
    }

    fun updateCustomAvatar(uri: Uri) {
        viewModelScope.launch {
            val savedPath = localStore.copyUriToInternalFile(
                uri = uri,
                subDir = "avatar",
                fileName = "maya_avatar_${System.currentTimeMillis()}.jpg"
            )
            if (savedPath != null) {
                updateSettings(_uiState.value.settings.copy(customAvatarPath = savedPath))
                showNotice("माया की नई अवतार फ़ोटो सेव हो गई।")
            } else {
                showNotice("अवतार फ़ोटो सेव नहीं हो सकी।")
            }
        }
    }

    fun resetDefaultAvatar() {
        updateSettings(_uiState.value.settings.copy(customAvatarPath = ""))
        showNotice("माया की डिफ़ॉल्ट साइबर अवतार फ़ोटो रीसेट हो गई।")
    }

    fun updateSettings(newSettings: MayaSettings) {
        localStore.saveSettings(newSettings)
        speechController.setAssistantName(newSettings.assistantName)
        _uiState.update { it.copy(settings = newSettings) }
    }

    fun updateAssistantName(name: String) {
        val cleaned = name.trim().ifBlank { "Maya" }
        updateSettings(_uiState.value.settings.copy(assistantName = cleaned))
        showNotice("असिस्टेंट नाम '$cleaned' सेव हो गया।")
    }

    fun clearContactsPermissionRequest() {
        _uiState.update { it.copy(requestContactsPermission = false) }
    }

    fun updateGeminiKey(key: String) {
        updateSettings(_uiState.value.settings.copy(geminiApiKey = key.trim()))
        showNotice(if (key.isBlank()) "Gemini API Key क्लियर कर दी गई।" else "Gemini API Key सुरक्षित सेव हो गई।")
    }

    fun updateElevenLabsSettings(apiKey: String, voiceId: String, mode: VoiceEngineMode) {
        updateSettings(
            _uiState.value.settings.copy(
                elevenLabsApiKey = apiKey.trim(),
                elevenLabsVoiceId = voiceId.trim().ifBlank { MayaLocalStore.DEFAULT_VOICE_ID },
                voiceEngineMode = mode
            )
        )
        showNotice("वॉइस सेटिंग्स सेव हो गईं।")
    }

    fun addMemory(text: String, silent: Boolean = false) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        val newItem = MemoryItem(text = trimmed)
        _uiState.update { state ->
            val updated = listOf(newItem) + state.memories
            localStore.saveMemories(updated)
            state.copy(memories = updated)
        }
        if (!silent) showNotice("मेमोरी सेव हो गई।")
    }

    fun deleteMemory(id: String) {
        _uiState.update { state ->
            val updated = state.memories.filterNot { it.id == id }
            localStore.saveMemories(updated)
            state.copy(memories = updated)
        }
    }

    fun cancelScheduledTask(task: ScheduledTask) {
        scheduler.cancelTask(task)
        _uiState.update { state ->
            val updated = state.tasks.map {
                if (it.id == task.id) it.copy(isCancelled = true) else it
            }
            localStore.saveTasks(updated)
            state.copy(tasks = updated)
        }
        showNotice("शेड्यूल्ड टास्क रद्द कर दिया गया।")
    }

    fun triggerTaskNow(task: ScheduledTask) {
        if (task.phoneNumber.isNotBlank()) {
            TaskScheduler.triggerPhoneCall(appContext, task.phoneNumber)
        }
        _uiState.update { state ->
            val updated = state.tasks.map {
                if (it.id == task.id) it.copy(isCompleted = true) else it
            }
            localStore.saveTasks(updated)
            state.copy(tasks = updated)
        }
    }

    fun onScheduledTaskFiredFromReceiver(
        taskId: String,
        title: String,
        targetName: String,
        phoneNumber: String
    ) {
        val reloaded = localStore.loadTasks()
        _uiState.update { it.copy(tasks = reloaded) }

        val announcement = if (phoneNumber.isNotBlank()) {
            "बॉस, समय पूरा हो गया! ${targetName.ifBlank { phoneNumber }} पर कॉल लगा रही हूँ।"
        } else {
            "बॉस, आपका शेड्यूल्ड टास्क समय पूरा हो गया: $title"
        }

        val alertMsg = ChatMessage(
            isUser = false,
            text = announcement,
            scheduledTaskId = taskId.ifBlank { null },
            badge = "अलार्म सक्रिय"
        )
        appendMessageToActiveSession(alertMsg, updateTitleIfDefault = false)
        speakText(announcement, alertMsg.id, resumeLiveAfter = false)
    }

    fun showNotice(message: String) {
        _uiState.update { it.copy(statusNotice = message) }
    }

    fun clearNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    override fun onCleared() {
        super.onCleared()
        MayaWakeService.stop(appContext)
        speechController.release()
        voiceEngine.release()
    }
}
