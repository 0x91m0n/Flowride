package xyz.x91m0n.volttrack.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "rides")
data class RideEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
    val matchedTrackJson: String? = null,
    val avgRoughnessRms: Float? = null,
    val maxShockG: Float? = null,
    val impactCount: Int = 0,
    val maxLeanAngleDeg: Float? = null
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["rideId", "timestampMs"])]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rideId: Long,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val speedKmh: Float,
    val smoothedSpeedKmh: Float,
    val bearingDeg: Float,
    val accuracyMeters: Float,
    val heartRateBpm: Int? = null,
    val roughnessRms: Float? = null,
    val leanAngleDeg: Float? = null,
    val peakShockG: Float? = null
)

@Entity(tableName = "maintenance_items")
data class MaintenanceItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val intervalKm: Double,
    val lastServiceOdometerKm: Double,
    val notifyThresholdKm: Double = 50.0,
    val notes: String = ""
)

@Entity(tableName = "scooter_profile")
data class ScooterProfileEntity(
    @PrimaryKey val id: Int = 1,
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
    val accentId: String = "slate",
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
    val webhookWifiOnly: Boolean = true,
    val phoneMountMode: String = "pocket",
    val roughnessCalibrationScale: Float = 1.0f,
    val roughnessCalibrated: Boolean = false,
    val heatmapStyleMode: String = "thermal",
    val graphicsPresetId: String = "balanced",
    val buildings3dMinZoom: Float = 13.5f,
    val showHouseNumbers: Boolean = true,
    val hidePrivacyZonesOnMap: Boolean = false,
    val crashDetectionEnabled: Boolean = true,
    val crashDetectionSensitivity: String = "medium"
)

@Entity(
    tableName = "ride_track_plays",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["rideId", "startedAtMs"])]
)
data class RideTrackPlayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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

@Entity(tableName = "privacy_zones")
data class PrivacyZoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 300.0,
    val trimStart: Boolean = true,
    val trimEnd: Boolean = true,
    val enabled: Boolean = true
)

@Entity(tableName = "freeze_zones")
data class FreezeZoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = 45.0,
    val enabled: Boolean = true
)

@Entity(
    tableName = "ride_incidents",
    foreignKeys = [
        ForeignKey(
            entity = RideEntity::class,
            parentColumns = ["id"],
            childColumns = ["rideId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["rideId", "timestampMs"])]
)
data class RideIncidentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rideId: Long? = null,
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val type: String,
    val severity: Int = 2,
    val peakG: Float? = null,
    val speedBeforeKmh: Float? = null,
    val speedAfterKmh: Float? = null,
    val isAutoDetected: Boolean = false,
    val confirmed: Boolean = true,
    val notes: String = ""
)
