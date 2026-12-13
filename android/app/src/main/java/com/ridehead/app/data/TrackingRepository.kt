package com.ridehead.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class TrackPoint(
    val lat: Double,
    val lng: Double,
    val ele: Double?,
    val tMillis: Long,
    val speedKmh: Double,
    val bearing: Float = 0f
)

data class TrackingState(
    val isTracking: Boolean = false,
    val isPaused: Boolean = false,
    val startWallClockMillis: Long = 0L,
    val elapsedMillis: Long = 0L,
    val points: List<TrackPoint> = emptyList(),
    val distanceM: Double = 0.0,
    val currentSpeedKmh: Double = 0.0,
    val avgSpeedKmh: Double = 0.0,
    val elevGainM: Double = 0.0,
    val gpsFixAccuracy: Float? = null,
    val gpsHasFix: Boolean = false,
    val rideId: String = "",
    val activityType: String = "Biking",
    val currentBearing: Float = 0f,
    val isAutoPaused: Boolean = false,
    // Running averages from any connected BLE sensors, sampled alongside GPS —
    // null when no sensor of that kind is connected/reporting. GPS remains the
    // authoritative speed/distance source; sensor speed is informational only.
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val avgCadenceRpm: Int? = null,
    val avgPowerWatts: Int? = null,
    val caloriesBurned: Double = 0.0
)

/**
 * App-wide singleton so the LocationTrackingService (which keeps running in the
 * background/foreground-service state) and the Compose UI observe the exact same
 * live ride data without needing to bind/unbind repeatedly.
 */
object TrackingRepository {
    private val _state = MutableStateFlow(TrackingState())
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    fun startNewRide(activityType: String) {
        _state.value = TrackingState(
            isTracking = true,
            isPaused = false,
            startWallClockMillis = System.currentTimeMillis(),
            rideId = UUID.randomUUID().toString(),
            activityType = activityType
        )
    }

    fun setPaused(paused: Boolean, auto: Boolean = false) {
        _state.value = _state.value.copy(isPaused = paused, isAutoPaused = if (paused) auto else false)
    }

    fun updateSensorAverages(avgHr: Int?, maxHr: Int?, avgCadence: Int?, avgPower: Int?) {
        _state.value = _state.value.copy(
            avgHeartRateBpm = avgHr, maxHeartRateBpm = maxHr,
            avgCadenceRpm = avgCadence, avgPowerWatts = avgPower
        )
    }

    fun updateCalories(totalCalories: Double) {
        _state.value = _state.value.copy(caloriesBurned = totalCalories)
    }

    fun updateGpsStatus(hasFix: Boolean, accuracy: Float?) {
        _state.value = _state.value.copy(gpsHasFix = hasFix, gpsFixAccuracy = accuracy)
    }

    fun addPoint(point: TrackPoint) {
        val s = _state.value
        val newPoints = s.points + point
        val newDistance = if (s.points.isEmpty()) 0.0
            else s.distanceM + haversine(s.points.last().lat, s.points.last().lng, point.lat, point.lng)
        val elapsedS = point.tMillis / 1000.0
        val avg = if (elapsedS > 0) (newDistance / elapsedS) * 3.6 else 0.0
        val gain = computeElevGain(newPoints)
        _state.value = s.copy(
            points = newPoints,
            distanceM = newDistance,
            currentSpeedKmh = point.speedKmh,
            avgSpeedKmh = avg,
            elevGainM = gain,
            elapsedMillis = point.tMillis,
            currentBearing = point.bearing
        )
    }

    fun tickClockOnly(elapsedMillis: Long) {
        _state.value = _state.value.copy(elapsedMillis = elapsedMillis)
    }

    fun reset() {
        _state.value = TrackingState()
    }

    private fun computeElevGain(points: List<TrackPoint>): Double {
        var gain = 0.0
        var last: Double? = null
        for (p in points) {
            val e = p.ele ?: continue
            if (last != null) {
                val delta = e - last!!
                if (delta > 0.8) gain += delta
            }
            last = e
        }
        return gain
    }
}

fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLon / 2).let { it * it }
    return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
}

/** Compass bearing (0-360, 0=north) from point 1 to point 2. Used as a fallback
 *  when the GPS fix itself doesn't report a bearing (loc.hasBearing() == false). */
fun bearingBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val deltaLambda = Math.toRadians(lon2 - lon1)
    val y = Math.sin(deltaLambda) * Math.cos(phi2)
    val x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(deltaLambda)
    val theta = Math.atan2(y, x)
    return ((Math.toDegrees(theta) + 360) % 360).toFloat()
}
