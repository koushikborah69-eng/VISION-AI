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

/**
 * Monitors Rotation Vector / Gravity IMU sensors to drive the stabilized Horizon Lock line
 * and detect vehicle bumps, braking, or phone tilt in portrait 9:16 orientation.
 */
class DeviceSensorMonitor(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gravitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val accelSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val stabilizer = HorizonStabilizer()
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private var isStarted = false

    @Volatile
    var latestOpticalShiftYNorm: Float = 0f
    @Volatile
    var isCalibrated: Boolean = false
    @Volatile
    var baseHorizonYRatio: Float = 0.50f

    private val _horizonState = MutableStateFlow(HorizonState())
    val horizonState: StateFlow<HorizonState> = _horizonState.asStateFlow()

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
        val chosen = rotationSensor ?: gravitySensor ?: accelSensor ?: return
        sm.registerListener(this, chosen, SensorManager.SENSOR_DELAY_GAME)
        isStarted = true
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
        val (rollDeg, pitchDeg) = when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                // In portrait holding orientation, pitch is orientationAngles[1] and roll is orientationAngles[2]
                val roll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()
                val pitch = (Math.toDegrees(orientationAngles[1].toDouble()).toFloat() + 90f)
                roll to pitch
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                val gx = event.values.getOrElse(0) { 0f }
                val gy = event.values.getOrElse(1) { 9.81f }
                val gz = event.values.getOrElse(2) { 0f }
                // Portrait roll angle around optical axis
                val roll = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                val planar = sqrt((gx * gx + gy * gy).toDouble())
                val pitch = Math.toDegrees(atan2(gz.toDouble(), planar)).toFloat()
                roll to pitch
            }
            else -> return
        }

        _horizonState.value = stabilizer.update(
            rawRollDeg = rollDeg,
            rawPitchDeg = pitchDeg,
            opticalShiftYNorm = latestOpticalShiftYNorm,
            isManuallyCalibrated = isCalibrated,
            baseHorizonYRatio = baseHorizonYRatio
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
