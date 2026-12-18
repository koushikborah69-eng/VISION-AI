package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject

sealed interface VoiceCommand {
    data object OpenCamera : VoiceCommand
    data object CapturePhoto : VoiceCommand
    data object StartVideoRecording : VoiceCommand
    data object StopVideoRecording : VoiceCommand
    data object DescribeFrontScene : VoiceCommand
    data object CountVehicles : VoiceCommand
    data object EnableDashcamMode : VoiceCommand
    data object StopScanning : VoiceCommand
    data object StartScanning : VoiceCommand
    data object SwitchCamera : VoiceCommand
    data object ToggleFlash : VoiceCommand
    data object OpenOcrScanner : VoiceCommand
    data class Unrecognized(val rawText: String) : VoiceCommand
}

object VoiceCommandParser {

    fun parse(spokenText: String): VoiceCommand {
        val text = spokenText.trim().lowercase()
        if (text.isEmpty()) return VoiceCommand.Unrecognized(spokenText)

        return when {
            "dashcam" in text || "gaadi mode" in text -> VoiceCommand.EnableDashcamMode
            "ocr" in text || "text padho" in text || "scan text" in text -> VoiceCommand.OpenOcrScanner
            ("video" in text || "recording" in text) &&
                ("band" in text || "roko" in text || "stop" in text) -> VoiceCommand.StopVideoRecording
            "video" in text || "recording shuru" in text || "record" in text -> VoiceCommand.StartVideoRecording
            "photo" in text || "tasveer" in text || "kheecho" in text || "capture" in text -> VoiceCommand.CapturePhoto
            ("scanning" in text || "scan" in text || "detection" in text) &&
                ("band" in text || "roko" in text || "stop" in text) -> VoiceCommand.StopScanning
            ("scanning" in text || "scan" in text || "detection" in text) &&
                ("shuru" in text || "chalu" in text || "start" in text) -> VoiceCommand.StartScanning
            "camera badlo" in text || "switch camera" in text || "front camera" in text || "back camera" in text -> VoiceCommand.SwitchCamera
            "flash" in text || "light" in text -> VoiceCommand.ToggleFlash
            "kitni gaadi" in text || "how many car" in text || "vehicles" in text -> VoiceCommand.CountVehicles
            "samne kya" in text || "saamne kya" in text || "what is in front" in text || "kya dikh raha" in text -> VoiceCommand.DescribeFrontScene
            "camera kholo" in text || "open camera" in text -> VoiceCommand.OpenCamera
            else -> VoiceCommand.Unrecognized(spokenText)
        }
    }

    fun buildHindiSceneAnnouncement(
        tracks: List<TrackedObject>,
        isModelActive: Boolean
    ): String {
        if (!isModelActive) {
            return "Sir, abhi koi AI object detection model install nahi hai. Model Management mein model load karein."
        }
        if (tracks.isEmpty()) {
            return "Sir, abhi camera ke saamne koi spashṭ vastu detect nahi hui hai."
        }

        val counts = tracks.groupingBy { it.category }.eachCount()
        if (counts.size == 1 && counts[ObjectCategory.HUMAN] == 1) {
            return "Sir, camera ne ek vyakti detect kiya hai."
        }

        val parts = counts.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { (category, count) ->
                val word = if (count == 1) category.hindiSingular else category.hindiPlural
                "${hindiCountWord(count)} $word"
            }

        val joined = when (parts.size) {
            1 -> parts.first()
            else -> parts.dropLast(1).joinToString(", ") + " aur " + parts.last()
        }
        return "Sir, saamne $joined dikh rahi hain."
    }

    fun buildHindiVehicleCountResponse(
        tracks: List<TrackedObject>,
        isModelActive: Boolean
    ): String {
        if (!isModelActive) {
            return "Sir, vehicle detection ke liye pehle Model Management mein AI model install karein."
        }
        val vehicles = tracks.filter { it.category.isVehicle }
        if (vehicles.isEmpty()) {
            return "Sir, abhi saamne koi gaadi detect nahi hui hai."
        }
        val total = vehicles.size
        val summary = vehicles.groupingBy { it.category }.eachCount().entries.joinToString(", ") { (cat, c) ->
            "${hindiCountWord(c)} ${if (c == 1) cat.hindiSingular else cat.hindiPlural}"
        }
        return "Sir, kul ${hindiCountWord(total)} gaadiyan dikh rahi hain: $summary."
    }

    private fun hindiCountWord(count: Int): String = when (count) {
        1 -> "ek"
        2 -> "do"
        3 -> "teen"
        4 -> "chaar"
        5 -> "paanch"
        else -> count.toString()
    }
}
