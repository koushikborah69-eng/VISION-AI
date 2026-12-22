package com.visionai.smartcamera.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.visionai.smartcamera.domain.logic.HorizonStabilizer
import com.visionai.smartcamera.domain.logic.HorizonState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2
import kotlin.math.sqrt

data class CompassState(
    val isAvailable: Boolean = false,
    val azimuthDeg: Float = 0f,
    val cardinal: String = "--"
) {
    fun formattedShort(): String = if (!isAvailable) {
        "HDG --"
    } else {
        "$cardinal ${azimuthDeg.toInt().toString().padStart(3, '0')}°"
    }

    companion object {
        fun normalizeAzimuth(deg: Float): Float = ((deg % 360f) + 360f) % 360f

        /** Shortest-arc circular EMA smoothing so crossing 359° <-> 0° never whips around 180°. */
        fun smoothAzimuth(prevDeg: Float?, rawDeg: Float, alpha: Float = 0.20f): Float {
            val normRaw = normalizeAzimuth(rawDeg)
            if (prevDeg == null) return normRaw
            var delta = normRaw - prevDeg
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            return normalizeAzimuth(prevDeg + delta * alpha)
        }

        fun cardinalFromAzimuth(deg: Float): String {
            val norm = normalizeAzimuth(deg)
            return when {
                norm >= 337.5f || norm < 22.5f -> "N"
                norm < 67.5f -> "NE"
                norm < 112.5f -> "E"
                norm < 157.5f -> "SE"
                norm < 202.5f -> "S"
                norm < 247.5f -> "SW"
                norm < 292.5f -> "W"
                else -> "NW"
            }
        }
    }
}

/**
 * Monitors Rotation Vector / Gravity / Magnetometer IMU sensors to drive the stabilized
 * Horizon Lock line, real compass heading, and tilt sensing in portrait 9:16 orientation.
 */
class DeviceSensorMonitor(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magneticSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    private val stabilizer = HorizonStabilizer()
    private val rotationMatrix = FloatArray(9)
    private val remappedRotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val lastAccel = FloatArray(3)
    private val lastMag = FloatArray(3)
    private var hasAccel = false
    private var hasMag = false
    private var smoothedAzimuthDeg: Float? = null
    private var isStarted = false

    @Volatile
    var latestOpticalShiftYNorm: Float = 0f
    @Volatile
    var isCalibrated: Boolean = false
    @Volatile
    var baseHorizonYRatio: Float = 0.50f
    @Volatile
    var displayRotation: Int = android.view.Surface.ROTATION_0

    private val _horizonState = MutableStateFlow(HorizonState())
    val horizonState: StateFlow<HorizonState> = _horizonState.asStateFlow()

    private val _compassState = MutableStateFlow(CompassState())
    val compassState: StateFlow<CompassState> = _compassState.asStateFlow()

    val sensorName: String
        get() = when {
            rotationSensor != null -> "Rotation Vector"
            gravitySensor != null -> "Gravity"
            accelSensor != null -> "Accelerometer"
            else -> "None"
        }

    fun start() {
        if (isStarted) return
        val sm = sensorManager ?: return
        val chosen = rotationSensor ?: gravitySensor ?: accelSensor
        if (chosen != null) {
            sm.registerListener(this, chosen, SensorManager.SENSOR_DELAY_GAME)
        }
        // Register magnetometer fallback when Rotation Vector is unavailable
        if (rotationSensor == null && magneticSensor != null) {
            sm.registerListener(this, magneticSensor, SensorManager.SENSOR_DELAY_UI)
            if (chosen !== accelSensor && accelSensor != null) {
                sm.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
        isStarted = chosen != null || magneticSensor != null
    }

    fun stop() {
        if (!isStarted) return
        sensorManager?.unregisterListener(this)
        isStarted = false
    }

    fun calibrateAutoHorizon(): Float {
        return stabilizer.captureAutoHorizonBaseline()
    }

    fun resetCalibration() {
        stabilizer.reset()
        _horizonState.value = HorizonState(horizonYRatio = 0.50f, isLocked = false, isSensorActive = isStarted)
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val roll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
                val pitch = (Math.toDegrees(orientationAngles[1].toDouble()).toFloat() + 90f)

                remapForDisplayRotation(rotationMatrix, remappedRotationMatrix)
                SensorManager.getOrientation(remappedRotationMatrix, orientationAngles)
                val rawAzimuth = CompassState.normalizeAzimuth(
                    Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                )
                publishCompassAzimuth(rawAzimuth)

                _horizonState.value = stabilizer.update(
                    rawRollDeg = roll,
                    rawPitchDeg = pitch,
                    opticalShiftYNorm = latestOpticalShiftYNorm,
                    isManuallyCalibrated = isCalibrated,
                    baseHorizonYRatio = baseHorizonYRatio
                )
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                System.arraycopy(event.values, 0, lastMag, 0, minOf(3, event.values.size))
                hasMag = true
                if (hasAccel && SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMag)) {
                    remapForDisplayRotation(rotationMatrix, remappedRotationMatrix)
                    SensorManager.getOrientation(remappedRotationMatrix, orientationAngles)
                    val rawAzimuth = CompassState.normalizeAzimuth(
                        Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                    )
                    publishCompassAzimuth(rawAzimuth)
                }
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val gx = event.values.getOrElse(0) { 0f }
                val gy = event.values.getOrElse(1) { 9.81f }
                val gz = event.values.getOrElse(2) { 0f }
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    System.arraycopy(event.values, 0, lastAccel, 0, minOf(3, event.values.size))
                    hasAccel = true
                }
                val roll = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                val planar = sqrt((gx * gx + gy * gy).toDouble())
                val pitch = Math.toDegrees(atan2(gz.toDouble(), planar)).toFloat()

                _horizonState.value = stabilizer.update(
                    rawRollDeg = roll,
                    rawPitchDeg = pitch,
                    opticalShiftYNorm = latestOpticalShiftYNorm,
                    isManuallyCalibrated = isCalibrated,
                    baseHorizonYRatio = baseHorizonYRatio
                )
            }
        }
    }

    private fun remapForDisplayRotation(inMatrix: FloatArray, outMatrix: FloatArray) {
        val (axisX, axisY) = when (displayRotation) {
            android.view.Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_Z
            android.view.Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
            android.view.Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_MINUS_Z
            else -> SensorManager.AXIS_X to SensorManager.AXIS_MINUS_Z
        }
        SensorManager.remapCoordinateSystem(inMatrix, axisX, axisY, outMatrix)
    }

    private fun publishCompassAzimuth(rawAzimuthDeg: Float) {
        if (!rawAzimuthDeg.isFinite()) return
        val smoothed = CompassState.smoothAzimuth(smoothedAzimuthDeg, rawAzimuthDeg, alpha = 0.20f)
        smoothedAzimuthDeg = smoothed
        _compassState.value = CompassState(
            isAvailable = true,
            azimuthDeg = smoothed,
            cardinal = CompassState.cardinalFromAzimuth(smoothed)
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
