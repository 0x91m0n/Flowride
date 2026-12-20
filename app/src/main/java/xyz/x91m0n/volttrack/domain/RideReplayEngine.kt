package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import xyz.x91m0n.volttrack.tracking.RideTelemetryEngine
import kotlin.math.roundToInt

data class ReplayFrame(
    val point: LiveTrackPoint,
    val fraction: Float,
    val distanceMeters: Double,
    val totalDistanceMeters: Double,
    val elapsedMs: Long,
    val totalDurationMs: Long,
    val accelMs2: Float
)

object RideReplayEngine {
    val SPEED_PRESETS: List<Float> = listOf(1f, 2f, 5f, 10f, 20f, 50f)

    fun totalDurationMs(points: List<LiveTrackPoint>): Long {
        if (points.size < 2) return 0L
        val span = points.last().timestampMs - points.first().timestampMs
        return if (span >= 1000L) span else (points.size - 1) * 1000L
    }

    fun cumulativeDistances(points: List<LiveTrackPoint>): DoubleArray {
        val dists = DoubleArray(points.size)
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            dists[i] = dists[i - 1] + SpeedGradientBuilder.haversineMeters(
                a.latitude, a.longitude, b.latitude, b.longitude
            )
        }
        return dists
    }

    fun sampleAtElapsed(
        points: List<LiveTrackPoint>,
        elapsedMs: Long,
        precomputedDistances: DoubleArray? = null
    ): ReplayFrame {
        if (points.isEmpty()) {
            return ReplayFrame(
                point = LiveTrackPoint(0L, 0.0, 0.0),
                fraction = 0f,
                distanceMeters = 0.0,
                totalDistanceMeters = 0.0,
                elapsedMs = 0L,
                totalDurationMs = 0L,
                accelMs2 = 0f
            )
        }
        if (points.size == 1) {
            return ReplayFrame(
                point = points.first(),
                fraction = 1f,
                distanceMeters = 0.0,
                totalDistanceMeters = 0.0,
                elapsedMs = 0L,
                totalDurationMs = 0L,
                accelMs2 = 0f
            )
        }

        val cumDist = precomputedDistances?.takeIf { it.size == points.size } ?: cumulativeDistances(points)
        val totalDist = cumDist.last()
        val totalDur = totalDurationMs(points).coerceAtLeast(1L)
        val clampedElapsed = elapsedMs.coerceIn(0L, totalDur)
        val startTs = points.first().timestampMs
        val hasRealTimestamps = (points.last().timestampMs - startTs) >= 1000L

        val segIdx: Int
        val t: Double

        if (hasRealTimestamps) {
            val targetTs = startTs + clampedElapsed
            var lo = 0
            var hi = points.lastIndex
            while (lo < hi - 1) {
                val mid = (lo + hi) ushr 1
                if (points[mid].timestampMs <= targetTs) lo = mid else hi = mid
            }
            segIdx = lo
            val span = (points[hi].timestampMs - points[lo].timestampMs).coerceAtLeast(1L)
            t = ((targetTs - points[lo].timestampMs).toDouble() / span.toDouble()).coerceIn(0.0, 1.0)
        } else {
            val rawPos = (clampedElapsed.toDouble() / totalDur.toDouble()) * points.lastIndex
            segIdx = rawPos.toInt().coerceIn(0, points.lastIndex - 1)
            t = (rawPos - segIdx).coerceIn(0.0, 1.0)
        }

        val p0 = points[segIdx]
        val p1 = points[segIdx + 1]
        val lat = p0.latitude + (p1.latitude - p0.latitude) * t
        val lng = p0.longitude + (p1.longitude - p0.longitude) * t
        val alt = p0.altitudeMeters + (p1.altitudeMeters - p0.altitudeMeters) * t
        val spd = (p0.speedKmh + (p1.speedKmh - p0.speedKmh) * t).toFloat()
        val smoothSpd = (p0.smoothedSpeedKmh + (p1.smoothedSpeedKmh - p0.smoothedSpeedKmh) * t).toFloat()
        val segMeters = cumDist[segIdx + 1] - cumDist[segIdx]
        val bearing = if (segMeters > 1.5) {
            RideTelemetryEngine.computeBearing(p0.latitude, p0.longitude, p1.latitude, p1.longitude)
        } else {
            val diff = shortestAngleDiff(p0.bearingDeg, p1.bearingDeg)
            ((p0.bearingDeg + diff * t.toFloat()) + 360f) % 360f
        }
        val hr = when {
            p0.heartRateBpm != null && p1.heartRateBpm != null ->
                (p0.heartRateBpm + (p1.heartRateBpm - p0.heartRateBpm) * t).roundToInt()
            else -> p0.heartRateBpm ?: p1.heartRateBpm
        }
        val dtSec = ((p1.timestampMs - p0.timestampMs) / 1000.0).coerceAtLeast(0.2)
        val accelMs2 = (((p1.smoothedSpeedKmh - p0.smoothedSpeedKmh) / 3.6f) / dtSec.toFloat()).coerceIn(-5f, 5f)
        val ts = (p0.timestampMs + ((p1.timestampMs - p0.timestampMs) * t).toLong())
        val distNow = cumDist[segIdx] + segMeters * t

        return ReplayFrame(
            point = LiveTrackPoint(
                timestampMs = ts,
                latitude = lat,
                longitude = lng,
                altitudeMeters = alt,
                speedKmh = spd,
                smoothedSpeedKmh = smoothSpd,
                bearingDeg = bearing,
                accuracyMeters = p0.accuracyMeters,
                heartRateBpm = hr
            ),
            fraction = (clampedElapsed.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f),
            distanceMeters = distNow,
            totalDistanceMeters = totalDist,
            elapsedMs = clampedElapsed,
            totalDurationMs = totalDur,
            accelMs2 = accelMs2
        )
    }

    private fun shortestAngleDiff(fromDeg: Float, toDeg: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }
}
