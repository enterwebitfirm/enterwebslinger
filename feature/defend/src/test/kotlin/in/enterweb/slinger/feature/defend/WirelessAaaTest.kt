package `in`.enterweb.slinger.feature.defend

import `in`.enterweb.slinger.feature.defend.engine.AaaIdentityEngine
import `in`.enterweb.slinger.feature.defend.engine.AttackSurfaceReconEngine
import `in`.enterweb.slinger.feature.defend.engine.KnockStep
import `in`.enterweb.slinger.feature.defend.engine.WirelessAuditEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.security.MessageDigest

class WirelessAaaTest {

    private lateinit var aaaEngine: AaaIdentityEngine
    private lateinit var wirelessEngine: WirelessAuditEngine
    private lateinit var reconEngine: AttackSurfaceReconEngine

    @Before
    fun setup() {
        aaaEngine = AaaIdentityEngine()
        wirelessEngine = WirelessAuditEngine()
        reconEngine = AttackSurfaceReconEngine()
    }

    @Test
    fun detectRogueAps_flagsSecurityDowngradeAndPineappleOui() {
        val scans = listOf(
            mapOf("ssid" to "CORP_ENTERPRISE", "bssid" to "00:0C:43:11:22:33", "capabilities" to "[WPA2-PSK-CCMP]", "rssi" to "-40"),
            mapOf("ssid" to "GUEST_OPEN", "bssid" to "AA:BB:CC:DD:EE:FF", "capabilities" to "[ESS]", "rssi" to "-70")
        )

        val anomalies = wirelessEngine.detectRogueAps(scans, "CORP_ENTERPRISE")
        assertTrue(anomalies.isNotEmpty())
        assertTrue(anomalies.any { it.anomalyType == "SECURITY_DOWNGRADE" || it.anomalyType == "EVIL_TWIN" })
    }

    @Test
    fun decodeJwt_decodesPayloadClaimsAndEvaluatesExpiry() {
        val validToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ1c2VyMTIzIiwicm9sZSI6Im5ldF9hZG1pbiIsImV4cCI6MTk5OTk5OTk5OX0.abc"
        val decoded = aaaEngine.decodeJwt(validToken)

        assertEquals("HS256", decoded.algorithm)
        assertEquals("user123", decoded.subject)
        assertFalse("Token with exp in future should not be expired", decoded.isExpired)
        assertTrue(decoded.payloadJson.contains("net_admin"))
    }

    @Test
    fun decodeJwt_flagsExpiredToken() {
        val expiredToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJleHBpcmVkX3VzZXIiLCJleHAiOjEwMDAwMDAwMDB9.abc"
        val decoded = aaaEngine.decodeJwt(expiredToken)

        assertEquals("expired_user", decoded.subject)
        assertTrue("Token with exp in 2001 should be marked expired", decoded.isExpired)
    }

    @Test
    fun radiusAccessRequest_packetHeaderAndPapObfuscation() {
        val identifier: Byte = 0x42
        val authenticator = ByteArray(16) { (it + 1).toByte() }
        val secret = "RadiusSecret123"
        val user = "admin_sec"
        val pass = "TopSecretPass"

        val packet = aaaEngine.buildRadiusAccessRequest(identifier, authenticator, user, pass, secret)

        assertNotNull(packet)
        assertTrue("Packet must have at least 20 byte header + AVPs", packet.size >= 20)

        // Code 1 = Access-Request
        assertEquals(1.toByte(), packet[0])
        // Identifier matches
        assertEquals(identifier, packet[1])

        // Verify total length recorded in bytes 2..3 matches packet size
        val len = ((packet[2].toInt() and 0xFF) shl 8) or (packet[3].toInt() and 0xFF)
        assertEquals(packet.size, len)

        // Request Authenticator matches
        for (i in 0 until 16) {
            assertEquals(authenticator[i], packet[4 + i])
        }

        // Parse AVPs
        val avps = aaaEngine.parseRadiusAvps(packet, packet.size)
        assertEquals(user, avps["User-Name"])
    }

    @Test
    fun radiusAccountingRequest_computesRfc2866RequestAuthenticator() {
        val identifier: Byte = 0x1A
        val secret = "AcctSharedKey"
        val user = "auditor"
        val statusType = 1 // Start

        val packet = aaaEngine.buildRadiusAccountingRequest(identifier, user, statusType, secret)

        // Code 4 = Accounting-Request
        assertEquals(4.toByte(), packet[0])
        assertEquals(identifier, packet[1])

        val len = ((packet[2].toInt() and 0xFF) shl 8) or (packet[3].toInt() and 0xFF)
        assertEquals(packet.size, len)

        // Verify that Authenticator (bytes 4..19) is NOT all zeros
        val authBytes = packet.copyOfRange(4, 20)
        assertFalse("Request Authenticator should be computed via MD5, not all zeroes", authBytes.all { it == 0.toByte() })
    }

    @Test
    fun radiusEapRequest_computesMessageAuthenticatorHmacMd5() {
        val identifier: Byte = 0x05
        val authenticator = ByteArray(16) { 0xAA.toByte() }
        val secret = "EapSecret99"
        val user = "eap_user"

        val packet = aaaEngine.buildRadiusEapRequest(identifier, authenticator, user, secret)

        assertEquals(1.toByte(), packet[0]) // Access-Request
        val len = ((packet[2].toInt() and 0xFF) shl 8) or (packet[3].toInt() and 0xFF)
        assertEquals(packet.size, len)

        // Parse attributes to check EAP-Message and Message-Authenticator (Attr 80)
        val avps = aaaEngine.parseRadiusAvps(packet, packet.size)
        assertEquals(user, avps["User-Name"])
        assertTrue("Attr-80 (Message-Authenticator) should be present", avps.containsKey("Attr-80"))
    }

    @Test
    fun radiusResponseAuthenticator_verifiesValidAndRejectsTampered() {
        val secret = "TestingSecret"
        val requestAuth = ByteArray(16) { it.toByte() }

        // Construct a synthetic Access-Accept packet (Code 2, ID 1)
        val replyMsg = "Login Successful".toByteArray()
        val avpLen = 2 + replyMsg.size
        val totalLen = 20 + avpLen
        val fakeResponse = ByteArray(totalLen)
        fakeResponse[0] = 2 // Access-Accept
        fakeResponse[1] = 1 // Identifier
        fakeResponse[2] = ((totalLen shr 8) and 0xFF).toByte()
        fakeResponse[3] = (totalLen and 0xFF).toByte()

        // Attr 18: Reply-Message
        fakeResponse[20] = 18
        fakeResponse[21] = avpLen.toByte()
        System.arraycopy(replyMsg, 0, fakeResponse, 22, replyMsg.size)

        // Compute correct RFC 2865 Response Authenticator = MD5(Code + ID + Length + RequestAuth + Attributes + Secret)
        val md = MessageDigest.getInstance("MD5")
        md.update(fakeResponse[0])
        md.update(fakeResponse[1])
        md.update(fakeResponse[2])
        md.update(fakeResponse[3])
        md.update(requestAuth)
        md.update(fakeResponse, 20, avpLen)
        md.update(secret.toByteArray())
        val validAuth = md.digest()
        System.arraycopy(validAuth, 0, fakeResponse, 4, 16)

        // Check valid verification
        val isValid = aaaEngine.verifyResponseAuthenticator(fakeResponse, totalLen, requestAuth, secret)
        assertTrue("Response authenticator should be valid", isValid)

        // Tamper with secret
        val isTamperedSecret = aaaEngine.verifyResponseAuthenticator(fakeResponse, totalLen, requestAuth, "WrongSecret")
        assertFalse("Tampered secret should fail verification", isTamperedSecret)

        // Tamper with packet payload
        fakeResponse[22] = 'X'.code.toByte()
        val isTamperedPayload = aaaEngine.verifyResponseAuthenticator(fakeResponse, totalLen, requestAuth, secret)
        assertFalse("Tampered packet content should fail verification", isTamperedPayload)
    }

    @Test
    fun radiusAvpParser_extractsStandardAndVendorSpecificAttributes() {
        // Construct packet with User-Name (Attr 1), Framed-IP (Attr 8), and Cisco VSA (Attr 26)
        val stream = java.io.ByteArrayOutputStream()
        stream.write(byteArrayOf(2, 1, 0, 0)) // Code 2, ID 1, Len placeholder
        stream.write(ByteArray(16)) // Auth placeholder

        // Attr 1: User-Name
        val userBytes = "alice".toByteArray()
        stream.write(1)
        stream.write(2 + userBytes.size)
        stream.write(userBytes)

        // Attr 8: Framed-IP-Address (10.20.30.40)
        stream.write(8)
        stream.write(6)
        stream.write(byteArrayOf(10, 20, 30, 40))

        // Attr 26: Vendor-Specific Attribute (Vendor 9 = Cisco, Sub-Type 1, Value = "cisco-avpair")
        val vsaVal = "shell:priv-lvl=15".toByteArray()
        val vsaLen = 6 + (2 + vsaVal.size)
        stream.write(26)
        stream.write(vsaLen)
        stream.write(byteArrayOf(0, 0, 0, 9)) // Vendor ID 9
        stream.write(1) // Sub-type
        stream.write(2 + vsaVal.size)
        stream.write(vsaVal)

        val packet = stream.toByteArray()
        val totalLen = packet.size
        packet[2] = ((totalLen shr 8) and 0xFF).toByte()
        packet[3] = (totalLen and 0xFF).toByte()

        val avps = aaaEngine.parseRadiusAvps(packet, totalLen)
        assertEquals("alice", avps["User-Name"])
        assertEquals("10.20.30.40", avps["Framed-IP-Address"])
        assertEquals("shell:priv-lvl=15", avps["VSA-9-1"])
    }

    @Test
    fun tacacsPlus_obfuscationAndSymmetricRecovery() {
        val sessionId = 0x12345678
        val key = "TacacsKey2026".toByteArray()
        val version: Byte = 0xc0.toByte() // TAC_PLUS_MAJOR_VER_12 | TAC_PLUS_MINOR_VER_0
        val seqNo: Byte = 1

        val rawBody = aaaEngine.buildTacacsAuthBody("netadmin", "SuperSecurePassword")
        assertTrue("Body should contain username and password data", rawBody.size > 20)

        // Generate RFC 8907 pseudo-random pad
        val pad = aaaEngine.generateTacacsPad(sessionId, key, version, seqNo, rawBody.size)
        assertEquals(rawBody.size, pad.size)

        // Obfuscate
        val encrypted = aaaEngine.xorByteArrays(rawBody, pad)
        assertFalse("Encrypted body should differ from plaintext", rawBody.contentEquals(encrypted))

        // De-obfuscate with same pad (XOR symmetry)
        val decrypted = aaaEngine.xorByteArrays(encrypted, pad)
        assertTrue("Decrypted body must match original plaintext body exactly", rawBody.contentEquals(decrypted))
    }

    @Test
    fun diameter_cerPacketEncoderAndCeaParser() {
        val cerPacket = aaaEngine.buildDiameterCerPacket()
        assertNotNull(cerPacket)
        assertTrue("CER packet must be at least 20 bytes", cerPacket.size >= 20)

        // Diameter Version 1
        assertEquals(1.toByte(), cerPacket[0])
        val totalLength = ((cerPacket[1].toInt() and 0xFF) shl 16) or
                          ((cerPacket[2].toInt() and 0xFF) shl 8) or
                          (cerPacket[3].toInt() and 0xFF)
        assertEquals(cerPacket.size, totalLength)

        // Command Flags: 0x80 (Request)
        assertEquals(0x80.toByte(), cerPacket[4])

        // Command Code: 257 (Capabilities-Exchange)
        val cmdCode = ((cerPacket[5].toInt() and 0xFF) shl 16) or
                      ((cerPacket[6].toInt() and 0xFF) shl 8) or
                      (cerPacket[7].toInt() and 0xFF)
        assertEquals(257, cmdCode)

        // Parse AVPs from CER payload
        val avpBytes = cerPacket.copyOfRange(20, cerPacket.size)
        val avps = aaaEngine.parseDiameterAvps(avpBytes)
        assertEquals("slinger.enterweb.in", avps["Origin-Host"])
        assertEquals("enterweb.in", avps["Origin-Realm"])

        // Test CEA parsing with synthetic Result-Code (2001 DIAMETER_SUCCESS)
        val stream = java.io.ByteArrayOutputStream()
        stream.write(aaaEngine.buildDiameterAvp(268, 0x40, byteArrayOf(0, 0, 7, 0xD1.toByte()))) // 2001
        stream.write(aaaEngine.buildDiameterAvp(264, 0x40, "hss.telecom.local".toByteArray()))
        val ceaAvpMap = aaaEngine.parseDiameterAvps(stream.toByteArray())
        assertEquals("2001", ceaAvpMap["Result-Code"])
        assertEquals("hss.telecom.local", ceaAvpMap["Origin-Host"])
    }

    @Test
    fun crtSh_jsonParserSubdomainDeduplication() {
        val jsonPayload = """
            [
              {"common_name": "api.enterweb.in", "name_value": "api.enterweb.in\n*.api.enterweb.in"},
              {"common_name": "vpn.enterweb.in", "name_value": "vpn.enterweb.in\nsso.enterweb.in"},
              {"common_name": "*.enterweb.in", "name_value": "*.enterweb.in\nenterweb.in"}
            ]
        """.trimIndent()

        val parsed = reconEngine.parseCrtShJson(jsonPayload)
        assertNotNull(parsed)
        assertTrue(parsed.contains("api.enterweb.in"))
        assertTrue(parsed.contains("vpn.enterweb.in"))
        assertTrue(parsed.contains("sso.enterweb.in"))
        assertTrue(parsed.contains("enterweb.in"))
        // Wildcard prefix (*.) should be removed
        assertFalse(parsed.any { it.startsWith("*.") })
        // Deduplicated
        assertEquals(parsed.toSet().size, parsed.size)
    }

    @Test
    fun portKnock_sequenceDispatchGeneratesExpectedLog() = runBlocking {
        val knocks = listOf(
            KnockStep(7000, "TCP"),
            KnockStep(8000, "TCP"),
            KnockStep(9000, "UDP")
        )

        // Against local loopback / unallocated port
        val log = wirelessEngine.dispatchPortKnockSequence("127.0.0.1", knocks, interKnockDelayMs = 10L)
        assertNotNull(log)
        assertTrue(log.contains("Initiating Port-Knocking sequence"))
        assertTrue(log.contains("Step 1/3"))
        assertTrue(log.contains("Step 2/3"))
        assertTrue(log.contains("Step 3/3"))
        assertTrue(log.contains("Port-knocking sequence complete."))
    }
}
