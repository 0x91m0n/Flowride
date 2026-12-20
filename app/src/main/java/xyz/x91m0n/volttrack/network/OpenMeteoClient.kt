package xyz.x91m0n.volttrack.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import xyz.x91m0n.volttrack.domain.model.HourlyWeatherPoint
import xyz.x91m0n.volttrack.domain.model.WeatherSnapshot
import java.util.Locale
import java.util.concurrent.TimeUnit

object OpenMeteoClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class OpenMeteoResponse(
        val current: CurrentWeather? = null,
        val hourly: HourlyWeather? = null,
        val daily: DailyWeather? = null
    )

    @Serializable
    private data class CurrentWeather(
        val time: String = "",
        @SerialName("temperature_2m") val temperature2m: Double,
        @SerialName("apparent_temperature") val apparentTemperature: Double? = null,
        @SerialName("relative_humidity_2m") val relativeHumidity2m: Int? = null,
        @SerialName("dew_point_2m") val dewPoint2m: Double? = null,
        @SerialName("precipitation") val precipitation: Double? = null,
        @SerialName("snowfall") val snowfall: Double? = null,
        @SerialName("wind_speed_10m") val windSpeed10m: Double,
        @SerialName("wind_gusts_10m") val windGusts10m: Double? = null,
        @SerialName("wind_direction_10m") val windDirection10m: Double,
        @SerialName("weather_code") val weatherCode: Int,
        @SerialName("visibility") val visibility: Double? = null,
        @SerialName("surface_pressure") val surfacePressure: Double? = null
    )

    @Serializable
    private data class HourlyWeather(
        val time: List<String> = emptyList(),
        @SerialName("temperature_2m") val temperature2m: List<Double> = emptyList(),
        @SerialName("precipitation_probability") val precipProb: List<Int> = emptyList(),
        @SerialName("wind_speed_10m") val windSpeed10m: List<Double> = emptyList(),
        @SerialName("weather_code") val weatherCode: List<Int> = emptyList(),
        @SerialName("snow_depth") val snowDepth: List<Double?> = emptyList(),
        @SerialName("snowfall") val snowfall: List<Double?> = emptyList(),
        @SerialName("precipitation") val precipitation: List<Double?> = emptyList(),
        @SerialName("soil_temperature_0cm") val soilTemperature0cm: List<Double?> = emptyList()
    )

    @Serializable
    private data class DailyWeather(
        val sunrise: List<String> = emptyList(),
        val sunset: List<String> = emptyList()
    )

    suspend fun fetchCurrentWeather(lat: Double, lng: Double): WeatherSnapshot? = withContext(Dispatchers.IO) {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation,snowfall,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m,visibility,surface_pressure" +
                "&hourly=temperature_2m,precipitation_probability,weather_code,wind_speed_10m,snow_depth,snowfall,precipitation,soil_temperature_0cm" +
                "&daily=sunrise,sunset&past_days=1&forecast_days=2&timezone=auto&wind_speed_unit=kmh",
            lat,
            lng
        )
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val parsed = json.decodeFromString(OpenMeteoResponse.serializer(), body)
                val c = parsed.current ?: return@runCatching null
                val h = parsed.hourly

                // Locate hourly index matching current.time ("YYYY-MM-DDTHH") because past_days=1 shifts index 0 to yesterday!
                val curPrefix = c.time.take(13)
                val curIdx = if (h != null && h.time.isNotEmpty()) {
                    val exact = if (curPrefix.length == 13) {
                        h.time.indexOfFirst { it.startsWith(curPrefix) }
                    } else -1
                    if (exact >= 0) exact else (h.time.size / 3).coerceIn(0, h.time.lastIndex)
                } else 0

                // Open-Meteo snow_depth is in METERS -> convert to cm
                val snowDepthCm = if (h != null) {
                    ((h.snowDepth.getOrNull(curIdx) ?: 0.0) * 100.0).coerceAtLeast(0.0)
                } else 0.0

                val windowStart = (curIdx - 23).coerceAtLeast(0)
                val snowfall24hCm = if (h != null && h.snowfall.isNotEmpty()) {
                    (windowStart..minOf(curIdx, h.snowfall.lastIndex)).sumOf { h.snowfall[it] ?: 0.0 }
                } else 0.0

                val surfaceTempC = h?.soilTemperature0cm?.getOrNull(curIdx)

                val hadFreezeThaw24h = if (h != null && h.temperature2m.isNotEmpty()) {
                    val hiIdx = minOf(curIdx, h.temperature2m.lastIndex)
                    val temps = (windowStart..hiIdx).map { h.temperature2m[it] }
                    val maxT = temps.maxOrNull() ?: c.temperature2m
                    val minT = temps.minOrNull() ?: c.temperature2m
                    val hadPrecip24h = (windowStart..minOf(curIdx, h.precipitation.lastIndex.coerceAtLeast(0)))
                        .any { (h.precipitation.getOrNull(it) ?: 0.0) > 0.1 }
                    maxT > 0.5 && (minT <= 0.5 || c.temperature2m <= 0.5) &&
                        (hadPrecip24h || snowDepthCm >= 0.5 || snowfall24hCm >= 0.2)
                } else false

                val forecast = if (h != null && h.time.isNotEmpty()) {
                    val startFuture = (curIdx + 1).coerceAtMost(h.time.size)
                    val endFuture = minOf(startFuture + 6, h.time.size, h.temperature2m.size)
                    (startFuture until endFuture).map { idx ->
                        val rawTime = h.time[idx]
                        val hhmm = if (rawTime.contains("T")) rawTime.substringAfter("T").take(5) else rawTime.take(5)
                        HourlyWeatherPoint(
                            hourLabel = hhmm,
                            tempC = h.temperature2m[idx],
                            precipProbPercent = h.precipProb.getOrNull(idx) ?: 0,
                            windKmh = h.windSpeed10m.getOrNull(idx) ?: 0.0,
                            weatherCode = h.weatherCode.getOrNull(idx) ?: 0
                        )
                    }
                } else emptyList()

                // With past_days=1, daily[1] is today; fall back to lastOrNull if shorter
                val dailySunrise = parsed.daily?.sunrise?.let { it.getOrNull(1) ?: it.lastOrNull() }
                val dailySunset = parsed.daily?.sunset?.let { it.getOrNull(1) ?: it.lastOrNull() }
                val sunriseLabel = dailySunrise?.substringAfter("T")?.take(5)
                val sunsetLabel = dailySunset?.substringAfter("T")?.take(5)

                WeatherSnapshot(
                    tempC = c.temperature2m,
                    windSpeedKmh = c.windSpeed10m,
                    windDirectionDeg = c.windDirection10m,
                    weatherCode = c.weatherCode,
                    label = describeWmoCode(c.weatherCode),
                    apparentTempC = c.apparentTemperature,
                    humidityPercent = c.relativeHumidity2m,
                    dewPointC = c.dewPoint2m,
                    precipitationMm = c.precipitation ?: 0.0,
                    snowfallCm = c.snowfall ?: 0.0,
                    snowDepthCm = snowDepthCm,
                    snowfall24hCm = snowfall24hCm,
                    surfaceTempC = surfaceTempC,
                    hadFreezeThaw24h = hadFreezeThaw24h,
                    sunriseLabel = sunriseLabel,
                    sunsetLabel = sunsetLabel,
                    sourceName = "Open-Meteo (ECMWF/ICON)",
                    windGustsKmh = c.windGusts10m,
                    visibilityMeters = c.visibility,
                    pressureHpa = c.surfacePressure,
                    fetchedAtMs = System.currentTimeMillis(),
                    hourlyForecast = forecast
                )
            }
        }.getOrNull()
    }

    fun describeWmoCode(code: Int): String = when (code) {
        0 -> "Ясно"
        1, 2 -> "Малооблачно"
        3 -> "Пасмурно"
        45, 48 -> "Туман"
        51, 53, 55, 56, 57 -> "Морось"
        61, 63, 65, 66, 67 -> "Дождь"
        71, 73, 75, 77 -> "Снег"
        80, 81, 82 -> "Ливень"
        85, 86 -> "Снегопад"
        95, 96, 99 -> "Гроза"
        else -> "Облачно"
    }
}
