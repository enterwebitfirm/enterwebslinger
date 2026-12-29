package `in`.enterweb.slinger.core.network

import `in`.enterweb.slinger.core.network.ssh.SshConfigurationBuilder
import `in`.enterweb.slinger.core.network.telnet.TelnetClientEngine
import `in`.enterweb.slinger.core.network.telnet.TelnetNegotiationParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class ProtocolEnginesHardeningTest {

    @Test
    fun testSshConfigurationBuilder_modernClientCreation() {
        val modernClient = SshConfigurationBuilder.createClient(legacyCompatibility = false)
        assertNotNull(modernClient)
        assertEquals(15, modernClient.connection.keepAlive.keepAliveInterval)
    }

    @Test
    fun testSshConfigurationBuilder_legacyClientCreation() {
        val legacyClient = SshConfigurationBuilder.createClient(legacyCompatibility = true)
        assertNotNull(legacyClient)
        assertEquals(15, legacyClient.connection.keepAlive.keepAliveInterval)
    }

    @Test
    fun testTelnetNegotiationParser_pureTextExtraction() {
        val parser = TelnetNegotiationParser()
        val input = "Cisco Router Login: ".toByteArray(Charsets.US_ASCII)
        val result = parser.processBytes(input, input.size)
        assertEquals("Cisco Router Login: ", result)
    }

    @Test
    fun testTelnetNegotiationParser_iacOptionHandling_naws() {
        val outStream = ByteArrayOutputStream()
        val parser = TelnetNegotiationParser(outStream = outStream, cols = 80, rows = 24)

        // Server sends IAC DO NAWS (255, 253, 31)
        val packet = byteArrayOf(
            TelnetClientEngine.IAC.toByte(),
            TelnetClientEngine.DO.toByte(),
            TelnetClientEngine.TELOPT_NAWS.toByte()
        )
        val text = parser.processBytes(packet, packet.size)
        assertEquals("", text) // Should consume control bytes without emitting garbage

        val sentBytes = outStream.toByteArray()
        assertTrue(sentBytes.isNotEmpty())
        // Client should reply IAC WILL NAWS (255, 251, 31) followed by subnegotiation
        assertEquals(TelnetClientEngine.IAC.toByte(), sentBytes[0])
        assertEquals(TelnetClientEngine.WILL.toByte(), sentBytes[1])
        assertEquals(TelnetClientEngine.TELOPT_NAWS.toByte(), sentBytes[2])
    }

    @Test
    fun testTelnetNegotiationParser_iacOptionHandling_echoAndSga() {
        val outStream = ByteArrayOutputStream()
        val parser = TelnetNegotiationParser(outStream = outStream)

        // Server sends IAC WILL ECHO (255, 251, 1) and IAC WILL SGA (255, 251, 3)
        val packet = byteArrayOf(
            TelnetClientEngine.IAC.toByte(),
            TelnetClientEngine.WILL.toByte(),
            TelnetClientEngine.TELOPT_ECHO.toByte(),
            TelnetClientEngine.IAC.toByte(),
            TelnetClientEngine.WILL.toByte(),
            TelnetClientEngine.TELOPT_SGA.toByte()
        )
        val text = parser.processBytes(packet, packet.size)
        assertEquals("", text)

        val sentBytes = outStream.toByteArray()
        // Client replies: DO ECHO (255, 253, 1), DO SGA (255, 253, 3)
        assertEquals(TelnetClientEngine.IAC.toByte(), sentBytes[0])
        assertEquals(TelnetClientEngine.DO.toByte(), sentBytes[1])
        assertEquals(TelnetClientEngine.TELOPT_ECHO.toByte(), sentBytes[2])
        assertEquals(TelnetClientEngine.IAC.toByte(), sentBytes[3])
        assertEquals(TelnetClientEngine.DO.toByte(), sentBytes[4])
        assertEquals(TelnetClientEngine.TELOPT_SGA.toByte(), sentBytes[5])
    }
}
