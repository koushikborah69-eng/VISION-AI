package com.visionai.smartcamera.domain.logic

import android.util.Log
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DashcamHazard
import com.visionai.smartcamera.domain.model.HazardSeverity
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
 * - Clearly labels calibrated estimates vs acquiring vs uncalibrated states.
 * - Snaps to 0 km/h only after baseline frames confirm an object is stationary.
 */
class DashcamKinematicsEngine {

    private data class PositionSample(
        val distanceMeters: Float,
        val lateralMeters: Float,
        val centerXNorm: Float,
        val cumCamShiftXNorm: Float,
        val timestampMs: Long
    )

    private val trackHistory = mutableMapOf<Int, MutableList<PositionSample>>()
    private val smoothedSpeedByTrack = mutableMapOf<Int, Float>()
    private var cumulativeCamShiftXNorm: Float = 0f

    @Synchronized
    fun analyze(
        tracks: List<TrackedObject>,
        calibration: CameraCalibrationConfig,
        timestampMs: Long,
        cameraShiftXNorm: Float = 0f
    ): Pair<List<VehicleTelemetry>, List<DashcamHazard>> {
        cumulativeCamShiftXNorm += cameraShiftXNorm
        val activeIds = tracks.map { it.trackId }.toSet()
        trackHistory.keys.retainAll(activeIds)
        smoothedSpeedByTrack.keys.retainAll(activeIds)

        val roadTracks = tracks.filter {
            it.category.isVehicle || it.category == ObjectCategory.HUMAN || it.category == ObjectCategory.TRAFFIC_SIGN
        }

        val telemetries = mutableListOf<VehicleTelemetry>()
        val hazards = mutableListOf<DashcamHazard>()

        for (track in roadTracks) {
            val isKinematicsTarget = track.category.isVehicle || track.category == ObjectCategory.HUMAN
            val (estimatedDistance, distanceMethod) = estimateDistanceWithMethod(track, calibration)
            var speedKmh: Float? = null
            var isSpeedAvailable = false
            var isStationary = false
            var reliability = SpeedReliability.UNCALIBRATED
            var speedNote: String

            if (!calibration.isCalibrated || calibration.focalLengthPx <= 0f) {
                speedNote = "Uncalibrated (calibrate focal length for km/h)"
                reliability = SpeedReliability.UNCALIBRATED
            } else if (estimatedDistance == null) {
                speedNote = "Unavailable (object too small / no reference size)"
                reliability = SpeedReliability.UNAVAILABLE
            } else if (isKinematicsTarget) {
                val frameW = calibration.frameWidthPx.coerceAtLeast(1)
                val lateralMeters = ((track.boundingBox.centerX - 0.5f) * frameW * estimatedDistance) /
                    calibration.focalLengthPx

                val history = trackHistory.getOrPut(track.trackId) { mutableListOf() }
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

                if (history.size < 3 || track.consecutiveHits < 3) {
                    speedNote = "Acquiring multi-frame baseline..."
                    reliability = SpeedReliability.ACQUIRING
                } else {
                    val oldest = history.first()
                    val latest = history.last()
                    val dtSec = (latest.timestampMs - oldest.timestampMs) / 1000f
                    if (dtSec < 0.25f) {
                        speedNote = "Awaiting >=250ms frame span"
                        reliability = SpeedReliability.ACQUIRING
                    } else {
                        // Longitudinal (depth) velocity compensated with ego vehicle speed
                        val deltaDist = oldest.distanceMeters - latest.distanceMeters
                        val relativeDepthSpeedMps = deltaDist / dtSec
                        val vzMps = calibration.egoSpeedMetersPerSec - relativeDepthSpeedMps

                        // Lateral velocity compensated with global camera horizontal pan shift
                        val camPanDeltaNorm = latest.cumCamShiftXNorm - oldest.cumCamShiftXNorm
                        val rawDxNorm = (latest.centerXNorm - oldest.centerXNorm) - camPanDeltaNorm
                        val avgDist = (oldest.distanceMeters + latest.distanceMeters) * 0.5f
                        val compensatedDxMeters = (rawDxNorm * frameW * avgDist) / calibration.focalLengthPx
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
                            speedNote = "Stationary confirmed ($distanceMethod)"
                        } else {
                            speedKmh = smoothedKmh
                            speedNote = "Estimated ($distanceMethod + motion comp)"
                        }
                        isSpeedAvailable = true
                        reliability = SpeedReliability.CALIBRATED_ESTIMATE

                        logDebug(
                            "track=#${track.trackId} ${track.label} conf=${(track.confidence * 100).toInt()}% " +
                                "dist=${"%.2f".format(latest.distanceMeters)}m ($distanceMethod) " +
                                "vx=${"%.2f".format(vxMps)}m/s vz=${"%.2f".format(vzMps)}m/s " +
                                "speed=${"%.1f".format(speedKmh)}km/h dt=${"%.2f".format(dtSec)}s " +
                                "camShiftX=${"%.3f".format(camPanDeltaNorm)} ts=$timestampMs"
                        )

                        if (track.category.isVehicle && relativeDepthSpeedMps > 2.5f && latest.distanceMeters < 22f) {
                            val ttc = latest.distanceMeters / relativeDepthSpeedMps
                            if (ttc in 0.1f..3.2f) {
                                hazards += DashcamHazard(
                                    id = "ttc_${track.trackId}",
                                    title = "Rapid Closing Distance",
                                    description = "${track.label} #${track.trackId} closing (~${"%.1f".format(latest.distanceMeters)}m, TTC ${"%.1f".format(ttc)}s)",
                                    severity = if (ttc < 1.6f) HazardSeverity.CRITICAL else HazardSeverity.WARNING,
                                    trackId = track.trackId,
                                    estimatedDistanceMeters = latest.distanceMeters
                                )
                            }
                        }
                    }
                }
            } else {
                speedNote = "Static sign"
                reliability = SpeedReliability.UNAVAILABLE
            }

            // Geometry-free center-lane proximity warning for pedestrians / close obstacles
            val inCenterLane = track.boundingBox.centerX in 0.28f..0.72f
            if (track.category == ObjectCategory.HUMAN && inCenterLane && track.boundingBox.height > 0.28f) {
                hazards += DashcamHazard(
                    id = "ped_${track.trackId}",
                    title = "Pedestrian in Path",
                    description = "Person detected near center lane (${(track.confidence * 100).toInt()}% conf)",
                    severity = HazardSeverity.CRITICAL,
                    trackId = track.trackId,
                    estimatedDistanceMeters = estimatedDistance
                )
            } else if (track.category.isVehicle && inCenterLane && track.boundingBox.width > 0.42f) {
                hazards += DashcamHazard(
                    id = "close_veh_${track.trackId}",
                    title = "Close Lead Vehicle",
                    description = "${track.label} occupying large center frame width",
                    severity = HazardSeverity.WARNING,
                    trackId = track.trackId,
                    estimatedDistanceMeters = estimatedDistance
                )
            }

            if (isKinematicsTarget) {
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
                    distanceMethod = distanceMethod
                )
            }
        }

        return telemetries to hazards.distinctBy { it.id }
    }

    /**
     * Pinhole camera geometric distance estimate:
     * distance = (realObjectWidthMeters * focalLengthPx) / objectPixelWidth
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
        if (!calibration.isCalibrated || calibration.focalLengthPx <= 0f || calibration.frameWidthPx <= 0) {
            return null to "uncalibrated"
        }
        val referenceWidthMeters = ObjectCategory.typicalWidthMeters(track.category) ?: return null to "no-ref"
        val pixelWidth = track.boundingBox.width * calibration.frameWidthPx
        val widthDist = if (pixelWidth >= 4f) {
            ((referenceWidthMeters * calibration.focalLengthPx) / pixelWidth)
                .takeIf { it.isFinite() && it in 0.5f..250f }
        } else {
            null
        }

        val belowHorizon = track.boundingBox.bottom - calibration.horizonYRatio
        val groundDist = if (calibration.frameHeightPx > 0 && calibration.cameraHeightMeters > 0.3f && belowHorizon > 0.03f) {
            val pixelBelowHorizon = belowHorizon * calibration.frameHeightPx
            ((calibration.cameraHeightMeters * calibration.focalLengthPx) / pixelBelowHorizon)
                .takeIf { it.isFinite() && it in 0.5f..250f }
        } else {
            null
        }

        return when {
            widthDist != null && pixelWidth >= 32f -> widthDist to "pinhole"
            widthDist != null && groundDist != null -> {
                // Distant small box: blend ground-plane perspective (less sensitive to width noise) with pinhole
                (groundDist * 0.6f + widthDist * 0.4f) to "perspective+pinhole"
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
        cumulativeCamShiftXNorm = 0f
    }

    private fun logDebug(msg: String) {
        runCatching { Log.d(TAG, msg) }
    }

    companion object {
        const val STATIONARY_THRESHOLD_KMH = 1.8f
    }
}
