package com.visionai.smartcamera.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.visionai.smartcamera.data.memory.MemorySettings
import com.visionai.smartcamera.domain.model.AppSettings
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.PrivacySettings
import com.visionai.smartcamera.domain.model.VoiceSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.visionDataStore: DataStore<Preferences> by preferencesDataStore(name = "vision_ai_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val INFERENCE_FPS = intPreferencesKey("inference_fps")
        val CONFIDENCE_THRESHOLD = floatPreferencesKey("confidence_threshold")
        val MAX_DETECTIONS = intPreferencesKey("max_detections")
        val USE_GPU = booleanPreferencesKey("use_gpu")
        val AUTO_SAVE_DASHCAM = booleanPreferencesKey("auto_save_dashcam")
        val HUD_GRID = booleanPreferencesKey("hud_grid")

        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val AUTO_ANNOUNCE = booleanPreferencesKey("auto_announce")
        val COOLDOWN_SEC = intPreferencesKey("cooldown_sec")
        val VOICE_COMMANDS = booleanPreferencesKey("voice_commands")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PREFER_HINDI = booleanPreferencesKey("prefer_hindi")

        val CLOUD_AI_OPT_IN = booleanPreferencesKey("cloud_ai_opt_in")
        val SAVE_TELEMETRY_OVERLAYS = booleanPreferencesKey("save_telemetry_overlays")
        val RECORD_AUDIO_VIDEO = booleanPreferencesKey("record_audio_video")
        val RETAIN_DEBUG_LOGS = booleanPreferencesKey("retain_debug_logs")

        val CAL_IS_CALIBRATED = booleanPreferencesKey("cal_is_calibrated")
        val CAL_FOCAL_PX = floatPreferencesKey("cal_focal_px")
        val CAL_HEIGHT_M = floatPreferencesKey("cal_height_m")
        val CAL_EGO_SPEED = floatPreferencesKey("cal_ego_speed")
        val CAL_HORIZON_Y = floatPreferencesKey("cal_horizon_y")
        val CAL_REF_WIDTH_PX = intPreferencesKey("cal_ref_width_px")

        val ACTIVE_MODEL_ID = stringPreferencesKey("active_model_id")

        val SAVE_MEMORY_ENABLED = booleanPreferencesKey("save_memory_enabled")
        val AUTO_CLEANUP_ENABLED = booleanPreferencesKey("auto_cleanup_enabled")
        val AUTO_CLEANUP_DAYS = intPreferencesKey("auto_cleanup_days")
    }

    val appSettings: Flow<AppSettings> = context.visionDataStore.data.map { prefs ->
        AppSettings(
            inferenceFps = prefs[Keys.INFERENCE_FPS] ?: 6,
            confidenceThreshold = prefs[Keys.CONFIDENCE_THRESHOLD] ?: 0.35f,
            maxDetections = prefs[Keys.MAX_DETECTIONS] ?: 20,
            useGpuAcceleration = prefs[Keys.USE_GPU] ?: true,
            autoSaveDashcamAlerts = prefs[Keys.AUTO_SAVE_DASHCAM] ?: false,
            hudGridEnabled = prefs[Keys.HUD_GRID] ?: true
        )
    }

    val voiceSettings: Flow<VoiceSettings> = context.visionDataStore.data.map { prefs ->
        VoiceSettings(
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            autoAnnounceScene = prefs[Keys.AUTO_ANNOUNCE] ?: false,
            announcementCooldownSec = prefs[Keys.COOLDOWN_SEC] ?: 8,
            voiceCommandsEnabled = prefs[Keys.VOICE_COMMANDS] ?: false,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            preferHindiLanguage = prefs[Keys.PREFER_HINDI] ?: true
        )
    }

    val privacySettings: Flow<PrivacySettings> = context.visionDataStore.data.map { prefs ->
        PrivacySettings(
            cloudAiOptIn = prefs[Keys.CLOUD_AI_OPT_IN] ?: false,
            saveTelemetryOverlays = prefs[Keys.SAVE_TELEMETRY_OVERLAYS] ?: false,
            recordAudioInVideo = prefs[Keys.RECORD_AUDIO_VIDEO] ?: true,
            retainDebugLogs = prefs[Keys.RETAIN_DEBUG_LOGS] ?: false
        )
    }

    val calibrationConfig: Flow<CameraCalibrationConfig> = context.visionDataStore.data.map { prefs ->
        CameraCalibrationConfig(
            isCalibrated = prefs[Keys.CAL_IS_CALIBRATED] ?: false,
            focalLengthPx = prefs[Keys.CAL_FOCAL_PX] ?: 0f,
            cameraHeightMeters = prefs[Keys.CAL_HEIGHT_M] ?: 1.25f,
            egoSpeedMetersPerSec = prefs[Keys.CAL_EGO_SPEED] ?: 0f,
            horizonYRatio = prefs[Keys.CAL_HORIZON_Y] ?: 0.50f,
            referenceFrameWidthPx = prefs[Keys.CAL_REF_WIDTH_PX] ?: 0
        )
    }

    val activeModelId: Flow<String?> = context.visionDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_MODEL_ID]
    }

    val memorySettings: Flow<MemorySettings> = context.visionDataStore.data.map { prefs ->
        MemorySettings(
            saveMemoryEnabled = prefs[Keys.SAVE_MEMORY_ENABLED] ?: true,
            autoCleanupEnabled = prefs[Keys.AUTO_CLEANUP_ENABLED] ?: false,
            autoCleanupDays = prefs[Keys.AUTO_CLEANUP_DAYS] ?: 30
        )
    }

    suspend fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        context.visionDataStore.edit { prefs ->
            val current = AppSettings(
                inferenceFps = prefs[Keys.INFERENCE_FPS] ?: 6,
                confidenceThreshold = prefs[Keys.CONFIDENCE_THRESHOLD] ?: 0.35f,
                maxDetections = prefs[Keys.MAX_DETECTIONS] ?: 20,
                useGpuAcceleration = prefs[Keys.USE_GPU] ?: true,
                autoSaveDashcamAlerts = prefs[Keys.AUTO_SAVE_DASHCAM] ?: false,
                hudGridEnabled = prefs[Keys.HUD_GRID] ?: true
            )
            val next = transform(current)
            prefs[Keys.INFERENCE_FPS] = next.inferenceFps.coerceIn(1, 15)
            prefs[Keys.CONFIDENCE_THRESHOLD] = next.confidenceThreshold.coerceIn(0.2f, 0.9f)
            prefs[Keys.MAX_DETECTIONS] = next.maxDetections.coerceIn(1, 25)
            prefs[Keys.USE_GPU] = next.useGpuAcceleration
            prefs[Keys.AUTO_SAVE_DASHCAM] = next.autoSaveDashcamAlerts
            prefs[Keys.HUD_GRID] = next.hudGridEnabled
        }
    }

    suspend fun updateVoiceSettings(transform: (VoiceSettings) -> VoiceSettings) {
        context.visionDataStore.edit { prefs ->
            val current = VoiceSettings(
                ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
                autoAnnounceScene = prefs[Keys.AUTO_ANNOUNCE] ?: false,
                announcementCooldownSec = prefs[Keys.COOLDOWN_SEC] ?: 8,
                voiceCommandsEnabled = prefs[Keys.VOICE_COMMANDS] ?: false,
                speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
                preferHindiLanguage = prefs[Keys.PREFER_HINDI] ?: true
            )
            val next = transform(current)
            prefs[Keys.TTS_ENABLED] = next.ttsEnabled
            prefs[Keys.AUTO_ANNOUNCE] = next.autoAnnounceScene
            prefs[Keys.COOLDOWN_SEC] = next.announcementCooldownSec.coerceIn(3, 60)
            prefs[Keys.VOICE_COMMANDS] = next.voiceCommandsEnabled
            prefs[Keys.SPEECH_RATE] = next.speechRate.coerceIn(0.6f, 1.5f)
            prefs[Keys.PREFER_HINDI] = next.preferHindiLanguage
        }
    }

    suspend fun updatePrivacySettings(transform: (PrivacySettings) -> PrivacySettings) {
        context.visionDataStore.edit { prefs ->
            val current = PrivacySettings(
                cloudAiOptIn = prefs[Keys.CLOUD_AI_OPT_IN] ?: false,
                saveTelemetryOverlays = prefs[Keys.SAVE_TELEMETRY_OVERLAYS] ?: false,
                recordAudioInVideo = prefs[Keys.RECORD_AUDIO_VIDEO] ?: true,
                retainDebugLogs = prefs[Keys.RETAIN_DEBUG_LOGS] ?: false
            )
            val next = transform(current)
            prefs[Keys.CLOUD_AI_OPT_IN] = next.cloudAiOptIn
            prefs[Keys.SAVE_TELEMETRY_OVERLAYS] = next.saveTelemetryOverlays
            prefs[Keys.RECORD_AUDIO_VIDEO] = next.recordAudioInVideo
            prefs[Keys.RETAIN_DEBUG_LOGS] = next.retainDebugLogs
        }
    }

    suspend fun updateCalibration(config: CameraCalibrationConfig) {
        context.visionDataStore.edit { prefs ->
            prefs[Keys.CAL_IS_CALIBRATED] = config.isCalibrated && config.focalLengthPx > 0f
            prefs[Keys.CAL_FOCAL_PX] = config.focalLengthPx.coerceAtLeast(0f)
            prefs[Keys.CAL_HEIGHT_M] = config.cameraHeightMeters.coerceIn(0.4f, 4.0f)
            prefs[Keys.CAL_EGO_SPEED] = config.egoSpeedMetersPerSec.coerceAtLeast(0f)
            prefs[Keys.CAL_HORIZON_Y] = config.horizonYRatio.coerceIn(0.30f, 0.70f)
            prefs[Keys.CAL_REF_WIDTH_PX] = config.referenceFrameWidthPx.coerceAtLeast(0)
        }
    }

    suspend fun setActiveModelId(modelId: String?) {
        context.visionDataStore.edit { prefs ->
            if (modelId == null) {
                prefs.remove(Keys.ACTIVE_MODEL_ID)
            } else {
                prefs[Keys.ACTIVE_MODEL_ID] = modelId
            }
        }
    }

    suspend fun updateMemorySettings(transform: (MemorySettings) -> MemorySettings) {
        context.visionDataStore.edit { prefs ->
            val current = MemorySettings(
                saveMemoryEnabled = prefs[Keys.SAVE_MEMORY_ENABLED] ?: true,
                autoCleanupEnabled = prefs[Keys.AUTO_CLEANUP_ENABLED] ?: false,
                autoCleanupDays = prefs[Keys.AUTO_CLEANUP_DAYS] ?: 30
            )
            val next = transform(current)
            prefs[Keys.SAVE_MEMORY_ENABLED] = next.saveMemoryEnabled
            prefs[Keys.AUTO_CLEANUP_ENABLED] = next.autoCleanupEnabled
            prefs[Keys.AUTO_CLEANUP_DAYS] = next.autoCleanupDays.coerceIn(7, 365)
        }
    }
}
