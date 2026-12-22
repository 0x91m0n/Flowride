package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun rejectsBridgeDetourLoopAndAcceptsCleanMatch() {
        val rawChunk = listOf(
            LiveTrackPoint(1000L, 57.15200, 65.52700),
            LiveTrackPoint(2000L, 57.15200, 65.52780),
            LiveTrackPoint(3000L, 57.15200, 65.52860)
        )
        // Clean straight match closely following raw GPS
        val cleanMatch = listOf(
            57.15202 to 65.52702,
            57.15202 to 65.52782,
            57.15202 to 65.52862
        )
        assertTrue(OsrmMapMatcher.isMatchedChunkSane(rawChunk, cleanMatch))

        // Overpass detour loop jumping ~160m north to ramp and back
        val detourMatch = listOf(
            57.15200 to 65.52700,
            57.15350 to 65.52780,
            57.15200 to 65.52860
        )
        assertFalse(OsrmMapMatcher.isMatchedChunkSane(rawChunk, detourMatch))

        // Duplicate same-second timestamps become strictly increasing
        val sameSecond = listOf(
            LiveTrackPoint(10_000L, 57.1520, 65.5270),
            LiveTrackPoint(10_400L, 57.1521, 65.5271),
            LiveTrackPoint(10_800L, 57.1522, 65.5272)
        )
        val ts = OsrmMapMatcher.buildStrictlyIncreasingTimestamps(sameSecond)
        assertEquals(listOf(10L, 11L, 12L), ts)
    }

    @Test
    fun splitsSmartSegmentsAndEvaluatesMatchQuality() {
        val pts = listOf(
            LiveTrackPoint(1_000L, 57.1520, 65.5270, smoothedSpeedKmh = 20f),
            LiveTrackPoint(3_000L, 57.1520, 65.5276, smoothedSpeedKmh = 20f),
            // 30s time gap (Freeze Zone / elevator) -> splits segment
            LiveTrackPoint(33_000L, 57.1535, 65.5276, smoothedSpeedKmh = 20f),
            LiveTrackPoint(35_000L, 57.1535, 65.5282, smoothedSpeedKmh = 20f)
        )
        val segments = OsrmMapMatcher.splitIntoSmartSegments(pts)
        assertEquals(2, segments.size)

        val clean = listOf(
            57.15202 to 65.52701,
            57.15202 to 65.52761
        )
        val score = OsrmMapMatcher.evaluateMatchedSegment(segments.first(), clean)
        assertTrue(score != null && score < 5.0)

        // Overpass jump > 38m rejected so courtyard/bridge stays raw GPS
        val overpassJump = listOf(
            57.15200 to 65.52700,
            57.15250 to 65.52730,
            57.15200 to 65.52760
        )
        assertEquals(null, OsrmMapMatcher.evaluateMatchedSegment(segments.first(), overpassJump))
    }
}
