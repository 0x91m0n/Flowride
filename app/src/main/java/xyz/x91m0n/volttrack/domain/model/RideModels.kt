package xyz.x91m0n.volttrack.domain.model

import kotlinx.serialization.Serializable

enum class CameraMode(val label: String) {
    FREE("Свободно"),
    FOLLOW("Слежение"),
    COURSE_UP("По курсу")
}

enum class TrackingStatus {
    IDLE,
    RECORDING,
    PAUSED,
    AUTO_PAUSED
}

@Serializable
data class LiveTrackPoint(
    val timestampMs: Long,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double = 0.0,
    val speedKmh: Float = 0f,
    val smoothedSpeedKmh: Float = 0f,
    val bearingDeg: Float = 0f,
    val accuracyMeters: Float = 5f,
    val heartRateBpm: Int? = null,
    val roughnessRms: Float? = null,
    val leanAngleDeg: Float? = null,
    val peakShockG: Float? = null
)

data class LiveTelemetryState(
    val status: TrackingStatus = TrackingStatus.IDLE,
    val isMockMode: Boolean = false,
    val currentSpeedKmh: Float = 0f,
    val maxSpeedKmh: Float = 0f,
    val totalAvgSpeedKmh: Float = 0f,
    val movingAvgSpeedKmh: Float = 0f,
    val distanceMeters: Double = 0.0,
    val currentAltitudeMeters: Double? = null,
    val elevationGainMeters: Double = 0.0,
    val elevationLossMeters: Double = 0.0,
    val currentGradePercent: Float = 0f,
    val currentAccelMs2: Float = 0f,
    val currentHeartRateBpm: Int? = null,
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val totalDurationMs: Long = 0L,
    val movingDurationMs: Long = 0L,
    val currentAccuracyMeters: Float? = null,
    val currentPosition: LiveTrackPoint? = null,
    val trackPoints: List<LiveTrackPoint> = emptyList(),
    val speedHistory: List<Float> = emptyList(),
    val altitudeHistory: List<Float> = emptyList(),
    val heartRateHistory: List<Int> = emptyList(),
    val startVoltage: Double? = null,
    val weatherTempC: Double? = null,
    val weatherWindKmh: Double? = null,
    val weatherWindDirDeg: Double? = null,
    val weatherCode: Int? = null,
    val weatherLabel: String? = null,
    val weatherSnapshot: WeatherSnapshot? = null,
    val forwardG: Float = 0f,
    val lateralG: Float = 0f,
    val leanAngleDeg: Float = 0f,
    val roadRoughnessRms: Float = 0f,
    val roadQualityLabel: String = "—",
    val peakShockG: Float = 0f,
    val impactCount: Int = 0,
    val hasBarometer: Boolean = false,
    val baroPressureHpa: Float? = null,
    val phoneMountMode: String = "pocket",
    val isMountCalibrated: Boolean = false,
    val isInFreezeZone: Boolean = false,
    val activeFreezeZoneName: String? = null,
    val gpsSpoofSuspected: Boolean = false,
    val gpsSpoofJumpKm: Double? = null,
    val gnssSatellitesUsed: Int? = null
)

data class HourlyWeatherPoint(
    val hourLabel: String,
    val tempC: Double,
    val precipProbPercent: Int,
    val windKmh: Double,
    val weatherCode: Int
)

data class WeatherSnapshot(
    val tempC: Double,
    val windSpeedKmh: Double,
    val windDirectionDeg: Double,
    val weatherCode: Int,
    val label: String,
    val apparentTempC: Double? = null,
    val humidityPercent: Int? = null,
    val dewPointC: Double? = null,
    val precipitationMm: Double = 0.0,
    val snowfallCm: Double = 0.0,
    val snowDepthCm: Double = 0.0,
    val snowfall24hCm: Double = 0.0,
    val surfaceTempC: Double? = null,
    val hadFreezeThaw24h: Boolean = false,
    val sunriseLabel: String? = null,
    val sunsetLabel: String? = null,
    val sourceName: String = "Open-Meteo (ECMWF/ICON)",
    val windGustsKmh: Double? = null,
    val visibilityMeters: Double? = null,
    val pressureHpa: Double? = null,
    val fetchedAtMs: Long = System.currentTimeMillis(),
    val hourlyForecast: List<HourlyWeatherPoint> = emptyList()
)

enum class AppTab(val label: String) {
    TELEMETRY("Телеметрия"),
    HISTORY("Поездки"),
    MAINTENANCE("ТО"),
    SETTINGS("Настройки")
}
