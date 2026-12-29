package `in`.enterweb.slinger.feature.probe

import `in`.enterweb.slinger.feature.probe.engine.PhysicalRackCalculatorsEngine
import `in`.enterweb.slinger.feature.probe.engine.PoeDeviceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PoeBudgetCalculatorTest {

    private val engine = PhysicalRackCalculatorsEngine()

    @Test
    fun testPoeBudgetCalculationUnderLimit() {
        val devices = listOf(
            PoeDeviceItem("1", "Camera 1", "Class 4", 15.0, 2, 30.0, true),
            PoeDeviceItem("2", "AP 1", "Class 6", 30.0, 2, 50.0, true)
        )

        val summary = engine.calculatePoeBudget(370.0, devices)
        assertEquals(370.0, summary.switchCapacityWatts, 0.01)
        assertEquals(90.0, summary.totalDeviceWatts, 0.01)
        assertFalse(summary.isOverloaded)
        assertTrue(summary.remainingHeadroomWatts > 0)
    }

    @Test
    fun testPoeBudgetOverload() {
        val devices = listOf(
            PoeDeviceItem("1", "High Power PTZ", "Class 8", 90.0, 5, 30.0, false)
        )

        val summary = engine.calculatePoeBudget(370.0, devices)
        assertTrue(summary.isOverloaded)
        assertTrue(summary.remainingHeadroomWatts < 0)
    }
}
