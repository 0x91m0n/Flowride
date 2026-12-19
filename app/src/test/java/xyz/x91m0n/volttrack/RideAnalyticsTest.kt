package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import xyz.x91m0n.volttrack.domain.RideAnalytics
import xyz.x91m0n.volttrack.domain.StatsPeriod

class RideAnalyticsTest {

    @Test
    fun computesWeeklySummaryIgnoringMocksAndUnfinishedRides() {
        val now = 100L * 24L * 3600L * 1000L
        val twoDaysAgo = now - 2L * 24L * 3600L * 1000L
        val twentyDaysAgo = now - 20L * 24L * 3600L * 1000L

        val rides = listOf(
            RideEntity(id = 1, startedAtMs = twoDaysAgo, endedAtMs = twoDaysAgo + 600_000L, isMock = false, distanceMeters = 5000.0, movingDurationMs = 600_000L, maxSpeedKmh = 42f),
            RideEntity(id = 2, startedAtMs = twoDaysAgo + 1000L, endedAtMs = twoDaysAgo + 300_000L, isMock = true, distanceMeters = 9000.0, movingDurationMs = 300_000L, maxSpeedKmh = 60f),
            RideEntity(id = 3, startedAtMs = twoDaysAgo + 2000L, endedAtMs = null, isMock = false, distanceMeters = 2000.0, movingDurationMs = 200_000L, maxSpeedKmh = 30f),
            RideEntity(id = 4, startedAtMs = twentyDaysAgo, endedAtMs = twentyDaysAgo + 900_000L, isMock = false, distanceMeters = 12000.0, movingDurationMs = 900_000L, maxSpeedKmh = 58f)
        )
        val plays = listOf(
            RideTrackPlayEntity(id = 1, rideId = 1, title = "Nightcall", artist = "Kavinsky", startedAtMs = twoDaysAgo, listenedSeconds = 200),
            RideTrackPlayEntity(id = 2, rideId = 4, title = "Nightcall", artist = "Kavinsky", startedAtMs = twentyDaysAgo, listenedSeconds = 180),
            RideTrackPlayEntity(id = 3, rideId = 4, title = "Resonance", artist = "HOME", startedAtMs = twentyDaysAgo, listenedSeconds = 150)
        )

        val week = RideAnalytics.compute(rides, plays, StatsPeriod.WEEK, now)
        assertEquals(1, week.rideCount)
        assertEquals(5.0, week.totalDistanceKm, 1e-4)
        assertEquals(42f, week.maxSpeedKmh, 1e-3f)
        assertEquals(1, week.topTracks.size)

        val month = RideAnalytics.compute(rides, plays, StatsPeriod.MONTH, now)
        assertEquals(2, month.rideCount)
        assertEquals(17.0, month.totalDistanceKm, 1e-4)
        assertEquals(58f, month.maxSpeedKmh, 1e-3f)
        assertEquals(12.0, month.longestRideKm, 1e-4)
        assertEquals(8.5, month.avgRideDistanceKm, 1e-4)
        assertEquals(7, month.weekdayKm.size)
        assertEquals(12, month.monthlyKm.size)
        assertEquals("Nightcall", month.topTracks.first().title)
        assertEquals(2, month.topTracks.first().playCount)
    }

    @Test
    fun computesYearWrappedArchetypeAndTemperatures() {
        val dec19 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 19, 14, 0, 0)
        }.timeInMillis
        val rides = listOf(
            RideEntity(
                id = 10,
                startedAtMs = dec19,
                endedAtMs = dec19 + 600_000L,
                isMock = false,
                distanceMeters = 4500.0,
                movingDurationMs = 600_000L,
                maxSpeedKmh = 38f,
                weatherTempC = -7.0,
                elevationGainMeters = 25.0
            )
        )
        val wrapped = RideAnalytics.computeForYear(rides, emptyList(), 2026)
        assertEquals(1, wrapped.rideCount)
        assertEquals(-7.0, wrapped.coldestTempC ?: 0.0, 1e-3)
        assertEquals(25.0, wrapped.totalElevationGainM, 1e-3)
        assertEquals("Покоритель морозов ❄", wrapped.archetypeTitle)
    }
}
