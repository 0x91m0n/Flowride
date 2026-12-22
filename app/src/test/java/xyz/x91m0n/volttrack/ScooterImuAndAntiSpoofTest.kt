package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.model.TrackingStatus
import xyz.x91m0n.volttrack.tracking.GpsAntiSpoofFilter
import xyz.x91m0n.volttrack.tracking.RideTelemetryEngine
import xyz.x91m0n.volttrack.tracking.ScooterImuEngine
import xyz.x91m0n.volttrack.tracking.SpoofDecision

class ScooterImuAndAntiSpoofTest {

    @Test
    fun verticalRoughnessAndImpactDetectionAreOrientationIndependent() {
        val upright = ScooterImuEngine()
        upright.setMountMode("pocket")
        upright.setRecording(true)
        upright.updateFromGpsKinematics(speedKmh = 20f, bearingDeg = 0f, gpsAccelMs2 = 0f, nowMs = 4_000L)
        upright.updateGravity(0f, 0f, 9.80665f)
        // Pure vertical bump ~3.5G while riding (above 3.2G riding threshold)
        upright.onLinearAcceleration(0f, 0f, 34.3f, nowMs = 5_000L)
        val snapUpright = upright.snapshot(nowMs = 5_000L)
        val impactUpright = upright.consumeImpactEvent()

        val rotatedPocket = ScooterImuEngine()
        rotatedPocket.setMountMode("pocket")
        rotatedPocket.setRecording(true)
        rotatedPocket.updateFromGpsKinematics(speedKmh = 20f, bearingDeg = 0f, gpsAccelMs2 = 0f, nowMs = 4_000L)
        // Phone lying sideways inside pocket (gravity along +X)
        rotatedPocket.updateGravity(9.80665f, 0f, 0f)
        rotatedPocket.onLinearAcceleration(34.3f, 0f, 0f, nowMs = 5_000L)
        val snapRotated = rotatedPocket.snapshot(nowMs = 5_000L)
        val impactRotated = rotatedPocket.consumeImpactEvent()

        assertEquals(snapUpright.roadRoughnessRms, snapRotated.roadRoughnessRms, 0.05f)
        assertNotNull(impactUpright)
        assertNotNull(impactRotated)
        assertEquals(impactUpright!!, impactRotated!!, 0.05f)
        assertEquals(1, snapUpright.impactCount)
        assertEquals(1, snapRotated.impactCount)
    }

    @Test
    fun pocketCentripetalPhysicsComputesLeanAngleFromTurn() {
        val imu = ScooterImuEngine()
        imu.setMountMode("pocket")
        // Moving at 36 km/h (10 m/s), heading north
        imu.updateFromGpsKinematics(speedKmh = 36f, bearingDeg = 0f, gpsAccelMs2 = 0f, nowMs = 1_000L)
        // 1 second later heading 20 deg right -> omega ~ 0.349 rad/s, a_lat ~ 3.49 m/s2 (~0.36G, lean ~20 deg)
        imu.updateFromGpsKinematics(speedKmh = 36f, bearingDeg = 20f, gpsAccelMs2 = 0f, nowMs = 2_000L)
        val snap = imu.snapshot(nowMs = 2_000L)
        assertTrue(snap.lateralG > 0.1f)
        assertTrue(snap.leanAngleDeg > 5f)
    }

    @Test
    fun antiSpoofRejects30KmUniversityTeleportAndAcceptsRealTravel() {
        val filter = GpsAntiSpoofFilter()

        // Trusted anchor in Tyumen
        val first = filter.evaluate(57.1522, 65.5272, accuracyMeters = 10f, timestampMs = 1_000L, imuIsMoving = false, gnssSatellitesUsed = 9)
        assertTrue(first is SpoofDecision.Trusted)

        // Indoor university teleport ~30 km away in 2 seconds with fake ±9m accuracy -> REJECTED!
        val spoof = filter.evaluate(57.1522, 65.0272, accuracyMeters = 9f, timestampMs = 3_000L, imuIsMoving = false, gnssSatellitesUsed = 3)
        assertTrue(spoof is SpoofDecision.RejectedSpoof)
        assertTrue((spoof as SpoofDecision.RejectedSpoof).jumpKm > 25.0)

        // Same ~30 km distance over 30 minutes (60 km/h real trip) -> TRUSTED!
        val realTrip = filter.evaluate(57.1522, 65.0272, accuracyMeters = 12f, timestampMs = 1_801_000L, imuIsMoving = true, gnssSatellitesUsed = 10)
        assertTrue(realTrip is SpoofDecision.Trusted)
    }

    @Test
    fun freezeZonePausesRecordingAndPreventsExitSpike() {
        val engine = RideTelemetryEngine()
        engine.startRide(nowMs = 0L)

        val p1 = engine.processLocation(57.1520, 65.5270, 80.0, 5f, 90f, 6f, 1_000L)
        assertNotNull(p1.acceptedPoint)

        // Inside bridge elevator freeze zone -> zero points, zero distance
        val frozen = engine.processLocation(
            latitude = 57.1522,
            longitude = 65.5272,
            altitudeMeters = 98.0,
            reportedSpeedMs = 4f,
            bearingDeg = 0f,
            accuracyMeters = 12f,
            timestampMs = 5_000L,
            isFrozen = true,
            freezeZoneName = "Лифт / Мост"
        )
        assertNull(frozen.acceptedPoint)
        assertTrue(frozen.state.isInFreezeZone)
        assertEquals(0.0, frozen.state.distanceMeters, 0.01)

        // Exiting freeze zone 120m across bridge -> accepted as clean fresh anchor without bogus jump distance
        val exit = engine.processLocation(
            latitude = 57.1531,
            longitude = 65.5272,
            altitudeMeters = 98.0,
            reportedSpeedMs = 5f,
            bearingDeg = 0f,
            accuracyMeters = 8f,
            timestampMs = 12_000L,
            isFrozen = false
        )
        assertEquals(TrackingStatus.RECORDING, exit.state.status)
        assertEquals(0.0, exit.state.distanceMeters, 0.01)
    }
}
