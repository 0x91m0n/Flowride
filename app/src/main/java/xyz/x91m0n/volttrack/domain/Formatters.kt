package xyz.x91m0n.volttrack.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object Formatters {
    fun speedKmh(speed: Float): String {
        val clamped = if (speed.isNaN() || speed < 0f) 0f else speed
        return String.format(Locale.US, "%.1f", clamped)
    }

    fun speedInt(speed: Float): String {
        val clamped = if (speed.isNaN() || speed < 0f) 0f else speed
        return clamped.roundToInt().toString()
    }

    fun distanceKm(meters: Double): String {
        val km = (meters / 1000.0).coerceAtLeast(0.0)
        return String.format(Locale.US, "%.2f", km)
    }

    fun distanceCompact(meters: Double): String {
        return if (meters < 1000.0) {
            "${meters.roundToInt()} м"
        } else {
            String.format(Locale.US, "%.2f км", meters / 1000.0)
        }
    }

    fun durationHms(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun voltage(v: Double?): String {
        return if (v == null || v.isNaN()) "--.- V" else String.format(Locale.US, "%.1f V", v)
    }

    fun whPerKm(whPerKm: Double?): String {
        return if (whPerKm == null || whPerKm.isNaN() || whPerKm.isInfinite()) {
            "—"
        } else {
            String.format(Locale.US, "%.1f Вт·ч/км", whPerKm)
        }
    }

    fun dateTimeShort(epochMs: Long): String {
        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("ru"))
        return fmt.format(Date(epochMs))
    }

    fun timeOfDayHms(epochMs: Long): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return fmt.format(Date(epochMs))
    }

    fun durationSecCompact(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        val m = s / 60
        val rem = s % 60
        return String.format(Locale.US, "%d:%02d", m, rem)
    }

    fun isoTimestamp(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(epochMs))
    }
}
