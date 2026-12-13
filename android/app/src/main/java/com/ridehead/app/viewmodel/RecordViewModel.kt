package com.ridehead.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ridehead.app.data.*
import com.ridehead.app.util.metersToMiles
import com.ridehead.app.util.nowIso
import kotlinx.coroutines.launch

class RecordViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)

    fun finishAndSave(name: String) {
        val s = TrackingRepository.state.value
        if (s.points.size < 2) {
            TrackingRepository.reset()
            return
        }
        viewModelScope.launch {
            val durationS = s.elapsedMillis / 1000.0
            val avgSpeedKmh = if (durationS > 0) (s.distanceM / durationS) * 3.6 else 0.0
            val maxSpeedKmh = s.points.maxOf { it.speedKmh }

            val ride = RideEntity(
                id = s.rideId,
                name = name,
                dateIso = nowIso(),
                distanceM = s.distanceM,
                durationS = durationS,
                elevGainM = s.elevGainM,
                avgSpeedKmh = avgSpeedKmh,
                maxSpeedKmh = maxSpeedKmh,
                activityType = s.activityType,
                avgHeartRateBpm = s.avgHeartRateBpm,
                maxHeartRateBpm = s.maxHeartRateBpm,
                avgCadenceRpm = s.avgCadenceRpm,
                avgPowerWatts = s.avgPowerWatts,
                caloriesBurned = s.caloriesBurned.toInt()
            )
            db.rideDao().insertRide(ride)
            db.rideDao().insertPoints(
                s.points.map {
                    RidePointEntity(
                        rideId = s.rideId,
                        lat = it.lat,
                        lng = it.lng,
                        ele = it.ele,
                        tMillis = it.tMillis,
                        speedKmh = it.speedKmh
                    )
                }
            )

            // update fastest-mile-ever record from this ride's mile splits
            val miles = metersToMiles(s.distanceM).toInt()
            if (miles >= 1) {
                // Recompute per-mile splits from the saved points for accuracy.
                var lastMileTime = 0L
                var lastMile = 0
                var fastestSplitMph = 0.0
                var cumMiles = 0.0
                for (i in 1 until s.points.size) {
                    val d = haversine(s.points[i - 1].lat, s.points[i - 1].lng, s.points[i].lat, s.points[i].lng)
                    cumMiles += d / 1609.344
                    val mark = cumMiles.toInt()
                    if (mark > lastMile) {
                        lastMile = mark
                        val splitMs = s.points[i].tMillis - lastMileTime
                        lastMileTime = s.points[i].tMillis
                        if (splitMs > 0) {
                            val splitMph = 1.0 / (splitMs / 3_600_000.0)
                            if (splitMph > fastestSplitMph) fastestSplitMph = splitMph
                        }
                    }
                }
                if (fastestSplitMph > 0) {
                    val current = db.bestMileDao().get(s.activityType)
                    if (current == null || fastestSplitMph > current.speedMph) {
                        db.bestMileDao().set(
                            BestMileEntity(
                                activityType = s.activityType,
                                speedMph = fastestSplitMph,
                                rideId = s.rideId,
                                dateIso = nowIso()
                            )
                        )
                    }
                }
            }

            TrackingRepository.reset()
        }
    }

    fun discard() {
        TrackingRepository.reset()
    }

    fun saveSegment(name: String, startLat: Double, startLng: Double, endLat: Double, endLng: Double) {
        viewModelScope.launch {
            db.segmentDao().insertSegment(
                SegmentEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    name = name,
                    startLat = startLat, startLng = startLng,
                    endLat = endLat, endLng = endLng,
                    createdAtIso = nowIso()
                )
            )
        }
    }
}
