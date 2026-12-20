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
import com.visionai.smartcamera.data.voice.VoiceProfile
import com.visionai.smartcamera.domain.model.AppSettings
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.domain.model.PerformancePreset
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
        val LANE_GUIDES = booleanPreferencesKey("lane_guides")
        val THERMAL_THROTTLE = booleanPreferencesKey("thermal_throttle")
        val LONG_RANGE_ROI = booleanPreferencesKey("long_range_roi")
        val PERF_PRESET = stringPreferencesKey("perf_preset")
        val HUD_ORANGE_HIGHLIGHTS = booleanPreferencesKey("hud_orange_highlights")
        val SCANNING_ANIMATION = booleanPreferencesKey("scanning_animation")
        val SHOW_FPS_DISPLAY = booleanPreferencesKey("show_fps_display")
        val OBJECT_TRACKING_ENABLED = booleanPreferencesKey("object_tracking_enabled")
        val DETECTION_SENSITIVITY = floatPreferencesKey("detection_sensitivity")
        val SHOW_TELEMETRY_PANELS = booleanPreferencesKey("show_telemetry_panels")

        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val AUTO_ANNOUNCE = booleanPreferencesKey("auto_announce")
        val COOLDOWN_SEC = intPreferencesKey("cooldown_sec")
        val VOICE_COMMANDS = booleanPreferencesKey("voice_commands")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val PREFER_HINDI = booleanPreferencesKey("prefer_hindi")
        val VEHICLE_COOLDOWN_SEC = intPreferencesKey("vehicle_cooldown_sec")
        val PEDESTRIAN_COOLDOWN_SEC = intPreferencesKey("pedestrian_cooldown_sec")
        val SIGN_COOLDOWN_SEC = intPreferencesKey("sign_cooldown_sec")
        val URGENT_INTERRUPTS_OCR = booleanPreferencesKey("urgent_interrupts_ocr")
        val VOICE_PROFILE = stringPreferencesKey("voice_profile")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val ROBOTIC_CHARACTER = booleanPreferencesKey("robotic_character_enabled")
        val PREFERRED_VOICE_NAME = stringPreferencesKey("preferred_voice_name")
        val PREFERRED_ENGINE_PACKAGE = stringPreferencesKey("preferred_engine_package")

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
        val CAL_HOOD_MASK = floatPreferencesKey("cal_hood_mask")

        val ACTIVE_MODEL_ID = stringPreferencesKey("active_model_id")
        val PREVIOUS_MODEL_ID = stringPreferencesKey("previous_model_id")
        val DASHBOARD_MODEL_ID = stringPreferencesKey("dashboard_model_id")
        val DASHCAM_MODEL_ID = stringPreferencesKey("dashcam_model_id")
        val OCR_MODEL_ID = stringPreferencesKey("ocr_model_id")

        val SAVE_MEMORY_ENABLED = booleanPreferencesKey("save_memory_enabled")
        val AUTO_CLEANUP_ENABLED = booleanPreferencesKey("auto_cleanup_enabled")
        val AUTO_CLEANUP_DAYS = intPreferencesKey("auto_cleanup_days")
    }

    private fun readAppSettings(prefs: Preferences): AppSettings {
        val presetName = prefs[Keys.PERF_PRESET]
        val preset = PerformancePreset.entries.firstOrNull { it.name == presetName }
            ?: PerformancePreset.BALANCED
        return AppSettings(
            inferenceFps = prefs[Keys.INFERENCE_FPS] ?: 5,
            confidenceThreshold = prefs[Keys.CONFIDENCE_THRESHOLD] ?: 0.65f,
            maxDetections = prefs[Keys.MAX_DETECTIONS] ?: 20,
            useGpuAcceleration = prefs[Keys.USE_GPU] ?: true,
            autoSaveDashcamAlerts = prefs[Keys.AUTO_SAVE_DASHCAM] ?: false,
            hudGridEnabled = prefs[Keys.HUD_GRID] ?: true,
            laneGuidesEnabled = prefs[Keys.LANE_GUIDES] ?: true,
            thermalAutoThrottle = prefs[Keys.THERMAL_THROTTLE] ?: true,
            longRangeRoiEnabled = prefs[Keys.LONG_RANGE_ROI] ?: false,
            performancePreset = preset,
            hudOrangeHighlights = prefs[Keys.HUD_ORANGE_HIGHLIGHTS] ?: true,
            scanningAnimationEnabled = prefs[Keys.SCANNING_ANIMATION] ?: true,
            showFpsDisplay = prefs[Keys.SHOW_FPS_DISPLAY] ?: true,
            objectTrackingEnabled = prefs[Keys.OBJECT_TRACKING_ENABLED] ?: true,
            detectionSensitivity = prefs[Keys.DETECTION_SENSITIVITY] ?: 0.50f,
            showTelemetryPanels = prefs[Keys.SHOW_TELEMETRY_PANELS] ?: true
        )
    }

    private fun readVoiceSettings(prefs: Preferences): VoiceSettings {
        val profileName = prefs[Keys.VOICE_PROFILE]
        val profile = VoiceProfile.entries.firstOrNull { it.name == profileName }
            ?: VoiceProfile.DEEP_JARVIS_MALE
        return VoiceSettings(
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            autoAnnounceScene = prefs[Keys.AUTO_ANNOUNCE] ?: false,
            announcementCooldownSec = prefs[Keys.COOLDOWN_SEC] ?: 8,
            voiceCommandsEnabled = prefs[Keys.VOICE_COMMANDS] ?: false,
            speechRate = prefs[Keys.SPEECH_RATE] ?: profile.defaultRate,
            preferHindiLanguage = prefs[Keys.PREFER_HINDI] ?: true,
            vehicleCooldownSec = prefs[Keys.VEHICLE_COOLDOWN_SEC] ?: 6,
            pedestrianCooldownSec = prefs[Keys.PEDESTRIAN_COOLDOWN_SEC] ?: 5,
            signCooldownSec = prefs[Keys.SIGN_COOLDOWN_SEC] ?: 12,
            urgentRoadInterruptsOcr = prefs[Keys.URGENT_INTERRUPTS_OCR] ?: true,
            voiceProfile = profile,
            voicePitch = prefs[Keys.VOICE_PITCH] ?: profile.defaultPitch,
            roboticCharacterEnabled = prefs[Keys.ROBOTIC_CHARACTER] ?: profile.wantsSubtleDsp,
            preferredVoiceName = prefs[Keys.PREFERRED_VOICE_NAME] ?: "",
            preferredEnginePackage = prefs[Keys.PREFERRED_ENGINE_PACKAGE] ?: ""
        )
    }

    val appSettings: Flow<AppSettings> = context.visionDataStore.data.map(::readAppSettings)

    val voiceSettings: Flow<VoiceSettings> = context.visionDataStore.data.map(::readVoiceSettings)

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
            referenceFrameWidthPx = prefs[Keys.CAL_REF_WIDTH_PX] ?: 0,
            hoodMaskRatio = prefs[Keys.CAL_HOOD_MASK] ?: 0.0f
        )
    }

    val activeModelId: Flow<String?> = context.visionDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_MODEL_ID]
    }

    val previousModelId: Flow<String?> = context.visionDataStore.data.map { prefs ->
        prefs[Keys.PREVIOUS_MODEL_ID]
    }

    val perModeModelIds: Flow<Triple<String?, String?, String?>> = context.visionDataStore.data.map { prefs ->
        Triple(
            prefs[Keys.DASHBOARD_MODEL_ID],
            prefs[Keys.DASHCAM_MODEL_ID],
            prefs[Keys.OCR_MODEL_ID]
        )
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
            val current = readAppSettings(prefs)
            val next = transform(current)
            prefs[Keys.INFERENCE_FPS] = next.inferenceFps.coerceIn(1, 15)
            prefs[Keys.CONFIDENCE_THRESHOLD] = next.confidenceThreshold.coerceIn(0.35f, 0.95f)
            prefs[Keys.MAX_DETECTIONS] = next.maxDetections.coerceIn(1, 25)
            prefs[Keys.USE_GPU] = next.useGpuAcceleration
            prefs[Keys.AUTO_SAVE_DASHCAM] = next.autoSaveDashcamAlerts
            prefs[Keys.HUD_GRID] = next.hudGridEnabled
            prefs[Keys.LANE_GUIDES] = next.laneGuidesEnabled
            prefs[Keys.THERMAL_THROTTLE] = next.thermalAutoThrottle
            prefs[Keys.LONG_RANGE_ROI] = next.longRangeRoiEnabled
            prefs[Keys.PERF_PRESET] = next.performancePreset.name
            prefs[Keys.HUD_ORANGE_HIGHLIGHTS] = next.hudOrangeHighlights
            prefs[Keys.SCANNING_ANIMATION] = next.scanningAnimationEnabled
            prefs[Keys.SHOW_FPS_DISPLAY] = next.showFpsDisplay
            prefs[Keys.OBJECT_TRACKING_ENABLED] = next.objectTrackingEnabled
            prefs[Keys.DETECTION_SENSITIVITY] = next.detectionSensitivity.coerceIn(0.1f, 1.0f)
            prefs[Keys.SHOW_TELEMETRY_PANELS] = next.showTelemetryPanels
        }
    }

    suspend fun updateVoiceSettings(transform: (VoiceSettings) -> VoiceSettings) {
        context.visionDataStore.edit { prefs ->
            val current = readVoiceSettings(prefs)
            val next = transform(current)
            prefs[Keys.TTS_ENABLED] = next.ttsEnabled
            prefs[Keys.AUTO_ANNOUNCE] = next.autoAnnounceScene
            prefs[Keys.COOLDOWN_SEC] = next.announcementCooldownSec.coerceIn(3, 60)
            prefs[Keys.VOICE_COMMANDS] = next.voiceCommandsEnabled
            prefs[Keys.SPEECH_RATE] = next.speechRate.coerceIn(0.6f, 1.5f)
            prefs[Keys.PREFER_HINDI] = next.preferHindiLanguage
            prefs[Keys.VEHICLE_COOLDOWN_SEC] = next.vehicleCooldownSec.coerceIn(2, 60)
            prefs[Keys.PEDESTRIAN_COOLDOWN_SEC] = next.pedestrianCooldownSec.coerceIn(2, 60)
            prefs[Keys.SIGN_COOLDOWN_SEC] = next.signCooldownSec.coerceIn(3, 90)
            prefs[Keys.URGENT_INTERRUPTS_OCR] = next.urgentRoadInterruptsOcr
            prefs[Keys.VOICE_PROFILE] = next.voiceProfile.name
            prefs[Keys.VOICE_PITCH] = next.voicePitch.coerceIn(0.60f, 1.25f)
            prefs[Keys.ROBOTIC_CHARACTER] = next.roboticCharacterEnabled
            prefs[Keys.PREFERRED_VOICE_NAME] = next.preferredVoiceName
            prefs[Keys.PREFERRED_ENGINE_PACKAGE] = next.preferredEnginePackage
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
            prefs[Keys.CAL_HOOD_MASK] = config.hoodMaskRatio.coerceIn(0f, 0.35f)
        }
    }

    suspend fun setActiveModelId(modelId: String?) {
        context.visionDataStore.edit { prefs ->
            val prev = prefs[Keys.ACTIVE_MODEL_ID]
            if (prev != null && prev != modelId) {
                prefs[Keys.PREVIOUS_MODEL_ID] = prev
            }
            if (modelId == null) {
                prefs.remove(Keys.ACTIVE_MODEL_ID)
            } else {
                prefs[Keys.ACTIVE_MODEL_ID] = modelId
            }
        }
    }

    suspend fun setModelForMode(mode: HudMode, modelId: String?) {
        context.visionDataStore.edit { prefs ->
            val key = when (mode) {
                HudMode.DASHBOARD -> Keys.DASHBOARD_MODEL_ID
                HudMode.DASHCAM -> Keys.DASHCAM_MODEL_ID
                HudMode.OCR_SCAN -> Keys.OCR_MODEL_ID
            }
            if (modelId == null) {
                prefs.remove(key)
            } else {
                prefs[key] = modelId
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
