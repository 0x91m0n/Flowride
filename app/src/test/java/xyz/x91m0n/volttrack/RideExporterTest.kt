package xyz.x91m0n.volttrack

import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.domain.RideExporter
import xyz.x91m0n.volttrack.domain.model.LiveTrackPoint

class RideExporterTest {

    private val sampleRide = RideEntity(
        id = 7L,
        startedAtMs = 1_700_000_000_000L,
        endedAtMs = 1_700_000_600_000L,
        distanceMeters = 4200.0,
        totalDurationMs = 600_000L,
        movingDurationMs = 520_000L,
        totalAvgSpeedKmh = 25.2f,
        movingAvgSpeedKmh = 29.1f,
        maxSpeedKmh = 41.5f,
        whPerKm = 19.4,
        weatherTempC = 14.0
    )

    private val samplePoints = listOf(
        LiveTrackPoint(1_700_000_000_000L, 57.1522, 65.5272, 82.0, 15f, 15f),
        LiveTrackPoint(1_700_000_060_000L, 57.1560, 65.5340, 84.5, 32f, 30f)
    )

    @Test
    fun buildsValidGpxAndGeoJson() {
        val gpx = RideExporter.buildGpx(sampleRide, samplePoints, emptyList())
        assertTrue(gpx.contains("<gpx version=\"1.1\""))
        assertTrue(gpx.contains("<trkpt lat=\"57.1522000\" lon=\"65.5272000\">"))
        assertTrue(gpx.contains("</gpx>"))

        val geoJson = RideExporter.buildGeoJson(sampleRide, samplePoints, emptyList())
        assertTrue(geoJson.contains("\"FeatureCollection\""))
        assertTrue(geoJson.contains("\"LineString\""))
        assertTrue(geoJson.contains("65.5272"))
    }
}
