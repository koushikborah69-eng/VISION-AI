package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.DetectionDiagnosticEntry
import com.visionai.smartcamera.domain.model.DetectionLabelHelper
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject

/**
 * Result of verifying raw model detections before tracking/HUD/voice consumption.
 */
data class DetectionVerificationResult(
    val acceptedDetections: List<DetectedObject>,
    val diagnostics: List<DetectionDiagnosticEntry>
)

/**
 * Pure-JVM real-world detection accuracy & false-positive verifier for EfficientDet-Lite0.
 *
 * Key honesty constraint:
 * - EfficientDet-Lite0 (COCO 80) has NO clothing class (no t-shirt/jeans/jacket) and NO goat class.
 * - Verification reduces phantom detections (e.g., hanging clothing mislabeled as `person`,
 *   furniture mislabeled as `truck`/`car`/`dog`, duplicate conflicting boxes on the same object,
 *   low-light noise) using category-specific thresholds, geometry checks, cross-class conflict
 *   suppression, and multi-frame stability gating.
 * - Borderline detections are never spoken aloud or reported as confirmed identities.
 */
object DetectionVerifier {

    const val DEFAULT_BASE_CONFIDENCE = 0.65f
    const val LOW_LIGHT_THRESHOLD_BOOST = 0.08f
    const val MIN_VERIFIED_FRAMES = 3
    const val HIGH_CONF_FAST_VERIFY = 0.88f
    const val POSSIBLE_FLOOR_MARGIN = 0.14f

    /**
     * Actual animal labels supported by bundled EfficientDet-Lite0 (`labelmap.txt`).
     * Note: `goat` is NOT in COCO 80 and is intentionally omitted.
     */
    val SUPPORTED_COCO_ANIMALS: Set<String> = setOf(
        "bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe"
    )

    /**
     * Specific Devanagari Hindi nouns for supported COCO labels so voice announcements
     * say "कुत्ता" / "बिल्ली" / "गाय" instead of generic "जानवर", and never invent "बकरी" (goat).
     */
    fun hindiNounForLabel(category: ObjectCategory, rawLabel: String): String {
        val label = rawLabel.trim().lowercase()
        return when (label) {
            "person", "human", "pedestrian" -> "व्यक्ति"
            "car", "automobile" -> "कार"
            "bicycle" -> "साइकिल"
            "motorcycle", "motorbike", "bike", "scooter" -> "बाइक"
            "bus" -> "बस"
            "truck", "van" -> "ट्रक"
            "airplane" -> "हवाई जहाज़"
            "train" -> "ट्रेन"
            "boat" -> "नाव"
            "traffic light" -> "ट्रैफिक लाइट"
            "stop sign" -> "स्टॉप साइन"
            "fire hydrant" -> "फायर हाइड्रेंट"
            "parking meter" -> "पार्किंग मीटर"
            // Supported COCO animals (specific nouns)
            "dog" -> "कुत्ता"
            "cat" -> "बिल्ली"
            "bird" -> "पक्षी"
            "horse" -> "घोड़ा"
            "sheep" -> "भेड़"
            "cow" -> "गाय"
            "elephant" -> "हाथी"
            "bear" -> "भालू"
            "zebra" -> "ज़ेब्रा"
            "giraffe" -> "जिराफ़"
            // Furniture & common everyday COCO objects
            "chair" -> "कुर्सी"
            "couch", "sofa" -> "सोफ़ा"
            "bed" -> "बिस्तर"
            "dining table", "desk" -> "मेज़"
            "bench" -> "बेंच"
            "potted plant" -> "गमला"
            "bottle" -> "बोतल"
            "cup" -> "कप"
            "backpack" -> "बैकपैक"
            "handbag" -> "हैंडबैग"
            "suitcase" -> "सूटकेस"
            "umbrella" -> "छाता"
            "tv" -> "टीवी"
            "laptop" -> "लैपटॉप"
            "cell phone" -> "मोबाइल फ़ोन"
            "book" -> "किताब"
            "clock" -> "घड़ी"
            "refrigerator" -> "फ़्रिज"
            else -> when (category) {
                ObjectCategory.TRUCK -> "ट्रक"
                ObjectCategory.BUS -> "बस"
                ObjectCategory.CAR -> "कार"
                ObjectCategory.BIKE -> "बाइक"
                ObjectCategory.HUMAN -> "व्यक्ति"
                ObjectCategory.TRAFFIC_SIGN -> "ट्रैफिक साइन"
                ObjectCategory.BIRD -> "पक्षी"
                ObjectCategory.ANIMAL -> "जानवर"
                ObjectCategory.TRANSPORT -> "वाहन"
                ObjectCategory.FURNITURE -> "फ़र्नीचर"
                else -> "वस्तु"
            }
        }
    }

    /**
     * Category-specific minimum confidence threshold for confirming a detection.
     * Calibrated around [baseThreshold] (default 0.65f) with an automatic boost in low light.
     */
    fun minimumConfirmedThreshold(
        category: ObjectCategory,
        rawLabel: String,
        baseThreshold: Float = DEFAULT_BASE_CONFIDENCE,
        isLowLight: Boolean = false
    ): Float {
        val base = baseThreshold.coerceIn(0.35f, 0.95f)
        val lightBoost = if (isLowLight) LOW_LIGHT_THRESHOLD_BOOST else 0f
        val categoryOffset = when {
            category == ObjectCategory.HUMAN -> 0.00f
            category == ObjectCategory.TRUCK || category == ObjectCategory.BUS -> 0.00f
            category == ObjectCategory.CAR || category == ObjectCategory.BIKE -> -0.05f
            category == ObjectCategory.ANIMAL -> -0.02f
            category == ObjectCategory.BIRD -> 0.00f
            category == ObjectCategory.TRAFFIC_SIGN -> -0.05f
            category == ObjectCategory.FURNITURE -> -0.05f
            category == ObjectCategory.HOUSEHOLD ||
                category == ObjectCategory.ELECTRONICS ||
                category == ObjectCategory.ACCESSORY -> -0.05f
            category == ObjectCategory.OTHER -> 0.05f
            else -> 0.00f
        }
        val floor = when {
            category == ObjectCategory.HUMAN -> 0.55f
            category == ObjectCategory.TRUCK || category == ObjectCategory.BUS -> 0.58f
            category == ObjectCategory.CAR || category == ObjectCategory.BIKE -> 0.50f
            category == ObjectCategory.ANIMAL || category == ObjectCategory.BIRD -> 0.55f
            else -> 0.50f
        }
        // Special safeguard: indoor objects rarely appear with a real `boat`/`airplane`/`train` outdoors at close range
        val extraLabelBoost = if (rawLabel.equals("truck", true) || rawLabel.equals("bus", true)) 0.02f else 0f
        return (base + categoryOffset + extraLabelBoost + lightBoost).coerceIn(floor, 0.95f)
    }

    /**
     * Checks whether a candidate bounding box has physically plausible geometry for its class.
     * Returns null if accepted, or a concise rejection reason string if rejected.
     */
    fun checkGeometrySanity(
        label: String,
        category: ObjectCategory,
        confidence: Float,
        box: NormalizedBox
    ): String? {
        if (!box.left.isFinite() || !box.top.isFinite() || !box.right.isFinite() || !box.bottom.isFinite()) {
            return "invalid_box_nan"
        }
        val w = box.width
        val h = box.height
        val minSide = if (category.isVehicle) 0.008f else 0.012f
        val minArea = if (category.isVehicle) 0.00012f else 0.00025f
        if (w < minSide || h < minSide) return "box_too_small"
        val area = box.area
        if (area < minArea) return "area_too_small"
        val aspect = h / w // >1 tall, <1 wide

        // Extreme degenerate slivers are almost always background edge artifacts
        if (aspect > 6.5f || aspect < 0.14f) return "extreme_aspect_ratio"

        when (category) {
            ObjectCategory.HUMAN -> {
                // Reject wide flat horizontal blobs (folded cloth on a bed/table, couch arm, etc.)
                if (aspect < 0.52f && confidence < 0.85f) {
                    return "person_flat_non_human_shape"
                }
                // Classic hanging clothing / T-shirt / jacket false-positive filter:
                // Square/boxy mid-air shapes well above the floor with moderate confidence.
                val looksLikeHangingCloth = aspect in 0.68f..1.32f &&
                    box.bottom < 0.72f &&
                    area in 0.015f..0.22f &&
                    confidence < 0.80f
                if (looksLikeHangingCloth) {
                    return "person_suspected_hanging_clothing"
                }
                // Very small mid-frame square patch without upright silhouette
                if (area < 0.006f && aspect < 1.15f && confidence < 0.78f) {
                    return "person_small_non_upright_patch"
                }
                // Giant box covering almost entire frame with uncertain score (close fabric/wall)
                if (area > 0.90f && confidence < 0.80f) {
                    return "person_full_frame_uncertain"
                }
            }
            ObjectCategory.TRUCK, ObjectCategory.BUS -> {
                // Vehicles are rarely paper-thin vertical poles
                if (aspect > 2.8f && confidence < 0.85f) {
                    return "heavy_vehicle_narrow_vertical_artifact"
                }
                // Close-up wall/furniture blob covering almost the whole frame unless very confident
                if (area > 0.82f && confidence < 0.82f) {
                    return "heavy_vehicle_oversized_uncertain"
                }
            }
            ObjectCategory.CAR -> {
                if (aspect > 2.6f && confidence < 0.85f) {
                    return "car_narrow_vertical_artifact"
                }
                if (area > 0.82f && confidence < 0.82f) {
                    return "car_oversized_uncertain"
                }
            }
            ObjectCategory.ANIMAL -> {
                // Reject extreme tall/thin sticks misclassified as dogs/cats
                if (aspect > 3.6f && confidence < 0.82f) {
                    return "animal_extreme_vertical_shape"
                }
                // Giant full-frame cushion/blanket false dog/cat
                if (area > 0.78f && confidence < 0.82f) {
                    return "animal_oversized_uncertain"
                }
            }
            else -> {
                if (label.equals("???") || label.isBlank()) return "unsupported_placeholder_label"
            }
        }
        return null
    }

    /**
     * Checks whether two overlapping detections represent semantically conflicting classes
     * on the same physical region (e.g., `truck` vs `bus`, `person` vs `chair`, `truck` vs `couch`).
     */
    fun conflictIouThreshold(a: DetectedObject, b: DetectedObject): Float? {
        if (a.label.equals(b.label, ignoreCase = true)) return 0.45f
        val catA = a.category
        val catB = b.category
        return when {
            // Same vehicle family conflict (avoid double box TRUCK + BUS or CAR + TRUCK)
            catA.isVehicle && catB.isVehicle -> 0.55f
            // Vehicle vs indoor furniture (never classify a sofa/bed/chair as a truck/car!)
            (catA.isVehicle && catB == ObjectCategory.FURNITURE) ||
                (catB.isVehicle && catA == ObjectCategory.FURNITURE) -> 0.42f
            // Vehicle vs household appliance (e.g. refrigerator mistaken for truck)
            (catA.isVehicle && (catB == ObjectCategory.ELECTRONICS || catB == ObjectCategory.HOUSEHOLD)) ||
                (catB.isVehicle && (catA == ObjectCategory.ELECTRONICS || catA == ObjectCategory.HOUSEHOLD)) -> 0.50f
            // Animal family conflict (dog vs cat vs sheep vs cow on the same body)
            (catA == ObjectCategory.ANIMAL && catB == ObjectCategory.ANIMAL) -> 0.52f
            // Animal vs furniture / accessory (avoid dog hallucination on pillow/couch/backpack)
            (catA == ObjectCategory.ANIMAL && (catB == ObjectCategory.FURNITURE || catB == ObjectCategory.ACCESSORY)) ||
                (catB == ObjectCategory.ANIMAL && (catA == ObjectCategory.FURNITURE || catA == ObjectCategory.ACCESSORY)) -> 0.55f
            // Furniture self-conflict (chair vs couch vs bed)
            (catA == ObjectCategory.FURNITURE && catB == ObjectCategory.FURNITURE) -> 0.60f
            // Human vs furniture (only suppress if nearly identical box and furniture wins clearly)
            (catA == ObjectCategory.HUMAN && catB == ObjectCategory.FURNITURE) ||
                (catB == ObjectCategory.HUMAN && catA == ObjectCategory.FURNITURE) -> 0.52f
            else -> null
        }
    }

    /**
     * Full per-frame verification pass applied to raw detections BEFORE tracking/HUD/voice.
     * Records a diagnostic entry for every evaluated prediction so false positives can be audited.
     */
    fun verifyFrameDetections(
        rawDetections: List<DetectedObject>,
        baseThreshold: Float = DEFAULT_BASE_CONFIDENCE,
        isLowLight: Boolean = false,
        maxDetections: Int = 20
    ): DetectionVerificationResult {
        if (rawDetections.isEmpty()) {
            return DetectionVerificationResult(emptyList(), emptyList())
        }

        val diagnostics = ArrayList<DetectionDiagnosticEntry>(rawDetections.size)
        val stageCandidates = ArrayList<DetectedObject>(rawDetections.size)

        val sortedRaw = rawDetections.sortedByDescending { it.confidence }
        for (det in sortedRaw) {
            val minConf = minimumConfirmedThreshold(
                category = det.category,
                rawLabel = det.label,
                baseThreshold = baseThreshold,
                isLowLight = isLowLight
            )
            val geomRejection = checkGeometrySanity(det.label, det.category, det.confidence, det.boundingBox)
            if (geomRejection != null) {
                diagnostics += DetectionDiagnosticEntry(
                    rawPrediction = det.label,
                    category = det.category,
                    confidence = det.confidence,
                    boundingBox = det.boundingBox,
                    frameTimestampMs = det.timestampMs,
                    trackingId = null,
                    finalClassification = DetectionLabelHelper.UNKNOWN_LABEL,
                    isVerified = false,
                    rejectionReason = geomRejection
                )
                continue
            }
            // Allow borderline POSSIBLE objects into visual tracking ONLY if above possible floor
            val possibleFloor = (minConf - POSSIBLE_FLOOR_MARGIN).coerceAtLeast(0.45f)
            if (det.confidence < possibleFloor) {
                diagnostics += DetectionDiagnosticEntry(
                    rawPrediction = det.label,
                    category = det.category,
                    confidence = det.confidence,
                    boundingBox = det.boundingBox,
                    frameTimestampMs = det.timestampMs,
                    trackingId = null,
                    finalClassification = DetectionLabelHelper.UNKNOWN_LABEL,
                    isVerified = false,
                    rejectionReason = "below_confidence_floor_${(possibleFloor * 100).toInt()}pct"
                )
                continue
            }
            stageCandidates += det
        }

        // Cross-class conflict & duplicate suppression
        val kept = ArrayList<DetectedObject>(minOf(stageCandidates.size, maxDetections))
        val suppressed = BooleanArray(stageCandidates.size)
        for (i in stageCandidates.indices) {
            if (suppressed[i]) continue
            val current = stageCandidates[i]
            if (kept.size >= maxDetections) {
                diagnostics += DetectionDiagnosticEntry(
                    rawPrediction = current.label,
                    category = current.category,
                    confidence = current.confidence,
                    boundingBox = current.boundingBox,
                    frameTimestampMs = current.timestampMs,
                    trackingId = null,
                    finalClassification = DetectionLabelHelper.UNKNOWN_LABEL,
                    isVerified = false,
                    rejectionReason = "max_detections_cap"
                )
                continue
            }

            // Extra rule: indoor furniture strongly overlapping a lower-confidence vehicle/human/animal suppresses it
            var blockedByConflict: String? = null
            for (winner in kept) {
                val threshold = conflictIouThreshold(winner, current) ?: continue
                val overlap = winner.boundingBox.iou(current.boundingBox)
                if (overlap > threshold) {
                    blockedByConflict = if (winner.label.equals(current.label, ignoreCase = true)) {
                        "duplicate_same_class_iou_${(overlap * 100).toInt()}"
                    } else {
                        "conflict_suppressed_by_${winner.label.lowercase()}_iou_${(overlap * 100).toInt()}"
                    }
                    break
                }
            }

            if (blockedByConflict != null) {
                diagnostics += DetectionDiagnosticEntry(
                    rawPrediction = current.label,
                    category = current.category,
                    confidence = current.confidence,
                    boundingBox = current.boundingBox,
                    frameTimestampMs = current.timestampMs,
                    trackingId = null,
                    finalClassification = DetectionLabelHelper.UNKNOWN_LABEL,
                    isVerified = false,
                    rejectionReason = blockedByConflict
                )
                continue
            }

            val minConf = minimumConfirmedThreshold(
                category = current.category,
                rawLabel = current.label,
                baseThreshold = baseThreshold,
                isLowLight = isLowLight
            )
            // Keep ONLY confirmed candidates when low confidence would cause vehicle/person/animal false positives.
            val isStrictIdentityClass = current.category.isVehicle ||
                current.category == ObjectCategory.HUMAN ||
                current.category == ObjectCategory.ANIMAL
            if (isStrictIdentityClass && current.confidence < minConf) {
                // Reject from confirmed detections unless it already exceeds confirmed threshold;
                // log explicitly as POSSIBLE OBJECT so diagnostics remain transparent without faking identity.
                diagnostics += DetectionDiagnosticEntry(
                    rawPrediction = current.label,
                    category = current.category,
                    confidence = current.confidence,
                    boundingBox = current.boundingBox,
                    frameTimestampMs = current.timestampMs,
                    trackingId = null,
                    finalClassification = DetectionLabelHelper.POSSIBLE_LABEL,
                    isVerified = false,
                    rejectionReason = "below_category_threshold_${(minConf * 100).toInt()}pct"
                )
                continue
            }

            // Suppress weaker lower-confidence conflicting candidates ahead in the sorted list
            for (j in i + 1 until stageCandidates.size) {
                if (suppressed[j]) continue
                val other = stageCandidates[j]
                val threshold = conflictIouThreshold(current, other) ?: continue
                if (current.boundingBox.iou(other.boundingBox) > threshold) {
                    suppressed[j] = true
                    diagnostics += DetectionDiagnosticEntry(
                        rawPrediction = other.label,
                        category = other.category,
                        confidence = other.confidence,
                        boundingBox = other.boundingBox,
                        frameTimestampMs = other.timestampMs,
                        trackingId = null,
                        finalClassification = DetectionLabelHelper.UNKNOWN_LABEL,
                        isVerified = false,
                        rejectionReason = "conflict_suppressed_by_${current.label.lowercase()}"
                    )
                }
            }

            kept += current
            val isConfirmed = current.confidence >= minConf
            diagnostics += DetectionDiagnosticEntry(
                rawPrediction = current.label,
                category = current.category,
                confidence = current.confidence,
                boundingBox = current.boundingBox,
                frameTimestampMs = current.timestampMs,
                trackingId = null,
                finalClassification = if (isConfirmed) current.label.uppercase() else DetectionLabelHelper.POSSIBLE_LABEL,
                isVerified = isConfirmed,
                rejectionReason = if (isConfirmed) null else "borderline_possible_object"
            )
        }

        return DetectionVerificationResult(
            acceptedDetections = kept,
            diagnostics = diagnostics
        )
    }

    /**
     * Multi-frame verification gate for tracked objects before HUD identity confirmation,
     * Visual Memory saving, or Hindi TTS voice announcements.
     */
    fun isTrackVerified(
        track: TrackedObject,
        baseThreshold: Float = DEFAULT_BASE_CONFIDENCE,
        isLowLight: Boolean = false,
        minConsecutiveHits: Int = MIN_VERIFIED_FRAMES
    ): Boolean {
        if (track.isCoasted) return false
        val minConf = minimumConfirmedThreshold(
            category = track.category,
            rawLabel = track.label,
            baseThreshold = baseThreshold,
            isLowLight = isLowLight
        )
        if (track.confidence < minConf) return false
        val geomOk = checkGeometrySanity(track.label, track.category, track.confidence, track.boundingBox) == null
        if (!geomOk) return false
        return track.consecutiveHits >= minConsecutiveHits ||
            (track.consecutiveHits >= 2 && track.confidence >= HIGH_CONF_FAST_VERIFY)
    }

    /**
     * Filters active tracked objects to strictly multi-frame-verified, currently visible detections.
     */
    fun filterVerifiedTracks(
        tracks: List<TrackedObject>,
        baseThreshold: Float = DEFAULT_BASE_CONFIDENCE,
        isLowLight: Boolean = false,
        minConsecutiveHits: Int = MIN_VERIFIED_FRAMES
    ): List<TrackedObject> = tracks.filter { track ->
        isTrackVerified(
            track = track,
            baseThreshold = baseThreshold,
            isLowLight = isLowLight,
            minConsecutiveHits = minConsecutiveHits
        )
    }

    /**
     * Attaches resolved tracking IDs to verification diagnostics for auditing/logging.
     */
    fun attachTrackingIds(
        diagnostics: List<DetectionDiagnosticEntry>,
        tracks: List<TrackedObject>
    ): List<DetectionDiagnosticEntry> {
        if (diagnostics.isEmpty() || tracks.isEmpty()) return diagnostics
        return diagnostics.map { entry ->
            val bestMatch = tracks
                .filter { it.label.equals(entry.rawPrediction, ignoreCase = true) }
                .maxByOrNull { it.boundingBox.iou(entry.boundingBox) }
            val matchedId = bestMatch?.takeIf { it.boundingBox.iou(entry.boundingBox) > 0.35f }?.trackId
            val verifiedHitsOk = bestMatch != null && !bestMatch.isCoasted &&
                (bestMatch.consecutiveHits >= MIN_VERIFIED_FRAMES ||
                    (bestMatch.consecutiveHits >= 2 && bestMatch.confidence >= HIGH_CONF_FAST_VERIFY))
            if (matchedId == null) {
                entry
            } else {
                val finalLabel = when {
                    entry.rejectionReason != null -> entry.finalClassification
                    verifiedHitsOk && entry.isVerified -> entry.rawPrediction.uppercase()
                    else -> DetectionLabelHelper.POSSIBLE_LABEL
                }
                entry.copy(
                    trackingId = matchedId,
                    finalClassification = finalLabel,
                    isVerified = entry.isVerified && verifiedHitsOk && entry.rejectionReason == null,
                    rejectionReason = entry.rejectionReason ?: if (!verifiedHitsOk) "awaiting_multiframe_verification" else null
                )
            }
        }
    }
}
