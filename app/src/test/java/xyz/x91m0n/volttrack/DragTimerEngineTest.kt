package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.tracking.DragDiscipline
import xyz.x91m0n.volttrack.tracking.DragPhase
import xyz.x91m0n.volttrack.tracking.DragTimerEngine
import xyz.x91m0n.volttrack.tracking.evaluateGpsQuality

class DragTimerEngineTest {

    @Test
    fun gpsQualityWarnsWheneverNotIdeal() {
        val ideal = evaluateGpsQuality(accuracyMeters = 3.5f, satellitesUsed = 12, updateHz = 5f, isFresh = true)
        assertTrue(ideal.isIdeal)
        assertNull(ideal.warningText)

        val mediocre = evaluateGpsQuality(accuracyMeters = 7.0f, satellitesUsed = 12, updateHz = 5f, isFresh = true)
        assertFalse(mediocre.isIdeal)
        assertNotNull(mediocre.warningText)
        assertTrue(mediocre.warningText!!.contains("открытую местность"))

        val lowSats = evaluateGpsQuality(accuracyMeters = 4.0f, satellitesUsed = 5, updateHz = 5f, isFresh = true)
        assertFalse(lowSats.isIdeal)
        assertNotNull(lowSats.warningText)

        val stale = evaluateGpsQuality(accuracyMeters = 2.0f, satellitesUsed = 14, updateHz = 5f, isFresh = false)
        assertFalse(stale.isIdeal)
        assertNotNull(stale.warningText)
    }

    @Test
    fun measuresZeroTo30WithSubTickInterpolationAndAutoArms() {
        val engine = DragTimerEngine(DragDiscipline.ZERO_30)
        // Moving -> WAITING_STOP
        val s0 = engine.onSample(57.1500, 65.5200, speedKmh = 10f, accuracyMeters = 3f, timestampMs = 1000L, satellitesUsed = 12)
        assertEquals(DragPhase.WAITING_STOP, s0.phase)
        // Come to stop -> ARMED
        val s1 = engine.onSample(57.1500, 65.5200, speedKmh = 0f, accuracyMeters = 3f, timestampMs = 2000L, satellitesUsed = 12)
        assertEquals(DragPhase.ARMED, s1.phase)
        // Launch
        val s2 = engine.onSample(57.15001, 65.5200, speedKmh = 10f, accuracyMeters = 3f, timestampMs = 2500L, satellitesUsed = 12)
        assertEquals(DragPhase.RUNNING, s2.phase)
        // Cross 30 km/h linearly between 20 and 40 km/h at t=4000..5000ms
        engine.onSample(57.1501, 65.5200, speedKmh = 20f, accuracyMeters = 3f, timestampMs = 4000L, satellitesUsed = 12)
        val finish = engine.onSample(57.1502, 65.5200, speedKmh = 40f, accuracyMeters = 3f, timestampMs = 5000L, satellitesUsed = 12)
        assertEquals(DragPhase.FINISHED, finish.phase)
        assertTrue(finish.runHadIdealGps)
        assertNotNull(finish.finalTimeSec)
        assertTrue(finish.splits.any { it.id == "0_20" })
        assertTrue(finish.splits.any { it.id == "0_30" })
        // 30 km/h is halfway between 20 (t=4000) and 40 (t=5000), so ~4500ms - start(~2250ms) = ~2.25s
        assertEquals(2.25, finish.finalTimeSec!!, 0.05)
    }

    @Test
    fun recordsAllSplitsAndMarksNonIdealGps() {
        val engine = DragTimerEngine(DragDiscipline.ALL_SPLITS)
        engine.onSample(57.1500, 65.5200, 0f, 3f, 0L, 12)
        engine.onSample(57.15001, 65.5200, 5f, 3f, 500L, 12)
        // Realistic acceleration: avg ~20 km/h for 3s (~17m), then ~47 km/h for 4s (~52m), then ~61 km/h for 3s (~51m)
        engine.onSample(57.15015, 65.5200, 35f, 14f, 3500L, 6)
        engine.onSample(57.15062, 65.5200, 60f, 14f, 7500L, 6)
        val st = engine.onSample(57.15110, 65.5200, 62f, 14f, 10500L, 6)
        assertFalse(st.runHadIdealGps)
        assertTrue(st.splits.any { it.id == "0_30" })
        assertTrue(st.splits.any { it.id == "0_60" })
        assertTrue(st.splits.any { it.id == "100m" })
    }
}
