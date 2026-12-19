package xyz.x91m0n.volttrack.map

import android.graphics.Color
import org.maplibre.android.style.expressions.Expression
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class GradientStopData(
    val progress: Double,
    val colorInt: Int
)

object SpeedGradientBuilder {
    private const val MAX_STOPS = 64
    private const val MIN_PROGRESS_DELTA = 1e-4

    private const val COLOR_CYAN = 0xFF00E5FF.toInt()
    private const val COLOR_LIME = 0xFFC6FF00.toInt()
    private const val COLOR_AMBER = 0xFFFFB300.toInt()
    private const val COLOR_RED = 0xFFFF3B30.toInt()

    fun speedToColorInt(speedKmh: Float): Int {
        val s = speedKmh.coerceIn(0f, 55f)
        return when {
            s <= 15f -> lerpColor(COLOR_CYAN, COLOR_LIME, s / 15f)
            s <= 28f -> lerpColor(COLOR_LIME, COLOR_AMBER, (s - 15f) / 13f)
            s <= 38f -> lerpColor(COLOR_AMBER, COLOR_RED, (s - 28f) / 10f)
            else -> COLOR_RED
        }
    }

    fun buildStopsData(points: List<LiveTrackPoint>): List<GradientStopData> {
        if (points.size < 2) {
            val fallbackColor = if (points.isEmpty()) COLOR_CYAN else speedToColorInt(points.first().smoothedSpeedKmh)
            return listOf(
                GradientStopData(0.0, fallbackColor),
                GradientStopData(1.0, fallbackColor)
            )
        }

        val cumDist = DoubleArray(points.size)
        var totalDist = 0.0
        for (i in 1 until points.size) {
            totalDist += haversineMeters(
                points[i - 1].latitude, points[i - 1].longitude,
                points[i].latitude, points[i].longitude
            )
            cumDist[i] = totalDist
        }

        if (totalDist < 0.5) {
            val c0 = speedToColorInt(points.first().smoothedSpeedKmh)
            val c1 = speedToColorInt(points.last().smoothedSpeedKmh)
            return listOf(
                GradientStopData(0.0, c0),
                GradientStopData(1.0, c1)
            )
        }

        val sampledIndices = LinkedHashSet<Int>()
        sampledIndices.add(0)
        if (points.size <= MAX_STOPS) {
            for (i in 1 until points.size - 1) {
                sampledIndices.add(i)
            }
        } else {
            val step = (points.size - 1).toDouble() / (MAX_STOPS - 1)
            for (k in 1 until MAX_STOPS - 1) {
                sampledIndices.add((k * step).roundToInt().coerceIn(1, points.size - 2))
            }
        }
        sampledIndices.add(points.size - 1)

        val result = mutableListOf<GradientStopData>()
        var lastProgress = -1.0
        for (idx in sampledIndices.sorted()) {
            val progress = (cumDist[idx] / totalDist).coerceIn(0.0, 1.0)
            val color = speedToColorInt(points[idx].smoothedSpeedKmh)
            if (result.isEmpty()) {
                result.add(GradientStopData(0.0, color))
                lastProgress = 0.0
            } else if (idx == points.size - 1) {
                if (1.0 - lastProgress < MIN_PROGRESS_DELTA) {
                    result[result.lastIndex] = GradientStopData(1.0, color)
                } else {
                    result.add(GradientStopData(1.0, color))
                }
            } else if (progress - lastProgress >= MIN_PROGRESS_DELTA && 1.0 - progress >= MIN_PROGRESS_DELTA) {
                result.add(GradientStopData(progress, color))
                lastProgress = progress
            }
        }

        if (result.size < 2) {
            val c = speedToColorInt(points.last().smoothedSpeedKmh)
            return listOf(GradientStopData(0.0, c), GradientStopData(1.0, c))
        }
        return result
    }

    fun buildExpression(points: List<LiveTrackPoint>): Expression {
        val stopsData = buildStopsData(points)
        val stops = stopsData.map { stop ->
            Expression.stop(stop.progress, Expression.color(stop.colorInt))
        }.toTypedArray()
        return Expression.interpolate(
            Expression.linear(),
            Expression.lineProgress(),
            *stops
        )
    }

    private fun lerpColor(start: Int, end: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val a0 = (start ushr 24) and 0xFF
        val r0 = (start ushr 16) and 0xFF
        val g0 = (start ushr 8) and 0xFF
        val b0 = start and 0xFF

        val a1 = (end ushr 24) and 0xFF
        val r1 = (end ushr 16) and 0xFF
        val g1 = (end ushr 8) and 0xFF
        val b1 = end and 0xFF

        val a = (a0 + (a1 - a0) * f).roundToInt() and 0xFF
        val r = (r0 + (r1 - r0) * f).roundToInt() and 0xFF
        val g = (g0 + (g1 - g0) * f).roundToInt() and 0xFF
        val b = (b0 + (b1 - b0) * f).roundToInt() and 0xFF
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }
}
