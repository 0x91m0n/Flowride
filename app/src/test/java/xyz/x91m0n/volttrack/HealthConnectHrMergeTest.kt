package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import xyz.x91m0n.volttrack.ble.HeartRateTrackMerger
import xyz.x91m0n.volttrack.ble.HrSample
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint

class HealthConnectHrMergeTest {

    private fun point(ts: Long, existingHr: Int? = null) = LiveTrackPoint(
        timestampMs = ts,
        latitude = 57.15,
        longitude = 65.52,
        altitudeMeters = 80.0,
        speedKmh = 20f,
        smoothedSpeedKmh = 20f,
        bearingDeg = 0f,
        accuracyMeters = 5f,
        heartRateBpm = existingHr
    )

    @Test
    fun matchesNearestSampleWithinThresholdAndComputesStats() {
        val points = listOf(
            point(100_000L),
            point(120_000L),
            point(200_000L) // > 30s away from any sample
        )
        val samples = listOf(
            HrSample(102_000L, 110),
            HrSample(118_000L, 130),
            HrSample(150_000L, 150) // 50s away from point(200_000)
        )

        val result = HeartRateTrackMerger.merge(points, samples, maxDeltaMs = 30_000L)
        assertEquals(2, result.matchedPointCount)
        assertEquals(110, result.updatedPoints[0].heartRateBpm)
        assertEquals(130, result.updatedPoints[1].heartRateBpm)
        assertNull(result.updatedPoints[2].heartRateBpm)
        assertEquals(120, result.avgBpm)
        assertEquals(130, result.maxBpm)
    }

    @Test
    fun preservesExistingHeartRateWhenSamplesEmpty() {
        val points = listOf(point(1_000L, 98), point(2_000L, 102))
        val result = HeartRateTrackMerger.merge(points, emptyList())
        assertEquals(0, result.matchedPointCount)
        assertEquals(98, result.updatedPoints[0].heartRateBpm)
        assertEquals(102, result.updatedPoints[1].heartRateBpm)
        assertEquals(100, result.avgBpm)
        assertEquals(102, result.maxBpm)
    }

    @Test
    fun fallsBackToSampleStatsWhenNoPointsMatchWithinWindow() {
        val points = listOf(point(1_000_000L))
        val samples = listOf(HrSample(10_000L, 100), HrSample(20_000L, 140), HrSample(30_000L, 5))
        val result = HeartRateTrackMerger.merge(points, samples, maxDeltaMs = 30_000L)
        assertEquals(0, result.matchedPointCount)
        assertNull(result.updatedPoints[0].heartRateBpm)
        assertEquals(120, result.avgBpm)
        assertEquals(140, result.maxBpm)
    }
}
