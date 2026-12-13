package com.ridehead.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RideDao {
    @Query("SELECT * FROM rides ORDER BY dateIso DESC")
    fun observeRides(): Flow<List<RideEntity>>

    @Query("SELECT * FROM rides ORDER BY dateIso DESC")
    suspend fun getAllRidesOnce(): List<RideEntity>

    @Query("SELECT * FROM rides WHERE id = :id")
    suspend fun getRide(id: String): RideEntity?

    @Insert
    suspend fun insertRide(ride: RideEntity)

    /** Rides sent over from the Wattbike Chase app: sending the same ride again just updates it. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRide(ride: RideEntity)

    @Query("DELETE FROM rides WHERE id = :id")
    suspend fun deleteRide(id: String)

    @Query("SELECT * FROM ride_points WHERE rideId = :rideId ORDER BY tMillis ASC")
    suspend fun getPoints(rideId: String): List<RidePointEntity>

    @Insert
    suspend fun insertPoints(points: List<RidePointEntity>)
}

@Dao
interface BestMileDao {
    @Query("SELECT * FROM best_mile WHERE activityType = :activityType")
    suspend fun get(activityType: String): BestMileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun set(entity: BestMileEntity)
}

@Dao
interface SegmentDao {
    @Query(
        """
        SELECT s.*,
        (SELECT MIN(durationMs) FROM segment_efforts WHERE segmentId = s.id) as bestDurationMs,
        (SELECT COUNT(*) FROM segment_efforts WHERE segmentId = s.id) as effortCount
        FROM segments s
        ORDER BY s.createdAtIso DESC
        """
    )
    fun observeSegmentsWithStats(): Flow<List<SegmentWithStats>>

    @Query("SELECT * FROM segments")
    suspend fun getAllOnce(): List<SegmentEntity>

    @Query("SELECT * FROM segments WHERE id = :id")
    suspend fun getSegment(id: String): SegmentEntity?

    @Insert
    suspend fun insertSegment(segment: SegmentEntity)

    @Query("DELETE FROM segments WHERE id = :id")
    suspend fun deleteSegment(id: String)

    @Query("SELECT * FROM segment_efforts WHERE segmentId = :segmentId ORDER BY dateIso DESC")
    fun observeEfforts(segmentId: String): Flow<List<SegmentEffortEntity>>

    @Insert
    suspend fun insertEffort(effort: SegmentEffortEntity)

    @Query("SELECT MIN(durationMs) FROM segment_efforts WHERE segmentId = :segmentId")
    suspend fun bestDuration(segmentId: String): Long?
}

@Dao
interface ZoneDao {
    @Insert
    suspend fun insertRideZone(zone: RideZoneEntity)

    @Query(
        """
        SELECT zoneName,
        MAX(avgSpeedMph) as bestAvgSpeedMph,
        COUNT(*) as visitCount,
        SUM(distanceM) as totalDistanceM
        FROM ride_zones
        GROUP BY zoneName
        ORDER BY zoneName ASC
        """
    )
    fun observeZonesWithStats(): Flow<List<ZoneWithStats>>

    @Query("SELECT * FROM ride_zones WHERE rideId = :rideId ORDER BY id ASC")
    suspend fun getZonesForRide(rideId: String): List<RideZoneEntity>

    @Query("SELECT * FROM ride_zones WHERE zoneName = :zoneName ORDER BY dateIso DESC")
    fun observeVisitsForZone(zoneName: String): Flow<List<RideZoneEntity>>

    @Query("SELECT * FROM best_zone WHERE zoneName = :zoneName")
    suspend fun getBestZone(zoneName: String): BestZoneEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setBestZone(entity: BestZoneEntity)
}
