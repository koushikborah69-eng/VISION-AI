package com.visionai.smartcamera.data.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.util.Log
import com.visionai.smartcamera.domain.logic.AlertPriority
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
    val statusNote: String = "Initializing voice engine...",
    val activeProfile: VoiceProfile = VoiceProfile.DEEP_JARVIS_MALE,
    val activeEnginePackage: String = "",
    val activeEngineLabel: String = "",
    val activeVoiceName: String = "",
    val activeVoiceLocale: String = "",
    val activeVoiceGender: VoiceGender = VoiceGender.UNSPECIFIED,
    val hasConfirmedMaleVoice: Boolean = false,
    val needsVoiceDataInstall: Boolean = false,
    val voiceWarningMessage: String = "",
    val activePitch: Float = VoiceProfile.DEEP_JARVIS_MALE.defaultPitch,
    val activeSpeechRate: Float = VoiceProfile.DEEP_JARVIS_MALE.defaultRate,
    val dspActive: Boolean = false,
    val dspStatusNote: String = "Pending initialization",
    val availableEngines: List<TtsEngineDescriptor> = emptyList(),
    val availableVoices: List<VoiceDescriptor> = emptyList()
)

class HindiVoiceAssistant(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var onCommandRecognized: ((String) -> Unit)? = null

    private var audioSessionId: Int = AudioManager.ERROR
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private var currentProfile: VoiceProfile = VoiceProfile.DEEP_JARVIS_MALE
    private var currentPitch: Float = VoiceProfile.DEEP_JARVIS_MALE.defaultPitch
    private var currentSpeechRate: Float = VoiceProfile.DEEP_JARVIS_MALE.defaultRate
    private var currentRoboticCharacter: Boolean = true
    private var currentPreferHindi: Boolean = true
    private var currentPreferredVoiceName: String = ""
    private var requestedEnginePackage: String = ""
    private var activeVoiceRef: Voice? = null
    private var rawVoicesByName: Map<String, Voice> = emptyMap()

    private val _state = MutableStateFlow(
        VoiceAssistantState(
            speechRecognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        )
    )
    val state: StateFlow<VoiceAssistantState> = _state.asStateFlow()

    init {
        initializeTtsEngine(enginePackage = "")
    }

    private fun initializeTtsEngine(enginePackage: String) {
        releaseAudioEffects()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        activeVoiceRef = null
        rawVoicesByName = emptyMap()
        requestedEnginePackage = enginePackage.trim()

        _state.value = _state.value.copy(
            ttsReady = false,
            statusNote = if (requestedEnginePackage.isNotBlank()) {
                "Switching TTS engine to $requestedEnginePackage..."
            } else {
                "Initializing JARVIS-style voice engine..."
            }
        )

        runCatching {
            tts = if (requestedEnginePackage.isNotBlank()) {
                TextToSpeech(context.applicationContext, this, requestedEnginePackage)
            } else {
                TextToSpeech(context.applicationContext, this)
            }
        }.onFailure { e ->
            Log.e(TAG, "TextToSpeech init failed", e)
            _state.value = _state.value.copy(
                ttsReady = false,
                statusNote = "Text-to-Speech unavailable on this device."
            )
        }
    }

    /** Applies updated voice preferences dynamically; re-initializes engine only when package changes. */
    fun applyConfiguration(
        profile: VoiceProfile,
        pitch: Float,
        speechRate: Float,
        roboticCharacterEnabled: Boolean,
        preferHindi: Boolean,
        preferredVoiceName: String,
        preferredEnginePackage: String
    ) {
        currentProfile = profile
        currentPitch = pitch.coerceIn(0.60f, 1.25f)
        currentSpeechRate = speechRate.coerceIn(0.60f, 1.50f)
        currentRoboticCharacter = roboticCharacterEnabled
        currentPreferHindi = preferHindi
        currentPreferredVoiceName = preferredVoiceName.trim()

        val engineChanged = preferredEnginePackage.trim() != requestedEnginePackage &&
            (preferredEnginePackage.isNotBlank() || requestedEnginePackage.isNotBlank())
        if (engineChanged) {
            initializeTtsEngine(preferredEnginePackage)
            return
        }

        if (_state.value.ttsReady) {
            refreshVoiceAndDspSelection()
        } else {
            _state.value = _state.value.copy(
                activeProfile = currentProfile,
                activePitch = currentPitch,
                activeSpeechRate = currentSpeechRate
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
        runCatching {
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioSessionId = runCatching {
            audioManager?.generateAudioSessionId() ?: AudioManager.ERROR
        }.getOrDefault(AudioManager.ERROR)

        refreshVoiceAndDspSelection()
    }

    private fun refreshVoiceAndDspSelection() {
        val engine = tts ?: return
        val hindiLocale = Locale.Builder().setLanguage("hi").setRegion("IN").build()
        val hiResult = engine.isLanguageAvailable(hindiLocale)
        val hindiSupported = hiResult >= TextToSpeech.LANG_AVAILABLE

        val defaultEnginePkg = runCatching { engine.defaultEngine.orEmpty() }.getOrDefault("")
        val enginesList = runCatching {
            engine.engines.orEmpty().map { info ->
                TtsEngineDescriptor(
                    packageName = info.name.orEmpty(),
                    label = info.label.orEmpty().ifBlank { info.name.orEmpty() },
                    isDefault = info.name == defaultEnginePkg
                )
            }
        }.getOrDefault(emptyList())

        val activeEnginePkg = requestedEnginePackage.ifBlank { defaultEnginePkg }
        val activeEngineLabel = enginesList.firstOrNull { it.packageName == activeEnginePkg }?.label
            ?: activeEnginePkg.ifBlank { "System default" }

        val rawVoices = runCatching { engine.voices.orEmpty().toList() }.getOrDefault(emptyList())
        rawVoicesByName = rawVoices.associateBy { it.name }

        val descriptors = rawVoices.map { voice ->
            VoiceDescriptor(
                name = voice.name,
                localeTag = voice.locale?.toLanguageTag().orEmpty(),
                quality = voice.quality,
                isNetworkRequired = voice.isNetworkConnectionRequired,
                features = voice.features?.toSet().orEmpty()
            )
        }

        val selection = JarvisVoiceCatalog.selectBestVoice(
            voices = descriptors,
            profile = currentProfile,
            preferHindi = currentPreferHindi,
            preferredVoiceName = currentPreferredVoiceName.takeIf { it.isNotBlank() }
        )

        val pickedDescriptor = selection.selectedVoice
        val pickedAndroidVoice = pickedDescriptor?.let { rawVoicesByName[it.name] }
        if (pickedAndroidVoice != null) {
            runCatching {
                engine.voice = pickedAndroidVoice
                activeVoiceRef = pickedAndroidVoice
            }.onFailure {
                Log.w(TAG, "Failed setting TTS voice ${pickedAndroidVoice.name}", it)
                activeVoiceRef = null
            }
        } else {
            val fallbackLocale = when {
                currentPreferHindi && hindiSupported -> hindiLocale
                currentProfile.wantsBritishForEnglish -> Locale.UK
                else -> Locale.US
            }
            runCatching { engine.setLanguage(fallbackLocale) }
        }

        engine.setPitch(currentPitch)
        engine.setSpeechRate(currentSpeechRate)

        val shouldEnableDsp = currentRoboticCharacter && currentProfile.wantsSubtleDsp
        val (dspActive, dspNote) = configureAudioEffects(shouldEnableDsp)

        val wantsMale = currentProfile.wantsMale
        val missingVoice = (!hindiSupported && currentPreferHindi) ||
            (wantsMale && !selection.hasConfirmedGenderMatch &&
                (pickedDescriptor == null || pickedDescriptor.detectedGender == VoiceGender.FEMALE))

        val warningMsg = when {
            !hindiSupported && currentPreferHindi ->
                "Hindi voice pack is not installed on $activeEngineLabel. Tap 'Install Voice Data' for natural Hindi speech."
            wantsMale && pickedDescriptor == null ->
                "No voices found on $activeEngineLabel. Install supported voice data or switch TTS engine."
            wantsMale && pickedDescriptor?.detectedGender == VoiceGender.FEMALE ->
                "No male voice is installed on $activeEngineLabel. Falling back to ${pickedDescriptor.name}. Install a male voice pack or switch TTS engine."
            wantsMale && !selection.hasConfirmedGenderMatch ->
                "$activeEngineLabel hides gender tags for ${pickedDescriptor?.name.orEmpty()}. Test the voice — if it sounds female, tap another Hindi voice below."
            else -> ""
        }

        val sortedPickerVoices = JarvisVoiceCatalog.sortVoicesForPicker(
            voices = descriptors,
            profile = currentProfile,
            preferHindi = currentPreferHindi
        )

        val statusSummary = if (hindiSupported) {
            "${currentProfile.displayName} • ${pickedDescriptor?.name ?: "hi-IN default"} • Pitch ${"%.2f".format(Locale.US, currentPitch)} • ${"%.2f".format(Locale.US, currentSpeechRate)}x"
        } else {
            "Hindi voice pack missing • Using ${pickedDescriptor?.localeTag ?: "default"}"
        }

        _state.value = _state.value.copy(
            ttsReady = true,
            hindiTtsSupported = hindiSupported,
            statusNote = statusSummary,
            activeProfile = currentProfile,
            activeEnginePackage = activeEnginePkg,
            activeEngineLabel = activeEngineLabel,
            activeVoiceName = pickedDescriptor?.name.orEmpty(),
            activeVoiceLocale = pickedDescriptor?.localeTag.orEmpty(),
            activeVoiceGender = pickedDescriptor?.detectedGender ?: VoiceGender.UNSPECIFIED,
            hasConfirmedMaleVoice = wantsMale && selection.hasConfirmedGenderMatch,
            needsVoiceDataInstall = missingVoice,
            voiceWarningMessage = warningMsg,
            activePitch = currentPitch,
            activeSpeechRate = currentSpeechRate,
            dspActive = dspActive,
            dspStatusNote = dspNote,
            availableEngines = enginesList,
            availableVoices = sortedPickerVoices
        )

        Log.i(
            TAG,
            JarvisVoiceCatalog.buildDiagnosticsSummary(
                enginePackage = activeEnginePkg,
                engineLabel = activeEngineLabel,
                voice = pickedDescriptor,
                profile = currentProfile,
                pitch = currentPitch,
                rate = currentSpeechRate,
                dspStatus = dspNote
            )
        )
    }

    /**
     * Applies subtle, warm cinematic AI resonance via real Android Equalizer & BassBoost
     * attached to the TTS audio session. Gracefully degrades to pitch/rate only when unsupported.
     */
    private fun configureAudioEffects(enable: Boolean): Pair<Boolean, String> {
        if (!enable) {
            runCatching { equalizer?.enabled = false }
            runCatching { bassBoost?.enabled = false }
            return false to "Off (natural voice output)"
        }
        if (audioSessionId == AudioManager.ERROR) {
            return false to "Pitch/rate only (no audio session ID)"
        }

        var eqReady = false
        var bassReady = false

        runCatching {
            val bass = bassBoost ?: BassBoost(0, audioSessionId).also { bassBoost = it }
            if (bass.strengthSupported) {
                bass.setStrength(180.toShort()) // Subtle chest warmth (~18%), never booming
                bass.enabled = true
                bassReady = bass.enabled
            } else {
                bass.enabled = false
            }
        }.onFailure {
            Log.d(TAG, "BassBoost unsupported on TTS session", it)
        }

        runCatching {
            val eq = equalizer ?: Equalizer(0, audioSessionId).also { equalizer = it }
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            val bands = eq.numberOfBands.toInt()
            for (b in 0 until bands) {
                val freqHz = eq.getCenterFreq(b.toShort()) / 1000
                val targetMb = when (freqHz) {
                    in 60..260 -> 300      // +3.0 dB warm baritone chest depth
                    in 320..750 -> -100    // -1.0 dB reduce boxy mud
                    in 1800..4200 -> 220   // +2.2 dB calm articulate presence
                    in 5000..10000 -> 150  // +1.5 dB subtle cinematic clarity sheen
                    else -> 0
                }
                val clamped = targetMb.coerceIn(minLevel, maxLevel).toShort()
                eq.setBandLevel(b.toShort(), clamped)
            }
            eq.enabled = true
            eqReady = eq.enabled
        }.onFailure {
            Log.d(TAG, "Equalizer unsupported on TTS session", it)
        }

        return when {
            eqReady && bassReady -> true to "Subtle EQ + Bass warmth active"
            eqReady -> true to "Subtle EQ warmth active"
            bassReady -> true to "Subtle Bass warmth active"
            else -> false to "Pitch/rate only (device EQ unavailable)"
        }
    }

    private fun releaseAudioEffects() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
        audioSessionId = AudioManager.ERROR
    }

    fun speak(text: String, speechRate: Float = currentSpeechRate, preferHindi: Boolean = currentPreferHindi) {
        speakAlert(
            text = text,
            priority = AlertPriority.URGENT_ROAD,
            speechRate = speechRate,
            preferHindi = preferHindi
        )
    }

    fun speakAlert(
        text: String,
        priority: AlertPriority,
        speechRate: Float = currentSpeechRate,
        preferHindi: Boolean = currentPreferHindi
    ) {
        if (text.isBlank()) return
        val engine = tts ?: return
        if (!_state.value.ttsReady) return

        val effectiveRate = speechRate.coerceIn(0.60f, 1.50f)
        val effectivePitch = currentPitch.coerceIn(0.60f, 1.25f)

        val currentVoice = activeVoiceRef
        if (currentVoice != null) {
            runCatching { engine.voice = currentVoice }
        } else {
            val targetLocale = when {
                preferHindi && _state.value.hindiTtsSupported ->
                    Locale.Builder().setLanguage("hi").setRegion("IN").build()
                currentProfile.wantsBritishForEnglish -> Locale.UK
                else -> Locale.US
            }
            runCatching { engine.language = targetLocale }
        }

        engine.setPitch(effectivePitch)
        engine.setSpeechRate(effectiveRate)

        val queueMode = if (priority == AlertPriority.URGENT_ROAD) {
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }

        val params = Bundle().apply {
            if (audioSessionId != AudioManager.ERROR) {
                putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, audioSessionId)
            }
        }

        engine.speak(text, queueMode, params, "vision_${priority.name}_${System.currentTimeMillis()}")
        _state.value = _state.value.copy(
            lastSpokenMessage = text,
            activePitch = effectivePitch,
            activeSpeechRate = effectiveRate
        )
    }

    /** Creates an Intent to download/install missing TTS voice packs on the active engine. */
    fun createInstallVoiceDataIntent(): Intent {
        val pkg = _state.value.activeEnginePackage
        return Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            if (pkg.isNotBlank()) setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** Fallback Intent opening Android's system Text-to-Speech output settings. */
    fun createTtsSettingsIntent(): Intent {
        return Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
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
        releaseAudioEffects()
        runCatching {
            tts?.stop()
            tts?.shutdown()
            speechRecognizer?.destroy()
        }
        tts = null
        speechRecognizer = null
    }
}
