package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder

class SpeedGradientBuilderTest {

    @Test
    fun producesStrictlyAscendingStopsForEdgeCasesAndDenseTracks() {
        val emptyStops = SpeedGradientBuilder.buildStopsData(emptyList())
        assertEquals(2, emptyStops.size)
        assertEquals(0.0, emptyStops[0].progress, 0.0)
        assertEquals(1.0, emptyStops[1].progress, 0.0)

        val dense = (0..120).map { i ->
            LiveTrackPoint(
                timestampMs = i * 1000L,
                latitude = 57.15 + i * 0.0002,
                longitude = 65.52 + i * 0.0002,
                smoothedSpeedKmh = (i % 45).toFloat()
            )
        }
        val stops = SpeedGradientBuilder.buildStopsData(dense)
        assertTrue(stops.size in 2..64)
        assertEquals(0.0, stops.first().progress, 1e-6)
        assertEquals(1.0, stops.last().progress, 1e-6)
        for (i in 1 until stops.size) {
            assertTrue("Stops must strictly increase", stops[i].progress > stops[i - 1].progress)
        }
    }
}
