package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.SuspensionCalibrator
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint
import xyz.x91m0n.volttrack.map.HeatmapFrequencyBuilder
import xyz.x91m0n.volttrack.tracking.ScooterImuEngine
import xyz.x91m0n.volttrack.ui.components.MarkdownBlock
import xyz.x91m0n.volttrack.ui.components.parseMarkdownBlocks

class SuspensionAndHeatmapTest {

    @Test
    fun calibratesSuspensionScaleFromMarkedRoughSegments() {
        val points = mutableListOf<LiveTrackPoint>()
        // 1 km straight line, first half smooth (rms=0.6), second half rough (rms=1.4)
        for (i in 0..20) {
            val lat = 57.1500 + i * 0.00045
            val rms = if (i < 10) 0.6f else 1.4f
            points.add(LiveTrackPoint(i * 5_000L, lat, 65.5200, smoothedSpeedKmh = 22f, roughnessRms = rms))
        }
        val segments = SuspensionCalibrator.buildSegments(points, targetSegmentCount = 6, currentScale = 1.0f)
        assertTrue(segments.size >= 4)

        // Nothing marked -> null
        assertNull(SuspensionCalibrator.computeCalibration(segments, emptySet()))

        // Mark rough tail segments
        val roughIds = segments.filter { it.medianRms >= 1.2f }.map { it.index }.toSet()
        val cal = SuspensionCalibrator.computeCalibration(segments, roughIds)
        assertNotNull(cal)
        // 2.75 / 1.40 ~= 1.96x
        assertTrue(cal!!.scale in 1.7f..2.2f)

        // Verify ScooterImuEngine applies calibration scale
        val imu = ScooterImuEngine()
        imu.setMountMode("mount")
        imu.updateGravity(0f, 0f, 9.80665f)
        imu.onLinearAcceleration(0f, 0f, 1.0f, 1_000L)
        val unscaled = imu.snapshot(1_000L).roadRoughnessRms
        imu.setCalibrationScale(cal.scale)
        imu.onLinearAcceleration(0f, 0f, 1.0f, 1_050L)
        val scaled = imu.snapshot(1_050L).roadRoughnessRms
        assertEquals(unscaled * cal.scale, scaled, 0.05f)
    }

    @Test
    fun heatmapFrequencyBuilderAssignsExpectedTiers() {
        val baseTrack = listOf(
            LiveTrackPoint(0L, 57.1500, 65.5200),
            LiveTrackPoint(1000L, 57.1505, 65.5200)
        )
        assertEquals(1, HeatmapFrequencyBuilder.build(listOf(baseTrack)).first().tier)
        assertEquals(2, HeatmapFrequencyBuilder.build(List(3) { baseTrack }).first().tier)
        assertEquals(3, HeatmapFrequencyBuilder.build(List(5) { baseTrack }).first().tier)
        assertEquals(4, HeatmapFrequencyBuilder.build(List(9) { baseTrack }).first().tier)
    }

    @Test
    fun markdownReleaseNotesParserStripsRawSyntaxIntoBlocks() {
        val md = """
            ## Flowride v1.8.0
            ### Новое
            - **Пресеты графики:** `Эконом`, `Баланс`, `Ультра 3D`
            * Простой пункт
            Обычная строка
        """.trimIndent()
        val blocks = parseMarkdownBlocks(md)
        assertEquals(5, blocks.size)
        assertEquals(MarkdownBlock.Heading(2, "Flowride v1.8.0"), blocks[0])
        assertEquals(MarkdownBlock.Heading(3, "Новое"), blocks[1])
        assertTrue(blocks[2] is MarkdownBlock.Bullet)
        assertEquals(MarkdownBlock.Bullet(0, "Простой пункт"), blocks[3])
        assertEquals(MarkdownBlock.Paragraph("Обычная строка"), blocks[4])
    }
}
