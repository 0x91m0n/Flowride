package xyz.x91m0n.volttrack.map

import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint

data class HeatmapTierSegment(
    val tier: Int, // 1 = 1 ride, 2 = 2-3 rides, 3 = 4-7 rides, 4 = 8+ rides
    val coords: List<Pair<Double, Double>>
)

/**
 * Computes visit-frequency heatmap tiers across all historical real rides (~35m spatial cells).
 * Frequently ridden streets glow warmer/brighter (cyan -> emerald -> amber -> crimson-magenta).
 */
object HeatmapFrequencyBuilder {
    private const val CELL_DEG_LAT = 0.00032 // ~35 m
    private const val CELL_DEG_LNG = 0.00058 // ~35 m at 57° N
    private const val MAX_OUTPUT_SEGMENTS = 450

    fun build(tracks: List<List<LiveTrackPoint>>): List<HeatmapTierSegment> {
        if (tracks.isEmpty()) return emptyList()

        // Count how many DISTINCT rides passed through each cell
        val cellRideCounts = HashMap<Long, Int>()
        for (track in tracks) {
            val visited = HashSet<Long>()
            for (pt in track) {
                visited.add(cellKey(pt.latitude, pt.longitude))
            }
            for (k in visited) {
                cellRideCounts[k] = (cellRideCounts[k] ?: 0) + 1
            }
        }

        val out = mutableListOf<HeatmapTierSegment>()
        for (track in tracks) {
            if (track.size < 2) continue
            var runTier = tierForCount(cellRideCounts[cellKey(track.first().latitude, track.first().longitude)] ?: 1)
            var runCoords = mutableListOf(track.first().latitude to track.first().longitude)

            for (i in 1 until track.size) {
                val pt = track[i]
                val nextTier = tierForCount(cellRideCounts[cellKey(pt.latitude, pt.longitude)] ?: 1)
                val coord = pt.latitude to pt.longitude
                if (nextTier == runTier) {
                    runCoords.add(coord)
                } else {
                    // Overlap boundary point so segments connect seamlessly with no gaps
                    runCoords.add(coord)
                    if (runCoords.size >= 2) {
                        out.add(HeatmapTierSegment(runTier, runCoords))
                    }
                    runTier = nextTier
                    runCoords = mutableListOf(coord)
                }
            }
            if (runCoords.size >= 2) {
                out.add(HeatmapTierSegment(runTier, runCoords))
            }
        }

        // Prioritize higher-frequency segments if capped for low-end device smoothness
        return if (out.size > MAX_OUTPUT_SEGMENTS) {
            out.sortedByDescending { it.tier }.take(MAX_OUTPUT_SEGMENTS).sortedBy { it.tier }
        } else {
            out.sortedBy { it.tier }
        }
    }

    internal fun tierForCount(rideCount: Int): Int = when {
        rideCount >= 8 -> 4
        rideCount >= 4 -> 3
        rideCount >= 2 -> 2
        else -> 1
    }

    private fun cellKey(lat: Double, lng: Double): Long {
        val cy = (lat / CELL_DEG_LAT).toLong()
        val cx = (lng / CELL_DEG_LNG).toLong()
        return (cy shl 32) xor (cx and 0xFFFFFFFFL)
    }
}
