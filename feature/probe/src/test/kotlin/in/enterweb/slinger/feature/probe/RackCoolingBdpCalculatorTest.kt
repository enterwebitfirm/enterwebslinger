package `in`.enterweb.slinger.feature.probe

import `in`.enterweb.slinger.feature.probe.engine.PhysicalRackCalculatorsEngine
import `in`.enterweb.slinger.feature.probe.engine.RackDeviceItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RackCoolingBdpCalculatorTest {

    private val engine = PhysicalRackCalculatorsEngine()

    @Test
    fun testRackCoolingCalculations() {
        val devices = listOf(
            RackDeviceItem("1", "Server 1", 2, 1000.0, 0.9, 1)
        )

        val res = engine.calculateRackParameters(devices, 1500.0, 9.0, 24.0, 85.0)
        assertEquals(2, res.totalRackUnits)
        assertEquals(1000.0, res.totalWatts, 0.01)
        assertEquals(3412.14, res.heatBtuPerHour, 1.0)
        assertTrue(res.coolingTons > 0)
    }

    @Test
    fun testTcpBdpCalculation() {
        val bdp = engine.calculateTcpBdp(1000.0, 40.0) // 1 Gbps @ 40ms RTT = 5,000,000 Bytes
        assertEquals(5_000_000L, bdp.bdpBytes)
        assertTrue(kotlin.math.abs(bdp.bdpMb - 4.768) < 0.01)
        assertTrue(bdp.sysctlCommands.contains("sysctl -w net.core.rmem_max=5000000"))
    }
}
