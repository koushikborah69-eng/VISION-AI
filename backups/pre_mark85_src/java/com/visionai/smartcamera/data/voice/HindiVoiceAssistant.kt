package com.visionai.smartcamera.data.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "HindiVoiceAssistant"

data class VoiceAssistantState(
    val ttsReady: Boolean = false,
    val hindiTtsSupported: Boolean = false,
    val speechRecognitionAvailable: Boolean = false,
    val isListening: Boolean = false,
    val lastSpokenMessage: String = "",
    val lastHeardCommand: String = "",
    val statusNote: String = "Initializing voice engine..."
)

class HindiVoiceAssistant(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var onCommandRecognized: ((String) -> Unit)? = null

    private val _state = MutableStateFlow(
        VoiceAssistantState(
            speechRecognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        )
    )
    val state: StateFlow<VoiceAssistantState> = _state.asStateFlow()

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext, this)
        }.onFailure { e ->
            Log.e(TAG, "TextToSpeech init failed", e)
            _state.value = _state.value.copy(
                ttsReady = false,
                statusNote = "Text-to-Speech unavailable on this device."
            )
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            _state.value = _state.value.copy(
                ttsReady = false,
                statusNote = "TTS initialization failed (code $status)."
            )
            return
        }

        val engine = tts ?: return
        val hindiLocale = Locale.Builder().setLanguage("hi").setRegion("IN").build()
        val hiResult = engine.setLanguage(hindiLocale)
        val hindiSupported = hiResult != TextToSpeech.LANG_MISSING_DATA &&
            hiResult != TextToSpeech.LANG_NOT_SUPPORTED

        if (!hindiSupported) {
            engine.setLanguage(Locale.US)
        }

        _state.value = _state.value.copy(
            ttsReady = true,
            hindiTtsSupported = hindiSupported,
            statusNote = if (hindiSupported) {
                "Hindi (hi-IN) offline TTS ready"
            } else {
                "Hindi voice pack not installed; using default English TTS"
            }
        )
    }

    fun speak(text: String, speechRate: Float = 1.0f, preferHindi: Boolean = true) {
        speakAlert(
            text = text,
            priority = com.visionai.smartcamera.domain.logic.AlertPriority.URGENT_ROAD,
            speechRate = speechRate,
            preferHindi = preferHindi
        )
    }

    fun speakAlert(
        text: String,
        priority: com.visionai.smartcamera.domain.logic.AlertPriority,
        speechRate: Float = 1.0f,
        preferHindi: Boolean = true
    ) {
        if (text.isBlank()) return
        val engine = tts ?: return
        if (!_state.value.ttsReady) return

        val targetLocale = if (preferHindi && _state.value.hindiTtsSupported) {
            Locale.Builder().setLanguage("hi").setRegion("IN").build()
        } else {
            Locale.US
        }
        engine.language = targetLocale
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.5f))
        val queueMode = if (priority == com.visionai.smartcamera.domain.logic.AlertPriority.URGENT_ROAD) {
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }
        engine.speak(text, queueMode, null, "vision_${priority.name}_${System.currentTimeMillis()}")
        _state.value = _state.value.copy(lastSpokenMessage = text)
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
    }

    fun startListening(preferHindi: Boolean, onResult: (String) -> Unit) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                speechRecognitionAvailable = false,
                isListening = false,
                statusNote = "On-device Speech Recognition service unavailable."
            )
            return
        }

        onCommandRecognized = onResult
        runCatching {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(isListening = true, statusNote = "Listening for voice command...")
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false)
                }

                override fun onError(error: Int) {
                    _state.value = _state.value.copy(
                        isListening = false,
                        statusNote = "Voice recognition error (code $error)"
                    )
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull().orEmpty()
                    _state.value = _state.value.copy(
                        isListening = false,
                        lastHeardCommand = best,
                        statusNote = if (best.isNotBlank()) "Heard: \"$best\"" else "No speech detected"
                    )
                    if (best.isNotBlank()) {
                        onCommandRecognized?.invoke(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE,
                    if (preferHindi) "hi-IN" else Locale.getDefault().toLanguageTag()
                )
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            recognizer.startListening(intent)
        }.onFailure { e ->
            Log.e(TAG, "Failed to start SpeechRecognizer", e)
            _state.value = _state.value.copy(
                isListening = false,
                statusNote = e.localizedMessage ?: "Microphone speech listener failed"
            )
        }
    }

    fun stopListening() {
        runCatching { speechRecognizer?.stopListening() }
        _state.value = _state.value.copy(isListening = false)
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
            speechRecognizer?.destroy()
        }
        tts = null
        speechRecognizer = null
    }
}
