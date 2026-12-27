package xyz.x91m0n.volttrack.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import xyz.x91m0n.volttrack.data.db.FreezeZoneEntity
import xyz.x91m0n.volttrack.data.db.MaintenanceItemEntity
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideIncidentEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.data.db.TrackPointEntity
import xyz.x91m0n.volttrack.data.db.VoltTrackDatabase
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint

class VoltTrackRepository(private val db: VoltTrackDatabase) {

    private val rideDao = db.rideDao()
    private val maintenanceDao = db.maintenanceDao()
    private val profileDao = db.scooterProfileDao()
    private val privacyZoneDao = db.privacyZoneDao()
    private val freezeZoneDao = db.freezeZoneDao()
    private val incidentDao = db.incidentDao()

    val profileFlow: Flow<ScooterProfileEntity> = profileDao.observeProfile()
        .map { it ?: ScooterProfileEntity() }

    val ridesFlow: Flow<List<RideEntity>> = rideDao.observeAllRides()
    val recentFinishedRidesFlow: Flow<List<RideEntity>> = rideDao.observeRecentFinishedRides()
    val allTrackPlaysFlow: Flow<List<RideTrackPlayEntity>> = rideDao.observeAllTrackPlays()
    val maintenanceItemsFlow: Flow<List<MaintenanceItemEntity>> = maintenanceDao.observeAll()
    val privacyZonesFlow: Flow<List<PrivacyZoneEntity>> = privacyZoneDao.observeAll()
    val freezeZonesFlow: Flow<List<FreezeZoneEntity>> = freezeZoneDao.observeAll()
    val incidentsFlow: Flow<List<RideIncidentEntity>> = incidentDao.observeAll()

    val totalOdometerKmFlow: Flow<Double> = combine(
        profileFlow,
        rideDao.observeTotalRealDistanceMeters()
    ) { profile, realMeters ->
        profile.initialOdometerKm + (realMeters / 1000.0)
    }

    suspend fun ensureSeeded() {
        VoltTrackDatabase.seedDefaults(db)
    }

    suspend fun getProfile(): ScooterProfileEntity {
        return profileDao.getProfile() ?: ScooterProfileEntity().also { profileDao.upsert(it) }
    }

    suspend fun updateProfile(transform: (ScooterProfileEntity) -> ScooterProfileEntity) {
        val current = getProfile()
        profileDao.upsert(transform(current))
    }

    suspend fun createRide(ride: RideEntity): Long = rideDao.insertRide(ride)

    suspend fun updateRide(ride: RideEntity) = rideDao.updateRide(ride)

    suspend fun getRideById(rideId: Long): RideEntity? = rideDao.getRideById(rideId)

    suspend fun getLatestUnfinishedRide(): RideEntity? = rideDao.getLatestUnfinishedRide()

    suspend fun updateRideMeta(rideId: Long, title: String, notes: String) =
        rideDao.updateRideMeta(rideId, title.trim(), notes.trim())

    suspend fun getAllRidesOnce(): List<RideEntity> = rideDao.getAllRidesOnce()

    suspend fun getAllTrackPointsOnce(): List<TrackPointEntity> = rideDao.getAllTrackPoints()

    suspend fun getAllTrackPlaysOnce(): List<RideTrackPlayEntity> = rideDao.getAllTrackPlays()

    suspend fun getAllMaintenanceOnce(): List<MaintenanceItemEntity> = maintenanceDao.getAllOnce()

    suspend fun getAllPrivacyZonesOnce(): List<PrivacyZoneEntity> = privacyZoneDao.getAllOnce()

    suspend fun getHeatmapTracks(maxPointsPerRide: Int = 240): List<List<LiveTrackPoint>> {
        val finishedIds = rideDao.getAllRidesOnce()
            .filter { it.endedAtMs != null && !it.isMock }
            .map { it.id }
            .toSet()
        if (finishedIds.isEmpty()) return emptyList()
        val byRide = rideDao.getAllTrackPoints()
            .filter { it.rideId in finishedIds }
            .groupBy { it.rideId }
        return byRide.values.mapNotNull { rawPts ->
            if (rawPts.size < 2) return@mapNotNull null
            val fullPts = rawPts.map { p ->
                LiveTrackPoint(
                    timestampMs = p.timestampMs,
                    latitude = p.latitude,
                    longitude = p.longitude,
                    altitudeMeters = p.altitudeMeters,
                    speedKmh = p.speedKmh,
                    smoothedSpeedKmh = p.smoothedSpeedKmh,
                    bearingDeg = p.bearingDeg,
                    accuracyMeters = p.accuracyMeters,
                    heartRateBpm = p.heartRateBpm
                )
            }
            val cleaned = xyz.x91m0n.volttrack.domain.TrackSpikeCleaner.cleanSpikes(fullPts).first
            if (cleaned.size < 2) return@mapNotNull null
            val step = ((cleaned.size - 1) / maxPointsPerRide.coerceAtLeast(2)).coerceAtLeast(1)
            val sampled = ArrayList<LiveTrackPoint>()
            var idx = 0
            while (idx < cleaned.size) {
                sampled.add(cleaned[idx])
                idx += step
            }
            if (sampled.last().timestampMs != cleaned.last().timestampMs) {
                sampled.add(cleaned.last())
            }
            sampled
        }
    }

    suspend fun restoreFullBackup(
        profile: ScooterProfileEntity?,
        rides: List<RideEntity>,
        trackPoints: List<TrackPointEntity>,
        trackPlays: List<RideTrackPlayEntity>,
        maintenanceItems: List<MaintenanceItemEntity>,
        privacyZones: List<PrivacyZoneEntity>
    ) {
        db.withTransaction {
            if (profile != null) {
                profileDao.upsert(profile.copy(id = 1))
            }
            rideDao.deleteAllRides()
            val rideIdMap = HashMap<Long, Long>()
            for (oldRide in rides) {
                val newId = rideDao.insertRide(oldRide.copy(id = 0L))
                rideIdMap[oldRide.id] = newId
            }
            val mappedPoints = trackPoints.mapNotNull { pt ->
                val newRideId = rideIdMap[pt.rideId] ?: return@mapNotNull null
                pt.copy(id = 0L, rideId = newRideId)
            }
            if (mappedPoints.isNotEmpty()) {
                mappedPoints.chunked(500).forEach { chunk ->
                    rideDao.insertTrackPoints(chunk)
                }
            }
            val mappedPlays = trackPlays.mapNotNull { play ->
                val newRideId = rideIdMap[play.rideId] ?: return@mapNotNull null
                play.copy(id = 0L, rideId = newRideId)
            }
            if (mappedPlays.isNotEmpty()) {
                rideDao.insertTrackPlays(mappedPlays)
            }
            maintenanceDao.deleteAll()
            if (maintenanceItems.isNotEmpty()) {
                maintenanceDao.insertAll(maintenanceItems.map { it.copy(id = 0L) })
            }
            privacyZoneDao.deleteAll()
            if (privacyZones.isNotEmpty()) {
                privacyZoneDao.insertAll(privacyZones.map { it.copy(id = 0L) })
            }
        }
    }

    suspend fun deleteRide(rideId: Long) = rideDao.deleteRideById(rideId)

    suspend fun markWebhookSent(rideId: Long) = rideDao.markWebhookSent(rideId)

    suspend fun saveMatchedTrackJson(rideId: Long, json: String?) =
        rideDao.updateMatchedTrackJson(rideId, json)

    suspend fun replaceRideTrackPoints(
        updatedRide: RideEntity,
        points: List<LiveTrackPoint>
    ) {
        db.withTransaction {
            rideDao.updateRide(updatedRide)
            rideDao.deleteTrackPointsForRide(updatedRide.id)
            if (points.isNotEmpty()) {
                points.map {
                    TrackPointEntity(
                        rideId = updatedRide.id,
                        timestampMs = it.timestampMs,
                        latitude = it.latitude,
                        longitude = it.longitude,
                        altitudeMeters = it.altitudeMeters,
                        speedKmh = it.speedKmh,
                        smoothedSpeedKmh = it.smoothedSpeedKmh,
                        bearingDeg = it.bearingDeg,
                        accuracyMeters = it.accuracyMeters,
                        heartRateBpm = it.heartRateBpm,
                        roughnessRms = it.roughnessRms,
                        leanAngleDeg = it.leanAngleDeg,
                        peakShockG = it.peakShockG
                    )
                }.chunked(500).forEach { chunk ->
                    rideDao.insertTrackPoints(chunk)
                }
            }
        }
    }

    suspend fun saveSyncedHeartRate(
        rideId: Long,
        updatedPoints: List<LiveTrackPoint>,
        avgBpm: Int?,
        maxBpm: Int?
    ) {
        db.withTransaction {
            rideDao.updateRideHeartRate(rideId, avgBpm, maxBpm)
            if (updatedPoints.isNotEmpty()) {
                rideDao.deleteTrackPointsForRide(rideId)
                rideDao.insertTrackPoints(
                    updatedPoints.map {
                        TrackPointEntity(
                            rideId = rideId,
                            timestampMs = it.timestampMs,
                            latitude = it.latitude,
                            longitude = it.longitude,
                            altitudeMeters = it.altitudeMeters,
                            speedKmh = it.speedKmh,
                            smoothedSpeedKmh = it.smoothedSpeedKmh,
                            bearingDeg = it.bearingDeg,
                            accuracyMeters = it.accuracyMeters,
                            heartRateBpm = it.heartRateBpm,
                            roughnessRms = it.roughnessRms,
                            leanAngleDeg = it.leanAngleDeg,
                            peakShockG = it.peakShockG
                        )
                    }
                )
            }
        }
    }

    suspend fun addTrackPlay(
        rideId: Long,
        title: String,
        artist: String,
        album: String,
        packageName: String,
        startedAtMs: Long,
        listenedSeconds: Int,
        latitude: Double?,
        longitude: Double?
    ): Long {
        return rideDao.insertTrackPlay(
            RideTrackPlayEntity(
                rideId = rideId,
                title = title,
                artist = artist,
                album = album,
                packageName = packageName,
                startedAtMs = startedAtMs,
                listenedSeconds = listenedSeconds.coerceAtLeast(0),
                latitude = latitude,
                longitude = longitude
            )
        )
    }

    suspend fun updateTrackPlayDuration(playId: Long, seconds: Int) {
        rideDao.updateTrackPlayDuration(playId, seconds.coerceAtLeast(0))
    }

    suspend fun getTrackPlaysForRide(rideId: Long): List<RideTrackPlayEntity> =
        rideDao.getTrackPlaysForRide(rideId)

    suspend fun appendTrackPoints(rideId: Long, points: List<LiveTrackPoint>) {
        if (points.isEmpty()) return
        rideDao.insertTrackPoints(
            points.map {
                TrackPointEntity(
                    rideId = rideId,
                    timestampMs = it.timestampMs,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    altitudeMeters = it.altitudeMeters,
                    speedKmh = it.speedKmh,
                    smoothedSpeedKmh = it.smoothedSpeedKmh,
                    bearingDeg = it.bearingDeg,
                    accuracyMeters = it.accuracyMeters,
                    heartRateBpm = it.heartRateBpm,
                    roughnessRms = it.roughnessRms,
                    leanAngleDeg = it.leanAngleDeg,
                    peakShockG = it.peakShockG
                )
            }
        )
    }

    suspend fun getTrackPointsForRide(rideId: Long): List<LiveTrackPoint> {
        return rideDao.getTrackPointsForRide(rideId).map {
            LiveTrackPoint(
                timestampMs = it.timestampMs,
                latitude = it.latitude,
                longitude = it.longitude,
                altitudeMeters = it.altitudeMeters,
                speedKmh = it.speedKmh,
                smoothedSpeedKmh = it.smoothedSpeedKmh,
                bearingDeg = it.bearingDeg,
                accuracyMeters = it.accuracyMeters,
                heartRateBpm = it.heartRateBpm,
                roughnessRms = it.roughnessRms,
                leanAngleDeg = it.leanAngleDeg,
                peakShockG = it.peakShockG
            )
        }
    }

    suspend fun addMaintenanceItem(name: String, intervalKm: Double, currentOdometerKm: Double, notifyThresholdKm: Double = 50.0) {
        maintenanceDao.insert(
            MaintenanceItemEntity(
                name = name.trim(),
                intervalKm = intervalKm.coerceAtLeast(10.0),
                lastServiceOdometerKm = currentOdometerKm,
                notifyThresholdKm = notifyThresholdKm.coerceAtLeast(10.0)
            )
        )
    }

    suspend fun resetMaintenanceService(item: MaintenanceItemEntity, currentOdometerKm: Double) {
        maintenanceDao.update(item.copy(lastServiceOdometerKm = currentOdometerKm))
    }

    suspend fun deleteMaintenanceItem(item: MaintenanceItemEntity) {
        maintenanceDao.delete(item)
    }

    suspend fun getEnabledPrivacyZones(): List<PrivacyZoneEntity> = privacyZoneDao.getEnabledZones()

    suspend fun addPrivacyZone(
        name: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double,
        trimStart: Boolean = true,
        trimEnd: Boolean = true
    ) {
        privacyZoneDao.insert(
            PrivacyZoneEntity(
                name = name.trim().ifEmpty { "Зона" },
                latitude = lat,
                longitude = lng,
                radiusMeters = radiusMeters.coerceIn(50.0, 2000.0),
                trimStart = trimStart,
                trimEnd = trimEnd,
                enabled = true
            )
        )
    }

    suspend fun togglePrivacyZone(zone: PrivacyZoneEntity) {
        privacyZoneDao.update(zone.copy(enabled = !zone.enabled))
    }

    suspend fun updatePrivacyZone(zone: PrivacyZoneEntity) {
        privacyZoneDao.update(zone)
    }

    suspend fun deletePrivacyZone(zone: PrivacyZoneEntity) {
        privacyZoneDao.delete(zone)
    }

    suspend fun getEnabledFreezeZones(): List<FreezeZoneEntity> = freezeZoneDao.getEnabledZones()

    suspend fun addFreezeZone(
        name: String,
        lat: Double,
        lng: Double,
        radiusMeters: Double
    ) {
        freezeZoneDao.insert(
            FreezeZoneEntity(
                name = name.trim().ifEmpty { "Лифт / Мост" },
                latitude = lat,
                longitude = lng,
                radiusMeters = radiusMeters.coerceIn(20.0, 150.0),
                enabled = true
            )
        )
    }

    suspend fun toggleFreezeZone(zone: FreezeZoneEntity) {
        freezeZoneDao.update(zone.copy(enabled = !zone.enabled))
    }

    suspend fun updateFreezeZone(zone: FreezeZoneEntity) {
        freezeZoneDao.update(zone)
    }

    suspend fun deleteFreezeZone(zone: FreezeZoneEntity) {
        freezeZoneDao.delete(zone)
    }

    fun observeIncidentsForRide(rideId: Long): Flow<List<RideIncidentEntity>> =
        incidentDao.observeForRide(rideId)

    suspend fun getIncidentsForRide(rideId: Long): List<RideIncidentEntity> =
        incidentDao.getForRide(rideId)

    suspend fun addIncident(incident: RideIncidentEntity): Long =
        incidentDao.insert(incident)

    suspend fun updateIncident(incident: RideIncidentEntity) =
        incidentDao.update(incident)

    suspend fun deleteIncident(id: Long) =
        incidentDao.deleteById(id)
}
