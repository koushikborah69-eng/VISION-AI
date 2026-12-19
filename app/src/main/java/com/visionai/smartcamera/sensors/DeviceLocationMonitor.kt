package com.visionai.smartcamera.sensors

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class GpsLockStatus(val statusLabel: String, val shortLabel: String) {
    NO_PERMISSION("PERMISSION REQUIRED", "PERM REQ"),
    PROVIDER_DISABLED("OFF", "OFF"),
    SEARCHING("SEARCHING", "SEARCHING"),
    LOCKED("GPS LOCKED", "GPS LOCKED")
}

data class GpsTelemetryState(
    val status: GpsLockStatus = GpsLockStatus.NO_PERMISSION,
    val hasPermission: Boolean = false,
    val speedMetersPerSec: Float? = null,
    val accuracyMeters: Float? = null,
    val lastFixTimestampMs: Long = 0L,
    val providerName: String = "",
    val isFixStale: Boolean = false
) {
    /** Real device GPS speed in km/h, strictly separate from camera object-relative speed. */
    val speedKmh: Float? get() = if (isFixStale || status != GpsLockStatus.LOCKED) null else speedMetersPerSec?.let { it * 3.6f }

    fun formattedSpeed(): String = speedKmh?.let { "${it.toInt()} km/h" } ?: "-- km/h"

    /**
     * Returns a state with stale speed cleared if no fresh fix arrived within [staleTimeoutMs].
     * Prevents displaying frozen/fabricated GPS speeds after signal loss (tunnels, indoors).
     */
    fun evaluateStaleness(nowMs: Long, staleTimeoutMs: Long = FIX_STALE_TIMEOUT_MS): GpsTelemetryState {
        if (status != GpsLockStatus.LOCKED || lastFixTimestampMs <= 0L) return this
        val ageMs = nowMs - lastFixTimestampMs
        return if (ageMs > staleTimeoutMs) {
            copy(
                status = GpsLockStatus.SEARCHING,
                speedMetersPerSec = null,
                accuracyMeters = null,
                isFixStale = true
            )
        } else {
            this
        }
    }

    companion object {
        const val FIX_STALE_TIMEOUT_MS = 15_000L
    }
}

/**
 * Monitors real device GPS status and live speed via standard Android [LocationManager].
 * Never fabricates location locks, accuracy, or speed values.
 * GPS speed here represents the user's own device motion ONLY — never an observed object's speed.
 */
class DeviceLocationMonitor(private val context: Context) : LocationListener {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private var isStarted = false

    private val _gpsState = MutableStateFlow(GpsTelemetryState())
    val gpsState: StateFlow<GpsTelemetryState> = _gpsState.asStateFlow()

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun start() {
        val granted = hasLocationPermission()
        if (!granted) {
            stop()
            _gpsState.value = GpsTelemetryState(
                status = GpsLockStatus.NO_PERMISSION,
                hasPermission = false
            )
            return
        }
        val lm = locationManager ?: run {
            stop()
            _gpsState.value = GpsTelemetryState(
                status = GpsLockStatus.PROVIDER_DISABLED,
                hasPermission = true
            )
            return
        }

        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val networkEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        if (!gpsEnabled && !networkEnabled) {
            stop()
            _gpsState.value = GpsTelemetryState(
                status = GpsLockStatus.PROVIDER_DISABLED,
                hasPermission = true
            )
            return
        }

        if (isStarted) {
            refreshStaleness()
            return
        }
        isStarted = true
        _gpsState.value = GpsTelemetryState(
            status = GpsLockStatus.SEARCHING,
            hasPermission = true,
            providerName = if (gpsEnabled) "GPS" else "NET"
        )

        runCatching {
            val lastGps = if (gpsEnabled) lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) else null
            val lastNet = if (networkEnabled) lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) else null
            val bestLast = listOfNotNull(lastGps, lastNet).maxByOrNull { it.time }
            if (bestLast != null && (System.currentTimeMillis() - bestLast.time) <= GpsTelemetryState.FIX_STALE_TIMEOUT_MS) {
                publishLocation(bestLast)
            }
        }

        runCatching {
            if (gpsEnabled) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 1f, this)
            } else if (networkEnabled) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 5f, this)
            }
        }.onFailure {
            isStarted = false
            _gpsState.value = GpsTelemetryState(
                status = GpsLockStatus.PROVIDER_DISABLED,
                hasPermission = true
            )
        }
    }

    /** Clears stale speed/lock if location fixes stop arriving (e.g., entering a tunnel or indoors). */
    fun refreshStaleness(nowMs: Long = System.currentTimeMillis()) {
        val current = _gpsState.value
        val updated = current.evaluateStaleness(nowMs)
        if (updated !== current) {
            _gpsState.value = updated
        }
    }

    fun stop() {
        if (!isStarted) return
        runCatching { locationManager?.removeUpdates(this) }
        isStarted = false
    }

    override fun onLocationChanged(location: Location) {
        publishLocation(location)
    }

    override fun onProviderEnabled(provider: String) {
        if (hasLocationPermission() && !isStarted) {
            start()
        }
    }

    override fun onProviderDisabled(provider: String) {
        val lm = locationManager ?: return
        val anyEnabled = runCatching {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
        if (!anyEnabled) {
            stop()
            _gpsState.value = GpsTelemetryState(
                status = GpsLockStatus.PROVIDER_DISABLED,
                hasPermission = hasLocationPermission()
            )
        }
    }

    @Deprecated("Deprecated in API 29")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    private fun publishLocation(location: Location) {
        val speedMps = if (location.hasSpeed() && location.speed.isFinite() && location.speed >= 0f) {
            location.speed
        } else {
            null
        }
        val accuracy = if (location.hasAccuracy() && location.accuracy.isFinite()) {
            location.accuracy
        } else {
            null
        }
        _gpsState.value = GpsTelemetryState(
            status = GpsLockStatus.LOCKED,
            hasPermission = true,
            speedMetersPerSec = speedMps,
            accuracyMeters = accuracy,
            lastFixTimestampMs = location.time,
            providerName = if (location.provider == LocationManager.GPS_PROVIDER) "GPS" else "NET",
            isFixStale = false
        )
    }
}
