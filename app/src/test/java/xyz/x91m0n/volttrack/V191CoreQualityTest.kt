package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.TrackEditorEngine
import xyz.x91m0n.volttrack.domain.TrackSpikeCleaner
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.HeatmapFrequencyBuilder
import xyz.x91m0n.volttrack.map.SpeedGradientBuilder
import xyz.x91m0n.volttrack.tracking.RideTelemetryEngine

class V191CoreQualityTest {

    @Test
    fun removesFourPoint100mOrangeNeedleAndPreservesStreetPath() {
        // Reproduces Screenshot 1: straight street north with a 4-point 100m out-and-back needle
        val rideWithNeedle = listOf(
            LiveTrackPoint(1_000L, 57.15200, 65.52700, smoothedSpeedKmh = 18f),
            LiveTrackPoint(3_000L, 57.15220, 65.52700, smoothedSpeedKmh = 18f),
            // 4-point Fused NLP needle shooting ~95m southwest and returning
            LiveTrackPoint(5_000L, 57.15185, 65.52625, smoothedSpeedKmh = 30f),
            LiveTrackPoint(7_000L, 57.15150, 65.52560, smoothedSpeedKmh = 34.3f),
            LiveTrackPoint(9_000L, 57.15188, 65.52630, smoothedSpeedKmh = 28f),
            LiveTrackPoint(11_000L, 57.15228, 65.52702, smoothedSpeedKmh = 18f),
            LiveTrackPoint(13_000L, 57.15250, 65.52702, smoothedSpeedKmh = 18f)
        )
        val (cleaned, removed) = TrackSpikeCleaner.cleanSpikes(rideWithNeedle)
        assertTrue("Expected needle points removed, got $removed", removed >= 3)
        assertTrue("Needle tip must be gone", cleaned.none { it.longitude < 65.5265 })
        assertEquals(57.15200, cleaned.first().latitude, 1e-6)
        assertEquals(57.15250, cleaned.last().latitude, 1e-6)
    }

    @Test
    fun liveEngineScrubsMultiPointNeedleAndResetsFakeMaxSpeed() {
        val engine = RideTelemetryEngine()
        engine.startRide(nowMs = 0L)

        engine.processLocation(57.15200, 65.52700, 80.0, 5.0f, 0f, 6f, 1_000L)
        engine.processLocation(57.15220, 65.52700, 80.0, 5.0f, 0f, 6f, 4_000L)
        // Gradual 4-point needle (each leg ~20–25m over 4s so it passes single-step jump guard)
        engine.processLocation(57.15200, 65.52668, 80.0, 6.0f, 225f, 12f, 8_000L)
        engine.processLocation(57.15180, 65.52635, 80.0, 9.5f, 225f, 12f, 12_000L) // fake 34 km/h tip
        engine.processLocation(57.15202, 65.52670, 80.0, 6.0f, 45f, 12f, 16_000L)
        val closed = engine.processLocation(57.15226, 65.52702, 80.0, 5.0f, 45f, 6f, 20_000L)

        assertTrue("Needle must be scrubbed live", closed.state.trackPoints.none { it.longitude < 65.5265 })
        assertTrue("Fake 34 km/h tip must not pollute maxSpeedKmh (got ${closed.state.maxSpeedKmh})", closed.state.maxSpeedKmh < 30f)
    }

    @Test
    fun median5AltitudeFilterBlocksSingle46mElevationGlitch() {
        val engine = RideTelemetryEngine()
        engine.startRide(nowMs = 0L)

        engine.processLocation(57.15200, 65.52700, 80.0, 5.0f, 0f, 5f, 1_000L)
        engine.processLocation(57.15210, 65.52700, 80.0, 5.0f, 0f, 5f, 3_000L)
        engine.processLocation(57.15220, 65.52700, 80.0, 5.0f, 0f, 5f, 5_000L)
        // Single bogus +46m Fused/WGS84 altitude jump
        val glitch = engine.processLocation(57.15230, 65.52700, 126.0, 5.0f, 0f, 5f, 7_000L)
        val after = engine.processLocation(57.15240, 65.52700, 80.0, 5.0f, 0f, 5f, 9_000L)

        assertEquals(0.0, glitch.state.elevationGainMeters, 0.01)
        assertEquals(0.0, after.state.elevationGainMeters, 0.01)
        assertEquals(0.0, after.state.elevationLossMeters, 0.01)
    }

    @Test
    fun distanceBasedSpeedGradientStaysStableWhenVertexInserted() {
        val base = (0..10).map { i ->
            val spd = if (i < 5) 12f else 36f
            LiveTrackPoint(i * 2_000L, 57.1500 + i * 0.0005, 65.5200, smoothedSpeedKmh = spd)
        }
        val stopsBefore = SpeedGradientBuilder.buildStopsData(base)

        // Add 15 redundant points strictly inside the slow first 10% segment
        val denseStart = buildList {
            add(base[0])
            for (k in 1..15) {
                val frac = k / 16.0
                add(LiveTrackPoint(k * 100L, 57.1500 + frac * 0.0005, 65.5200, smoothedSpeedKmh = 12f))
            }
            addAll(base.drop(1))
        }
        val stopsAfter = SpeedGradientBuilder.buildStopsData(denseStart)

        val colorBefore75 = stopsBefore.minBy { kotlin.math.abs(it.progress - 0.75) }.colorInt
        val colorAfter75 = stopsAfter.minBy { kotlin.math.abs(it.progress - 0.75) }.colorInt
        assertEquals("Editing first segment must not shift color at 75% progress!", colorBefore75, colorAfter75)
    }

    @Test
    fun editorCutRangeMoveVertexAndTruthfulMaxSpeedRecompute() {
        val pts = listOf(
            LiveTrackPoint(0L, 57.15000, 65.52000, smoothedSpeedKmh = 18f),
            LiveTrackPoint(2_000L, 57.15020, 65.52000, smoothedSpeedKmh = 19f),
            LiveTrackPoint(4_000L, 57.15025, 65.52100, smoothedSpeedKmh = 34.3f), // bad spike
            LiveTrackPoint(6_000L, 57.15030, 65.52120, smoothedSpeedKmh = 31.0f), // bad spike
            LiveTrackPoint(8_000L, 57.15040, 65.52000, smoothedSpeedKmh = 20f)
        )
        val (cut, removed) = TrackEditorEngine.cutRange(pts, 1, 4)
        assertEquals(2, removed)
        assertEquals(3, cut.size)

        val moved = TrackEditorEngine.moveVertex(cut, 1, 57.15022, 65.52005)
        assertEquals(57.15022, moved[1].latitude, 1e-6)
        assertEquals(19f, moved[1].smoothedSpeedKmh, 0.01f)

        val oldRide = RideEntity(
            id = 1L, startedAtMs = 0L, endedAtMs = 8_000L,
            totalDurationMs = 8_000L, movingDurationMs = 8_000L,
            maxSpeedKmh = 34.3f, distanceMeters = 500.0
        )
        val recomputed = TrackEditorEngine.recomputeRideStats(oldRide, moved)
        assertEquals(20f, recomputed.maxSpeedKmh, 0.01f)
    }

    @Test
    fun heatmapKeepsAllStreetSegmentsWithoutMidStreetGaps() {
        // 60 distinct short street rides -> previously truncated by MAX_OUTPUT_SEGMENTS = 450
        val tracks = (0 until 60).map { r ->
            val latBase = 57.10 + r * 0.002
            (0..20).map { i ->
                LiveTrackPoint(i * 1000L, latBase, 65.50 + i * 0.0005, smoothedSpeedKmh = 20f)
            }
        }
        val segs = HeatmapFrequencyBuilder.build(tracks)
        assertEquals("Every distinct street must stay intact", 60, segs.size)
    }
}
