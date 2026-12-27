package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder

data class TrackRideStats(
    val playId: Long,
    val avgSpeedKmh: Float,
    val maxSpeedKmh: Float,
    val distanceMeters: Double,
    val sampleCount: Int
)

/**
 * Pure Kotlin helper for computing per-track speed/distance metrics during a ride
 * and finding the active song at any replay timestamp.
 */
object RideMusicStats {

    fun computePerTrackStats(
        points: List<LiveTrackPoint>,
        plays: List<RideTrackPlayEntity>
    ): Map<Long, TrackRideStats> {
        if (points.isEmpty() || plays.isEmpty()) return emptyMap()
        val result = LinkedHashMap<Long, TrackRideStats>()

        for (play in plays) {
            val durSec = maxOf(play.listenedSeconds, 15)
            val startMs = play.startedAtMs
            val endMs = startMs + durSec * 1000L
            val window = points.filter { it.timestampMs in startMs..endMs }
            if (window.isEmpty()) continue

            val moving = window.filter { it.smoothedSpeedKmh >= 1.5f }
            val speedSource = if (moving.isNotEmpty()) moving else window
            val avgSpd = speedSource.map { it.smoothedSpeedKmh }.average().toFloat()
            val maxSpd = window.maxOf { it.smoothedSpeedKmh }
            var dist = 0.0
            for (i in 1 until window.size) {
                val a = window[i - 1]
                val b = window[i]
                dist += SpeedGradientBuilder.haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            }
            result[play.id] = TrackRideStats(
                playId = play.id,
                avgSpeedKmh = avgSpd,
                maxSpeedKmh = maxSpd,
                distanceMeters = dist,
                sampleCount = window.size
            )
        }
        return result
    }

    /**
     * Returns the track playing at [timestampMs], preferring the song whose
     * [startedAtMs, startedAtMs + listenedSeconds*1000] interval contains [timestampMs].
     */
    fun findTrackAtTimestamp(
        plays: List<RideTrackPlayEntity>,
        timestampMs: Long
    ): RideTrackPlayEntity? {
        if (plays.isEmpty()) return null
        val sorted = plays.sortedBy { it.startedAtMs }
        for (i in sorted.lastIndex downTo 0) {
            val p = sorted[i]
            val endMs = p.startedAtMs + maxOf(p.listenedSeconds, 15) * 1000L
            if (timestampMs in p.startedAtMs..endMs) {
                return p
            }
        }
        return null
    }

    fun fastestTrackId(stats: Map<Long, TrackRideStats>): Long? {
        return stats.values
            .filter { it.sampleCount >= 2 && it.avgSpeedKmh >= 5f }
            .maxByOrNull { it.avgSpeedKmh }
            ?.playId
    }
}
