package `in`.enterweb.slinger.feature.pulse

import `in`.enterweb.slinger.feature.pulse.engine.BleIotDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

class BleIotDecoderTest {

    @Test
    fun testIBeaconDecoding() {
        val uuid = UUID.fromString("e2c56db5-dffb-48d2-b060-d0f5a71096e0")
        val buffer = ByteBuffer.allocate(23).order(ByteOrder.BIG_ENDIAN)
        buffer.put(0x02.toByte())
        buffer.put(0x15.toByte())
        buffer.putLong(uuid.mostSignificantBits)
        buffer.putLong(uuid.leastSignificantBits)
        buffer.putShort(100.toShort()) // Major
        buffer.putShort(200.toShort()) // Minor
        buffer.put((-59).toByte()) // TxPower at 1m

        val decoded = BleIotDecoder.decodeIBeacon(buffer.array(), rssi = -59)
        assertNotNull(decoded)
        assertEquals("iBeacon", decoded!!.type)
        assertEquals("100", decoded.metrics["Major"])
        assertEquals("200", decoded.metrics["Minor"])
        assertEquals("-59 dBm", decoded.metrics["Calibrated TxPower"])
        assertEquals("1.0m", decoded.metrics["Est. Distance"])
    }

    @Test
    fun testEddystoneUrlDecoding() {
        // Eddystone-URL: 0x10, TxPower: 0xF4 (-12), URL Scheme 0x01 (https://www.), "enterweb", 0x07 (.com)
        val bytes = byteArrayOf(
            0x10.toByte(),
            (-12).toByte(),
            0x01.toByte(),
            'e'.code.toByte(), 'n'.code.toByte(), 't'.code.toByte(), 'e'.code.toByte(),
            'r'.code.toByte(), 'w'.code.toByte(), 'e'.code.toByte(), 'b'.code.toByte(),
            0x07.toByte()
        )

        val decoded = BleIotDecoder.decodeEddystone(bytes)
        assertNotNull(decoded)
        assertEquals("Eddystone-URL", decoded!!.type)
        assertEquals("https://www.enterweb.com", decoded.summary)
    }

    @Test
    fun testEddystoneTlmDecoding() {
        // Eddystone-TLM: 0x20 (type), 0x00 (version), 3000mV (battery), 24.5 C (temp)
        val buffer = ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN)
        buffer.put(0x20.toByte())
        buffer.put(0x00.toByte())
        buffer.putShort(3000.toShort()) // 3000 mV
        buffer.putShort(((24 shl 8) or 128).toShort()) // 24.5 °C
        buffer.putInt(500) // PDU
        buffer.putInt(36000) // Uptime (3600s)

        val decoded = BleIotDecoder.decodeEddystone(buffer.array())
        assertNotNull(decoded)
        assertEquals("Eddystone-TLM", decoded!!.type)
        assertEquals("3000 mV", decoded.metrics["Battery"])
        assertTrue(decoded.metrics["Temperature"]!!.startsWith("24.5"))
    }

    @Test
    fun testBTHomeDecoding() {
        // BTHome v2: 0x40 (device info), 0x01, 85 (Battery 85%), 0x02, temp (21.5 C = 2150 = 0x0866)
        val bytes = byteArrayOf(
            0x40.toByte(),
            0x01.toByte(), 85.toByte(), // Battery: 85%
            0x02.toByte(), 0x66.toByte(), 0x08.toByte() // Temp: 2150 -> 21.5 C
        )

        val decoded = BleIotDecoder.decodeBTHome(bytes)
        assertNotNull(decoded)
        assertEquals("BTHome v2", decoded!!.type)
        assertEquals("85%", decoded.metrics["Battery"])
        assertEquals("21.5 °C", decoded.metrics["Temperature"])
    }
}
