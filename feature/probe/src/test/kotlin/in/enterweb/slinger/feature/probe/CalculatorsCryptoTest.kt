package `in`.enterweb.slinger.feature.probe

import `in`.enterweb.slinger.feature.probe.engine.CalculatorsCryptoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream

class CalculatorsCryptoTest {

    private lateinit var engine: CalculatorsCryptoEngine

    @Before
    fun setUp() {
        engine = CalculatorsCryptoEngine()
    }

    @Test
    fun testPointToPointSlash31Subnet() {
        val result = engine.calculateSubnet("192.168.10.0", 31)
        assertNotNull(result)
        assertEquals("192.168.10.0/31", result!!.cidr)
        assertEquals(2L, result.totalUsableHosts)
        assertEquals("192.168.10.0", result.firstUsableHost)
        assertEquals("192.168.10.1", result.lastUsableHost)
        assertTrue(result.isPrivate)
    }

    @Test
    fun testTunnelMssCalculations() {
        val wireguard = engine.calculateTunnelMss("WireGuard", 1500)
        assertEquals(1420, wireguard.mtu)
        assertEquals(80, wireguard.overheadBytes)
        assertEquals(1380, wireguard.tcpMssIpv4)
        assertEquals(1360, wireguard.tcpMssIpv6)

        val vxlan = engine.calculateTunnelMss("VXLAN", 1500)
        assertEquals(1450, vxlan.mtu)
        assertEquals(1410, vxlan.tcpMssIpv4)
    }

    @Test
    fun testMacAddressOUIandRandomizedBit() {
        // Standard VMware OUI
        val vmwareMac = engine.analyzeMac("00:50:56:12:34:56")
        assertEquals("VMware, Inc.", vmwareMac.vendorOui)
        assertFalse(vmwareMac.isLocallyAdministered)
        assertFalse(vmwareMac.isMulticast)

        // Randomized Android MAC (second bit set: e.g. 02:xx, 06:xx, 0A:xx, 0E:xx)
        val randomizedMac = engine.analyzeMac("DA:A1:19:22:33:44")
        assertTrue(randomizedMac.isLocallyAdministered)
    }

    @Test
    fun testOpticalBudgetCalculation() {
        val budget = engine.calculateOpticalLinkBudget(
            lengthKm = 10.0,
            wavelengthNm = 1310,
            txPowerDbm = 0.0,
            splices = 4,
            connectors = 2,
            safetyMarginDb = 3.0
        )
        // 10 * 0.35 = 3.5 dB fiber + 0.4 dB splices + 1.0 dB connectors + 3.0 dB margin = 7.9 dB loss
        assertEquals(7.9, budget.totalLossDb, 0.01)
        assertEquals(-7.9, budget.rxPowerDbm, 0.01)
    }

    @Test
    fun testSorTraceParser() {
        // Construct minimal valid Telcordia SR-4731 SOR binary payload (Map + FxdParams + DataPts + KeyEvents)
        val baos = java.io.ByteArrayOutputStream()
        fun writeLeShort(buf: java.io.ByteArrayOutputStream, v: Int) {
            buf.write(v and 0xFF); buf.write((v shr 8) and 0xFF)
        }
        fun writeLeInt(buf: java.io.ByteArrayOutputStream, v: Int) {
            buf.write(v and 0xFF); buf.write((v shr 8) and 0xFF); buf.write((v shr 16) and 0xFF); buf.write((v shr 24) and 0xFF)
        }

        val fxd = java.io.ByteArrayOutputStream().apply {
            write("FxdParams\u0000".toByteArray(Charsets.US_ASCII))
            writeLeInt(this, 1_700_000_000) // timestamp
            write("km".toByteArray(Charsets.US_ASCII))
            writeLeShort(this, 13100) // 1310 nm * 10
            writeLeInt(this, 0); writeLeInt(this, 0)
            writeLeShort(this, 1) // 1 pulse width
            writeLeShort(this, 50) // 50 ns
            writeLeInt(this, 10000) // spacing
            writeLeInt(this, 4) // 4 data points
        }.toByteArray()

        val dataPts = java.io.ByteArrayOutputStream().apply {
            write("DataPts\u0000".toByteArray(Charsets.US_ASCII))
            writeLeInt(this, 4)
            writeLeShort(this, 1)
            writeLeInt(this, 4)
            writeLeShort(this, 1000) // 1.0x scale
            listOf(12000, 12500, 13000, 14200).forEach { writeLeShort(this, it) }
        }.toByteArray()

        val keyEvents = java.io.ByteArrayOutputStream().apply {
            write("KeyEvents\u0000".toByteArray(Charsets.US_ASCII))
            writeLeShort(this, 1) // 1 event
            writeLeShort(this, 1)
            writeLeInt(this, 100_000) // prop time -> ~2.042 km
            writeLeShort(this, 300)
            writeLeShort(this, 150) // 0.15 dB splice loss
            writeLeInt(this, -65000)
            write("0F9999".toByteArray(Charsets.US_ASCII))
            repeat(20) { write(0) }
            write(0) // empty null-terminated comment
        }.toByteArray()

        // Compute map size first
        val mapHeader = java.io.ByteArrayOutputStream().apply {
            write("Map\u0000".toByteArray(Charsets.US_ASCII))
            writeLeShort(this, 200) // rev 2.00
            writeLeInt(this, 0) // placeholder map size
            writeLeShort(this, 3) // 3 blocks
            listOf("FxdParams" to fxd.size, "DataPts" to dataPts.size, "KeyEvents" to keyEvents.size).forEach { (name, sz) ->
                write(name.toByteArray(Charsets.US_ASCII))
                write(0)
                writeLeShort(this, 200)
                writeLeInt(this, sz)
            }
        }.toByteArray()
        // Patch mapSize at offset 6
        val mapSize = mapHeader.size
        mapHeader[6] = (mapSize and 0xFF).toByte()
        mapHeader[7] = ((mapSize shr 8) and 0xFF).toByte()
        mapHeader[8] = ((mapSize shr 16) and 0xFF).toByte()
        mapHeader[9] = ((mapSize shr 24) and 0xFF).toByte()

        baos.write(mapHeader); baos.write(fxd); baos.write(dataPts); baos.write(keyEvents)

        val result = engine.parseSorTrace(ByteArrayInputStream(baos.toByteArray()))
        assertEquals(1310, result.wavelengthNm)
        assertEquals(50, result.pulseWidthNs)
        assertEquals(1, result.events.size)
        assertEquals(4, result.tracePoints.size)
    }

    @Test
    fun testTotpGeneration() {
        // Secret Base32 "JBSWY3DPEHPK3PXP" (standard RFC 6238 test secret)
        val otp = engine.generateTotp("JBSWY3DPEHPK3PXP")
        assertEquals(6, otp.length)
        assertTrue(otp.all { it.isDigit() })
    }
}
