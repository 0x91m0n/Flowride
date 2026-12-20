package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.TrackEditorEngine
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint

class TrackEditorEngineTest {

    @Test
    fun insertsWaypointOntoClosestSegmentWithInterpolatedTelemetry() {
        val base = listOf(
            LiveTrackPoint(1000L, 57.15000, 65.52000, altitudeMeters = 80.0, speedKmh = 18f, smoothedSpeedKmh = 18f, heartRateBpm = 110),
            LiveTrackPoint(11000L, 57.15000, 65.52400, altitudeMeters = 90.0, speedKmh = 26f, smoothedSpeedKmh = 26f, heartRateBpm = 130)
        )
        val (updated, idx) = TrackEditorEngine.insertWaypointAtBestSegment(base, 57.15035, 65.52200)
        assertEquals(3, updated.size)
        assertEquals(1, idx)
        val added = updated[1]
        assertTrue(added.timestampMs in 1001L..10999L)
        assertEquals(85.0, added.altitudeMeters, 1.0)
        assertEquals(22f, added.smoothedSpeedKmh, 1.5f)
        assertEquals(120, added.heartRateBpm)
    }

    @Test
    fun chainInsertAndSubdivideAndRecomputeStats() {
        val base = listOf(
            LiveTrackPoint(0L, 57.15000, 65.52000, altitudeMeters = 80.0, smoothedSpeedKmh = 20f),
            LiveTrackPoint(20_000L, 57.15000, 65.52300, altitudeMeters = 80.0, smoothedSpeedKmh = 20f)
        )
        val (chained, idx1) = TrackEditorEngine.insertWaypointAfterIndex(base, 0, 57.15060, 65.52100)
        assertEquals(3, chained.size)
        assertEquals(1, idx1)

        val smoothed = TrackEditorEngine.subdivideLongSegments(chained, maxSegmentMeters = 25.0)
        assertTrue(smoothed.size > chained.size)

        val ride = RideEntity(
            id = 1L,
            startedAtMs = 0L,
            endedAtMs = 20_000L,
            totalDurationMs = 20_000L,
            movingDurationMs = 20_000L,
            distanceMeters = 100.0,
            matchedTrackJson = "{stale}"
        )
        val updatedRide = TrackEditorEngine.recomputeRideStats(ride, smoothed)
        assertTrue(updatedRide.distanceMeters > 200.0)
        assertNull(updatedRide.matchedTrackJson)
    }

    @Test
    fun removesNearestPointWithinRadiusWhileKeepingTwoPoints() {
        val pts = listOf(
            LiveTrackPoint(0L, 57.15000, 65.52000),
            LiveTrackPoint(1000L, 57.15050, 65.52050),
            LiveTrackPoint(2000L, 57.15100, 65.52100)
        )
        val (miss, removedMiss) = TrackEditorEngine.removeNearestPoint(pts, 57.16000, 65.54000, maxRadiusMeters = 50.0)
        assertFalse(removedMiss)
        assertEquals(3, miss.size)

        val (hit, removedHit) = TrackEditorEngine.removeNearestPoint(pts, 57.15052, 65.52052, maxRadiusMeters = 50.0)
        assertTrue(removedHit)
        assertEquals(2, hit.size)

        // Cannot drop below 2 points
        val (floor, removedFloor) = TrackEditorEngine.removeNearestPoint(hit, 57.15000, 65.52000, maxRadiusMeters = 100.0)
        assertFalse(removedFloor)
        assertEquals(2, floor.size)
    }
}
