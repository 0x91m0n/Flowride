package xyz.x91m0n.volttrack.domain

import xyz.x91m0n.volttrack.data.db.RideEntity
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity

data class BatteryConsumptionResult(
    val startSocPercent: Double,
    val endSocPercent: Double,
    val consumedWh: Double,
    val whPerKm: Double?
)

object BatteryCalculator {
    // Realistic resting Li-Ion 18650/21700 per-cell voltage -> SoC% curve
    private val cellCurve = listOf(
        3.00 to 0.0,
        3.20 to 4.0,
        3.40 to 12.0,
        3.55 to 25.0,
        3.68 to 45.0,
        3.80 to 62.0,
        3.92 to 76.0,
        4.05 to 88.0,
        4.15 to 96.0,
        4.20 to 100.0
    )

    fun voltageToSocPercent(packVoltage: Double, profile: ScooterProfileEntity): Double {
        if (profile.seriesCells <= 0) return 0.0
        val minV = profile.cutoffVoltage.coerceAtLeast(profile.seriesCells * 2.7)
        val maxV = profile.fullVoltage.coerceAtLeast(minV + 1.0)
        // Map user's custom cutoff..full onto 3.00..4.20 normalized cell voltage so custom packs behave intuitively
        val normalizedFrac = ((packVoltage - minV) / (maxV - minV)).coerceIn(0.0, 1.0)
        val equivCellV = 3.00 + normalizedFrac * (4.20 - 3.00)

        for (i in 0 until cellCurve.lastIndex) {
            val (v0, soc0) = cellCurve[i]
            val (v1, soc1) = cellCurve[i + 1]
            if (equivCellV <= v1) {
                val t = ((equivCellV - v0) / (v1 - v0)).coerceIn(0.0, 1.0)
                return soc0 + t * (soc1 - soc0)
            }
        }
        return 100.0
    }

    fun calculateConsumption(
        startVoltage: Double,
        endVoltage: Double,
        distanceMeters: Double,
        profile: ScooterProfileEntity
    ): BatteryConsumptionResult {
        val startSoc = voltageToSocPercent(startVoltage, profile)
        val endSoc = voltageToSocPercent(endVoltage, profile)
        val deltaSoc = (startSoc - endSoc).coerceAtLeast(0.0)
        val consumedWh = profile.capacityWh * (deltaSoc / 100.0)
        val distanceKm = distanceMeters / 1000.0
        val whPerKm = if (distanceKm >= 0.1 && consumedWh > 0.0) consumedWh / distanceKm else null
        return BatteryConsumptionResult(
            startSocPercent = startSoc,
            endSocPercent = endSoc,
            consumedWh = consumedWh,
            whPerKm = whPerKm
        )
    }

    fun averageHistoricalWhPerKm(rides: List<RideEntity>, fallbackWhPerKm: Double = 18.0): Double {
        val valid = rides.mapNotNull { it.whPerKm }.filter { it in 5.0..65.0 }
        return if (valid.isEmpty()) fallbackWhPerKm else valid.take(10).average()
    }

    fun estimateRemainingRangeKm(
        currentVoltage: Double?,
        profile: ScooterProfileEntity,
        historicalWhPerKm: Double
    ): Double? {
        val v = currentVoltage ?: return null
        val soc = voltageToSocPercent(v, profile)
        val remainingWh = profile.capacityWh * (soc / 100.0)
        val rate = historicalWhPerKm.coerceIn(6.0, 60.0)
        return (remainingWh / rate).coerceAtLeast(0.0)
    }
}
