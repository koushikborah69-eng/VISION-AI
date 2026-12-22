package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.OcrTextBlock

/**
 * Current detected road speed-limit sign state.
 * Never fabricates a limit: [limitKmh] is null when no reliable sign is active.
 */
data class SpeedLimitState(
    val limitKmh: Int? = null,
    val rawText: String = "",
    val source: String = "",
    val confidence: Float = 0f,
    val detectedAtMs: Long = 0L,
    val boundingBox: NormalizedBox? = null
) {
    val isKnown: Boolean get() = limitKmh != null

    fun displayBadgeText(): String = limitKmh?.let { "$it KM/H" } ?: "SPEED LIMIT UNKNOWN"

    fun isExpired(nowMs: Long, ttlMs: Long = SpeedLimitSignDetector.DEFAULT_TTL_MS): Boolean {
        return limitKmh != null && (nowMs - detectedAtMs) > ttlMs
    }
}

/**
 * Pure-JVM road speed-limit sign recognizer built on OCR blocks and optional computer-vision
 * circular red-border confirmation.
 *
 * Truthfulness rules:
 * - Only accepts real standard road speed limit numbers (10..130 km/h).
 * - Rejects stray digits (prices, clock times, phone numbers, distances like "50m") unless
 *   supported by explicit speed-limit wording OR a verified red-ring road-sign border OR an
 *   overlapping detected traffic sign bounding box.
 * - Expires cleanly back to SPEED LIMIT UNKNOWN when no sign is seen within TTL.
 */
object SpeedLimitSignDetector {

    const val DEFAULT_TTL_MS = 30_000L

    val SUPPORTED_LIMITS_KMH: Set<Int> = setOf(
        10, 15, 20, 25, 30, 35, 40, 45, 50, 60, 70, 80, 90, 100, 110, 120, 130
    )

    private val CONTEXT_KEYWORDS = listOf(
        "speed limit",
        "speed",
        "limit",
        "max",
        "km/h",
        "kmph",
        "km/hr",
        "kph",
        "गति सीमा",
        "गति",
        "सीमा"
    )

    private val TIME_OR_PRICE_OR_DIST_REGEX = Regex(
        pattern = """(?:\d{1,2}:\d{2})|(?:₹|rs\.?|inr|\$)\s*\d+|\d+\s*(?:m|meter|meters|ft|kg|g|ml|l|%)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val EXPLICIT_LIMIT_REGEX = Regex(
        pattern = """(?:speed\s*limit|limit|max|गति\s*सीमा|सीमा)\s*[:\-]?\s*(\d{2,3})|(\d{2,3})\s*(?:km/h|kmph|km/hr|kph)\b""",
        option = RegexOption.IGNORE_CASE
    )

    private val STANDALONE_NUMBER_REGEX = Regex("""^\s*(\d{2,3})\s*$""")

    /** Converts Devanagari numerals (०-९) to ASCII digits (0-9). */
    fun normalizeNumerals(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '०'..'९' -> sb.append(('0'.code + (ch.code - '०'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Evaluates OCR blocks against optional computer-vision red-ring confirmation flags
     * and optional detected traffic-sign boxes.
     *
     * @param hasRedSignBorderByIndex map from block index to true when bitmap pixel analysis
     *   confirmed a circular/ring red road-sign border around that OCR block.
     * @param trafficSignBoxes normalized boxes from the object detector labeled `stop sign` / `traffic sign`.
     */
    fun detectFromOcrBlocks(
        blocks: List<OcrTextBlock>,
        timestampMs: Long,
        hasRedSignBorderByIndex: Map<Int, Boolean> = emptyMap(),
        trafficSignBoxes: List<NormalizedBox> = emptyList()
    ): SpeedLimitState? {
        if (blocks.isEmpty()) return null

        val normalizedBlocks = blocks.map { normalizeNumerals(it.text).trim() }
        val combinedTextLower = normalizedBlocks.joinToString(" ").lowercase()
        val sceneHasSpeedKeyword = CONTEXT_KEYWORDS.any { it in combinedTextLower }

        var best: SpeedLimitState? = null

        for (i in blocks.indices) {
            val block = blocks[i]
            val normText = normalizedBlocks[i]
            if (normText.isBlank()) continue
            val lower = normText.lowercase()
            if (TIME_OR_PRICE_OR_DIST_REGEX.containsMatchIn(lower) && !CONTEXT_KEYWORDS.any { it in lower }) {
                continue
            }

            val box = block.boundingBox
            val hasRedRing = hasRedSignBorderByIndex[i] == true
            val overlapsDetectedSign = box != null && trafficSignBoxes.any { it.iou(box) > 0.15f }
            val explicitMatch = EXPLICIT_LIMIT_REGEX.find(normText)

            if (explicitMatch != null) {
                val rawNum = (explicitMatch.groupValues[1].ifBlank { explicitMatch.groupValues[2] }).toIntOrNull()
                if (rawNum != null && rawNum in SUPPORTED_LIMITS_KMH) {
                    val conf = when {
                        hasRedRing -> 0.96f
                        overlapsDetectedSign -> 0.90f
                        else -> 0.85f
                    }
                    val candidate = SpeedLimitState(
                        limitKmh = rawNum,
                        rawText = block.text,
                        source = if (hasRedRing) "CV+OCR Sign" else "OCR Speed Sign",
                        confidence = conf,
                        detectedAtMs = timestampMs,
                        boundingBox = box
                    )
                    if (best == null || candidate.confidence > best.confidence) best = candidate
                }
                continue
            }

            // Standalone speed-limit sign digit (e.g., "40" inside a red circular road sign)
            val standalone = STANDALONE_NUMBER_REGEX.find(normText) ?: continue
            val value = standalone.groupValues[1].toIntOrNull() ?: continue
            if (value !in SUPPORTED_LIMITS_KMH) continue

            // Reject unverified random digits unless backed by real sign evidence
            val aspectOk = box == null || (box.width > 0.01f && box.height > 0.01f && (box.height / box.width) in 0.35f..2.2f)
            if (!aspectOk) continue

            val conf = when {
                hasRedRing -> 0.92f
                sceneHasSpeedKeyword -> 0.82f
                overlapsDetectedSign -> 0.78f
                else -> 0f // insufficient evidence -> DO NOT GUESS
            }
            if (conf <= 0f) continue

            val candidate = SpeedLimitState(
                limitKmh = value,
                rawText = block.text,
                source = when {
                    hasRedRing -> "Red-Ring CV+OCR"
                    overlapsDetectedSign -> "Traffic Sign OCR"
                    else -> "OCR Keyword+Digit"
                },
                confidence = conf,
                detectedAtMs = timestampMs,
                boundingBox = box
            )
            if (best == null || candidate.confidence > best.confidence) best = candidate
        }

        return best
    }

    /**
     * Updates the persistent speed-limit state, preferring a newly verified sign and
     * expiring stale signs cleanly back to SPEED LIMIT UNKNOWN after [ttlMs].
     */
    fun mergeWithPrevious(
        previous: SpeedLimitState,
        detected: SpeedLimitState?,
        nowMs: Long,
        ttlMs: Long = DEFAULT_TTL_MS
    ): SpeedLimitState {
        if (detected != null && detected.isKnown) {
            return detected
        }
        return if (previous.isExpired(nowMs, ttlMs)) {
            SpeedLimitState()
        } else {
            previous
        }
    }

    /** True when a calibrated, available measured speed exceeds the active road speed limit. */
    fun isSpeedExceeded(
        measuredSpeedKmh: Float?,
        isSpeedAvailable: Boolean,
        activeLimitKmh: Int?
    ): Boolean {
        if (!isSpeedAvailable || measuredSpeedKmh == null || activeLimitKmh == null) return false
        return measuredSpeedKmh > activeLimitKmh.toFloat() + 0.5f
    }
}
