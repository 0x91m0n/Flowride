package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.PrivacyZoneEntity
import xyz.x91m0n.volttrack.domain.PrivacyTrimmer
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint

class PrivacyTrimmerTest {

    @Test
    fun trimsContiguousStartAndEndInsideZoneWhileKeepingMiddle() {
        val homeZone = PrivacyZoneEntity(
            id = 1L,
            name = "Home",
            latitude = 57.1522,
            longitude = 65.5272,
            radiusMeters = 300.0,
            trimStart = true,
            trimEnd = true,
            enabled = true
        )
        val points = listOf(
            LiveTrackPoint(1000L, 57.1522, 65.5272), // inside start (trim)
            LiveTrackPoint(2000L, 57.1530, 65.5280), // inside start (trim)
            LiveTrackPoint(3000L, 57.1580, 65.5350), // outside (keep)
            LiveTrackPoint(4000L, 57.1523, 65.5273), // mid-ride pass-by (keep!)
            LiveTrackPoint(5000L, 57.1600, 65.5400), // outside (keep)
            LiveTrackPoint(6000L, 57.1525, 65.5274)  // inside end (trim)
        )

        val result = PrivacyTrimmer.trimTrackWithStats(points, listOf(homeZone))
        assertEquals(3, result.points.size)
        assertEquals(2, result.trimmedStartCount)
        assertEquals(1, result.trimmedEndCount)
        assertEquals(3000L, result.points.first().timestampMs)
        assertEquals(5000L, result.points.last().timestampMs)
    }

    @Test
    fun respectsStartOnlyPrivacyZoneSetting() {
        val startOnlyZone = PrivacyZoneEntity(
            id = 2L,
            name = "Home Start Only",
            latitude = 57.1522,
            longitude = 65.5272,
            radiusMeters = 300.0,
            trimStart = true,
            trimEnd = false,
            enabled = true
        )
        val points = listOf(
            LiveTrackPoint(1000L, 57.1522, 65.5272), // inside start (trim)
            LiveTrackPoint(2000L, 57.1580, 65.5350), // outside (keep)
            LiveTrackPoint(3000L, 57.1525, 65.5274)  // inside end (KEEP because trimEnd=false)
        )

        val result = PrivacyTrimmer.trimTrackWithStats(points, listOf(startOnlyZone))
        assertEquals(2, result.points.size)
        assertEquals(2000L, result.points.first().timestampMs)
        assertEquals(3000L, result.points.last().timestampMs)
    }
}
