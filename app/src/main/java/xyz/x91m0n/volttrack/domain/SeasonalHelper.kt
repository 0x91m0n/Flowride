package xyz.x91m0n.volttrack.domain

import java.util.Calendar

object SeasonalHelper {
    /**
     * Returns true during the final weeks of the year (Dec 15–31) and New Year holidays (Jan 1–10).
     */
    fun isYearEndSeason(month1Based: Int, dayOfMonth: Int): Boolean {
        return (month1Based == 12 && dayOfMonth >= 15) ||
            (month1Based == 1 && dayOfMonth <= 10)
    }

    fun isYearEndSeasonNow(): Boolean {
        val cal = Calendar.getInstance()
        return isYearEndSeason(
            month1Based = cal.get(Calendar.MONTH) + 1,
            dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    /**
     * In early January, "Итоги года" highlights the just-completed year; otherwise the current year.
     */
    fun wrappedTargetYear(year: Int, month1Based: Int): Int {
        return if (month1Based == 1) year - 1 else year
    }

    fun wrappedTargetYearNow(): Int {
        val cal = Calendar.getInstance()
        return wrappedTargetYear(
            year = cal.get(Calendar.YEAR),
            month1Based = cal.get(Calendar.MONTH) + 1
        )
    }
}
