package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.RideReplayEngine
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint

class RideReplayEngineTest {

    @Test
    fun interpolatesPositionSpeedAndDistanceSmoothly() {
        val pts = listOf(
            LiveTrackPoint(1000L, 57.15000, 65.52000, altitudeMeters = 80.0, speedKmh = 10f, smoothedSpeedKmh = 10f, bearingDeg = 90f, heartRateBpm = 100),
            LiveTrackPoint(11000L, 57.15000, 65.52200, altitudeMeters = 100.0, speedKmh = 30f, smoothedSpeedKmh = 30f, bearingDeg = 90f, heartRateBpm = 140)
        )
        assertEquals(10_000L, RideReplayEngine.totalDurationMs(pts))

        val mid = RideReplayEngine.sampleAtElapsed(pts, 5000L)
        assertEquals(0.5f, mid.fraction, 0.001f)
        assertEquals(65.52100, mid.point.longitude, 1e-5)
        assertEquals(90.0, mid.point.altitudeMeters, 0.1)
        assertEquals(20f, mid.point.smoothedSpeedKmh, 0.1f)
        assertEquals(120, mid.point.heartRateBpm)
        assertTrue(mid.distanceMeters > mid.totalDistanceMeters * 0.45)
        assertTrue(mid.distanceMeters < mid.totalDistanceMeters * 0.55)
        assertTrue(mid.accelMs2 > 0f)
    }

    @Test
    fun handlesFlatTimestampsAndClampsBounds() {
        val pts = listOf(
            LiveTrackPoint(1000L, 57.15000, 65.52000, smoothedSpeedKmh = 15f),
            LiveTrackPoint(1000L, 57.15100, 65.52100, smoothedSpeedKmh = 25f),
            LiveTrackPoint(1000L, 57.15200, 65.52200, smoothedSpeedKmh = 35f)
        )
        val dur = RideReplayEngine.totalDurationMs(pts)
        assertEquals(2000L, dur)

        val clampedStart = RideReplayEngine.sampleAtElapsed(pts, -500L)
        assertEquals(0f, clampedStart.fraction, 0.001f)
        assertEquals(57.15000, clampedStart.point.latitude, 1e-5)

        val clampedEnd = RideReplayEngine.sampleAtElapsed(pts, 99_999L)
        assertEquals(1f, clampedEnd.fraction, 0.001f)
        assertEquals(57.15200, clampedEnd.point.latitude, 1e-5)
    }
}
