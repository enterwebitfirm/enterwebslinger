package `in`.enterweb.slinger.feature.probe

import `in`.enterweb.slinger.feature.probe.engine.PcapDissectorEngine
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PcapDissectorTest {

    private lateinit var pcapDissectorEngine: PcapDissectorEngine

    @Before
    fun setUp() {
        pcapDissectorEngine = PcapDissectorEngine()
    }

    @Test
    fun testPcapHeaderValidation() {
        val validPcapHeader = byteArrayOf(
            0xd4.toByte(), 0xc3.toByte(), 0xb2.toByte(), 0xa1.toByte(),
            0x02, 0x00, 0x04, 0x00,
            0x00, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00,
            0xff.toByte(), 0xff.toByte(), 0x00, 0x00,
            0x01, 0x00, 0x00, 0x00
        )
        val isValid = pcapDissectorEngine.parsePcapHeader(validPcapHeader)
        assertTrue(isValid)
    }
}
