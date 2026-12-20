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
    data object OpenMemory : VoiceCommand
    data object SystemStatus : VoiceCommand
    data object ReportNearestSpeed : VoiceCommand
    data object ToggleHudPanels : VoiceCommand
    data object ToggleScanningAnimation : VoiceCommand
    data object ToggleOrangeHighlight : VoiceCommand
    data class Unrecognized(val rawText: String) : VoiceCommand
}

object VoiceCommandParser {

    fun parse(spokenText: String): VoiceCommand {
        val raw = spokenText.trim().lowercase()
        val text = raw
            .removePrefix("jarvis ")
            .removePrefix("jarvis,")
            .removePrefix("जार्विस ")
            .trim()
        if (text.isEmpty()) return VoiceCommand.Unrecognized(spokenText)

        return when {
            "dashcam" in text || "gaadi mode" in text -> VoiceCommand.EnableDashcamMode
            "ocr" in text || "text padho" in text || "scan text" in text -> VoiceCommand.OpenOcrScanner
            "memory kholo" in text || "open memory" in text || "history kholo" in text -> VoiceCommand.OpenMemory
            "system status" in text || "diagnostics" in text || "battery" in text || "gps status" in text || "status batao" in text -> VoiceCommand.SystemStatus
            "speed batao" in text || "raftaar" in text || "kitni speed" in text || "distance" in text || "doori" in text -> VoiceCommand.ReportNearestSpeed
            "hud panel" in text || "panels" in text || "side panel" in text -> VoiceCommand.ToggleHudPanels
            "animation" in text || "radar" in text || "arc reactor" in text -> VoiceCommand.ToggleScanningAnimation
            "orange" in text || "highlight" in text || "mark 85" in text -> VoiceCommand.ToggleOrangeHighlight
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
            return "अभी कोई एआई ऑब्जेक्ट डिटेक्शन मॉडल लोड नहीं है। मॉडल मैनेजमेंट में मॉडल चुनें।"
        }
        val activeTracks = tracks.filter { !it.isCoasted }
        if (activeTracks.isEmpty()) {
            return "अभी कैमरे के सामने कोई स्पष्ट वस्तु दिखाई नहीं दे रही है।"
        }

        if (activeTracks.size == 1) {
            val single = activeTracks.first()
            val noun = DetectionVerifier.hindiNounForLabel(single.category, single.label)
            return "सामने एक $noun दिखाई दे रहा है।"
        }

        val counts = activeTracks.groupingBy { it.category to it.label.lowercase() }.eachCount()
        val parts = counts.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { (key, count) ->
                val (category, rawLabel) = key
                val word = if (count == 1) {
                    DetectionVerifier.hindiNounForLabel(category, rawLabel)
                } else {
                    category.hindiPlural
                }
                "${hindiCountWord(count)} $word"
            }

        val joined = when (parts.size) {
            1 -> parts.first()
            else -> parts.dropLast(1).joinToString(", ") + " और " + parts.last()
        }
        return "सामने $joined दिखाई दे रहे हैं।"
    }

    fun buildHindiVehicleCountResponse(
        tracks: List<TrackedObject>,
        isModelActive: Boolean
    ): String {
        if (!isModelActive) {
            return "वाहन पहचान के लिए पहले मॉडल मैनेजमेंट में एआई मॉडल लोड करें।"
        }
        val vehicles = tracks.filter { it.category.isVehicle }
        if (vehicles.isEmpty()) {
            return "अभी सामने कोई वाहन दिखाई नहीं दे रहा है।"
        }
        val total = vehicles.size
        val summary = vehicles.groupingBy { it.category }.eachCount().entries.joinToString(", ") { (cat, c) ->
            "${hindiCountWord(c)} ${if (c == 1) cat.hindiSingular else cat.hindiPlural}"
        }
        return "कुल ${hindiCountWord(total)} वाहन हैं: $summary।"
    }

    private fun hindiCountWord(count: Int): String = when (count) {
        1 -> "एक"
        2 -> "दो"
        3 -> "तीन"
        4 -> "चार"
        5 -> "पाँच"
        else -> count.toString()
    }
}
