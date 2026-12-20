package xyz.x91m0n.volttrack

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.SolarTimeHelper
import java.util.Calendar
import java.util.TimeZone

class SolarTimeHelperTest {

    @Test
    fun tyumenDecemberMiddayIsDayAndMidnightIsNight() {
        val tz = TimeZone.getTimeZone("GMT+5")
        val midday = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 12, 30, 0)
        }.timeInMillis
        val midnight = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 20, 0, 15, 0)
        }.timeInMillis

        val dayInfo = SolarTimeHelper.computeSolarInfo(57.1522, 65.5272, midday, tz)
        val nightInfo = SolarTimeHelper.computeSolarInfo(57.1522, 65.5272, midnight, tz)

        assertTrue("Expected midday to be daylight, got $dayInfo", dayInfo.isDaylight)
        assertFalse("Expected midnight to be night, got $nightInfo", nightInfo.isDaylight)
        assertTrue(dayInfo.sunriseLabel.contains(":"))
        assertTrue(dayInfo.sunsetLabel.contains(":"))
    }

    @Test
    fun tyumenSummerLateEveningIsStillDaylight() {
        val tz = TimeZone.getTimeZone("GMT+5")
        val evening = Calendar.getInstance(tz).apply {
            set(2026, Calendar.JUNE, 21, 21, 0, 0)
        }.timeInMillis

        val info = SolarTimeHelper.computeSolarInfo(57.1522, 65.5272, evening, tz)
        assertTrue("Expected June 21 21:00 in Tyumen to be daylight, got $info", info.isDaylight)
    }
}
