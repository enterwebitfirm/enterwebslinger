package `in`.enterweb.slinger.feature.pulse

import `in`.enterweb.slinger.feature.pulse.engine.CellularBandCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CellularBandCalculatorTest {

    @Test
    fun testLteBandCalculations() {
        val b1 = CellularBandCalculator.calculateLteBand(100)
        assertTrue(b1.bandName.startsWith("B1"))
        assertNotNull(b1.dlFrequencyMhz)
        assertEquals(2120.0, b1.dlFrequencyMhz!!, 0.1)

        val b3 = CellularBandCalculator.calculateLteBand(1500)
        assertTrue(b3.bandName.startsWith("B3"))
        assertEquals(1835.0, b3.dlFrequencyMhz!!, 0.1)

        val b28 = CellularBandCalculator.calculateLteBand(9400)
        assertTrue(b28.bandName.startsWith("B28"))
        assertEquals(777.0, b28.dlFrequencyMhz!!, 0.1)

        val b40 = CellularBandCalculator.calculateLteBand(39000)
        assertTrue(b40.bandName.startsWith("B40"))
        assertEquals(2335.0, b40.dlFrequencyMhz!!, 0.1)

        val invalid = CellularBandCalculator.calculateLteBand(-1)
        assertEquals("LTE", invalid.bandName)
        assertNull(invalid.dlFrequencyMhz)
    }

    @Test
    fun testNrBandCalculations() {
        val n1 = CellularBandCalculator.calculateNrBand(425000)
        assertTrue(n1.bandName.startsWith("n1"))
        assertNotNull(n1.dlFrequencyMhz)
        assertEquals(2125.0, n1.dlFrequencyMhz!!, 0.1)

        val n28 = CellularBandCalculator.calculateNrBand(155000)
        assertTrue(n28.bandName.startsWith("n28"))
        assertEquals(775.0, n28.dlFrequencyMhz!!, 0.1)

        val n78 = CellularBandCalculator.calculateNrBand(630000)
        assertTrue(n78.bandName.startsWith("n78"))
        assertEquals(3450.0, n78.dlFrequencyMhz!!, 0.1)

        val invalid = CellularBandCalculator.calculateNrBand(Integer.MAX_VALUE)
        assertEquals("5G NR", invalid.bandName)
        assertNull(invalid.dlFrequencyMhz)
    }

    @Test
    fun testSentinelValueSanitization() {
        // RSRP
        assertEquals(-85, CellularBandCalculator.sanitizeRsrp(-85))
        assertNull(CellularBandCalculator.sanitizeRsrp(Integer.MAX_VALUE))
        assertNull(CellularBandCalculator.sanitizeRsrp(-150)) // below -140
        assertNull(CellularBandCalculator.sanitizeRsrp(-30))  // above -43

        // RSRQ
        assertEquals(-12, CellularBandCalculator.sanitizeRsrq(-12))
        assertNull(CellularBandCalculator.sanitizeRsrq(Integer.MAX_VALUE))
        assertNull(CellularBandCalculator.sanitizeRsrq(10)) // above 3

        // SINR
        assertEquals(15.5f, CellularBandCalculator.sanitizeSinr(15.5f)!!, 0.01f)
        assertNull(CellularBandCalculator.sanitizeSinr(Float.MAX_VALUE))
        assertNull(CellularBandCalculator.sanitizeSinr(Integer.MAX_VALUE.toFloat()))

        // PCI
        assertEquals(312, CellularBandCalculator.sanitizePci(312))
        assertNull(CellularBandCalculator.sanitizePci(Integer.MAX_VALUE))
        assertNull(CellularBandCalculator.sanitizePci(1500))

        // TAC
        assertEquals(42100, CellularBandCalculator.sanitizeTac(42100))
        assertNull(CellularBandCalculator.sanitizeTac(Integer.MAX_VALUE))
        assertNull(CellularBandCalculator.sanitizeTac(0))

        // Cell ID
        assertEquals(12345678L, CellularBandCalculator.sanitizeCellId(12345678L))
        assertNull(CellularBandCalculator.sanitizeCellId(Long.MAX_VALUE))
        assertNull(CellularBandCalculator.sanitizeCellId(0xFFFFFFFFL))
    }
}
