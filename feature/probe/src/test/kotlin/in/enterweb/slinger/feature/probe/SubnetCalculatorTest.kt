package `in`.enterweb.slinger.feature.probe

import `in`.enterweb.slinger.feature.probe.engine.CalculatorsCryptoEngine
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class SubnetCalculatorTest {

    private lateinit var calculatorsCryptoEngine: CalculatorsCryptoEngine

    @Before
    fun setUp() {
        calculatorsCryptoEngine = CalculatorsCryptoEngine()
    }

    @Test
    fun testSlash24Subnet() {
        val result = calculatorsCryptoEngine.calculateSubnet("10.0.10.0", 24)
        org.junit.Assert.assertNotNull(result)
        assertEquals("10.0.10.0/24", result!!.cidr)
        assertEquals(254L, result.totalUsableHosts)
    }
}
