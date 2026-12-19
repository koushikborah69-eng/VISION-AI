package com.visionai.smartcamera.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface VisionRoute {
    @Serializable data object Splash : VisionRoute
    @Serializable data object MainCamera : VisionRoute
    @Serializable data object DetectionDashboard : VisionRoute
    @Serializable data object Dashcam : VisionRoute
    @Serializable data object OcrScanner : VisionRoute
    @Serializable data object Gallery : VisionRoute
    @Serializable data object VisualMemory : VisionRoute
    @Serializable data object VoiceSettings : VisionRoute
    @Serializable data object ModelManagement : VisionRoute
    @Serializable data object AppSettings : VisionRoute
    @Serializable data object PrivacySettings : VisionRoute
    @Serializable data object About : VisionRoute
}
