package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.domain.RideMusicStats
import xyz.x91m0n.volttrack.domain.TrackSpikeCleaner
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.network.OsrmMapMatcher
import xyz.x91m0n.volttrack.tracking.CrashDetector
import xyz.x91m0n.volttrack.tracking.RideTelemetryEngine

class V190UpgradeTest {

    @Test
    fun trackSpikeCleanerRemovesIntersectionSpikeAndKeepsNormalTurn() {
        val withSpike = listOf(
            LiveTrackPoint(1000L, 57.15200, 65.52700),
            LiveTrackPoint(2000L, 57.15210, 65.52700),
            LiveTrackPoint(3000L, 57.15212, 65.52755), // ~33m east lightning-bolt spike
            LiveTrackPoint(4000L, 57.15220, 65.52702),
            LiveTrackPoint(5000L, 57.15235, 65.52702)
        )
        val (cleaned, removed) = TrackSpikeCleaner.cleanSpikes(withSpike)
        assertEquals(1, removed)
        assertEquals(4, cleaned.size)
        assertTrue(cleaned.none { it.timestampMs == 3000L })

        // Normal 90-degree street turn must be preserved
        val turn = listOf(
            LiveTrackPoint(1000L, 57.15200, 65.52700),
            LiveTrackPoint(3000L, 57.15230, 65.52700),
            LiveTrackPoint(5000L, 57.15230, 65.52760)
        )
        val (cleanTurn, removedTurn) = TrackSpikeCleaner.cleanSpikes(turn)
        assertEquals(0, removedTurn)
        assertEquals(3, cleanTurn.size)
    }

    @Test
    fun crashDetectorIgnoresPotholeAndDetectsImpactPlusStopOrFall() {
        val detector = CrashDetector(enabled = true, sensitivity = "medium")

        // Pothole hit at 25 km/h followed by continued riding at 22 km/h -> NO crash alert
        assertNull(detector.onSample(magG = 4.2f, gx = 0f, gy = 0f, gz = 1f, speedKmh = 25f, nowMs = 1_000L))
        assertNull(detector.onSample(magG = 3.5f, gx = 0f, gy = 0f, gz = 1f, speedKmh = 25f, nowMs = 1_040L))
        assertNull(detector.onSample(magG = 1.0f, gx = 0f, gy = 0f, gz = 1f, speedKmh = 22f, nowMs = 4_000L))

        // Real crash: sustained impact at 28 km/h followed by sudden stop + tilted gravity -> DETECTED
        assertNull(detector.onSample(magG = 4.5f, gx = 0f, gy = 0f, gz = 1f, speedKmh = 28f, nowMs = 10_000L))
        assertNull(detector.onSample(magG = 3.6f, gx = 0f, gy = 0f, gz = 1f, speedKmh = 26f, nowMs = 10_050L))
        val crash = detector.onSample(magG = 0.3f, gx = 1f, gy = 0f, gz = 0f, speedKmh = 0.5f, nowMs = 13_200L)
        assertNotNull(crash)
        assertEquals("crash", crash!!.type)
        assertTrue(crash.peakG >= 4.5f)
    }

    @Test
    fun rideTelemetryScrubsOnlineVSpikeAndKeepsDistanceAccurate() {
        val engine = RideTelemetryEngine()
        engine.startRide(nowMs = 0L)

        engine.processLocation(57.15200, 65.52700, 80.0, 5.5f, 0f, 6f, 1_000L)
        engine.processLocation(57.15215, 65.52700, 80.0, 5.5f, 0f, 6f, 3_000L)
        // Spike ~28m east
        engine.processLocation(57.15216, 65.52748, 80.0, 6.0f, 88f, 10f, 4_500L)
        // Back on straight road north
        val res = engine.processLocation(57.15230, 65.52700, 80.0, 5.5f, 0f, 6f, 6_000L)

        // Online scrubber should have removed the middle spike vertex (or jump guard blocked it)
        assertEquals(3, res.state.trackPoints.size)
        assertTrue(res.state.distanceMeters in 25.0..45.0)
        assertTrue(res.state.trackPoints.none { it.longitude > 65.5272 })
    }

    @Test
    fun rideTelemetryRetroactiveScrubberRemovesSlowVSpike() {
        val engine = RideTelemetryEngine()
        engine.startRide(nowMs = 0L)

        engine.processLocation(57.15200, 65.52700, 80.0, 5.5f, 0f, 6f, 1_000L)
        engine.processLocation(57.15215, 65.52700, 80.0, 5.5f, 0f, 6f, 3_500L)
        // Slower spike ~28m east over 2.5s (~41 km/h, passes jump guard)
        engine.processLocation(57.15216, 65.52748, 80.0, 5.5f, 88f, 10f, 6_000L)
        // Back on straight road north over 2.5s
        val res = engine.processLocation(57.15230, 65.52700, 80.0, 5.5f, 0f, 6f, 8_500L)

        assertEquals(3, res.state.trackPoints.size)
        assertTrue(res.state.trackPoints.none { it.longitude > 65.5272 })
        assertTrue(res.state.distanceMeters in 25.0..45.0)
    }

    @Test
    fun rideMusicStatsComputesPerTrackSpeedAndReplayLookup() {
        val pts = listOf(
            LiveTrackPoint(10_000L, 57.1520, 65.5270, smoothedSpeedKmh = 20f),
            LiveTrackPoint(20_000L, 57.1525, 65.5270, smoothedSpeedKmh = 30f),
            LiveTrackPoint(40_000L, 57.1530, 65.5270, smoothedSpeedKmh = 15f),
            LiveTrackPoint(50_000L, 57.1533, 65.5270, smoothedSpeedKmh = 17f)
        )
        val plays = listOf(
            RideTrackPlayEntity(id = 1L, rideId = 1L, title = "Fast", artist = "A", startedAtMs = 10_000L, listenedSeconds = 20),
            RideTrackPlayEntity(id = 2L, rideId = 1L, title = "Chill", artist = "B", startedAtMs = 35_000L, listenedSeconds = 25)
        )
        val stats = RideMusicStats.computePerTrackStats(pts, plays)
        assertEquals(25f, stats[1L]!!.avgSpeedKmh, 0.1f)
        assertEquals(16f, stats[2L]!!.avgSpeedKmh, 0.1f)
        assertEquals(1L, RideMusicStats.fastestTrackId(stats))

        assertEquals("Fast", RideMusicStats.findTrackAtTimestamp(plays, 22_000L)?.title)
        assertEquals("Chill", RideMusicStats.findTrackAtTimestamp(plays, 48_000L)?.title)
        assertNull(RideMusicStats.findTrackAtTimestamp(plays, 90_000L))
    }

    @Test
    fun perLegRouteParserAndHybridStitchKeepCleanRoadAndRejectDetour() {
        val sampleJson = """
            {
              "code": "Ok",
              "routes": [
                {
                  "legs": [
                    {
                      "distance": 110.0,
                      "steps": [
                        { "geometry": { "type": "LineString", "coordinates": [[65.52700, 57.15200], [65.52702, 57.15250]] } },
                        { "geometry": { "type": "LineString", "coordinates": [[65.52702, 57.15250], [65.52702, 57.15300]] } }
                      ]
                    },
                    {
                      "distance": 260.0,
                      "steps": [
                        { "geometry": { "type": "LineString", "coordinates": [[65.52700, 57.15300], [65.52900, 57.15350], [65.52700, 57.15400]] } }
                      ]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val legs = OsrmMapMatcher.parseRouteLegsGeometry(sampleJson)
        assertEquals(2, legs.size)
        assertEquals(3, legs[0].size) // duplicate boundary vertex deduped
        assertEquals(3, legs[1].size)

        val segment = listOf(
            LiveTrackPoint(1_000L, 57.15200, 65.52700, smoothedSpeedKmh = 20f),
            LiveTrackPoint(6_000L, 57.15250, 65.52700, smoothedSpeedKmh = 22f),
            LiveTrackPoint(11_000L, 57.15300, 65.52700, smoothedSpeedKmh = 24f),
            LiveTrackPoint(16_000L, 57.15350, 65.52700, smoothedSpeedKmh = 20f),
            LiveTrackPoint(21_000L, 57.15400, 65.52700, smoothedSpeedKmh = 18f)
        )
        val (stitched, counts) = OsrmMapMatcher.stitchHybridLegs(
            segment = segment,
            anchorIndices = listOf(0, 2, 4),
            snappedLegs = legs
        )
        // Leg 0 cleanly snapped, leg 1 (~120m detour) rejected and fell back to raw GPS!
        assertEquals(1, counts.first)
        assertEquals(1, counts.second)
        assertTrue(stitched.size >= 4)
        // All timestamps must be strictly non-decreasing (no backward overlap jumps)
        for (i in 1 until stitched.size) {
            assertTrue(stitched[i].timestampMs >= stitched[i - 1].timestampMs)
        }
        // Detour point east (~65.52900) must NOT appear in stitched output
        assertTrue(stitched.none { it.longitude > 65.5275 })
    }
}
