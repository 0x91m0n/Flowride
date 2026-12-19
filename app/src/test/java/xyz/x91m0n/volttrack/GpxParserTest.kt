package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.GpxParser

class GpxParserTest {

    @Test
    fun parsesTrackPointsWithMixedAttributeOrdersAndQuotes() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1">
              <trk><trkseg>
                <trkpt lat="57.152200" lon="65.527200"><ele>80</ele></trkpt>
                <trkpt lon='65.531100' lat='57.154400' />
                <trkpt lat="999.0" lon="65.5" />
              </trkseg></trk>
            </gpx>
        """.trimIndent()
        val pts = GpxParser.parse(xml)
        assertEquals(2, pts.size)
        assertEquals(57.1522, pts[0].first, 1e-6)
        assertEquals(65.5272, pts[0].second, 1e-6)
        assertEquals(57.1544, pts[1].first, 1e-6)
        assertEquals(65.5311, pts[1].second, 1e-6)
    }

    @Test
    fun parsesRoutePointsAndHandlesEmpty() {
        assertTrue(GpxParser.parse("").isEmpty())
        val xml = """<gpx><rte><rtept lat="55.75" lon="37.61"></rtept></rte></gpx>"""
        val pts = GpxParser.parse(xml)
        assertEquals(1, pts.size)
        assertEquals(55.75, pts[0].first, 1e-6)
    }
}
