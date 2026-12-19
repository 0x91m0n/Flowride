package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.tracking.RideTelemetryEngine

class RideCrashRecoveryTest {

    @Test
    fun restoresUnfinishedRideStateAndPointsCleanly() {
        val engine = RideTelemetryEngine()
        val ride = RideEntity(
            id = 7,
            startedAtMs = 1_000L,
            endedAtMs = null,
            distanceMeters = 3250.0,
            totalDurationMs = 420_000L,
            movingDurationMs = 390_000L,
            maxSpeedKmh = 54.5f,
            elevationGainMeters = 18.0,
            elevationLossMeters = 12.0,
            startVoltage = 58.2
        )
        val pts = listOf(
            LiveTrackPoint(1_000L, 57.15, 65.52, 80.0, 20f, 20f, 0f, 5f, 118),
            LiveTrackPoint(5_000L, 57.151, 65.521, 82.0, 35f, 34f, 45f, 4f, 132)
        )

        val restored = engine.restoreRide(ride, pts, nowMs = 500_000L)
        assertEquals(TrackingStatus.RECORDING, restored.status)
        assertEquals(3250.0, restored.distanceMeters, 1e-3)
        assertEquals(420_000L, restored.totalDurationMs)
        assertEquals(390_000L, restored.movingDurationMs)
        assertEquals(54.5f, restored.maxSpeedKmh, 1e-3f)
        assertEquals(2, restored.trackPoints.size)
        assertEquals(125, restored.avgHeartRateBpm)
        assertEquals(132, restored.maxHeartRateBpm)
    }
}
