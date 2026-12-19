package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import xyz.x91m0n.volttrack.ble.HeartRateBleParser

class HeartRateBleParserTest {

    @Test
    fun parsesUint8AndUint16BleHeartRateMeasurements() {
        // Flags 0x00 = UINT8 format, BPM = 134
        val uint8Packet = byteArrayOf(0x00, 134.toByte())
        assertEquals(134, HeartRateBleParser.parseHeartRateMeasurement(uint8Packet))

        // Flags 0x01 = UINT16 little-endian format, BPM = 162
        val uint16Packet = byteArrayOf(0x01, 162.toByte(), 0x00)
        assertEquals(162, HeartRateBleParser.parseHeartRateMeasurement(uint16Packet))

        // Invalid / out-of-range packets return null
        assertNull(HeartRateBleParser.parseHeartRateMeasurement(byteArrayOf(0x00)))
        assertNull(HeartRateBleParser.parseHeartRateMeasurement(byteArrayOf(0x00, 10)))
    }
}
