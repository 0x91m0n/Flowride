package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.RoadSafetyAnalyzer
import xyz.x91m0n.volttrack.domain.RoadSurfaceLevel
import xyz.x91m0n.volttrack.domain.model.WeatherSnapshot

class RoadSafetyAnalyzerTest {

    @Test
    fun detectsBlackIceWhenFreezingRainOrFreezeThaw() {
        val freezingRain = WeatherSnapshot(
            tempC = -1.0,
            windSpeedKmh = 10.0,
            windDirectionDeg = 0.0,
            weatherCode = 66,
            label = "Дождь",
            humidityPercent = 90,
            dewPointC = -1.5,
            precipitationMm = 1.2
        )
        val res = RoadSafetyAnalyzer.analyze(freezingRain)
        assertEquals(RoadSurfaceLevel.BLACK_ICE, res.level)
        assertTrue(res.batteryColdWarning)
        assertTrue(res.measuredFactors.contains("90%"))
        assertTrue(res.measuredFactors.contains("1.2"))
        assertTrue(res.maintenanceNote.isNotBlank())

        val freezeThaw = WeatherSnapshot(
            tempC = -3.0,
            windSpeedKmh = 8.0,
            windDirectionDeg = 180.0,
            weatherCode = 3,
            label = "Пасмурно",
            snowDepthCm = 5.0,
            hadFreezeThaw24h = true
        )
        val ftRes = RoadSafetyAnalyzer.analyze(freezeThaw)
        assertEquals(RoadSurfaceLevel.BLACK_ICE, ftRes.level)
        assertTrue(ftRes.measuredFactors.contains("переход через 0°C"))
        assertTrue(ftRes.measuredFactors.contains("покров 5 см"))
    }

    @Test
    fun detectsSlipperyWinterWithSnowDepthAndDrySummerConditions() {
        val snow = WeatherSnapshot(
            tempC = -8.0,
            windSpeedKmh = 8.0,
            windDirectionDeg = 90.0,
            weatherCode = 3,
            label = "Пасмурно",
            snowDepthCm = 6.0,
            snowfall24hCm = 3.2
        )
        val snowRes = RoadSafetyAnalyzer.analyze(snow)
        assertEquals(RoadSurfaceLevel.SLIPPERY, snowRes.level)
        assertTrue(snowRes.summary.contains("6 см"))
        assertTrue(snowRes.summary.contains("реагент"))
        assertTrue(snowRes.measuredFactors.contains("+3.2 см"))
        assertFalse(snowRes.tips.any { it.contains("обоими тормозами и рекуперацией") })
        assertTrue(snowRes.tips.any { it.contains("отключите или минимизируйте рекуперацию") })

        val deepFreeze = snow.copy(tempC = -20.0)
        val deepFreezeRes = RoadSafetyAnalyzer.analyze(deepFreeze)
        assertFalse(deepFreezeRes.tips.any { it.contains("обоими тормозами и рекуперацией") })
        assertTrue(deepFreezeRes.tips.any { it.contains("отключите или минимизируйте рекуперацию") })

        val dry = WeatherSnapshot(
            tempC = 22.0,
            windSpeedKmh = 8.0,
            windDirectionDeg = 180.0,
            weatherCode = 0,
            label = "Ясно",
            humidityPercent = 45,
            dewPointC = 10.0
        )
        val dryRes = RoadSafetyAnalyzer.analyze(dry)
        assertEquals(RoadSurfaceLevel.DRY, dryRes.level)
        assertFalse(dryRes.batteryColdWarning)
        assertTrue(dryRes.measuredFactors.contains("22°C"))
    }

    @Test
    fun detectsHighWindAndCompassDirection() {
        val windy = WeatherSnapshot(
            tempC = 14.0,
            windSpeedKmh = 28.0,
            windGustsKmh = 44.0,
            windDirectionDeg = 225.0,
            weatherCode = 3,
            label = "Пасмурно"
        )
        assertEquals(RoadSurfaceLevel.HIGH_WIND, RoadSafetyAnalyzer.analyze(windy).level)
        assertEquals("ЮЗ", RoadSafetyAnalyzer.windDirectionLabel(225.0))
        assertEquals("С", RoadSafetyAnalyzer.windDirectionLabel(359.0))
    }
}
