package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SceneAnalysis
import com.visionai.smartcamera.domain.model.SceneEnvironment
import com.visionai.smartcamera.domain.model.TrackedObject

object SceneUnderstandingEngine {

    fun analyze(
        tracks: List<TrackedObject>,
        isModelActive: Boolean,
        timestampMs: Long
    ): SceneAnalysis {
        if (!isModelActive || tracks.isEmpty()) {
            return SceneAnalysis(
                environment = SceneEnvironment.UNKNOWN,
                peopleCount = 0,
                vehicleCount = 0,
                totalObjects = 0,
                visibleLabels = emptyList(),
                spatialRelationships = emptyList(),
                activityHypotheses = emptyList(),
                isModelActive = isModelActive,
                timestampMs = timestampMs
            )
        }

        val peopleCount = tracks.count { it.category == ObjectCategory.HUMAN }
        val vehicleCount = tracks.count { it.category.isVehicle }
        val trafficSignCount = tracks.count { it.category == ObjectCategory.TRAFFIC_SIGN }
        val indoorSignals = tracks.count {
            it.category == ObjectCategory.FURNITURE ||
                it.category == ObjectCategory.ELECTRONICS ||
                it.category == ObjectCategory.HOUSEHOLD
        }
        val outdoorSignals = vehicleCount + trafficSignCount + tracks.count {
            it.category == ObjectCategory.BIRD
        }

        val environment = when {
            vehicleCount >= 1 || trafficSignCount >= 1 -> SceneEnvironment.ROAD_TRAFFIC
            indoorSignals >= 1 && outdoorSignals == 0 -> SceneEnvironment.INDOOR
            outdoorSignals > indoorSignals -> SceneEnvironment.OUTDOOR
            else -> SceneEnvironment.UNKNOWN
        }

        val spatialRelationships = buildSpatialRelationships(tracks)
        val activities = inferActivities(tracks, peopleCount, vehicleCount, environment)
        val labels = tracks.map { it.label }.distinct()

        return SceneAnalysis(
            environment = environment,
            peopleCount = peopleCount,
            vehicleCount = vehicleCount,
            totalObjects = tracks.size,
            visibleLabels = labels,
            spatialRelationships = spatialRelationships,
            activityHypotheses = activities,
            isModelActive = true,
            timestampMs = timestampMs
        )
    }

    private fun buildSpatialRelationships(tracks: List<TrackedObject>): List<String> {
        val relations = mutableListOf<String>()
        tracks.take(4).forEach { track ->
            val horizontal = when {
                track.boundingBox.centerX < 0.35f -> "left"
                track.boundingBox.centerX > 0.65f -> "right"
                else -> "center"
            }
            val depthBand = when {
                track.boundingBox.area >= 0.16f -> "foreground"
                track.boundingBox.area <= 0.03f -> "background"
                else -> "mid-range"
            }
            relations += "${track.label} (#${track.trackId}) in $horizontal $depthBand"
        }

        val person = tracks.firstOrNull { it.category == ObjectCategory.HUMAN }
        val laptop = tracks.firstOrNull { it.label.equals("laptop", ignoreCase = true) }
        val vehicle = tracks.firstOrNull { it.category.isVehicle }
        if (person != null && laptop != null && person.boundingBox.iou(laptop.boundingBox) > 0.02f) {
            relations += "person positioned near laptop"
        }
        if (person != null && vehicle != null) {
            val dx = kotlin.math.abs(person.boundingBox.centerX - vehicle.boundingBox.centerX)
            if (dx < 0.28f) {
                relations += "person aligned closely with ${vehicle.label}"
            }
        }
        return relations
    }

    private fun inferActivities(
        tracks: List<TrackedObject>,
        peopleCount: Int,
        vehicleCount: Int,
        environment: SceneEnvironment
    ): List<String> {
        val activities = mutableListOf<String>()
        val hasLaptop = tracks.any { it.label.equals("laptop", ignoreCase = true) }
        val hasChairOrTable = tracks.any { it.category == ObjectCategory.FURNITURE }
        val hasFood = tracks.any { it.category == ObjectCategory.FOOD }
        val movingVehicles = tracks.count {
            it.category.isVehicle && (kotlin.math.abs(it.velocityXPerSec) > 0.04f || kotlin.math.abs(it.velocityYPerSec) > 0.04f)
        }

        if (peopleCount > 0 && hasLaptop && hasChairOrTable) {
            activities += "Desk work / computing detected from visible person, laptop, and furniture"
        }
        if (peopleCount > 0 && hasFood) {
            activities += "Dining / food handling context observed"
        }
        if (environment == SceneEnvironment.ROAD_TRAFFIC) {
            if (movingVehicles > 0) {
                activities += "Active road traffic motion ($movingVehicles moving vehicle(s))"
            } else if (vehicleCount > 0) {
                activities += "Stationary or slow-moving vehicles in frame"
            }
        }
        if (peopleCount >= 2 && activities.isEmpty()) {
            activities += "Multiple people present in frame ($peopleCount)"
        }
        return activities
    }
}
