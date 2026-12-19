package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.network.OsrmMapMatcher

class OsrmMapMatcherTest {

    @Test
    fun parsesOsrmMatchJsonAndReprojectsSpeeds() {
        val sampleJson = """
            {
              "code": "Ok",
              "matchings": [
                {
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [65.52720, 57.15220],
                      [65.52900, 57.15300],
                      [65.53100, 57.15400]
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val coords = OsrmMapMatcher.parseMatchGeometry(sampleJson)
        assertEquals(3, coords.size)
        assertEquals(57.15220, coords[0].first, 1e-6)
        assertEquals(65.52720, coords[0].second, 1e-6)

        val rawPoints = listOf(
            LiveTrackPoint(1000L, 57.15218, 65.52718, smoothedSpeedKmh = 14f, heartRateBpm = 112),
            LiveTrackPoint(5000L, 57.15402, 65.53105, smoothedSpeedKmh = 36f, heartRateBpm = 140)
        )
        val matched = OsrmMapMatcher.reprojectTelemetry(coords, rawPoints)
        assertEquals(3, matched.size)
        assertEquals(14f, matched.first().smoothedSpeedKmh, 0.01f)
        assertEquals(112, matched.first().heartRateBpm)
        assertEquals(36f, matched.last().smoothedSpeedKmh, 0.01f)
    }

    @Test
    fun deduplicatesClustersAndChunksLargeTracks() {
        val clustered = listOf(
            LiveTrackPoint(0L, 57.15220, 65.52720),
            LiveTrackPoint(500L, 57.152205, 65.527205), // < 1m duplicate
            LiveTrackPoint(1000L, 57.15250, 65.52750)
        )
        val deduped = OsrmMapMatcher.deduplicateClosePoints(clustered, minGapMeters = 4.0)
        assertEquals(2, deduped.size)

        val pts = (0 until 150).map { i ->
            LiveTrackPoint(i * 1000L, 57.15 + i * 0.0001, 65.52 + i * 0.0001)
        }
        val chunks = OsrmMapMatcher.chunkPoints(pts, maxChunkSize = 55, overlap = 3)
        assertTrue(chunks.size >= 3)
        assertEquals(55, chunks.first().size)
        assertEquals(pts.last().timestampMs, chunks.last().last().timestampMs)
    }
}
