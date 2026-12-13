package com.ridehead.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "rides")
data class RideEntity(
    @PrimaryKey val id: String,
    val name: String,
    val dateIso: String,
    val distanceM: Double,
    val durationS: Double,
    val elevGainM: Double,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val activityType: String = "Biking",
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val avgCadenceRpm: Int? = null,
    val avgPowerWatts: Int? = null,
    val caloriesBurned: Int? = null
)

@Entity(
    tableName = "ride_points",
    foreignKeys = [ForeignKey(
        entity = RideEntity::class,
        parentColumns = ["id"],
        childColumns = ["rideId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("rideId")]
)
data class RidePointEntity(
    @PrimaryKey(autoGenerate = true) val pointId: Long = 0,
    val rideId: String,
    val lat: Double,
    val lng: Double,
    val ele: Double?,
    val tMillis: Long,   // elapsed ms since ride start
    val speedKmh: Double
)

// Fastest mile ever, tracked separately per activity type (a fast mile biking
// isn't comparable to a fast mile walking).
@Entity(tableName = "best_mile")
data class BestMileEntity(
    @PrimaryKey val activityType: String,
    val speedMph: Double,
    val rideId: String,
    val dateIso: String
)

@Entity(tableName = "segments")
data class SegmentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val startLat: Double,
    val startLng: Double,
    val endLat: Double,
    val endLng: Double,
    val createdAtIso: String
)

@Entity(
    tableName = "segment_efforts",
    foreignKeys = [ForeignKey(
        entity = SegmentEntity::class,
        parentColumns = ["id"],
        childColumns = ["segmentId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("segmentId")]
)
data class SegmentEffortEntity(
    @PrimaryKey(autoGenerate = true) val effortId: Long = 0,
    val segmentId: String,
    val rideId: String,
    val durationMs: Long,
    val dateIso: String
)

/** A segment plus its aggregate stats, populated by a single joined query
 *  so the segments list doesn't need N+1 lookups. */
data class SegmentWithStats(
    @androidx.room.Embedded val segment: SegmentEntity,
    val bestDurationMs: Long?,
    val effortCount: Int
)

/** A single continuous stretch of a ride spent inside a named place — a
 *  neighborhood, trail, park, etc. — auto-detected via reverse geocoding. */
/** A single continuous stretch of a ride spent inside a named place — a
 *  neighborhood, trail, park, etc. — auto-detected via reverse geocoding.
 *  Deliberately has NO foreign key to RideEntity: zone visits get logged
 *  live, mid-ride, while the ride itself hasn't been saved to the database
 *  yet (that only happens when you tap Finish → Save) — a foreign key here
 *  would make every live zone-entry write fail until the ride was saved. */
@Entity(
    tableName = "ride_zones",
    indices = [Index("rideId"), Index("zoneName")]
)
data class RideZoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rideId: String,
    val zoneName: String,
    val durationMs: Long,
    val distanceM: Double,
    val avgSpeedMph: Double,
    val dateIso: String
)

/** Your best-ever average speed through a given named zone, so a live ride can
 *  tell whether this pass through it beat your personal best there. */
@Entity(tableName = "best_zone")
data class BestZoneEntity(
    @PrimaryKey val zoneName: String,
    val avgSpeedMph: Double,
    val rideId: String,
    val dateIso: String
)

data class ZoneWithStats(
    val zoneName: String,
    val bestAvgSpeedMph: Double,
    val visitCount: Int,
    val totalDistanceM: Double
)
