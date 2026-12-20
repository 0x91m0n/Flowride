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
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

object YandexWeatherClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class YandexResponse(
        val fact: YandexFact? = null,
        val forecasts: List<YandexForecast> = emptyList()
    )

    @Serializable
    private data class YandexFact(
        val temp: Double,
        @SerialName("feels_like") val feelsLike: Double? = null,
        val condition: String = "",
        @SerialName("wind_speed") val windSpeed: Double = 0.0,
        @SerialName("wind_gust") val windGust: Double? = null,
        @SerialName("wind_dir") val windDir: String = "c",
        @SerialName("pressure_mm") val pressureMm: Double? = null,
        val humidity: Int? = null,
        @SerialName("prec_type") val precType: Int = 0,
        @SerialName("prec_strength") val precStrength: Double = 0.0
    )

    @Serializable
    private data class YandexForecast(
        val sunrise: String? = null,
        val sunset: String? = null,
        val hours: List<YandexHour> = emptyList()
    )

    @Serializable
    private data class YandexHour(
        val hour: String = "0",
        val temp: Double = 0.0,
        @SerialName("wind_speed") val windSpeed: Double = 0.0,
        @SerialName("prec_prob") val precProb: Int = 0,
        val condition: String = ""
    )

    suspend fun fetch(lat: Double, lng: Double, apiKey: String): WeatherSnapshot? = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return@withContext null

        val url = String.format(
            Locale.US,
            "https://api.weather.yandex.ru/v2/forecast?lat=%.4f&lon=%.4f&lang=ru_RU&limit=1&hours=true",
            lat,
            lng
        )
        runCatching {
            val req = Request.Builder()
                .url(url)
                .header("X-Yandex-Weather-Key", cleanKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val parsed = json.decodeFromString(YandexResponse.serializer(), body)
                val f = parsed.fact ?: return@runCatching null
                val today = parsed.forecasts.firstOrNull()
                val curHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val hourly = today?.hours.orEmpty()
                    .filter { (it.hour.toIntOrNull() ?: -1) > curHour }
                    .take(6)
                    .map { hr ->
                        HourlyWeatherPoint(
                            hourLabel = String.format(Locale.US, "%02d:00", hr.hour.toIntOrNull() ?: 0),
                            tempC = hr.temp,
                            precipProbPercent = hr.precProb,
                            windKmh = hr.windSpeed * 3.6,
                            weatherCode = conditionToWmo(hr.condition)
                        )
                    }

                WeatherSnapshot(
                    tempC = f.temp,
                    windSpeedKmh = f.windSpeed * 3.6,
                    windDirectionDeg = dirToDegrees(f.windDir),
                    weatherCode = conditionToWmo(f.condition),
                    label = conditionToRuLabel(f.condition),
                    apparentTempC = f.feelsLike,
                    humidityPercent = f.humidity,
                    pressureHpa = f.pressureMm?.let { it / 0.750062 },
                    windGustsKmh = f.windGust?.let { it * 3.6 },
                    sunriseLabel = today?.sunrise,
                    sunsetLabel = today?.sunset,
                    sourceName = "Яндекс Погода (Meteum)",
                    fetchedAtMs = System.currentTimeMillis(),
                    hourlyForecast = hourly
                )
            }
        }.getOrNull()
    }

    private fun dirToDegrees(dir: String): Double = when (dir.lowercase(Locale.US)) {
        "n" -> 0.0
        "ne" -> 45.0
        "e" -> 90.0
        "se" -> 135.0
        "s" -> 180.0
        "sw" -> 225.0
        "w" -> 270.0
        "nw" -> 315.0
        else -> 0.0
    }

    private fun conditionToWmo(cond: String): Int = when (cond.lowercase(Locale.US)) {
        "clear" -> 0
        "partly-cloudy" -> 2
        "cloudy", "overcast" -> 3
        "light-rain" -> 61
        "rain", "moderate-rain" -> 63
        "heavy-rain", "continuous-heavy-rain", "showers" -> 65
        "wet-snow" -> 66
        "light-snow" -> 71
        "snow" -> 73
        "snow-showers", "hail" -> 85
        "thunderstorm", "thunderstorm-with-rain", "thunderstorm-with-hail" -> 95
        "drizzle" -> 51
        else -> 3
    }

    private fun conditionToRuLabel(cond: String): String = when (cond.lowercase(Locale.US)) {
        "clear" -> "Ясно"
        "partly-cloudy" -> "Малооблачно"
        "cloudy" -> "Облачно"
        "overcast" -> "Пасмурно"
        "drizzle" -> "Морось"
        "light-rain" -> "Небольшой дождь"
        "rain", "moderate-rain" -> "Дождь"
        "heavy-rain", "continuous-heavy-rain" -> "Сильный дождь"
        "showers" -> "Ливень"
        "wet-snow" -> "Мокрый снег"
        "light-snow" -> "Небольшой снег"
        "snow" -> "Снег"
        "snow-showers" -> "Снегопад"
        "hail" -> "Град"
        "thunderstorm", "thunderstorm-with-rain", "thunderstorm-with-hail" -> "Гроза"
        else -> "Облачно"
    }
}
