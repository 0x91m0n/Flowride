package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Pure Kotlin GPS spike / lightning-bolt cleaner and Douglas-Peucker simplifier.
 * Shared by live RideTelemetryEngine and OsrmMapMatcher.
 */
object TrackSpikeCleaner {

    /**
     * Computes interior deflection turn angle (0° = straight ahead, 180° = full U-turn reversal)
     * at vertex [b] for path [a] -> [b] -> [c].
     */
    fun turnAngleDeg(a: LiveTrackPoint, b: LiveTrackPoint, c: LiveTrackPoint): Float {
        val b1 = xyz.x91m0n.volttrack.tracking.RideTelemetryEngine.computeBearing(
            a.latitude, a.longitude, b.latitude, b.longitude
        )
        val b2 = xyz.x91m0n.volttrack.tracking.RideTelemetryEngine.computeBearing(
            b.latitude, b.longitude, c.latitude, c.longitude
        )
        var diff = abs(b2 - b1) % 360f
        if (diff > 180f) diff = 360f - diff
        return diff
    }

    /**
     * Returns true when [b] is a classic GPS V-spike / intersection lightning-bolt between [a] and [c].
     */
    fun isSpikeVertex(a: LiveTrackPoint, b: LiveTrackPoint, c: LiveTrackPoint): Boolean {
        val dAB = SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
        val dBC = SpeedGradientBuilder.haversineMeters(b.latitude, b.longitude, c.latitude, c.longitude)
        val dAC = SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, c.latitude, c.longitude)
        val dtMs = (c.timestampMs - a.timestampMs).coerceAtLeast(0L)
        if (dtMs > 12_000L) return false

        val angle = turnAngleDeg(a, b, c)
        val sumLegs = dAB + dBC
        if (sumLegs <= 1.0) return false

        // Classic V-spike: shoots >10m off-track and snaps right back within 10s
        if (dAB > 10.0 && dBC > 10.0 && angle > 120f && dAC < 0.48 * sumLegs && dtMs <= 10_000L) {
            return true
        }
        // Extreme single-step backtrack: >145° reversal within 4.5s jumping >12m and returning
        if (dtMs <= 4_500L && angle > 145f && dAB > 12.0 && dBC > 8.0 && dAC < dAB * 0.65) {
            return true
        }
        return false
    }

    /**
     * Detects and removes multi-point out-and-back GPS needles/spurs (2..9 vertices, e.g.
     * Google Fused NLP pulling the track 60–150m into a courtyard and snapping back to the street).
     * Real city block loops are preserved because their lateral width exceeds [maxLoopWidth].
     */
    fun removeMultiPointNeedles(
        points: List<LiveTrackPoint>,
        maxWindow: Int = 9
    ): Pair<List<LiveTrackPoint>, Int> {
        if (points.size < 4) return points to 0
        val working = points.toMutableList()
        var totalRemoved = 0

        for (pass in 0 until 4) {
            var removedThisPass = 0
            var i = 0
            while (i <= working.size - 3) {
                var cutEnd = -1
                val maxJ = (i + maxWindow).coerceAtMost(working.lastIndex)
                for (j in maxJ downTo (i + 2)) {
                    if (isNeedleSpan(working, i, j)) {
                        cutEnd = j
                        break
                    }
                }
                if (cutEnd > i + 1) {
                    val removeCount = cutEnd - i - 1
                    repeat(removeCount) { working.removeAt(i + 1) }
                    removedThisPass += removeCount
                    totalRemoved += removeCount
                    if (i > 0) i--
                } else {
                    i++
                }
            }
            if (removedThisPass == 0) break
        }
        return working to totalRemoved
    }

    /**
     * Checks whether the tail of [points] just closed a multi-point GPS needle ending at `points.lastIndex`.
     * Returns the base index `startIdx` so interior points `(startIdx + 1) until points.lastIndex` can be dropped live.
     */
    fun findTrailingNeedleStart(
        points: List<LiveTrackPoint>,
        maxWindow: Int = 9
    ): Int? {
        if (points.size < 4) return null
        val j = points.lastIndex
        val minI = (j - maxWindow).coerceAtLeast(0)
        for (i in minI..(j - 2)) {
            if (isNeedleSpan(points, i, j)) {
                return i
            }
        }
        return null
    }

    private fun isNeedleSpan(points: List<LiveTrackPoint>, i: Int, j: Int): Boolean {
        val start = points[i]
        val end = points[j]
        val dtMs = (end.timestampMs - start.timestampMs).coerceAtLeast(0L)
        if (dtMs > 30_000L) return false

        val chord = SpeedGradientBuilder.haversineMeters(start.latitude, start.longitude, end.latitude, end.longitude)
        var pathLen = 0.0
        var maxTipDist = 0.0
        var tipIdx = i + 1
        for (k in i until j) {
            pathLen += SpeedGradientBuilder.haversineMeters(
                points[k].latitude, points[k].longitude,
                points[k + 1].latitude, points[k + 1].longitude
            )
            if (k > i) {
                val dStart = SpeedGradientBuilder.haversineMeters(
                    start.latitude, start.longitude,
                    points[k].latitude, points[k].longitude
                )
                if (dStart > maxTipDist) {
                    maxTipDist = dStart
                    tipIdx = k
                }
            }
        }

        if (maxTipDist < 18.0 || pathLen < 36.0) return false
        if (chord >= pathLen * 0.34) return false

        val tip = points[tipIdx]
        var maxLoopWidth = 0.0
        for (k in (i + 1) until j) {
            if (k == tipIdx) continue
            val w = perpendicularDistanceMeters(points[k], start, tip)
            if (w > maxLoopWidth) maxLoopWidth = w
        }
        return maxLoopWidth < maxOf(14.0, maxTipDist * 0.28)
    }

    /**
     * Iteratively removes single-point backtrack spikes first (preserving innocent neighbor
     * vertices surgically), then removes remaining multi-point GPS needles (2..9 vertices).
     * Returns Pair(cleanedPoints, removedSpikeCount).
     */
    fun cleanSpikes(points: List<LiveTrackPoint>): Pair<List<LiveTrackPoint>, Int> {
        if (points.size < 3) return points to 0
        val working = points.toMutableList()
        var totalRemoved = 0

        for (pass in 0 until 4) {
            var removedThisPass = 0
            var i = 1
            while (i < working.size - 1) {
                val a = working[i - 1]
                val b = working[i]
                val c = working[i + 1]
                if (isSpikeVertex(a, b, c)) {
                    working.removeAt(i)
                    removedThisPass++
                    totalRemoved++
                    // Re-check previous vertex because removing B may reveal a nested spike
                    if (i > 1) i--
                } else {
                    i++
                }
            }
            if (removedThisPass == 0) break
        }

        val (afterNeedles, needleRemoved) = removeMultiPointNeedles(working)
        return afterNeedles to (totalRemoved + needleRemoved)
    }

    /**
     * Simplifies track using Douglas-Peucker algorithm with perpendicular distance in meters.
     */
    fun simplifyDouglasPeucker(
        points: List<LiveTrackPoint>,
        epsilonMeters: Double = 3.5
    ): List<LiveTrackPoint> {
        if (points.size <= 2 || epsilonMeters <= 0.0) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true

        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)

        while (stack.isNotEmpty()) {
            val (startIdx, endIdx) = stack.removeLast()
            if (endIdx - startIdx <= 1) continue

            val startPt = points[startIdx]
            val endPt = points[endIdx]
            var maxDist = -1.0
            var maxIdx = -1

            for (i in (startIdx + 1) until endIdx) {
                val d = perpendicularDistanceMeters(points[i], startPt, endPt)
                if (d > maxDist) {
                    maxDist = d
                    maxIdx = i
                }
            }

            if (maxDist > epsilonMeters && maxIdx > startIdx) {
                keep[maxIdx] = true
                stack.addLast(startIdx to maxIdx)
                stack.addLast(maxIdx to endIdx)
            }
        }

        val out = ArrayList<LiveTrackPoint>(points.size)
        for (i in points.indices) {
            if (keep[i]) out.add(points[i])
        }
        return out
    }

    private fun perpendicularDistanceMeters(
        pt: LiveTrackPoint,
        lineStart: LiveTrackPoint,
        lineEnd: LiveTrackPoint
    ): Double {
        val midLatRad = Math.toRadians((lineStart.latitude + lineEnd.latitude) * 0.5)
        val metersPerDegLat = 111_320.0
        val metersPerDegLng = 111_320.0 * cos(midLatRad).coerceAtLeast(0.1)

        val ax = (lineStart.longitude - lineStart.longitude) * metersPerDegLng
        val ay = 0.0
        val bx = (lineEnd.longitude - lineStart.longitude) * metersPerDegLng
        val by = (lineEnd.latitude - lineStart.latitude) * metersPerDegLat
        val px = (pt.longitude - lineStart.longitude) * metersPerDegLng
        val py = (pt.latitude - lineStart.latitude) * metersPerDegLat

        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-6) {
            return sqrt((px - ax) * (px - ax) + (py - ay) * (py - ay))
        }
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
        val projX = ax + t * dx
        val projY = ay + t * dy
        return sqrt((px - projX) * (px - projX) + (py - projY) * (py - projY))
    }
}
