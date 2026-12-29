package `in`.enterweb.slinger.feature.defend

import `in`.enterweb.slinger.feature.defend.engine.VpnGatewayProbeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VpnGatewayProbeTest {

    private lateinit var engine: VpnGatewayProbeEngine

    @Before
    fun setup() {
        engine = VpnGatewayProbeEngine()
    }

    @Test
    fun buildIkeSaInitV2Packet_hasValidLengthAndHeaders() {
        val spi = ByteArray(8) { it.toByte() }
        val packet = engine.buildIkeSaInitV2Packet(spi)

        assertNotNull(packet)
        assertTrue("Packet should have IKE header + SA payload", packet.size >= 28)

        // Initiator SPI matches
        for (i in 0 until 8) {
            assertEquals(spi[i], packet[i])
        }

        // Next payload is SA (33)
        assertEquals(33.toByte(), packet[16])
        // Version 2.0 (0x20)
        assertEquals(0x20.toByte(), packet[17])
        // Exchange type IKE_SA_INIT (34)
        assertEquals(34.toByte(), packet[18])
        // Initiator flag set (0x08)
        assertEquals(0x08.toByte(), packet[19])

        // Verify total length recorded at offset 24..27 matches packet.size
        val recordedLength = ((packet[24].toInt() and 0xFF) shl 24) or
                ((packet[25].toInt() and 0xFF) shl 16) or
                ((packet[26].toInt() and 0xFF) shl 8) or
                (packet[27].toInt() and 0xFF)
        assertEquals(packet.size, recordedLength)
    }

    @Test
    fun buildIkePhase1V1Packet_hasValidV1Header() {
        val spi = ByteArray(8) { (it + 1).toByte() }
        val packet = engine.buildIkePhase1V1Packet(spi)

        assertNotNull(packet)
        assertTrue(packet.size >= 28)

        // Next payload: 1 (SA)
        assertEquals(1.toByte(), packet[16])
        // Version: 0x10 (v1.0)
        assertEquals(0x10.toByte(), packet[17])
        // Exchange Type: 2 (Identity Protection / Main Mode)
        assertEquals(2.toByte(), packet[18])
    }

    @Test
    fun matchVendorId_recognizesKnownVendors() {
        // Cisco Systems hex signature
        val ciscoBytes = hexStringToByteArray("12F5F28C457168A9702D9FE274CC0100")
        assertEquals("Cisco Systems", engine.matchVendorId(ciscoBytes))

        // Cisco VPN 3000
        val cisco3000 = hexStringToByteArray("AFCAD71368A1F1C96B8696FC77570100")
        assertEquals("Cisco VPN 3000", engine.matchVendorId(cisco3000))

        // Fortinet FortiGate
        val fortiBytes = hexStringToByteArray("8299031757A36082C6EA0B467394BE70")
        assertEquals("Fortinet FortiGate", engine.matchVendorId(fortiBytes))

        // Palo Alto Networks
        val panBytes = hexStringToByteArray("4048B7D500000000")
        assertEquals("Palo Alto Networks", engine.matchVendorId(panBytes))

        // SonicWall
        val sonicBytes = hexStringToByteArray("404BF4CB36BF0F04356D38055FC5E5E1")
        assertEquals("SonicWall", engine.matchVendorId(sonicBytes))

        // strongSwan
        val strongBytes = hexStringToByteArray("882FE56D146E9F761A9EE10D9609A47F")
        assertEquals("strongSwan", engine.matchVendorId(strongBytes))

        // Text matching fallback
        val textBytes = "Fortinet Inc. VPN Gateway".toByteArray()
        assertEquals("Fortinet FortiGate", engine.matchVendorId(textBytes))
    }

    @Test
    fun isNatTVendorId_recognizesRfc3947AndDrafts() {
        val rfc3947 = hexStringToByteArray("4A131C81070358455CA14E28A6D0E128")
        assertTrue(engine.isNatTVendorId(rfc3947))

        val draft02 = hexStringToByteArray("90CB80913EBB696E086381B5EC427B1F")
        assertTrue(engine.isNatTVendorId(draft02))

        val draft00 = hexStringToByteArray("CD60464335DF21F87CF3E2265026AB26")
        assertTrue(engine.isNatTVendorId(draft00))
    }

    private fun hexStringToByteArray(s: String): ByteArray {
        val len = s.length
        val data = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            data[i / 2] = ((Character.digit(s[i], 16) shl 4) + Character.digit(s[i + 1], 16)).toByte()
            i += 2
        }
        return data
    }
}
