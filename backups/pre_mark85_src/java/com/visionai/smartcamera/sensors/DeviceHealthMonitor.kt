package com.visionai.smartcamera.sensors

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeviceHealthState(
    val thermalStatusName: String = "NOMINAL",
    val thermalLevel: Int = 0,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val isThrottled: Boolean = false,
    val throttleReason: String = "",
    val recommendedMaxFps: Int = 15,
    val forceCpuFallback: Boolean = false
)

/**
 * Monitors Android thermal status (API 29+) and battery percentage to step down
 * inference FPS or fall back cleanly to CPU XNNPACK before overheating or draining.
 */
class DeviceHealthMonitor(private val context: Context) {

    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var thermalListener: Any? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var isStarted = false

    private var lastThermalLevel = 0
    private var lastBatteryPct = 100
    private var lastCharging = false

    private val _healthState = MutableStateFlow(DeviceHealthState())
    val healthState: StateFlow<DeviceHealthState> = _healthState.asStateFlow()

    fun start() {
        if (isStarted) return
        isStarted = true

        // Register battery state receiver
        runCatching {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent == null) return
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    if (level >= 0) {
                        lastBatteryPct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                    }
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    lastCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    publishState()
                }
            }
            batteryReceiver = receiver
            val sticky = context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (sticky != null) {
                receiver.onReceive(context, sticky)
            }
        }

        // Register thermal status listener on Android 10+ (API 29+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val listener = PowerManager.OnThermalStatusChangedListener { status ->
                    lastThermalLevel = status
                    publishState()
                }
                thermalListener = listener
                powerManager?.let {
                    lastThermalLevel = it.currentThermalStatus
                    it.addThermalStatusListener(listener)
                }
                publishState()
            }
        }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        runCatching {
            batteryReceiver?.let { context.unregisterReceiver(it) }
        }
        batteryReceiver = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
                if (listener != null) {
                    powerManager?.removeThermalStatusListener(listener)
                }
            }
        }
        thermalListener = null
    }

    private fun publishState() {
        val (statusName, maxFpsThermal, cpuThermal) = when {
            lastThermalLevel >= 4 -> Triple("CRITICAL", 1, true)
            lastThermalLevel >= 3 -> Triple("SEVERE", 2, true)
            lastThermalLevel >= 2 -> Triple("MODERATE", 4, false)
            lastThermalLevel >= 1 -> Triple("LIGHT", 7, false)
            else -> Triple("NOMINAL", 15, false)
        }
        val lowBattery = !lastCharging && lastBatteryPct <= 15
        val criticalBattery = !lastCharging && lastBatteryPct <= 8
        val maxFpsBattery = when {
            criticalBattery -> 1
            lowBattery -> 3
            else -> 15
        }
        val effectiveMaxFps = minOf(maxFpsThermal, maxFpsBattery)
        val reasons = buildList {
            if (lastThermalLevel >= 2) add("Thermal $statusName")
            if (lowBattery) add("Battery $lastBatteryPct%")
        }
        _healthState.value = DeviceHealthState(
            thermalStatusName = statusName,
            thermalLevel = lastThermalLevel,
            batteryPercent = lastBatteryPct,
            isCharging = lastCharging,
            isThrottled = reasons.isNotEmpty(),
            throttleReason = reasons.joinToString(" • "),
            recommendedMaxFps = effectiveMaxFps,
            forceCpuFallback = cpuThermal || criticalBattery
        )
    }
}
