package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.RideTrackPlayEntity
import java.util.Calendar

enum class StatsPeriod(val label: String, val durationMs: Long?) {
    WEEK("Неделя", 7L * 24L * 3600L * 1000L),
    MONTH("Месяц", 30L * 24L * 3600L * 1000L),
    ALL("Всё время", null)
}

data class TopTrackStat(
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalListenedSec: Int
)

data class RideAnalyticsSummary(
    val rideCount: Int,
    val totalDistanceKm: Double,
    val totalMovingMs: Long,
    val maxSpeedKmh: Float,
    val longestRideKm: Double,
    val avgMovingSpeedKmh: Float,
    val topTracks: List<TopTrackStat>,
    val weekdayKm: List<Float> = List(7) { 0f },
    val monthlyKm: List<Float> = List(12) { 0f },
    val timeOfDayCounts: List<Int> = List(4) { 0 }, // Morning, Day, Evening, Night
    val totalElevationGainM: Double = 0.0,
    val avgRideDistanceKm: Double = 0.0,
    val coldestTempC: Double? = null,
    val warmestTempC: Double? = null,
    val bestStreakDays: Int = 0,
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val totalWhConsumed: Double? = null,
    val archetypeTitle: String = "Новичок сезона",
    val archetypeSubtitle: String = "Первые километры впереди!",
    val usedMockFallback: Boolean = false
)

object RideAnalytics {
    fun compute(
        rides: List<RideEntity>,
        trackPlays: List<RideTrackPlayEntity>,
        period: StatsPeriod,
        nowMs: Long = System.currentTimeMillis()
    ): RideAnalyticsSummary {
        val minStartMs = period.durationMs?.let { nowMs - it } ?: Long.MIN_VALUE
        val filtered = rides.filter { ride ->
            ride.endedAtMs != null && !ride.isMock && ride.startedAtMs >= minStartMs
        }
        return buildSummary(filtered, trackPlays, usedMockFallback = false)
    }

    fun computeForYear(
        rides: List<RideEntity>,
        trackPlays: List<RideTrackPlayEntity>,
        year: Int
    ): RideAnalyticsSummary {
        val cal = Calendar.getInstance()
        val yearRides = rides.filter { ride ->
            if (ride.endedAtMs == null) return@filter false
            cal.timeInMillis = ride.startedAtMs
            cal.get(Calendar.YEAR) == year
        }
        val realYearRides = yearRides.filter { !it.isMock }
        return if (realYearRides.isNotEmpty()) {
            buildSummary(realYearRides, trackPlays, usedMockFallback = false)
        } else {
            buildSummary(yearRides, trackPlays, usedMockFallback = yearRides.isNotEmpty())
        }
    }

    private fun buildSummary(
        filtered: List<RideEntity>,
        trackPlays: List<RideTrackPlayEntity>,
        usedMockFallback: Boolean
    ): RideAnalyticsSummary {
        val rideIds = filtered.map { it.id }.toSet()

        val totalDistMeters = filtered.sumOf { it.distanceMeters }
        val totalDistKm = totalDistMeters / 1000.0
        val totalMovingMs = filtered.sumOf { it.movingDurationMs }
        val maxSpeed = filtered.maxOfOrNull { it.maxSpeedKmh } ?: 0f
        val longestKm = (filtered.maxOfOrNull { it.distanceMeters } ?: 0.0) / 1000.0
        val avgSpeed = if (totalMovingMs > 1000L) {
            (totalDistKm / (totalMovingMs / 3_600_000.0)).toFloat()
        } else 0f
        val avgRideKm = if (filtered.isNotEmpty()) totalDistKm / filtered.size else 0.0
        val totalElev = filtered.sumOf { it.elevationGainMeters.coerceAtLeast(0.0) }

        val temps = filtered.mapNotNull { it.weatherTempC }
        val coldest = temps.minOrNull()
        val warmest = temps.maxOrNull()

        val hrAvgs = filtered.mapNotNull { it.avgHeartRateBpm }
        val avgHr = if (hrAvgs.isNotEmpty()) hrAvgs.average().toInt() else null
        val maxHr = filtered.mapNotNull { it.maxHeartRateBpm }.maxOrNull()

        val whValues = filtered.mapNotNull { it.consumedWh }
        val totalWh = if (whValues.isNotEmpty()) whValues.sum() else null

        val weekdayKm = FloatArray(7)
        val monthlyKm = FloatArray(12)
        val todCounts = IntArray(4)
        val dayKeys = sortedSetOf<Long>()
        val cal = Calendar.getInstance()

        for (r in filtered) {
            cal.timeInMillis = r.startedAtMs
            val km = (r.distanceMeters / 1000.0).toFloat()
            val dow = cal.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2..Sat=7
            val monFirstIdx = (dow + 5) % 7
            weekdayKm[monFirstIdx] += km

            val monthIdx = cal.get(Calendar.MONTH).coerceIn(0, 11)
            monthlyKm[monthIdx] += km

            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val todIdx = when (hour) {
                in 5..11 -> 0  // Morning
                in 12..17 -> 1 // Day
                in 18..22 -> 2 // Evening
                else -> 3      // Night
            }
            todCounts[todIdx] += 1

            val dayNum = r.startedAtMs / 86_400_000L
            dayKeys.add(dayNum)
        }

        val bestStreak = computeBestStreak(dayKeys.toList())

        val groupedTracks = trackPlays
            .filter { it.rideId in rideIds && it.title.isNotBlank() }
            .groupBy { "${it.artist.trim().lowercase()}|${it.title.trim().lowercase()}" }
            .values
            .map { group ->
                val sample = group.first()
                TopTrackStat(
                    title = sample.title.trim(),
                    artist = sample.artist.trim(),
                    playCount = group.size,
                    totalListenedSec = group.sumOf { it.listenedSeconds.coerceAtLeast(0) }
                )
            }
            .sortedWith(
                compareByDescending<TopTrackStat> { it.playCount }
                    .thenByDescending { it.totalListenedSec }
            )
            .take(5)

        val (archTitle, archSub) = resolveArchetype(
            rideCount = filtered.size,
            totalDistKm = totalDistKm,
            maxSpeed = maxSpeed,
            coldestTemp = coldest,
            todCounts = todCounts
        )

        return RideAnalyticsSummary(
            rideCount = filtered.size,
            totalDistanceKm = totalDistKm,
            totalMovingMs = totalMovingMs,
            maxSpeedKmh = maxSpeed,
            longestRideKm = longestKm,
            avgMovingSpeedKmh = avgSpeed,
            topTracks = groupedTracks,
            weekdayKm = weekdayKm.toList(),
            monthlyKm = monthlyKm.toList(),
            timeOfDayCounts = todCounts.toList(),
            totalElevationGainM = totalElev,
            avgRideDistanceKm = avgRideKm,
            coldestTempC = coldest,
            warmestTempC = warmest,
            bestStreakDays = bestStreak,
            avgHeartRateBpm = avgHr,
            maxHeartRateBpm = maxHr,
            totalWhConsumed = totalWh,
            archetypeTitle = archTitle,
            archetypeSubtitle = archSub,
            usedMockFallback = usedMockFallback
        )
    }

    private fun computeBestStreak(sortedDays: List<Long>): Int {
        if (sortedDays.isEmpty()) return 0
        var best = 1
        var cur = 1
        for (i in 1 until sortedDays.size) {
            if (sortedDays[i] == sortedDays[i - 1] + 1L) {
                cur++
                if (cur > best) best = cur
            } else {
                cur = 1
            }
        }
        return best
    }

    private fun resolveArchetype(
        rideCount: Int,
        totalDistKm: Double,
        maxSpeed: Float,
        coldestTemp: Double?,
        todCounts: IntArray
    ): Pair<String, String> {
        if (rideCount == 0) return "Старт сезона" to "Время записать первый маршрут!"
        val nightCount = todCounts[3]
        val eveningCount = todCounts[2]
        return when {
            coldestTemp != null && coldestTemp <= -5.0 ->
                "Покоритель морозов ❄" to "Не останавливает даже ${coldestTemp.toInt()}°C за бортом"
            nightCount >= (rideCount * 0.4f) && nightCount >= 2 ->
                "Ночной рейсер 🌙" to "Город принадлежит тебе, когда улицы пустеют"
            maxSpeed >= 50f ->
                "Адреналин на максимуме ⚡" to "Разгон до ${maxSpeed.toInt()} км/ч — серьёзный темп"
            totalDistKm >= 150.0 ->
                "Дальнобойщик 🛣" to "Уже позади ${totalDistKm.toInt()} км чистого кайфа"
            eveningCount >= (rideCount * 0.4f) ->
                "Мастер закатов 🌇" to "Лучшие километры — вечером под любимую музыку"
            else ->
                "Городской пилот 🛴" to "Стабильный ритм, свобода от пробок и свой вайб"
        }
    }
}
