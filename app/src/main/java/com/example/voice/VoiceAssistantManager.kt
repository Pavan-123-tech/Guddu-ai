package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.data.local.AssistantLanguage
import com.example.data.local.UserSettings
import com.example.data.local.VoiceGender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "VoiceAssistantManager"

enum class VoiceState {
    IDLE,
    WAKE_STANDBY,
    LISTENING,
    SPEAKING,
    PAUSED
}

class VoiceAssistantManager(context: Context) {
    private val appContext = context.applicationContext

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    private val _voiceState = MutableStateFlow(VoiceState.IDLE)
    val voiceState: StateFlow<VoiceState> = _voiceState.asStateFlow()

    private val _rmsDb = MutableStateFlow(0f)
    val rmsDb: StateFlow<Float> = _rmsDb.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _ttsAvailable = MutableStateFlow(true)
    val ttsAvailable: StateFlow<Boolean> = _ttsAvailable.asStateFlow()

    val isSpeechRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    private var currentSettings = UserSettings()
    private var currentSpokenText: String = ""
    private var lastSpokenCharIndex: Int = 0
    private var onFinalQueryCallback: ((String) -> Unit)? = null
    private var isWakeListenSession = false

    init {
        initTextToSpeech()
    }

    private fun initTextToSpeech() {
        try {
            textToSpeech = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    _ttsAvailable.value = true
                    applyVoiceSettings(currentSettings)
                    textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _voiceState.value = VoiceState.SPEAKING
                        }

                        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                            lastSpokenCharIndex = end.coerceAtLeast(lastSpokenCharIndex)
                        }

                        override fun onDone(utteranceId: String?) {
                            currentSpokenText = ""
                            lastSpokenCharIndex = 0
                            _voiceState.value = VoiceState.IDLE
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _voiceState.value = VoiceState.IDLE
                        }
                    })
                } else {
                    ttsReady = false
                    _ttsAvailable.value = false
                    Log.e(TAG, "TextToSpeech init failed with status $status")
                }
            }
        } catch (e: Exception) {
            ttsReady = false
            _ttsAvailable.value = false
            Log.e(TAG, "TextToSpeech creation threw exception", e)
        }
    }

    fun updateSettings(settings: UserSettings) {
        currentSettings = settings
        if (ttsReady) {
            applyVoiceSettings(settings)
        }
    }

    private fun applyVoiceSettings(settings: UserSettings) {
        val tts = textToSpeech ?: return
        val localeTag = if (settings.language == AssistantLanguage.AUTO) "hi-IN" else settings.language.code
        val locale = Locale.forLanguageTag(localeTag)
        val langResult = tts.setLanguage(locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale("en", "IN"))
        }

        val genderAdjustedPitch = when (settings.voiceGender) {
            VoiceGender.MALE -> (settings.speechPitch * 0.86f).coerceIn(0.6f, 1.5f)
            VoiceGender.FEMALE -> (settings.speechPitch * 1.05f).coerceIn(0.6f, 1.5f)
        }
        tts.setSpeechRate(settings.speechRate)
        tts.setPitch(genderAdjustedPitch)

        try {
            val voices = tts.voices?.filter {
                it.locale.language.equals(locale.language, ignoreCase = true) ||
                    it.locale.language.equals("en", ignoreCase = true)
            }.orEmpty()

            val targetVoice = selectVoiceForGender(voices, settings.voiceGender)
            if (targetVoice != null) {
                tts.voice = targetVoice
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not select specific TTS voice", e)
        }
    }

    private fun selectVoiceForGender(voices: List<Voice>, gender: VoiceGender): Voice? {
        if (voices.isEmpty()) return null
        val keywords = if (gender == VoiceGender.MALE) {
            listOf("male", "man", "iod", "iol", "iob", "wavenet-b", "wavenet-d", "neural2-b", "neural2-d", "-m-")
        } else {
            listOf("female", "woman", "iog", "iob", "wavenet-a", "wavenet-c", "neural2-a", "neural2-c", "-f-")
        }
        return voices.firstOrNull { voice ->
            val lower = voice.name.lowercase(Locale.ROOT)
            keywords.any { it in lower }
        } ?: voices.firstOrNull()
    }

    fun startListening(
        language: AssistantLanguage,
        wakeStandby: Boolean = false,
        onQueryReady: (String) -> Unit
    ) {
        if (!isSpeechRecognitionAvailable) {
            _voiceError.value = "Speech recognition service is unavailable on this device."
            _voiceState.value = VoiceState.IDLE
            return
        }

        // Interrupt TTS if currently speaking
        if (_voiceState.value == VoiceState.SPEAKING || _voiceState.value == VoiceState.PAUSED) {
            stopSpeaking()
        }

        _voiceError.value = null
        _partialTranscript.value = ""
        onFinalQueryCallback = onQueryReady
        isWakeListenSession = wakeStandby

        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _voiceState.value = if (isWakeListenSession) VoiceState.WAKE_STANDBY else VoiceState.LISTENING
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    _rmsDb.value = rmsdB.coerceIn(0f, 12f)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _rmsDb.value = 0f
                }

                override fun onError(error: Int) {
                    _rmsDb.value = 0f
                    if (isWakeListenSession && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                        _voiceState.value = VoiceState.IDLE
                        return
                    }
                    _voiceState.value = VoiceState.IDLE
                    _voiceError.value = mapSpeechError(error)
                }

                override fun onResults(results: Bundle?) {
                    _rmsDb.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull()?.trim().orEmpty()
                    _partialTranscript.value = ""
                    _voiceState.value = VoiceState.IDLE

                    if (text.isNotBlank()) {
                        if (isWakeListenSession) {
                            handleWakePhraseResult(text)
                        } else {
                            onFinalQueryCallback?.invoke(text)
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                val targetLang = if (language == AssistantLanguage.AUTO) "hi-IN" else language.code
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, targetLang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, targetLang)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _voiceState.value = VoiceState.IDLE
            _voiceError.value = "Could not start microphone listener: ${e.localizedMessage}"
        }
    }

    private fun handleWakePhraseResult(transcript: String) {
        val lower = transcript.lowercase(Locale.ROOT)
        val wakePrefixes = listOf("hey guddu", "ok guddu", "hi guddu", "guddu", "हे गुड्डू", "गुड्डू")
        val matched = wakePrefixes.firstOrNull { lower.contains(it) }
        if (matched != null) {
            val idx = lower.indexOf(matched) + matched.length
            val remainder = transcript.substring(idx).trim(',', ' ', '.', '!', '?')
            if (remainder.isNotBlank()) {
                onFinalQueryCallback?.invoke(remainder)
            } else {
                // Wake word heard without command; switch immediately to active listening!
                startListening(currentSettings.language, wakeStandby = false) { query ->
                    onFinalQueryCallback?.invoke(query)
                }
            }
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping speech recognizer", e)
        }
        _rmsDb.value = 0f
        _partialTranscript.value = ""
        if (_voiceState.value == VoiceState.LISTENING || _voiceState.value == VoiceState.WAKE_STANDBY) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    fun speak(text: String) {
        if (!currentSettings.voiceResponsesEnabled) return
        if (!ttsReady) {
            _voiceError.value = "Text-to-Speech engine is unavailable on this device."
            return
        }
        val cleanText = cleanForSpeech(text)
        if (cleanText.isBlank()) return

        currentSpokenText = cleanText
        lastSpokenCharIndex = 0
        applyVoiceSettings(currentSettings)
        val utteranceId = UUID.randomUUID().toString()
        textToSpeech?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        _voiceState.value = VoiceState.SPEAKING
    }

    fun pauseSpeaking() {
        if (_voiceState.value == VoiceState.SPEAKING) {
            textToSpeech?.stop()
            _voiceState.value = VoiceState.PAUSED
        }
    }

    fun resumeSpeaking() {
        if (_voiceState.value == VoiceState.PAUSED && ttsReady) {
            val remaining = if (lastSpokenCharIndex in 1 until currentSpokenText.length) {
                currentSpokenText.substring(lastSpokenCharIndex).trimStart()
            } else {
                currentSpokenText
            }
            if (remaining.isNotBlank()) {
                currentSpokenText = remaining
                lastSpokenCharIndex = 0
                val utteranceId = UUID.randomUUID().toString()
                textToSpeech?.speak(remaining, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
                _voiceState.value = VoiceState.SPEAKING
            } else {
                _voiceState.value = VoiceState.IDLE
            }
        }
    }

    fun stopSpeaking() {
        try {
            textToSpeech?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping TTS", e)
        }
        currentSpokenText = ""
        lastSpokenCharIndex = 0
        if (_voiceState.value == VoiceState.SPEAKING || _voiceState.value == VoiceState.PAUSED) {
            _voiceState.value = VoiceState.IDLE
        }
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun destroy() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {
        }
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
        } catch (_: Exception) {
        }
    }

    private fun cleanForSpeech(text: String): String {
        return text
            .replace(Regex("[*_`#>-]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun mapSpeechError(errorCode: Int): String? = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error. Check microphone access."
        SpeechRecognizer.ERROR_CLIENT -> null
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice input."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Please try speaking again."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Try again in a moment."
        SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
        else -> "Speech recognition unavailable (code $errorCode)."
    }
}
