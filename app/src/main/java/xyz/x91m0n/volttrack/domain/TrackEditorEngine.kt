package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import xyz.x91m0n.volttrack.tracking.RideTelemetryEngine
import kotlin.math.cos
import kotlin.math.roundToInt

enum class TrackEditTool(val label: String) {
    CUT_RANGE("Вырезать"),
    MOVE_VERTEX("Двигать"),
    DELETE_NEAREST("Удалить"),
    ADD_AUTO("Добавить")
}

object TrackEditorEngine {

    /**
     * Inserts a new artificial GPS waypoint onto the closest segment [i, i+1] using
     * local flat-Earth projection. Returns updated list and inserted index.
     */
    fun insertWaypointAtBestSegment(
        points: List<LiveTrackPoint>,
        lat: Double,
        lng: Double
    ): Pair<List<LiveTrackPoint>, Int> {
        if (points.isEmpty()) {
            val single = LiveTrackPoint(
                timestampMs = System.currentTimeMillis(),
                latitude = lat,
                longitude = lng,
                accuracyMeters = 5f
            )
            return listOf(single) to 0
        }
        if (points.size == 1) {
            val first = points.first()
            val added = LiveTrackPoint(
                timestampMs = first.timestampMs + 1000L,
                latitude = lat,
                longitude = lng,
                altitudeMeters = first.altitudeMeters,
                speedKmh = first.speedKmh,
                smoothedSpeedKmh = first.smoothedSpeedKmh,
                bearingDeg = RideTelemetryEngine.computeBearing(first.latitude, first.longitude, lat, lng),
                accuracyMeters = 5f,
                heartRateBpm = first.heartRateBpm
            )
            return listOf(first, added) to 1
        }

        val metersPerDegLat = 111_132.0
        var bestSegIdx = 0
        var bestDistSq = Double.MAX_VALUE
        var bestT = 0.5

        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val midLatRad = Math.toRadians((a.latitude + b.latitude) * 0.5)
            val metersPerDegLng = metersPerDegLat * cos(midLatRad).coerceAtLeast(0.1)

            val ax = 0.0
            val ay = 0.0
            val bx = (b.longitude - a.longitude) * metersPerDegLng
            val by = (b.latitude - a.latitude) * metersPerDegLat
            val px = (lng - a.longitude) * metersPerDegLng
            val py = (lat - a.latitude) * metersPerDegLat

            val abLenSq = bx * bx + by * by
            val t = if (abLenSq > 1e-6) {
                (((px - ax) * bx + (py - ay) * by) / abLenSq).coerceIn(0.05, 0.95)
            } else {
                0.5
            }
            val projX = bx * t
            val projY = by * t
            val dx = px - projX
            val dy = py - projY
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestSegIdx = i
                bestT = t
            }
        }

        return insertInterpolatedBetween(points, bestSegIdx, bestT, lat, lng)
    }

    /**
     * Inserts a new waypoint right after [afterIndex] (or appends at the end if last index).
     * Ideal for manually tracing sequential points across a GPS dropout/courtyard.
     */
    fun insertWaypointAfterIndex(
        points: List<LiveTrackPoint>,
        afterIndex: Int,
        lat: Double,
        lng: Double
    ): Pair<List<LiveTrackPoint>, Int> {
        if (points.size < 2) return insertWaypointAtBestSegment(points, lat, lng)
        val safeIdx = afterIndex.coerceIn(0, points.lastIndex)
        if (safeIdx == points.lastIndex) {
            val last = points.last()
            val prev = points[safeIdx - 1]
            val segDist = SpeedGradientBuilder.haversineMeters(last.latitude, last.longitude, lat, lng)
            val estSpeedMs = (last.smoothedSpeedKmh / 3.6).coerceAtLeast(3.5)
            val dtMs = ((segDist / estSpeedMs) * 1000.0).toLong().coerceIn(500L, 60_000L)
            val brg = RideTelemetryEngine.computeBearing(last.latitude, last.longitude, lat, lng)
            val updatedLast = last.copy(bearingDeg = RideTelemetryEngine.computeBearing(prev.latitude, prev.longitude, last.latitude, last.longitude))
            val added = LiveTrackPoint(
                timestampMs = last.timestampMs + dtMs,
                latitude = lat,
                longitude = lng,
                altitudeMeters = last.altitudeMeters,
                speedKmh = last.speedKmh,
                smoothedSpeedKmh = last.smoothedSpeedKmh,
                bearingDeg = brg,
                accuracyMeters = 5f,
                heartRateBpm = last.heartRateBpm
            )
            val out = points.toMutableList()
            out[safeIdx] = updatedLast
            out.add(added)
            return out to out.lastIndex
        }
        return insertInterpolatedBetween(points, safeIdx, 0.5, lat, lng)
    }

    private fun insertInterpolatedBetween(
        points: List<LiveTrackPoint>,
        segIdx: Int,
        tRaw: Double,
        lat: Double,
        lng: Double
    ): Pair<List<LiveTrackPoint>, Int> {
        val a = points[segIdx]
        val b = points[segIdx + 1]
        val t = tRaw.coerceIn(0.05, 0.95)

        val interpTs = if (b.timestampMs > a.timestampMs + 1L) {
            (a.timestampMs + ((b.timestampMs - a.timestampMs) * t).toLong())
                .coerceIn(a.timestampMs + 1L, b.timestampMs - 1L)
        } else {
            a.timestampMs
        }
        val interpAlt = a.altitudeMeters + (b.altitudeMeters - a.altitudeMeters) * t
        // Use median speed of nearby clean neighbors so bad spikes don't tint inserted points
        val neighborSpeeds = ((segIdx - 2).coerceAtLeast(0)..(segIdx + 3).coerceAtMost(points.lastIndex))
            .map { points[it].smoothedSpeedKmh }
            .filter { it >= 0.5f }
            .sorted()
        val medianSpd = if (neighborSpeeds.isNotEmpty()) neighborSpeeds[neighborSpeeds.size / 2] else null
        val rawInterpSpd = (a.speedKmh + (b.speedKmh - a.speedKmh) * t).toFloat()
        val rawInterpSmoothed = (a.smoothedSpeedKmh + (b.smoothedSpeedKmh - a.smoothedSpeedKmh) * t).toFloat()
        val interpSpd = if (medianSpd != null && (rawInterpSpd > medianSpd * 1.9f || rawInterpSpd < 0.5f)) medianSpd else rawInterpSpd
        val interpSmoothed = if (medianSpd != null && (rawInterpSmoothed > medianSpd * 1.9f || rawInterpSmoothed < 0.5f)) medianSpd else rawInterpSmoothed
        val interpHr = when {
            a.heartRateBpm != null && b.heartRateBpm != null ->
                (a.heartRateBpm + (b.heartRateBpm - a.heartRateBpm) * t).roundToInt()
            else -> a.heartRateBpm ?: b.heartRateBpm
        }

        val bearingAtoNew = RideTelemetryEngine.computeBearing(a.latitude, a.longitude, lat, lng)
        val bearingNewToB = RideTelemetryEngine.computeBearing(lat, lng, b.latitude, b.longitude)

        val inserted = LiveTrackPoint(
            timestampMs = interpTs,
            latitude = lat,
            longitude = lng,
            altitudeMeters = interpAlt,
            speedKmh = interpSpd,
            smoothedSpeedKmh = interpSmoothed,
            bearingDeg = bearingNewToB,
            accuracyMeters = 5f,
            heartRateBpm = interpHr
        )

        val out = points.toMutableList()
        out[segIdx] = a.copy(bearingDeg = bearingAtoNew)
        out.add(segIdx + 1, inserted)
        return out to (segIdx + 1)
    }

    /**
     * Finds the vertex index closest to (lat, lng) within [maxRadiusMeters], or null if none in range.
     */
    fun findNearestVertexIndex(
        points: List<LiveTrackPoint>,
        lat: Double,
        lng: Double,
        maxRadiusMeters: Double = 35.0
    ): Int? {
        if (points.isEmpty()) return null
        var bestIdx = -1
        var bestDist = Double.MAX_VALUE
        for (i in points.indices) {
            val d = SpeedGradientBuilder.haversineMeters(lat, lng, points[i].latitude, points[i].longitude)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        return if (bestIdx >= 0 && bestDist <= maxRadiusMeters) bestIdx else null
    }

    /**
     * Removes all interior points strictly between `min(indexA, indexB)` and `max(indexA, indexB)`.
     * Preserves both endpoint vertices and guarantees at least 2 points remain.
     * Returns Pair(updatedPoints, removedCount).
     */
    fun cutRange(
        points: List<LiveTrackPoint>,
        indexA: Int,
        indexB: Int
    ): Pair<List<LiveTrackPoint>, Int> {
        if (points.size <= 2) return points to 0
        val lo = minOf(indexA, indexB).coerceIn(0, points.lastIndex)
        val hi = maxOf(indexA, indexB).coerceIn(0, points.lastIndex)
        if (hi - lo <= 1) return points to 0
        val out = ArrayList<LiveTrackPoint>(points.size - (hi - lo - 1))
        for (i in 0..lo) out.add(points[i])
        for (i in hi..points.lastIndex) out.add(points[i])
        return out to (hi - lo - 1)
    }

    /**
     * Moves vertex at [index] to ([newLat], [newLng]), updating adjacent bearings while
     * preserving exact speed, timestamp, altitude and heart-rate telemetry.
     */
    fun moveVertex(
        points: List<LiveTrackPoint>,
        index: Int,
        newLat: Double,
        newLng: Double
    ): List<LiveTrackPoint> {
        if (index !in points.indices) return points
        val out = points.toMutableList()
        val old = out[index]
        val nextBrg = if (index < out.lastIndex) {
            RideTelemetryEngine.computeBearing(newLat, newLng, out[index + 1].latitude, out[index + 1].longitude)
        } else old.bearingDeg
        out[index] = old.copy(latitude = newLat, longitude = newLng, bearingDeg = nextBrg)
        if (index > 0) {
            val prev = out[index - 1]
            out[index - 1] = prev.copy(
                bearingDeg = RideTelemetryEngine.computeBearing(prev.latitude, prev.longitude, newLat, newLng)
            )
        }
        return out
    }

    /**
     * Deletes the vertex closest to (lat, lng) within [maxRadiusMeters], keeping at least 2 points.
     */
    fun removeNearestPoint(
        points: List<LiveTrackPoint>,
        lat: Double,
        lng: Double,
        maxRadiusMeters: Double = 25.0
    ): Pair<List<LiveTrackPoint>, Boolean> {
        if (points.size <= 2) return points to false
        var bestIdx = -1
        var bestDist = Double.MAX_VALUE
        for (i in points.indices) {
            val pt = points[i]
            val d = SpeedGradientBuilder.haversineMeters(lat, lng, pt.latitude, pt.longitude)
            if (d < bestDist) {
                bestDist = d
                bestIdx = i
            }
        }
        if (bestIdx < 0 || bestDist > maxRadiusMeters) {
            return points to false
        }
        val out = points.toMutableList()
        out.removeAt(bestIdx)
        return out to true
    }

    /**
     * Inserts smoothly interpolated intermediate points along segments longer than [maxSegmentMeters]
     * so map speed-gradients and replay animation stay silky across bridged GPS gaps.
     */
    fun subdivideLongSegments(
        points: List<LiveTrackPoint>,
        maxSegmentMeters: Double = 35.0
    ): List<LiveTrackPoint> {
        if (points.size < 2) return points
        val out = ArrayList<LiveTrackPoint>(points.size)
        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            out.add(a)
            val dist = SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            if (dist > maxSegmentMeters) {
                val steps = (dist / maxSegmentMeters).toInt().coerceIn(2, 40)
                val brg = RideTelemetryEngine.computeBearing(a.latitude, a.longitude, b.latitude, b.longitude)
                for (s in 1 until steps) {
                    val t = s.toDouble() / steps.toDouble()
                    val ts = (a.timestampMs + ((b.timestampMs - a.timestampMs) * t).toLong())
                    val hr = if (a.heartRateBpm != null && b.heartRateBpm != null) {
                        (a.heartRateBpm + (b.heartRateBpm - a.heartRateBpm) * t).roundToInt()
                    } else a.heartRateBpm ?: b.heartRateBpm
                    out.add(
                        LiveTrackPoint(
                            timestampMs = ts,
                            latitude = a.latitude + (b.latitude - a.latitude) * t,
                            longitude = a.longitude + (b.longitude - a.longitude) * t,
                            altitudeMeters = a.altitudeMeters + (b.altitudeMeters - a.altitudeMeters) * t,
                            speedKmh = (a.speedKmh + (b.speedKmh - a.speedKmh) * t).toFloat(),
                            smoothedSpeedKmh = (a.smoothedSpeedKmh + (b.smoothedSpeedKmh - a.smoothedSpeedKmh) * t).toFloat(),
                            bearingDeg = brg,
                            accuracyMeters = 5f,
                            heartRateBpm = hr
                        )
                    )
                }
            }
        }
        out.add(points.last())
        return out
    }

    /**
     * Recomputes ride distance, elevation gain/loss, max/avg speeds from the edited track,
     * and clears stale matchedTrackJson so manual edits are always respected.
     */
    fun recomputeRideStats(ride: RideEntity, points: List<LiveTrackPoint>): RideEntity {
        if (points.size < 2) return ride.copy(matchedTrackJson = null)

        var dist = 0.0
        var gain = 0.0
        var loss = 0.0
        var maxSpd = 0f

        for (i in points.indices) {
            if (points[i].smoothedSpeedKmh > maxSpd) {
                maxSpd = points[i].smoothedSpeedKmh
            }
            if (i > 0) {
                val a = points[i - 1]
                val b = points[i]
                dist += SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
                val altDelta = b.altitudeMeters - a.altitudeMeters
                if (altDelta in 0.5..35.0) gain += altDelta
                else if (altDelta in -35.0..-0.5) loss += -altDelta
            }
        }

        val totalDur = ride.totalDurationMs.takeIf { it > 1000L }
            ?: (points.last().timestampMs - points.first().timestampMs).coerceAtLeast(1000L)
        val movingDur = ride.movingDurationMs.takeIf { it > 1000L } ?: totalDur
        val totalAvg = ((dist / 1000.0) / (totalDur / 3_600_000.0)).toFloat()
        val movingAvg = ((dist / 1000.0) / (movingDur / 3_600_000.0)).toFloat()

        return ride.copy(
            distanceMeters = dist,
            elevationGainMeters = gain,
            elevationLossMeters = loss,
            maxSpeedKmh = maxSpd,
            totalAvgSpeedKmh = totalAvg,
            movingAvgSpeedKmh = movingAvg,
            matchedTrackJson = null
        )
    }
}
