package com.visionai.smartcamera.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.visionai.smartcamera.domain.model.SceneAnalysis

sealed interface CloudAiResult {
    data class Available(val responseText: String) : CloudAiResult
    data class Disabled(val reason: String) : CloudAiResult
    data class Error(val message: String) : CloudAiResult
}

interface CloudAiRepository {
    fun isConfigured(): Boolean
    fun isOnline(context: Context): Boolean
    suspend fun describeScene(
        context: Context,
        optIn: Boolean,
        sceneAnalysis: SceneAnalysis,
        frameBitmap: Bitmap?
    ): CloudAiResult

    suspend fun askQuestion(
        context: Context,
        optIn: Boolean,
        prompt: String,
        sceneAnalysis: SceneAnalysis
    ): CloudAiResult
}

/**
 * Default offline-safe implementation used when Firebase AI Logic is not provisioned/enabled.
 * Never fabricates cloud AI responses or requires any paid API key.
 */
class DisabledCloudAiRepository : CloudAiRepository {

    override fun isConfigured(): Boolean = false

    override fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override suspend fun describeScene(
        context: Context,
        optIn: Boolean,
        sceneAnalysis: SceneAnalysis,
        frameBitmap: Bitmap?
    ): CloudAiResult {
        if (!optIn) {
            return CloudAiResult.Disabled(
                "Cloud AI upload is turned off in Privacy Settings. On-device scene analysis remains active."
            )
        }
        return CloudAiResult.Disabled(
            "Cloud AI requires Firebase AI Logic configuration (not enabled in this build). Offline camera, LiteRT detection, OCR, and Hindi TTS continue working normally."
        )
    }

    override suspend fun askQuestion(
        context: Context,
        optIn: Boolean,
        prompt: String,
        sceneAnalysis: SceneAnalysis
    ): CloudAiResult {
        if (!optIn) {
            return CloudAiResult.Disabled(
                "Enable Cloud AI opt-in in Privacy Settings and configure Firebase AI Logic to use cloud conversation."
            )
        }
        return CloudAiResult.Disabled(
            "Cloud AI conversation requires Firebase AI Logic (currently unconfigured). On-device object detection and Hindi voice commands remain available offline."
        )
    }
}
