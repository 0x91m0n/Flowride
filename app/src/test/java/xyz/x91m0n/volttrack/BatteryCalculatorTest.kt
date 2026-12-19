package xyz.x91m0n.volttrack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import xyz.x91m0n.volttrack.data.db.ScooterProfileEntity
import xyz.x91m0n.volttrack.domain.BatteryCalculator

class BatteryCalculatorTest {

    private val profile14S = ScooterProfileEntity(
        seriesCells = 14,
        nominalVoltage = 52.0,
        fullVoltage = 58.8,
        cutoffVoltage = 42.0,
        capacityWh = 1040.0
    )

    @Test
    fun socCurveHandlesFullCutoffAndMidpoint() {
        assertEquals(100.0, BatteryCalculator.voltageToSocPercent(58.8, profile14S), 0.1)
        assertEquals(0.0, BatteryCalculator.voltageToSocPercent(42.0, profile14S), 0.1)
        val mid = BatteryCalculator.voltageToSocPercent(51.5, profile14S)
        assertTrue("Expected realistic mid SoC around 40..65%, got $mid", mid in 40.0..65.0)
    }

    @Test
    fun calculatesWhPerKmAndEstimatedRange() {
        val result = BatteryCalculator.calculateConsumption(
            startVoltage = 58.0,
            endVoltage = 52.4,
            distanceMeters = 20_000.0,
            profile = profile14S
        )
        assertTrue(result.consumedWh > 200.0)
        assertNotNull(result.whPerKm)
        assertTrue(result.whPerKm!! in 10.0..35.0)

        val range = BatteryCalculator.estimateRemainingRangeKm(52.4, profile14S, result.whPerKm!!)
        assertNotNull(range)
        assertTrue(range!! > 15.0)
    }
}
