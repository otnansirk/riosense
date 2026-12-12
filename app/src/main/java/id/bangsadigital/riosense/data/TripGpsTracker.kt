package id.bangsadigital.riosense.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import id.bangsadigital.riosense.BuildConfig
import id.bangsadigital.riosense.model.TripRoutePoint
import kotlin.math.roundToInt

/**
 * 100% Offline GPS breadcrumb tracker backed by Android's native [LocationManager].
 * Zero Google Play Services dependency; active only while a trip is running (0% CPU when parked).
 */
class TripGpsTracker(
    private val context: Context,
    private val onSpeedChanged: (Int) -> Unit = {},
    private val onPositionChanged: (lat: Double, lng: Double, bearingDeg: Float?, hasBearing: Boolean) -> Unit = { _, _, _, _ -> },
    private val onPointCaptured: (TripRoutePoint, Float) -> Unit
) {
    private val locationManager =
        context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var isTracking = false
    private var lastLocation: Location? = null
    private var lastAcceptedElapsedMs = 0L
    private var jumpRejectStreak = 0
    private var lastGpsFixMs = 0L
    private var lastFusedFixMs = 0L

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val maxAcc = if (location.provider == LocationManager.NETWORK_PROVIDER) 250f else 150f
            if (location.hasAccuracy() && location.accuracy > maxAcc) return
            val nowMs = System.currentTimeMillis()
            val nowElapsedMs = SystemClock.elapsedRealtime()
            when (location.provider) {
                LocationManager.GPS_PROVIDER -> lastGpsFixMs = nowMs
                "fused" -> {
                    if (nowMs - lastGpsFixMs < 8_000L) return
                    lastFusedFixMs = nowMs
                }
                LocationManager.NETWORK_PROVIDER -> {
                    if (nowMs - maxOf(lastGpsFixMs, lastFusedFixMs) < 15_000L) return
                }
            }

            val prev = lastLocation
            val distM = if (prev != null) prev.distanceTo(location) else 0f
            val dtSec = if (prev != null) {
                if (lastAcceptedElapsedMs > 0L && nowElapsedMs > lastAcceptedElapsedMs) {
                    (nowElapsedMs - lastAcceptedElapsedMs) / 1000f
                } else if (location.elapsedRealtimeNanos > 0L && prev.elapsedRealtimeNanos > 0L &&
                    location.elapsedRealtimeNanos > prev.elapsedRealtimeNanos
                ) {
                    (location.elapsedRealtimeNanos - prev.elapsedRealtimeNanos) / 1_000_000_000f
                } else {
                    ((location.time - prev.time) / 1000f).coerceAtLeast(0f)
                }
            } else 0f

            val rawSpeedKmh = when {
                location.hasSpeed() -> (location.speed * 3.6f).roundToInt().coerceIn(0, 220)
                prev != null && dtSec >= 1.5f && distM < 3f -> 0
                prev != null && dtSec in 0.5f..15f && distM >= 6f -> ((distM / dtSec) * 3.6f).roundToInt().coerceIn(0, 220)
                else -> 0
            }
            val liveSpeedKmh = if (rawSpeedKmh < 3) 0 else rawSpeedKmh
            onSpeedChanged(liveSpeedKmh)

            val computedBearing: Float? = when {
                location.hasBearing() && ((location.hasSpeed() && location.speed >= 1.0f) || distM >= 4f) ->
                    ((location.bearing % 360f) + 360f) % 360f
                prev != null && distM >= 4f ->
                    ((prev.bearingTo(location) % 360f) + 360f) % 360f
                else -> null
            }
            onPositionChanged(location.latitude, location.longitude, computedBearing, computedBearing != null)

            val deltaKm = if (prev != null) {
                val minMoveM = if (location.hasSpeed() && location.speed >= 1.2f) {
                    8f
                } else {
                    val accFloor = if (location.hasAccuracy()) location.accuracy * 0.45f else 10f
                    maxOf(10f, minOf(accFloor, 30f))
                }
                if (distM < minMoveM) return

                val validMove = if (dtSec > 0.2f) (distM / dtSec) <= 75f else distM <= 300f
                if (!validMove) {
                    jumpRejectStreak++
                    if (jumpRejectStreak >= 3 || dtSec > 15f) {
                        lastLocation = location
                        lastAcceptedElapsedMs = nowElapsedMs
                        jumpRejectStreak = 0
                    }
                    return
                }
                jumpRejectStreak = 0
                if (distM >= 8f) distM / 1000f else 0f
            } else {
                0f
            }

            lastLocation = location
            lastAcceptedElapsedMs = nowElapsedMs

            if (BuildConfig.DEBUG) {
                Log.d(
                    "RioSenseTrip",
                    "fix provider=${location.provider} acc=${location.accuracy} distM=$distM dt=$dtSec deltaKm=$deltaKm speed=$liveSpeedKmh"
                )
            }

            onPointCaptured(
                TripRoutePoint(
                    lat = location.latitude,
                    lng = location.longitude,
                    speedKmh = liveSpeedKmh
                ),
                deltaKm
            )
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        val hasFine = hasFineLocationPermission()
        val hasAny = hasLocationPermission()
        if (isTracking || !hasAny) return
        val lm = locationManager ?: return
        lastLocation = null
        lastAcceptedElapsedMs = 0L
        jumpRejectStreak = 0
        lastGpsFixMs = 0L
        lastFusedFixMs = 0L

        val providers = runCatching { lm.allProviders }.getOrDefault(emptyList())
        var registeredAny = false

        if (hasFine && LocationManager.GPS_PROVIDER in providers) {
            runCatching {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    1000L,
                    0f,
                    listener,
                    Looper.getMainLooper()
                )
                registeredAny = true
            }
        }
        if (hasFine && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManager.FUSED_PROVIDER in providers) {
            runCatching {
                lm.requestLocationUpdates(
                    LocationManager.FUSED_PROVIDER,
                    2000L,
                    0f,
                    listener,
                    Looper.getMainLooper()
                )
                registeredAny = true
            }
        }
        if (LocationManager.NETWORK_PROVIDER in providers) {
            runCatching {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    5000L,
                    20f,
                    listener,
                    Looper.getMainLooper()
                )
                registeredAny = true
            }
        }

        isTracking = registeredAny
        if (registeredAny) {
            val seedProviders = buildList {
                if (hasFine && LocationManager.GPS_PROVIDER in providers) add(LocationManager.GPS_PROVIDER)
                if (hasFine && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocationManager.FUSED_PROVIDER in providers) {
                    add(LocationManager.FUSED_PROVIDER)
                }
                if (LocationManager.NETWORK_PROVIDER in providers) add(LocationManager.NETWORK_PROVIDER)
            }
            val latestKnown = seedProviders
                .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
                .filter { !it.hasAccuracy() || it.accuracy <= 250f }
                .maxByOrNull { it.time }
            if (latestKnown != null) {
                val b = if (latestKnown.hasBearing() && latestKnown.bearing.isFinite()) {
                    ((latestKnown.bearing % 360f) + 360f) % 360f
                } else null
                onPositionChanged(latestKnown.latitude, latestKnown.longitude, b, b != null)
            }
        }
        if (BuildConfig.DEBUG) {
            Log.d("RioSenseTrip", "startTracking registeredAny=$registeredAny providers=$providers")
        }
    }

    fun ensureTracking() {
        if (!isTracking && hasLocationPermission()) {
            startTracking()
        }
    }

    fun stopTracking() {
        if (!isTracking) return
        isTracking = false
        runCatching { locationManager?.removeUpdates(listener) }
        lastLocation = null
        lastAcceptedElapsedMs = 0L
        jumpRejectStreak = 0
        lastGpsFixMs = 0L
        lastFusedFixMs = 0L
        onSpeedChanged(0)
    }
}
