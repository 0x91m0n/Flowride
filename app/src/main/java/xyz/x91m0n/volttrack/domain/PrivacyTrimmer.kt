package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder

data class TrimResult(
    val points: List<LiveTrackPoint>,
    val trimmedStartCount: Int,
    val trimmedEndCount: Int
)

object PrivacyTrimmer {
    /**
     * Trims contiguous points at the start and end of a track that fall inside enabled privacy zones,
     * respecting per-zone [PrivacyZoneEntity.trimStart] and [PrivacyZoneEntity.trimEnd] options.
     * Points in the middle of a ride that pass near a zone are preserved so route continuity isn't broken.
     */
    fun trimTrack(
        points: List<LiveTrackPoint>,
        zones: List<PrivacyZoneEntity>
    ): List<LiveTrackPoint> = trimTrackWithStats(points, zones).points

    fun trimTrackWithStats(
        points: List<LiveTrackPoint>,
        zones: List<PrivacyZoneEntity>
    ): TrimResult {
        val enabledZones = zones.filter { it.enabled && it.radiusMeters > 0.0 }
        if (points.isEmpty() || enabledZones.isEmpty()) {
            return TrimResult(points, 0, 0)
        }

        val startZones = enabledZones.filter { it.trimStart }
        val endZones = enabledZones.filter { it.trimEnd }

        var startIdx = 0
        if (startZones.isNotEmpty()) {
            while (startIdx < points.size && isInsideAnyZone(points[startIdx], startZones)) {
                startIdx++
            }
        }

        var endIdx = points.lastIndex
        if (endZones.isNotEmpty()) {
            while (endIdx >= startIdx && isInsideAnyZone(points[endIdx], endZones)) {
                endIdx--
            }
        }

        if (startIdx > endIdx) {
            return TrimResult(emptyList(), startIdx, points.size - startIdx)
        }
        return TrimResult(
            points = points.subList(startIdx, endIdx + 1),
            trimmedStartCount = startIdx,
            trimmedEndCount = points.lastIndex - endIdx
        )
    }

    fun isInsideAnyZone(point: LiveTrackPoint, zones: List<PrivacyZoneEntity>): Boolean {
        return zones.any { zone ->
            zone.enabled && SpeedGradientBuilder.haversineMeters(
                point.latitude, point.longitude,
                zone.latitude, zone.longitude
            ) <= zone.radiusMeters
        }
    }
}
