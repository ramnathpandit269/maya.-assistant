package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class MayaSpeechController(
    private val context: Context,
    private val onWakeWordOnlyDetected: () -> Unit,
    private val onWakeWordWithCommand: () -> Unit,
    private val onFinalTranscript: (String) -> Unit,
    private val onStatusError: (String) -> Unit
) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var pendingRestartRunnable: Runnable? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private var liveModeActive = false
    private var isPausedForSpeech = false
    private var customAssistantName = "Maya"

    fun setAssistantName(name: String) {
        customAssistantName = name.trim().ifBlank { "Maya" }
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startSingleListening() {
        liveModeActive = false
        isPausedForSpeech = false
        cancelPendingRestart()
        startInternal()
    }

    fun startLiveMode() {
        liveModeActive = true
        isPausedForSpeech = false
        cancelPendingRestart()
        startInternal()
    }

    fun pauseForAssistantSpeech() {
        isPausedForSpeech = true
        cancelPendingRestart()
        stopInternal()
    }

    fun resumeLiveModeIfActive() {
        if (liveModeActive) {
            isPausedForSpeech = false
            scheduleRestart(300L)
        }
    }

    fun stopAll() {
        liveModeActive = false
        isPausedForSpeech = false
        cancelPendingRestart()
        stopInternal()
    }

    private fun cancelPendingRestart() {
        pendingRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRestartRunnable = null
    }

    private fun scheduleRestart(delayMs: Long) {
        cancelPendingRestart()
        val runnable = Runnable {
            pendingRestartRunnable = null
            if (liveModeActive && !isPausedForSpeech) {
                startInternal()
            }
        }
        pendingRestartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun startInternal() {
        mainHandler.post {
            cancelPendingRestart()
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _isListening.value = false
                onStatusError("इस डिवाइस पर इन-बिल्ट Speech Recognizer उपलब्ध नहीं है।")
                return@post
            }

            destroyRecognizerInternal()
            _partialTranscript.value = ""

            val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                }

                override fun onBeginningOfSpeech() {
                    _isListening.value = true
                }

                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _rmsLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    _rmsLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    _partialTranscript.value = ""
                    destroyRecognizerInternal()

                    if (liveModeActive && !isPausedForSpeech) {
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                            liveModeActive = false
                            onStatusError("माइक परमिशन (RECORD_AUDIO) दें ताकि माया सुन सके।")
                        } else {
                            // Continuous safe loop: 300ms restart on silence / error
                            val delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 500L else 300L
                            scheduleRestart(delayMs)
                        }
                    } else if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        onStatusError("माइक परमिशन (RECORD_AUDIO) दें ताकि माया सुन सके।")
                    } else if (error != SpeechRecognizer.ERROR_CLIENT &&
                        error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        onStatusError("आवाज़ सुनने में समस्या आई, कृपया दोबारा बोलें।")
                    }
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    _rmsLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
                    _partialTranscript.value = ""
                    destroyRecognizerInternal()

                    if (best.isNotBlank()) {
                        if (liveModeActive) {
                            isPausedForSpeech = true
                            val wakeCheck = parseWakeWord(best, matches)
                            when {
                                wakeCheck.isWakeWordOnly -> {
                                    onWakeWordOnlyDetected()
                                }
                                wakeCheck.hadWakeWord -> {
                                    onWakeWordWithCommand()
                                    onFinalTranscript(wakeCheck.commandText)
                                }
                                else -> {
                                    onFinalTranscript(best)
                                }
                            }
                        } else {
                            val wakeCheck = parseWakeWord(best, matches)
                            if (wakeCheck.isWakeWordOnly) {
                                onWakeWordOnlyDetected()
                            } else if (wakeCheck.hadWakeWord) {
                                onWakeWordWithCommand()
                                onFinalTranscript(wakeCheck.commandText)
                            } else {
                                onFinalTranscript(best)
                            }
                        }
                    } else if (liveModeActive && !isPausedForSpeech) {
                        scheduleRestart(300L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }

            runCatching {
                sr.startListening(intent)
                _isListening.value = true
            }.onFailure {
                _isListening.value = false
                if (liveModeActive && !isPausedForSpeech) {
                    scheduleRestart(300L)
                } else {
                    onStatusError("SpeechRecognizer शुरू नहीं हो पाया।")
                }
            }
        }
    }

    private data class WakeParseResult(
        val hadWakeWord: Boolean,
        val isWakeWordOnly: Boolean,
        val commandText: String
    )

    private fun parseWakeWord(primary: String, allAlternatives: List<String>): WakeParseResult {
        val customLower = customAssistantName.trim().lowercase(Locale.getDefault())
        val exactWakeSet = buildSet {
            addAll(
                listOf(
                    "माया", "हे माया", "हेलो माया", "अरे माया", "ओके माया",
                    "maya", "maaya", "hey maya", "hi maya", "hello maya", "ok maya"
                )
            )
            if (customLower.isNotBlank()) {
                add(customLower)
                add("hey $customLower")
                add("hi $customLower")
                add("hello $customLower")
                add("ok $customLower")
                add("हे $customLower")
                add("हेलो $customLower")
            }
        }

        val candidates = (listOf(primary) + allAlternatives).map { it.trim() }.filter { it.isNotBlank() }
        for (candidate in candidates) {
            val cleanLower = candidate.lowercase(Locale.getDefault())
                .trim(',', '.', '!', '?')
                .replace(Regex("\\s+"), " ")
            if (exactWakeSet.contains(cleanLower)) {
                return WakeParseResult(hadWakeWord = true, isWakeWordOnly = true, commandText = "")
            }
        }

        val escapedCustom = Regex.escape(customLower)
        val prefixPattern = Regex(
            "^(?:हे\\s+माया|हेलो\\s+माया|अरे\\s+माया|ओके\\s+माया|माया|hey\\s+maya|hi\\s+maya|hello\\s+maya|ok\\s+maya|maya|maaya|हे\\s+$escapedCustom|हेलो\\s+$escapedCustom|hey\\s+$escapedCustom|hi\\s+$escapedCustom|hello\\s+$escapedCustom|ok\\s+$escapedCustom|$escapedCustom)[,\\s]+(.+)$",
            RegexOption.IGNORE_CASE
        )
        val match = prefixPattern.find(primary.trim())
        if (match != null) {
            val remainder = match.groupValues[1].trim()
            if (remainder.isNotBlank()) {
                return WakeParseResult(hadWakeWord = true, isWakeWordOnly = false, commandText = remainder)
            }
        }

        return WakeParseResult(hadWakeWord = false, isWakeWordOnly = false, commandText = primary.trim())
    }

    private fun stopInternal() {
        mainHandler.post {
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialTranscript.value = ""
            destroyRecognizerInternal()
        }
    }

    private fun destroyRecognizerInternal() {
        runCatching { recognizer?.stopListening() }
        runCatching { recognizer?.cancel() }
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun release() {
        stopAll()
    }
}
