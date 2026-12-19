package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.domain.SeasonalHelper

class SeasonalHelperTest {

    @Test
    fun activatesYearEndSeasonOnlyInFinalWeeksAndEarlyJanuary() {
        assertTrue(SeasonalHelper.isYearEndSeason(12, 15))
        assertTrue(SeasonalHelper.isYearEndSeason(12, 19))
        assertTrue(SeasonalHelper.isYearEndSeason(12, 31))
        assertTrue(SeasonalHelper.isYearEndSeason(1, 1))
        assertTrue(SeasonalHelper.isYearEndSeason(1, 10))

        assertFalse(SeasonalHelper.isYearEndSeason(12, 14))
        assertFalse(SeasonalHelper.isYearEndSeason(1, 11))
        assertFalse(SeasonalHelper.isYearEndSeason(7, 20))
    }

    @Test
    fun selectsPreviousYearInJanuary() {
        assertEquals(2026, SeasonalHelper.wrappedTargetYear(2026, 12))
        assertEquals(2026, SeasonalHelper.wrappedTargetYear(2027, 1))
    }
}
