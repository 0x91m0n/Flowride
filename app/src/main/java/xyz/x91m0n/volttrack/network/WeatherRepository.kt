package xyz.x91m0n.volttrack.network

import xyz.x91m0n.volttrack.domain.model.WeatherSnapshot

object WeatherRepository {
    suspend fun fetchWeather(
        lat: Double,
        lng: Double,
        yandexApiKey: String
    ): WeatherSnapshot? {
        val openMeteo = OpenMeteoClient.fetchCurrentWeather(lat, lng)
        val cleanYandexKey = yandexApiKey.trim()
        if (cleanYandexKey.isEmpty()) {
            return openMeteo
        }

        val yandex = YandexWeatherClient.fetch(lat, lng, cleanYandexKey)
        if (yandex != null && openMeteo != null) {
            return yandex.copy(
                dewPointC = yandex.dewPointC ?: openMeteo.dewPointC,
                precipitationMm = if (yandex.precipitationMm > 0.0) yandex.precipitationMm else openMeteo.precipitationMm,
                snowfallCm = if (yandex.snowfallCm > 0.0) yandex.snowfallCm else openMeteo.snowfallCm,
                snowDepthCm = openMeteo.snowDepthCm,
                snowfall24hCm = openMeteo.snowfall24hCm,
                surfaceTempC = openMeteo.surfaceTempC,
                hadFreezeThaw24h = openMeteo.hadFreezeThaw24h,
                visibilityMeters = yandex.visibilityMeters ?: openMeteo.visibilityMeters,
                sunriseLabel = yandex.sunriseLabel ?: openMeteo.sunriseLabel,
                sunsetLabel = yandex.sunsetLabel ?: openMeteo.sunsetLabel,
                sourceName = "Яндекс Погода + Open-Meteo",
                hourlyForecast = yandex.hourlyForecast.ifEmpty { openMeteo.hourlyForecast }
            )
        }
        return yandex ?: openMeteo
    }
}
