package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.model.MayaSettings
import com.example.model.VoiceEngineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.sin

class MayaVoiceEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var speakJob: Job? = null
    private var waveJob: Job? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private var activeCompletionCallback: (() -> Unit)? = null

    init {
        initAndroidTts()
    }

    private fun initAndroidTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                configureFemaleHindiVoice()
            }
        }
    }

    private fun configureFemaleHindiVoice() {
        val engine = tts ?: return
        val hindiLocale = Locale("hi", "IN")
        val res = engine.setLanguage(hindiLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale("en", "IN"))
        }
        engine.setPitch(1.15f)
        engine.setSpeechRate(1.02f)

        // Prefer a female Hindi or Indian English voice if present on device
        runCatching {
            val voices = engine.voices.orEmpty()
            val preferred = voices.firstOrNull { voice ->
                voice.locale.language == "hi" &&
                    (voice.name.contains("female", ignoreCase = true) ||
                        voice.name.contains("hia", ignoreCase = true) ||
                        voice.name.contains("hid", ignoreCase = true) ||
                        voice.name.contains("hie", ignoreCase = true))
            } ?: voices.firstOrNull { it.locale.language == "hi" }
            if (preferred != null) {
                engine.voice = preferred
            }
        }
    }

    fun speak(
        text: String,
        settings: MayaSettings,
        messageId: String? = null,
        onStatusNotice: ((String) -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ) {
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank()) {
            onComplete?.invoke()
            return
        }

        stop()
        _speakingMessageId.value = messageId
        activeCompletionCallback = onComplete

        speakJob = scope.launch {
            val canTryElevenLabs = settings.voiceEngineMode != VoiceEngineMode.MOBILE_TTS_ONLY &&
                settings.elevenLabsApiKey.isNotBlank() &&
                settings.elevenLabsVoiceId.isNotBlank() &&
                isNetworkAvailable()

            if (canTryElevenLabs) {
                val audioFile = fetchElevenLabsAudio(
                    text = cleanText,
                    apiKey = settings.elevenLabsApiKey.trim(),
                    voiceId = settings.elevenLabsVoiceId.trim()
                )
                if (audioFile != null && audioFile.exists() && audioFile.length() > 100) {
                    playAudioFile(audioFile, onComplete)
                    return@launch
                } else if (settings.voiceEngineMode == VoiceEngineMode.ELEVENLABS_ONLY) {
                    withContext(Dispatchers.Main) {
                        _isSpeaking.value = false
                        _speakingMessageId.value = null
                        _audioLevel.value = 0f
                        onStatusNotice?.invoke("ElevenLabs वॉइस उपलब्ध नहीं है — Settings में Key/Voice ID जांचें या Auto चुनें।")
                        onComplete?.invoke()
                    }
                    return@launch
                }
            } else if (settings.voiceEngineMode == VoiceEngineMode.ELEVENLABS_ONLY) {
                withContext(Dispatchers.Main) {
                    _isSpeaking.value = false
                    _speakingMessageId.value = null
                    _audioLevel.value = 0f
                    onStatusNotice?.invoke("ElevenLabs Only चुना है, लेकिन API Key या इंटरनेट उपलब्ध नहीं है।")
                    onComplete?.invoke()
                }
                return@launch
            }

            // Fallback or Mobile TTS Only
            withContext(Dispatchers.Main) {
                speakWithAndroidTts(cleanText, onComplete)
            }
        }
    }

    private fun fetchElevenLabsAudio(text: String, apiKey: String, voiceId: String): File? {
        return runCatching {
            val url = "https://api.elevenlabs.io/v1/text-to-speech/$voiceId"
            val payload = JSONObject().apply {
                put("text", text.take(1200))
                put("model_id", "eleven_multilingual_v2")
                put("voice_settings", JSONObject().apply {
                    put("stability", 0.50)
                    put("similarity_boost", 0.78)
                    put("style", 0.35)
                    put("use_speaker_boost", true)
                })
            }
            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(url)
                .addHeader("xi-api-key", apiKey)
                .addHeader("Accept", "audio/mpeg")
                .addHeader("Content-Type", "application/json")
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                if (bytes.size < 256) return null
                val file = File(context.cacheDir, "maya_voice_${UUID.randomUUID()}.mp3")
                file.writeBytes(bytes)
                file
            }
        }.getOrNull()
    }

    private suspend fun playAudioFile(file: File, onComplete: (() -> Unit)?) {
        withContext(Dispatchers.Main) {
            runCatching {
                releasePlayer()
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    setOnPreparedListener { mp ->
                        _isSpeaking.value = true
                        startSpeakingWaveSimulation()
                        mp.start()
                    }
                    setOnCompletionListener {
                        file.delete()
                        finishSpeaking(onComplete)
                    }
                    setOnErrorListener { _, _, _ ->
                        file.delete()
                        finishSpeaking(onComplete)
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = player
            }.onFailure {
                file.delete()
                finishSpeaking(onComplete)
            }
        }
    }

    private fun speakWithAndroidTts(text: String, onComplete: (() -> Unit)?) {
        val engine = tts
        if (engine == null || !ttsReady) {
            finishSpeaking(onComplete)
            return
        }
        configureFemaleHindiVoice()
        val utteranceId = "maya_${UUID.randomUUID()}"
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                mainHandler.post {
                    _isSpeaking.value = true
                    startSpeakingWaveSimulation()
                }
            }

            override fun onDone(id: String?) {
                mainHandler.post {
                    finishSpeaking(onComplete)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                mainHandler.post {
                    finishSpeaking(onComplete)
                }
            }

            override fun onError(id: String?, errorCode: Int) {
                mainHandler.post {
                    finishSpeaking(onComplete)
                }
            }
        })

        val result = engine.speak(text.take(1500), TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            finishSpeaking(onComplete)
        }
    }

    private fun startSpeakingWaveSimulation() {
        waveJob?.cancel()
        waveJob = scope.launch {
            var phase = 0.0
            while (isActive && _isSpeaking.value) {
                val base = (sin(phase) * 0.35 + sin(phase * 2.3) * 0.25 + 0.55).toFloat()
                _audioLevel.value = base.coerceIn(0.18f, 1.0f)
                phase += 0.42
                delay(55)
            }
            _audioLevel.value = 0f
        }
    }

    private fun finishSpeaking(onComplete: (() -> Unit)?) {
        waveJob?.cancel()
        _isSpeaking.value = false
        _speakingMessageId.value = null
        _audioLevel.value = 0f
        releasePlayer()
        val cb = onComplete ?: activeCompletionCallback
        activeCompletionCallback = null
        cb?.invoke()
    }

    fun stop() {
        speakJob?.cancel()
        waveJob?.cancel()
        activeCompletionCallback = null
        runCatching { tts?.stop() }
        releasePlayer()
        _isSpeaking.value = false
        _speakingMessageId.value = null
        _audioLevel.value = 0f
    }

    private fun releasePlayer() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    fun release() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun sanitizeForSpeech(text: String): String {
        return text
            .replace(Regex("[*#_`~>|\\[\\]]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
