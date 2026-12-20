package xyz.x91m0n.volttrack.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

data class SolarInfo(
    val isDaylight: Boolean,
    val sunriseLabel: String,
    val sunsetLabel: String
)

/**
 * Pure offline astronomical sunrise/sunset calculator (NOAA approximation).
 * Handles high northern latitudes (e.g., Tyumen 57°N) and polar day/night edge cases safely.
 */
object SolarTimeHelper {

    fun computeSolarInfo(
        latitude: Double,
        longitude: Double,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): SolarInfo {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val currentMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val tzOffsetHours = timeZone.getOffset(nowMs) / 3_600_000.0

        val lat = latitude.coerceIn(-89.0, 89.0)
        val latRad = lat * PI / 180.0

        // Fractional year (radians)
        val gamma = 2.0 * PI / 365.0 * (dayOfYear - 1 + (currentMinutes / 60.0 - 12.0) / 24.0)

        // Equation of time (minutes)
        val eqTime = 229.18 * (
            0.000075 +
                0.001868 * cos(gamma) -
                0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) -
                0.040849 * sin(2 * gamma)
            )

        // Solar declination (radians)
        val decl = 0.006918 -
            0.399912 * cos(gamma) +
            0.070257 * sin(gamma) -
            0.006758 * cos(2 * gamma) +
            0.000907 * sin(2 * gamma) -
            0.002697 * cos(3 * gamma) +
            0.00148 * sin(3 * gamma)

        // Civil-like zenith angle (90.833 deg accounts for solar radius + atmospheric refraction)
        val zenithRad = 90.833 * PI / 180.0
        val cosHa = (cos(zenithRad) / (cos(latRad) * cos(decl))) - (tan(latRad) * tan(decl))

        // Polar edge cases
        if (cosHa > 1.0) {
            return SolarInfo(isDaylight = false, sunriseLabel = "—", sunsetLabel = "—")
        }
        if (cosHa < -1.0) {
            return SolarInfo(isDaylight = true, sunriseLabel = "—", sunsetLabel = "—")
        }

        val haDeg = acos(cosHa) * 180.0 / PI
        val sunriseUtcMin = 720.0 - 4.0 * (longitude + haDeg) - eqTime
        val sunsetUtcMin = 720.0 - 4.0 * (longitude - haDeg) - eqTime

        val sunriseLocal = normalizeMinutes(sunriseUtcMin + tzOffsetHours * 60.0)
        val sunsetLocal = normalizeMinutes(sunsetUtcMin + tzOffsetHours * 60.0)

        val isDay = if (sunriseLocal <= sunsetLocal) {
            currentMinutes in sunriseLocal until sunsetLocal
        } else {
            currentMinutes >= sunriseLocal || currentMinutes < sunsetLocal
        }

        return SolarInfo(
            isDaylight = isDay,
            sunriseLabel = formatMinutes(sunriseLocal),
            sunsetLabel = formatMinutes(sunsetLocal)
        )
    }

    private fun normalizeMinutes(raw: Double): Int {
        val mod = ((floor(raw).toInt() % 1440) + 1440) % 1440
        return mod
    }

    private fun formatMinutes(minutes: Int): String {
        val h = (minutes / 60).coerceIn(0, 23)
        val m = (minutes % 60).coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", h, m)
    }
}
