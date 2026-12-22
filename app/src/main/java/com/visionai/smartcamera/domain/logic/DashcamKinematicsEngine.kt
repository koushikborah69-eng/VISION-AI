package com.visionai.smartcamera.domain.logic

import android.util.Log
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DashcamHazard
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.domain.model.MotionDirection
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import kotlin.math.abs
import kotlin.math.hypot

private const val TAG = "DashcamKinematics"

/**
 * Computes perspective-aware distance and camera-motion-compensated real-time speed
 * estimates for tracked vehicles (car, bike, bus, truck) and pedestrians (person).
 *
 * Truthfulness rules:
 * - Never fabricates speeds when calibration is unavailable.
 * - Clearly labels calibrated estimates vs acquiring vs CALIBRATE states.
 * - Retains per-track history briefly across temporary occlusions without emitting stale boxes.
 * - Snaps to 0 km/h only after baseline frames confirm an object is stationary.
 * - Logs track ID, category, speed, calibration state, and unavailable reason for every target.
 */
class DashcamKinematicsEngine(
    private val diagnosticLogger: ((String) -> Unit)? = null
) {

    private data class PositionSample(
        val distanceMeters: Float,
        val lateralMeters: Float,
        val centerXNorm: Float,
        val cumCamShiftXNorm: Float,
        val timestampMs: Long
    )

    private val trackHistory = mutableMapOf<Int, MutableList<PositionSample>>()
    private val smoothedSpeedByTrack = mutableMapOf<Int, Float>()
    private val smoothedDistanceByTrack = mutableMapOf<Int, Float>()
    private val distanceOutlierCountByTrack = mutableMapOf<Int, Int>()
    private val lastSeenTimestampByTrack = mutableMapOf<Int, Long>()
    private var cumulativeCamShiftXNorm: Float = 0f

    @Synchronized
    fun analyze(
        tracks: List<TrackedObject>,
        calibration: CameraCalibrationConfig,
        timestampMs: Long,
        cameraShiftXNorm: Float = 0f,
        activeSpeedLimitKmh: Int? = null
    ): Pair<List<VehicleTelemetry>, List<DashcamHazard>> {
        cumulativeCamShiftXNorm += cameraShiftXNorm
        val activeIds = tracks.map { it.trackId }.toSet()

        // Retain history briefly (up to TRACK_HISTORY_TTL_MS) across 1..N missed frames so
        // ObjectTracker re-identification keeps continuous speed instead of resetting to ACQUIRING.
        // Note: telemetry is STILL emitted only for currently detected tracks (zero stale boxes).
        val staleIds = lastSeenTimestampByTrack.entries
            .filter { (id, lastMs) -> id !in activeIds && (timestampMs - lastMs) > TRACK_HISTORY_TTL_MS }
            .map { it.key }
        for (staleId in staleIds) {
            trackHistory.remove(staleId)
            smoothedSpeedByTrack.remove(staleId)
            smoothedDistanceByTrack.remove(staleId)
            distanceOutlierCountByTrack.remove(staleId)
            lastSeenTimestampByTrack.remove(staleId)
        }
        // Also prune any orphaned entry without a timestamp
        trackHistory.keys.removeAll { it !in activeIds && it !in lastSeenTimestampByTrack }
        smoothedSpeedByTrack.keys.removeAll { it !in activeIds && it !in lastSeenTimestampByTrack }
        smoothedDistanceByTrack.keys.removeAll { it !in activeIds && it !in lastSeenTimestampByTrack }
        distanceOutlierCountByTrack.keys.removeAll { it !in activeIds && it !in lastSeenTimestampByTrack }

        val effectiveFocalPx = calibration.effectiveFocalLengthPx()
        val isCalValid = calibration.isCalibrated && effectiveFocalPx > 0f

        val hoodMaskTop = if (calibration.hoodMaskRatio > 0.01f) {
            (1f - calibration.hoodMaskRatio.coerceIn(0f, 0.35f))
        } else {
            1.01f
        }
        val roadTracks = tracks.filter {
            val inRoadView = it.boundingBox.top < hoodMaskTop
            inRoadView && (it.category.isVehicle || it.category == ObjectCategory.HUMAN || it.category == ObjectCategory.TRAFFIC_SIGN)
        }

        val telemetries = mutableListOf<VehicleTelemetry>()
        val hazards = mutableListOf<DashcamHazard>()

        for (track in roadTracks) {
            // Only road vehicles receive speed estimation; pedestrians keep distance only for warnings/voice.
            val isKinematicsTarget = track.category.isVehicle
            if (isKinematicsTarget) {
                lastSeenTimestampByTrack[track.trackId] = timestampMs
            }

            val (rawDistance, distanceMethod) = estimateDistanceWithMethod(track, calibration)
            val estimatedDistance = when {
                !isCalValid || rawDistance == null -> null
                track.isCoasted -> smoothedDistanceByTrack[track.trackId] ?: rawDistance
                else -> {
                    val prevDist = smoothedDistanceByTrack[track.trackId]
                    val prevOutliers = distanceOutlierCountByTrack[track.trackId] ?: 0
                    val (filtered, nextOutliers) = filterDistanceSample(prevDist, rawDistance, prevOutliers)
                    smoothedDistanceByTrack[track.trackId] = filtered
                    distanceOutlierCountByTrack[track.trackId] = nextOutliers
                    filtered
                }
            }
            var speedKmh: Float? = null
            var isSpeedAvailable = false
            var isStationary = false
            var motionDirection = MotionDirection.UNKNOWN
            var reliability = SpeedReliability.UNCALIBRATED
            var speedNote: String
            var unavailableReason: String? = null

            if (!isCalValid) {
                speedNote = "Calibration required for km/h"
                reliability = SpeedReliability.UNCALIBRATED
                unavailableReason = if (!calibration.isCalibrated) {
                    "calibration-disabled"
                } else {
                    "invalid-focal-length(${calibration.focalLengthPx})"
                }
            } else if (estimatedDistance == null) {
                speedNote = "Unavailable ($distanceMethod)"
                reliability = SpeedReliability.UNAVAILABLE
                unavailableReason = "distance-unavailable($distanceMethod)"
            } else if (isKinematicsTarget && track.isCoasted) {
                // Coasted track (brief occlusion/drop): never add fake position samples,
                // keep emitting the last valid smoothed speed if already established.
                val cachedSpeed = smoothedSpeedByTrack[track.trackId]
                if (cachedSpeed != null) {
                    isSpeedAvailable = true
                    reliability = SpeedReliability.CALIBRATED_ESTIMATE
                    if (cachedSpeed < STATIONARY_THRESHOLD_KMH) {
                        speedKmh = 0f
                        isStationary = true
                        speedNote = "Stationary (tracking coast)"
                    } else {
                        speedKmh = cachedSpeed
                        speedNote = "Estimated (tracking coast)"
                    }
                } else {
                    speedNote = "Tracking through brief drop..."
                    reliability = SpeedReliability.ACQUIRING
                    unavailableReason = "coasted-no-baseline"
                }
            } else if (isKinematicsTarget) {
                val frameW = calibration.frameWidthPx.coerceAtLeast(1)
                val lateralMeters = ((track.boundingBox.centerX - 0.5f) * frameW * estimatedDistance) /
                    effectiveFocalPx

                val history = trackHistory.getOrPut(track.trackId) { mutableListOf() }
                // Reset track history if gap exceeds TTL so stale distant position never corrupts velocity
                val prevSample = history.lastOrNull()
                if (prevSample != null && (timestampMs - prevSample.timestampMs) > TRACK_HISTORY_TTL_MS) {
                    history.clear()
                    smoothedSpeedByTrack.remove(track.trackId)
                }
                history += PositionSample(
                    distanceMeters = estimatedDistance,
                    lateralMeters = lateralMeters,
                    centerXNorm = track.boundingBox.centerX,
                    cumCamShiftXNorm = cumulativeCamShiftXNorm,
                    timestampMs = timestampMs
                )
                if (history.size > 8) {
                    history.removeAt(0)
                }

                if (history.size < MIN_BASELINE_SAMPLES || track.consecutiveHits < MIN_BASELINE_SAMPLES) {
                    speedNote = "Acquiring baseline (${history.size}/$MIN_BASELINE_SAMPLES frames)"
                    reliability = SpeedReliability.ACQUIRING
                    unavailableReason = "insufficient-frames(history=${history.size},hits=${track.consecutiveHits},need=$MIN_BASELINE_SAMPLES)"
                } else {
                    val oldest = history.first()
                    val latest = history.last()
                    val dtSec = (latest.timestampMs - oldest.timestampMs) / 1000f
                    if (dtSec < MIN_FRAME_SPAN_SEC) {
                        speedNote = "Awaiting >=250ms span (${(dtSec * 1000).toInt()}ms)"
                        reliability = SpeedReliability.ACQUIRING
                        unavailableReason = "insufficient-dt(${"%.3f".format(dtSec)}s<${MIN_FRAME_SPAN_SEC}s)"
                    } else {
                        // Longitudinal (depth) velocity compensated with ego vehicle speed
                        val deltaDist = oldest.distanceMeters - latest.distanceMeters
                        val relativeDepthSpeedMps = deltaDist / dtSec
                        val vzMps = calibration.egoSpeedMetersPerSec - relativeDepthSpeedMps

                        // Lateral velocity compensated with global camera horizontal pan shift
                        val camPanDeltaNorm = latest.cumCamShiftXNorm - oldest.cumCamShiftXNorm
                        val rawDxNorm = (latest.centerXNorm - oldest.centerXNorm) - camPanDeltaNorm
                        val avgDist = (oldest.distanceMeters + latest.distanceMeters) * 0.5f
                        val compensatedDxMeters = (rawDxNorm * frameW * avgDist) / effectiveFocalPx
                        val vxMps = compensatedDxMeters / dtSec

                        val rawSpeedMps = hypot(vxMps, vzMps)
                        val maxPlausibleKmh = if (track.category == ObjectCategory.HUMAN) 35f else 220f
                        val clampedKmh = (rawSpeedMps * 3.6f).coerceIn(0f, maxPlausibleKmh)

                        val prevSmoothed = smoothedSpeedByTrack[track.trackId]
                        val smoothedKmh = if (prevSmoothed == null) {
                            clampedKmh
                        } else {
                            // Responsive EMA smoothing (faster when acceleration is genuine)
                            val alpha = if (abs(clampedKmh - prevSmoothed) > 12f) 0.50f else 0.35f
                            prevSmoothed * (1f - alpha) + clampedKmh * alpha
                        }
                        smoothedSpeedByTrack[track.trackId] = smoothedKmh

                        if (smoothedKmh < STATIONARY_THRESHOLD_KMH) {
                            speedKmh = 0f
                            isStationary = true
                            motionDirection = MotionDirection.STATIONARY
                            speedNote = "Stationary confirmed ($distanceMethod)"
                        } else {
                            speedKmh = smoothedKmh
                            motionDirection = when {
                                abs(relativeDepthSpeedMps) >= abs(vxMps) * 0.85f && relativeDepthSpeedMps > 0.55f -> MotionDirection.APPROACHING
                                abs(relativeDepthSpeedMps) >= abs(vxMps) * 0.85f && relativeDepthSpeedMps < -0.55f -> MotionDirection.DEPARTING
                                vxMps < -0.45f -> MotionDirection.MOVING_LEFT
                                vxMps > 0.45f -> MotionDirection.MOVING_RIGHT
                                else -> MotionDirection.UNKNOWN
                            }
                            speedNote = "Estimated ($distanceMethod + motion comp)"
                        }
                        isSpeedAvailable = true
                        reliability = SpeedReliability.CALIBRATED_ESTIMATE

                        logDebug(
                            "track=#${track.trackId} cat=${track.category.name} label=${track.label} " +
                                "conf=${(track.confidence * 100).toInt()}% calibrated=$isCalValid " +
                                "f=${"%.1f".format(effectiveFocalPx)}px dist=${"%.2f".format(latest.distanceMeters)}m ($distanceMethod) " +
                                "vx=${"%.2f".format(vxMps)}m/s vz=${"%.2f".format(vzMps)}m/s " +
                                "speed=${"%.1f".format(speedKmh)}km/h stationary=$isStationary " +
                                "dt=${"%.2f".format(dtSec)}s camShiftX=${"%.3f".format(camPanDeltaNorm)} ts=$timestampMs"
                        )

                        if (track.category.isVehicle && relativeDepthSpeedMps > 2.5f && latest.distanceMeters < 22f) {
                            val ttc = latest.distanceMeters / relativeDepthSpeedMps
                            if (ttc in 0.1f..3.2f) {
                                hazards += DashcamHazard(
                                    id = "ttc_${track.trackId}",
                                    title = "Rapid Closing Distance",
                                    description = "Closing #${track.trackId} (~${"%.1f".format(latest.distanceMeters)}m, TTC ${"%.1f".format(ttc)}s)",
                                    severity = if (ttc < 1.6f) HazardSeverity.CRITICAL else HazardSeverity.WARNING,
                                    trackId = track.trackId,
                                    estimatedDistanceMeters = latest.distanceMeters
                                )
                            }
                        }
                    }
                }
            } else if (track.category == ObjectCategory.HUMAN) {
                // Pedestrians never display or report movement speed; distance remains available for safety warnings.
                speedKmh = null
                isSpeedAvailable = false
                isStationary = false
                motionDirection = MotionDirection.UNKNOWN
                speedNote = "Pedestrian speed disabled"
                reliability = SpeedReliability.UNAVAILABLE
                unavailableReason = "pedestrian-speed-disabled"
            } else {
                // Clamp stationary infrastructure (traffic signs, lights, hydrants) strictly to 0 km/h
                speedKmh = 0f
                isSpeedAvailable = true
                isStationary = true
                motionDirection = MotionDirection.STATIONARY
                speedNote = "Stationary class (clamped 0 km/h)"
                reliability = SpeedReliability.CALIBRATED_ESTIMATE
            }

            if (isKinematicsTarget && !isSpeedAvailable) {
                logDebug(
                    "track=#${track.trackId} cat=${track.category.name} label=${track.label} " +
                        "conf=${(track.confidence * 100).toInt()}% calibrated=$isCalValid " +
                        "f=${"%.1f".format(effectiveFocalPx)}px speed=N/A reason=${unavailableReason ?: reliability.name} " +
                        "dist=${estimatedDistance?.let { "%.2f".format(it) } ?: "N/A"}m($distanceMethod) ts=$timestampMs"
                )
            }

            // Geometry-free center-lane proximity warning for pedestrians / close obstacles
            val inCenterLane = track.boundingBox.centerX in 0.28f..0.72f
            if (track.category == ObjectCategory.HUMAN && inCenterLane && track.boundingBox.height > 0.28f) {
                hazards += DashcamHazard(
                    id = "ped_${track.trackId}",
                    title = "Collision Warning",
                    description = "Obstacle ahead in center lane",
                    severity = HazardSeverity.CRITICAL,
                    trackId = track.trackId,
                    estimatedDistanceMeters = estimatedDistance
                )
            } else if (track.category.isVehicle && inCenterLane && track.boundingBox.width > 0.42f) {
                hazards += DashcamHazard(
                    id = "close_veh_${track.trackId}",
                    title = "Close Lead Distance",
                    description = "Close target in center lane",
                    severity = HazardSeverity.WARNING,
                    trackId = track.trackId,
                    estimatedDistanceMeters = estimatedDistance
                )
            }

            if (track.category.isVehicle &&
                SpeedLimitSignDetector.isSpeedExceeded(speedKmh, isSpeedAvailable, activeSpeedLimitKmh)
            ) {
                val measuredInt = speedKmh?.toInt() ?: 0
                hazards += DashcamHazard(
                    id = "overspeed_${track.trackId}",
                    title = "Speed Limit Exceeded",
                    description = "$measuredInt / $activeSpeedLimitKmh km/h",
                    severity = HazardSeverity.CRITICAL,
                    trackId = track.trackId,
                    estimatedDistanceMeters = estimatedDistance
                )
            }

            telemetries += VehicleTelemetry(
                trackId = track.trackId,
                label = track.label,
                category = track.category,
                confidence = track.confidence,
                boundingBox = track.boundingBox,
                estimatedDistanceMeters = estimatedDistance,
                isDistanceEstimated = estimatedDistance != null,
                estimatedSpeedKmh = speedKmh,
                isSpeedAvailable = isSpeedAvailable,
                speedStatusNote = speedNote,
                speedReliability = reliability,
                isStationary = isStationary,
                distanceMethod = distanceMethod,
                motionDirection = motionDirection
            )
        }

        return telemetries to hazards.distinctBy { it.id }
    }

    /**
     * Pinhole camera geometric distance estimate:
     * distance = (realObjectWidthMeters * effectiveFocalLengthPx) / objectPixelWidth
     * Returns null when uncalibrated or reference width is unknown.
     */
    fun estimateDistanceMeters(
        track: TrackedObject,
        calibration: CameraCalibrationConfig
    ): Float? = estimateDistanceWithMethod(track, calibration).first

    /**
     * Uses pinhole width projection for close/medium objects and blends perspective
     * ground-plane distance for distant objects (>10m / small pixel width) when the
     * ground contact point lies reliably below the calibrated horizon.
     */
    fun estimateDistanceWithMethod(
        track: TrackedObject,
        calibration: CameraCalibrationConfig
    ): Pair<Float?, String> {
        val effectiveFocalPx = calibration.effectiveFocalLengthPx()
        if (!calibration.isCalibrated || effectiveFocalPx <= 0f || calibration.frameWidthPx <= 0) {
            return null to "uncalibrated"
        }
        val referenceWidthMeters = ObjectCategory.typicalWidthMeters(track.category) ?: return null to "no-ref"
        val pixelWidth = track.boundingBox.width * calibration.frameWidthPx
        val widthDist = if (pixelWidth >= 3f) {
            ((referenceWidthMeters * effectiveFocalPx) / pixelWidth)
                .takeIf { it.isFinite() && it in 0.5f..250f }
        } else {
            null
        }

        val isGroundContactClass = track.category.isVehicle || track.category == ObjectCategory.HUMAN
        val belowHorizon = track.boundingBox.bottom - calibration.horizonYRatio
        val groundDist = if (isGroundContactClass &&
            calibration.frameHeightPx > 0 &&
            calibration.cameraHeightMeters > 0.3f &&
            belowHorizon > 0.03f
        ) {
            val pixelBelowHorizon = belowHorizon * calibration.frameHeightPx
            ((calibration.cameraHeightMeters * effectiveFocalPx) / pixelBelowHorizon)
                .takeIf { it.isFinite() && it in 0.5f..250f }
        } else {
            null
        }

        return when {
            widthDist != null && pixelWidth >= 32f -> widthDist to "pinhole"
            widthDist != null && groundDist != null -> {
                val consistencyRatio = maxOf(widthDist, groundDist) / minOf(widthDist, groundDist).coerceAtLeast(0.5f)
                if (consistencyRatio > 2.8f) {
                    // Large divergence (e.g., slight camera pitch/ramp): favor pinhole cautiously
                    (widthDist * 0.70f + groundDist * 0.30f) to "pinhole+persp"
                } else {
                    // Distant small box: blend ground-plane perspective (lower width jitter) with pinhole
                    (groundDist * 0.60f + widthDist * 0.40f) to "perspective+pinhole"
                }
            }
            groundDist != null -> groundDist to "ground-plane"
            widthDist != null -> widthDist to "pinhole-far"
            else -> null to "too-small"
        }
    }

    @Synchronized
    fun reset() {
        trackHistory.clear()
        smoothedSpeedByTrack.clear()
        smoothedDistanceByTrack.clear()
        distanceOutlierCountByTrack.clear()
        lastSeenTimestampByTrack.clear()
        cumulativeCamShiftXNorm = 0f
    }

    private fun logDebug(msg: String) {
        diagnosticLogger?.invoke(msg)
        runCatching { Log.d(TAG, msg) }
    }

    companion object {
        const val STATIONARY_THRESHOLD_KMH = 1.8f
        const val MIN_BASELINE_SAMPLES = 3
        const val MIN_FRAME_SPAN_SEC = 0.25f
        const val TRACK_HISTORY_TTL_MS = 1500L
        const val DISTANCE_OUTLIER_JUMP_RATIO = 0.55f

        /**
         * Temporal distance EMA filter with single-frame outlier jump clamping.
         * Suppresses bounding-box jitter while accepting genuine sustained changes on the 2nd frame.
         * Returns (smoothedDistanceMeters, nextConsecutiveOutlierCount).
         */
        fun filterDistanceSample(
            previousMeters: Float?,
            rawMeters: Float,
            consecutiveOutliers: Int = 0
        ): Pair<Float, Int> {
            if (previousMeters == null || !previousMeters.isFinite() || previousMeters <= 0f) {
                return rawMeters.coerceIn(0.5f, 250f) to 0
            }
            val relChange = abs(rawMeters - previousMeters) / previousMeters.coerceAtLeast(1f)
            return if (relChange > DISTANCE_OUTLIER_JUMP_RATIO && consecutiveOutliers < 1) {
                // Clamp single-frame spike to ±25% until confirmed by the next frame
                val clamped = if (rawMeters > previousMeters) {
                    previousMeters * 1.25f
                } else {
                    previousMeters * 0.75f
                }
                clamped.coerceIn(0.5f, 250f) to (consecutiveOutliers + 1)
            } else {
                val alpha = if (relChange > 0.20f) 0.72f else 0.50f
                val smoothed = previousMeters * (1f - alpha) + rawMeters * alpha
                smoothed.coerceIn(0.5f, 250f) to 0
            }
        }
    }
}
