package xyz.x91m0n.volttrack.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import xyz.x91m0n.volttrack.data.VoltTrackRepository
import xyz.x91m0n.volttrack.data.db.MaintenanceItemEntity
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.data.db.TrackPointEntity

@Serializable
data class BackupProfile(
    val name: String = "Мой самокат (14S)",
    val seriesCells: Int = 14,
    val nominalVoltage: Double = 52.0,
    val fullVoltage: Double = 58.8,
    val cutoffVoltage: Double = 42.0,
    val capacityWh: Double = 1040.0,
    val initialOdometerKm: Double = 0.0,
    val lastKnownVoltage: Double = 58.2,
    val autoPauseEnabled: Boolean = true,
    val autoPauseDelaySec: Int = 120,
    val keepScreenOn: Boolean = true,
    val mapStyleId: String = "openfreemap_dark",
    val themeId: String = "slate",
    val showBatteryMetrics: Boolean = true,
    val showDevMockButton: Boolean = false,
    val debugModeEnabled: Boolean = false,
    val pinnedHudActions: String = "",
    val compactPinnedHud: Boolean = false,
    val riderMarkerStyleId: String = "arrow",
    val riderMarkerPulse: Boolean = false,
    val customMarkerPath: String = "",
    val enableMotionEffects: Boolean = true,
    val minTrackListenSec: Int = 15,
    val hrSensorAddress: String = "",
    val hrSensorName: String = "",
    val autoLaunchMiFitness: Boolean = false,
    val dashStyleId: String = "arc_sport",
    val dashMaxSpeedKmh: Float = 65f,
    val speedWarningKmh: Float = 0f,
    val enable3dBuildings: Boolean = true,
    val mapEngineId: String = "maplibre",
    val yandexMapKitApiKey: String = "",
    val autoMapDayNight: Boolean = false,
    val dayMapStyleId: String = "openfreemap_bright",
    val nightMapStyleId: String = "openfreemap_dark",
    val showTrafficLayer: Boolean = false,
    val trafficProviderId: String = "osm",
    val tomtomApiKey: String = "",
    val customTrafficTileUrl: String = "",
    val yandexWeatherApiKey: String = "",
    val enableFestiveSnow: Boolean = true,
    val webhookUrl: String = "",
    val webhookWifiOnly: Boolean = true
)

@Serializable
data class BackupRide(
    val id: Long,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val isMock: Boolean = false,
    val title: String = "",
    val notes: String = "",
    val distanceMeters: Double = 0.0,
    val totalDurationMs: Long = 0L,
    val movingDurationMs: Long = 0L,
    val totalAvgSpeedKmh: Float = 0f,
    val movingAvgSpeedKmh: Float = 0f,
    val maxSpeedKmh: Float = 0f,
    val elevationGainMeters: Double = 0.0,
    val elevationLossMeters: Double = 0.0,
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val startVoltage: Double? = null,
    val endVoltage: Double? = null,
    val consumedWh: Double? = null,
    val whPerKm: Double? = null,
    val weatherTempC: Double? = null,
    val weatherWindKmh: Double? = null,
    val weatherWindDirDeg: Double? = null,
    val weatherCode: Int? = null,
    val weatherLabel: String? = null,
    val webhookSent: Boolean = false,
    val matchedTrackJson: String? = null
)

@Serializable
data class BackupTrackPoint(
    val rideId: Long,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val speedKmh: Float,
    val smoothedSpeedKmh: Float,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val heartRateBpm: Int? = null
)

@Serializable
data class BackupTrackPlay(
    val rideId: Long,
    val title: String,
    val artist: String,
    val album: String = "",
    val packageName: String = "",
    val startedAtMs: Long,
    val listenedSeconds: Int = 0,
    val latitude: Double? = null,
    val longitude: Double? = null
)

@Serializable
data class BackupMaintenanceItem(
    val name: String,
    val intervalKm: Double,
    val lastServiceOdometerKm: Double,
    val notifyThresholdKm: Double = 50.0,
    val notes: String = ""
)

@Serializable
data class BackupPrivacyZone(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 300.0,
    val trimStart: Boolean = true,
    val trimEnd: Boolean = true,
    val enabled: Boolean = true
)

@Serializable
data class VoltBackupPayload(
    val version: Int = 1,
    val exportedAtMs: Long = 0L,
    val profile: BackupProfile? = null,
    val rides: List<BackupRide> = emptyList(),
    val trackPoints: List<BackupTrackPoint> = emptyList(),
    val trackPlays: List<BackupTrackPlay> = emptyList(),
    val maintenanceItems: List<BackupMaintenanceItem> = emptyList(),
    val privacyZones: List<BackupPrivacyZone> = emptyList()
)

object VoltBackupManager {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun encodeBackup(payload: VoltBackupPayload): String =
        json.encodeToString(VoltBackupPayload.serializer(), payload)

    fun decodeBackup(rawJson: String): VoltBackupPayload =
        json.decodeFromString(VoltBackupPayload.serializer(), rawJson)

    suspend fun exportToJson(repo: VoltTrackRepository): String {
        val p = repo.getProfile()
        val rides = repo.getAllRidesOnce()
        val points = repo.getAllTrackPointsOnce()
        val plays = repo.getAllTrackPlaysOnce()
        val maintenance = repo.getAllMaintenanceOnce()
        val zones = repo.getAllPrivacyZonesOnce()

        val payload = VoltBackupPayload(
            version = 1,
            exportedAtMs = System.currentTimeMillis(),
            profile = BackupProfile(
                name = p.name,
                seriesCells = p.seriesCells,
                nominalVoltage = p.nominalVoltage,
                fullVoltage = p.fullVoltage,
                cutoffVoltage = p.cutoffVoltage,
                capacityWh = p.capacityWh,
                initialOdometerKm = p.initialOdometerKm,
                lastKnownVoltage = p.lastKnownVoltage,
                autoPauseEnabled = p.autoPauseEnabled,
                autoPauseDelaySec = p.autoPauseDelaySec,
                keepScreenOn = p.keepScreenOn,
                mapStyleId = p.mapStyleId,
                themeId = p.themeId,
                showBatteryMetrics = p.showBatteryMetrics,
                showDevMockButton = p.showDevMockButton,
                debugModeEnabled = p.debugModeEnabled,
                pinnedHudActions = p.pinnedHudActions,
                compactPinnedHud = p.compactPinnedHud,
                riderMarkerStyleId = p.riderMarkerStyleId,
                riderMarkerPulse = p.riderMarkerPulse,
                customMarkerPath = p.customMarkerPath,
                enableMotionEffects = p.enableMotionEffects,
                minTrackListenSec = p.minTrackListenSec,
                hrSensorAddress = p.hrSensorAddress,
                hrSensorName = p.hrSensorName,
                autoLaunchMiFitness = p.autoLaunchMiFitness,
                dashStyleId = p.dashStyleId,
                dashMaxSpeedKmh = p.dashMaxSpeedKmh,
                speedWarningKmh = p.speedWarningKmh,
                enable3dBuildings = p.enable3dBuildings,
                mapEngineId = p.mapEngineId,
                yandexMapKitApiKey = p.yandexMapKitApiKey,
                autoMapDayNight = p.autoMapDayNight,
                dayMapStyleId = p.dayMapStyleId,
                nightMapStyleId = p.nightMapStyleId,
                showTrafficLayer = p.showTrafficLayer,
                trafficProviderId = p.trafficProviderId,
                tomtomApiKey = p.tomtomApiKey,
                customTrafficTileUrl = p.customTrafficTileUrl,
                yandexWeatherApiKey = p.yandexWeatherApiKey,
                enableFestiveSnow = p.enableFestiveSnow,
                webhookUrl = p.webhookUrl,
                webhookWifiOnly = p.webhookWifiOnly
            ),
            rides = rides.map {
                BackupRide(
                    id = it.id,
                    startedAtMs = it.startedAtMs,
                    endedAtMs = it.endedAtMs,
                    isMock = it.isMock,
                    title = it.title,
                    notes = it.notes,
                    distanceMeters = it.distanceMeters,
                    totalDurationMs = it.totalDurationMs,
                    movingDurationMs = it.movingDurationMs,
                    totalAvgSpeedKmh = it.totalAvgSpeedKmh,
                    movingAvgSpeedKmh = it.movingAvgSpeedKmh,
                    maxSpeedKmh = it.maxSpeedKmh,
                    elevationGainMeters = it.elevationGainMeters,
                    elevationLossMeters = it.elevationLossMeters,
                    avgHeartRateBpm = it.avgHeartRateBpm,
                    maxHeartRateBpm = it.maxHeartRateBpm,
                    startVoltage = it.startVoltage,
                    endVoltage = it.endVoltage,
                    consumedWh = it.consumedWh,
                    whPerKm = it.whPerKm,
                    weatherTempC = it.weatherTempC,
                    weatherWindKmh = it.weatherWindKmh,
                    weatherWindDirDeg = it.weatherWindDirDeg,
                    weatherCode = it.weatherCode,
                    weatherLabel = it.weatherLabel,
                    webhookSent = it.webhookSent,
                    matchedTrackJson = it.matchedTrackJson
                )
            },
            trackPoints = points.map {
                BackupTrackPoint(
                    rideId = it.rideId,
                    timestampMs = it.timestampMs,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    altitudeMeters = it.altitudeMeters,
                    speedKmh = it.speedKmh,
                    smoothedSpeedKmh = it.smoothedSpeedKmh,
                    bearingDeg = it.bearingDeg,
                    accuracyMeters = it.accuracyMeters,
                    heartRateBpm = it.heartRateBpm
                )
            },
            trackPlays = plays.map {
                BackupTrackPlay(
                    rideId = it.rideId,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    packageName = it.packageName,
                    startedAtMs = it.startedAtMs,
                    listenedSeconds = it.listenedSeconds,
                    latitude = it.latitude,
                    longitude = it.longitude
                )
            },
            maintenanceItems = maintenance.map {
                BackupMaintenanceItem(
                    name = it.name,
                    intervalKm = it.intervalKm,
                    lastServiceOdometerKm = it.lastServiceOdometerKm,
                    notifyThresholdKm = it.notifyThresholdKm,
                    notes = it.notes
                )
            },
            privacyZones = zones.map {
                BackupPrivacyZone(
                    name = it.name,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    radiusMeters = it.radiusMeters,
                    trimStart = it.trimStart,
                    trimEnd = it.trimEnd,
                    enabled = it.enabled
                )
            }
        )
        return encodeBackup(payload)
    }

    suspend fun importFromJson(repo: VoltTrackRepository, rawJson: String): String {
        val payload = decodeBackup(rawJson)
        val profile = payload.profile?.let {
            ScooterProfileEntity(
                id = 1,
                name = it.name,
                seriesCells = it.seriesCells,
                nominalVoltage = it.nominalVoltage,
                fullVoltage = it.fullVoltage,
                cutoffVoltage = it.cutoffVoltage,
                capacityWh = it.capacityWh,
                initialOdometerKm = it.initialOdometerKm,
                lastKnownVoltage = it.lastKnownVoltage,
                autoPauseEnabled = it.autoPauseEnabled,
                autoPauseDelaySec = it.autoPauseDelaySec,
                keepScreenOn = it.keepScreenOn,
                mapStyleId = it.mapStyleId,
                accentId = it.themeId,
                themeId = it.themeId,
                showBatteryMetrics = it.showBatteryMetrics,
                showDevMockButton = it.showDevMockButton,
                debugModeEnabled = it.debugModeEnabled,
                pinnedHudActions = it.pinnedHudActions,
                compactPinnedHud = it.compactPinnedHud,
                riderMarkerStyleId = it.riderMarkerStyleId,
                riderMarkerPulse = it.riderMarkerPulse,
                customMarkerPath = it.customMarkerPath,
                enableMotionEffects = it.enableMotionEffects,
                minTrackListenSec = it.minTrackListenSec,
                hrSensorAddress = it.hrSensorAddress,
                hrSensorName = it.hrSensorName,
                autoLaunchMiFitness = it.autoLaunchMiFitness,
                dashStyleId = it.dashStyleId,
                dashMaxSpeedKmh = it.dashMaxSpeedKmh.coerceIn(25f, 120f),
                speedWarningKmh = it.speedWarningKmh.coerceIn(0f, 120f),
                enable3dBuildings = it.enable3dBuildings,
                mapEngineId = it.mapEngineId,
                yandexMapKitApiKey = it.yandexMapKitApiKey,
                autoMapDayNight = it.autoMapDayNight,
                dayMapStyleId = it.dayMapStyleId,
                nightMapStyleId = it.nightMapStyleId,
                showTrafficLayer = it.showTrafficLayer,
                trafficProviderId = it.trafficProviderId,
                tomtomApiKey = it.tomtomApiKey,
                customTrafficTileUrl = it.customTrafficTileUrl,
                yandexWeatherApiKey = it.yandexWeatherApiKey,
                enableFestiveSnow = it.enableFestiveSnow,
                webhookUrl = it.webhookUrl,
                webhookWifiOnly = it.webhookWifiOnly
            )
        }
        repo.restoreFullBackup(
            profile = profile,
            rides = payload.rides.map {
                RideEntity(
                    id = it.id,
                    startedAtMs = it.startedAtMs,
                    endedAtMs = it.endedAtMs,
                    isMock = it.isMock,
                    title = it.title,
                    notes = it.notes,
                    distanceMeters = it.distanceMeters,
                    totalDurationMs = it.totalDurationMs,
                    movingDurationMs = it.movingDurationMs,
                    totalAvgSpeedKmh = it.totalAvgSpeedKmh,
                    movingAvgSpeedKmh = it.movingAvgSpeedKmh,
                    maxSpeedKmh = it.maxSpeedKmh,
                    elevationGainMeters = it.elevationGainMeters,
                    elevationLossMeters = it.elevationLossMeters,
                    avgHeartRateBpm = it.avgHeartRateBpm,
                    maxHeartRateBpm = it.maxHeartRateBpm,
                    startVoltage = it.startVoltage,
                    endVoltage = it.endVoltage,
                    consumedWh = it.consumedWh,
                    whPerKm = it.whPerKm,
                    weatherTempC = it.weatherTempC,
                    weatherWindKmh = it.weatherWindKmh,
                    weatherWindDirDeg = it.weatherWindDirDeg,
                    weatherCode = it.weatherCode,
                    weatherLabel = it.weatherLabel,
                    webhookSent = it.webhookSent,
                    matchedTrackJson = it.matchedTrackJson
                )
            },
            trackPoints = payload.trackPoints.map {
                TrackPointEntity(
                    rideId = it.rideId,
                    timestampMs = it.timestampMs,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    altitudeMeters = it.altitudeMeters,
                    speedKmh = it.speedKmh,
                    smoothedSpeedKmh = it.smoothedSpeedKmh,
                    bearingDeg = it.bearingDeg,
                    accuracyMeters = it.accuracyMeters,
                    heartRateBpm = it.heartRateBpm
                )
            },
            trackPlays = payload.trackPlays.map {
                RideTrackPlayEntity(
                    rideId = it.rideId,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    packageName = it.packageName,
                    startedAtMs = it.startedAtMs,
                    listenedSeconds = it.listenedSeconds,
                    latitude = it.latitude,
                    longitude = it.longitude
                )
            },
            maintenanceItems = payload.maintenanceItems.map {
                MaintenanceItemEntity(
                    name = it.name,
                    intervalKm = it.intervalKm,
                    lastServiceOdometerKm = it.lastServiceOdometerKm,
                    notifyThresholdKm = it.notifyThresholdKm,
                    notes = it.notes
                )
            },
            privacyZones = payload.privacyZones.map {
                PrivacyZoneEntity(
                    name = it.name,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    radiusMeters = it.radiusMeters,
                    trimStart = it.trimStart,
                    trimEnd = it.trimEnd,
                    enabled = it.enabled
                )
            }
        )
        return "Восстановлено: ${payload.rides.size} поездок, ${payload.maintenanceItems.size} ТО, ${payload.privacyZones.size} зон"
    }
}
