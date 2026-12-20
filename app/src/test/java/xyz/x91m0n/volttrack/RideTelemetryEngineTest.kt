package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.tracking.RideTelemetryEngine

class RideTelemetryEngineTest {

    @Test
    fun rejectsLowAccuracyAndTeleportSpikes() {
        val engine = RideTelemetryEngine(maxAccuracyMeters = 20f, maxPlausibleSpeedKmh = 120f)
        engine.startRide(nowMs = 1000L)

        // Rejected due to accuracy > 20m
        val noisy = engine.processLocation(57.1522, 65.5272, 80.0, 5f, 0f, 28f, 2000L)
        assertNull(noisy.acceptedPoint)

        // Valid start point
        val p1 = engine.processLocation(57.1522, 65.5272, 80.0, 5f, 90f, 5f, 3000L)
        assertTrue(p1.acceptedPoint != null)

        // Teleport jump ~11 km in 1s (> 120 km/h) -> rejected
        val spike = engine.processLocation(57.2522, 65.5272, 80.0, 5f, 90f, 5f, 4000L)
        assertNull(spike.acceptedPoint)
    }

    @Test
    fun suppressesTrafficLightDriftAndComputesDualStats() {
        val engine = RideTelemetryEngine()
        engine.configureAutoPause(enabled = true, delaySeconds = 10)
        engine.startRide(nowMs = 0L)

        // Point 1 at t=1s moving ~20 km/h
        engine.processLocation(57.15220, 65.52720, 80.0, 5.5f, 90f, 4f, 1000L)
        // Point 2 at t=3s (~36m east, ~20 km/h)
        val moveRes = engine.processLocation(57.15220, 65.52780, 80.0, 5.5f, 90f, 4f, 3000L)
        assertTrue(moveRes.state.distanceMeters > 30.0)
        assertEquals(3000L, moveRes.state.totalDurationMs)

        // Stopped at traffic light: speed < 1.8 km/h -> zero distance drift
        val distBeforeStop = moveRes.state.distanceMeters
        engine.processLocation(57.15222, 65.52781, 80.0, 0.2f, 90f, 6f, 6000L)
        val stopRes = engine.processLocation(57.15221, 65.52782, 80.0, 0.1f, 90f, 6f, 8000L)
        assertEquals(distBeforeStop, stopRes.state.distanceMeters, 0.01)
        assertEquals(0f, stopRes.state.currentSpeedKmh, 0.01f)

        // After >10s idle -> auto-pause triggers
        val pausedState = engine.advanceClock(20_000L)
        assertEquals(TrackingStatus.AUTO_PAUSED, pausedState.status)
        assertTrue(pausedState.totalDurationMs > pausedState.movingDurationMs)

        // Resumes automatically once moving >= 3.5 km/h
        val resumed = engine.processLocation(57.15225, 65.52800, 80.0, 4.0f, 90f, 5f, 22_000L)
        assertEquals(TrackingStatus.RECORDING, resumed.state.status)
    }

    @Test
    fun recoversFromInitialStaleFixInsteadOfDeadlocking() {
        val engine = RideTelemetryEngine()
        engine.startRide(nowMs = 1000L)

        // Stale initial fix far away
        val stale = engine.processLocation(57.10000, 65.40000, 80.0, 0f, 0f, 15f, 2000L)
        assertTrue(stale.acceptedPoint != null)

        // 3 consecutive real fixes ~10 km away -> first 2 rejected as spikes, 3rd re-anchors without adding jump distance
        val j1 = engine.processLocation(57.15220, 65.52720, 80.0, 5.0f, 90f, 8f, 3000L)
        assertNull(j1.acceptedPoint)
        val j2 = engine.processLocation(57.15221, 65.52724, 80.0, 5.0f, 90f, 8f, 4000L)
        assertNull(j2.acceptedPoint)
        val j3 = engine.processLocation(57.15222, 65.52728, 80.0, 5.0f, 90f, 8f, 5000L)
        assertNull(j3.acceptedPoint)
        assertEquals(0.0, j3.state.distanceMeters, 0.01)

        // 4th real fix continues tracking normally with only the real short segment distance
        val next = engine.processLocation(57.15222, 65.52745, 80.0, 5.0f, 90f, 6f, 7000L)
        assertTrue(next.acceptedPoint != null)
        assertTrue(next.state.distanceMeters in 5.0..25.0)
    }

    @Test
    fun acceptsUrbanPocketAccuracyUpTo45Meters() {
        val engine = RideTelemetryEngine()
        engine.startRide(nowMs = 0L)

        val p1 = engine.processLocation(57.15220, 65.52720, 80.0, 5.0f, 90f, 38f, 1000L)
        assertTrue(p1.acceptedPoint != null)

        val p2 = engine.processLocation(57.15220, 65.52750, 80.0, 5.0f, 90f, 44f, 4000L)
        assertTrue(p2.acceptedPoint != null)
        assertTrue(p2.state.distanceMeters > 10.0)

        // 65m fix is NOT saved to track/distance, yet updates live marker position
        val coarse = engine.processLocation(57.15230, 65.52790, 80.0, 5.0f, 90f, 65f, 6000L)
        assertNull(coarse.acceptedPoint)
        assertEquals(57.15230, coarse.state.currentPosition!!.latitude, 1e-5)

        // 120m fix is dropped entirely without moving marker
        val junk = engine.processLocation(57.16000, 65.54000, 80.0, 5.0f, 90f, 120f, 8000L)
        assertNull(junk.acceptedPoint)
        assertEquals(57.15220, junk.state.currentPosition!!.latitude, 1e-5)
    }
}
