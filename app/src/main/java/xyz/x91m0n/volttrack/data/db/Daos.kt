package xyz.x91m0n.volttrack.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RideDao {
    @Insert
    suspend fun insertRide(ride: RideEntity): Long

    @Update
    suspend fun updateRide(ride: RideEntity)

    @Query("SELECT * FROM rides WHERE id = :rideId")
    suspend fun getRideById(rideId: Long): RideEntity?

    @Query("SELECT * FROM rides WHERE endedAtMs IS NULL ORDER BY startedAtMs DESC LIMIT 1")
    suspend fun getLatestUnfinishedRide(): RideEntity?

    @Query("SELECT * FROM rides ORDER BY startedAtMs DESC")
    fun observeAllRides(): Flow<List<RideEntity>>

    @Query("SELECT * FROM rides ORDER BY startedAtMs DESC")
    suspend fun getAllRidesOnce(): List<RideEntity>

    @Query("UPDATE rides SET title = :title, notes = :notes WHERE id = :rideId")
    suspend fun updateRideMeta(rideId: Long, title: String, notes: String)

    @Query("DELETE FROM rides")
    suspend fun deleteAllRides()

    @Query("SELECT * FROM rides WHERE endedAtMs IS NOT NULL ORDER BY startedAtMs DESC LIMIT 20")
    fun observeRecentFinishedRides(): Flow<List<RideEntity>>

    @Query("SELECT COALESCE(SUM(distanceMeters), 0.0) FROM rides WHERE endedAtMs IS NOT NULL AND isMock = 0")
    fun observeTotalRealDistanceMeters(): Flow<Double>

    @Query("SELECT COALESCE(SUM(distanceMeters), 0.0) FROM rides WHERE endedAtMs IS NOT NULL")
    fun observeTotalAllDistanceMeters(): Flow<Double>

    @Query("DELETE FROM rides WHERE id = :rideId")
    suspend fun deleteRideById(rideId: Long)

    @Query("UPDATE rides SET webhookSent = 1 WHERE id = :rideId")
    suspend fun markWebhookSent(rideId: Long)

    @Query("UPDATE rides SET matchedTrackJson = :matchedJson WHERE id = :rideId")
    suspend fun updateMatchedTrackJson(rideId: Long, matchedJson: String?)

    @Query("UPDATE rides SET avgHeartRateBpm = :avgBpm, maxHeartRateBpm = :maxBpm WHERE id = :rideId")
    suspend fun updateRideHeartRate(rideId: Long, avgBpm: Int?, maxBpm: Int?)

    @Query("DELETE FROM track_points WHERE rideId = :rideId")
    suspend fun deleteTrackPointsForRide(rideId: Long)

    @Insert
    suspend fun insertTrackPoints(points: List<TrackPointEntity>)

    @Query("SELECT * FROM track_points ORDER BY rideId ASC, timestampMs ASC")
    suspend fun getAllTrackPoints(): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE rideId = :rideId ORDER BY timestampMs ASC")
    suspend fun getTrackPointsForRide(rideId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE rideId = :rideId ORDER BY timestampMs ASC")
    fun observeTrackPointsForRide(rideId: Long): Flow<List<TrackPointEntity>>

    @Insert
    suspend fun insertTrackPlay(play: RideTrackPlayEntity): Long

    @Insert
    suspend fun insertTrackPlays(plays: List<RideTrackPlayEntity>)

    @Query("SELECT * FROM ride_track_plays ORDER BY startedAtMs ASC")
    suspend fun getAllTrackPlays(): List<RideTrackPlayEntity>

    @Query("SELECT * FROM ride_track_plays ORDER BY startedAtMs ASC")
    fun observeAllTrackPlays(): Flow<List<RideTrackPlayEntity>>

    @Query("UPDATE ride_track_plays SET listenedSeconds = :seconds WHERE id = :id")
    suspend fun updateTrackPlayDuration(id: Long, seconds: Int)

    @Query("SELECT * FROM ride_track_plays WHERE rideId = :rideId ORDER BY startedAtMs ASC")
    suspend fun getTrackPlaysForRide(rideId: Long): List<RideTrackPlayEntity>

    @Query("SELECT * FROM ride_track_plays WHERE rideId = :rideId ORDER BY startedAtMs ASC")
    fun observeTrackPlaysForRide(rideId: Long): Flow<List<RideTrackPlayEntity>>
}

@Dao
interface MaintenanceDao {
    @Query("SELECT * FROM maintenance_items ORDER BY id ASC")
    fun observeAll(): Flow<List<MaintenanceItemEntity>>

    @Query("SELECT * FROM maintenance_items ORDER BY id ASC")
    suspend fun getAllOnce(): List<MaintenanceItemEntity>

    @Query("DELETE FROM maintenance_items")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM maintenance_items")
    suspend fun count(): Int

    @Insert
    suspend fun insert(item: MaintenanceItemEntity): Long

    @Insert
    suspend fun insertAll(items: List<MaintenanceItemEntity>)

    @Update
    suspend fun update(item: MaintenanceItemEntity)

    @Delete
    suspend fun delete(item: MaintenanceItemEntity)
}

@Dao
interface ScooterProfileDao {
    @Query("SELECT * FROM scooter_profile WHERE id = 1")
    fun observeProfile(): Flow<ScooterProfileEntity?>

    @Query("SELECT * FROM scooter_profile WHERE id = 1")
    suspend fun getProfile(): ScooterProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ScooterProfileEntity)
}

@Dao
interface PrivacyZoneDao {
    @Query("SELECT * FROM privacy_zones ORDER BY id ASC")
    fun observeAll(): Flow<List<PrivacyZoneEntity>>

    @Query("SELECT * FROM privacy_zones ORDER BY id ASC")
    suspend fun getAllOnce(): List<PrivacyZoneEntity>

    @Query("SELECT * FROM privacy_zones WHERE enabled = 1")
    suspend fun getEnabledZones(): List<PrivacyZoneEntity>

    @Insert
    suspend fun insert(zone: PrivacyZoneEntity): Long

    @Insert
    suspend fun insertAll(zones: List<PrivacyZoneEntity>)

    @Update
    suspend fun update(zone: PrivacyZoneEntity)

    @Delete
    suspend fun delete(zone: PrivacyZoneEntity)

    @Query("DELETE FROM privacy_zones")
    suspend fun deleteAll()
}

@Dao
interface FreezeZoneDao {
    @Query("SELECT * FROM freeze_zones ORDER BY id ASC")
    fun observeAll(): Flow<List<FreezeZoneEntity>>

    @Query("SELECT * FROM freeze_zones ORDER BY id ASC")
    suspend fun getAllOnce(): List<FreezeZoneEntity>

    @Query("SELECT * FROM freeze_zones WHERE enabled = 1")
    suspend fun getEnabledZones(): List<FreezeZoneEntity>

    @Insert
    suspend fun insert(zone: FreezeZoneEntity): Long

    @Insert
    suspend fun insertAll(zones: List<FreezeZoneEntity>)

    @Update
    suspend fun update(zone: FreezeZoneEntity)

    @Delete
    suspend fun delete(zone: FreezeZoneEntity)

    @Query("DELETE FROM freeze_zones")
    suspend fun deleteAll()
}

@Dao
interface IncidentDao {
    @Query("SELECT * FROM ride_incidents ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<RideIncidentEntity>>

    @Query("SELECT * FROM ride_incidents WHERE rideId = :rideId ORDER BY timestampMs ASC")
    fun observeForRide(rideId: Long): Flow<List<RideIncidentEntity>>

    @Query("SELECT * FROM ride_incidents WHERE rideId = :rideId ORDER BY timestampMs ASC")
    suspend fun getForRide(rideId: Long): List<RideIncidentEntity>

    @Query("SELECT * FROM ride_incidents ORDER BY timestampMs DESC")
    suspend fun getAllOnce(): List<RideIncidentEntity>

    @Insert
    suspend fun insert(incident: RideIncidentEntity): Long

    @Update
    suspend fun update(incident: RideIncidentEntity)

    @Delete
    suspend fun delete(incident: RideIncidentEntity)

    @Query("DELETE FROM ride_incidents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM ride_incidents")
    suspend fun deleteAll()
}
