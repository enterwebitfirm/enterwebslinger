package `in`.enterweb.slinger.feature.operate

import `in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao
import `in`.enterweb.slinger.core.network.telnet.TelnetClientEngine
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.feature.operate.engine.ActiveDirectoryEngine
import `in`.enterweb.slinger.feature.operate.engine.BatchAutomationEngine
import `in`.enterweb.slinger.feature.operate.engine.BmcCloudContainerEngine
import `in`.enterweb.slinger.feature.operate.engine.DiffLineType
import `in`.enterweb.slinger.feature.operate.engine.FileManagerStagingEngine
import `in`.enterweb.slinger.feature.operate.engine.MikroTikVncEngine
import `in`.enterweb.slinger.feature.operate.engine.NetDevOpsEngine
import `in`.enterweb.slinger.feature.operate.engine.ServerAdminEngine
import `in`.enterweb.slinger.feature.operate.engine.TerminalEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OperateEnginesTest {

    private lateinit var activeSessionRegistry: ActiveSessionRegistry
    private lateinit var credentialVault: CredentialVault
    private lateinit var writeGateController: WriteGateController
    private lateinit var okHttpClient: OkHttpClient

    private lateinit var terminalEngine: TerminalEngine
    private lateinit var batchAutomationEngine: BatchAutomationEngine
    private lateinit var mikroTikVncEngine: MikroTikVncEngine
    private lateinit var fileManagerStagingEngine: FileManagerStagingEngine
    private lateinit var activeDirectoryEngine: ActiveDirectoryEngine
    private lateinit var serverAdminEngine: ServerAdminEngine
    private lateinit var bmcCloudContainerEngine: BmcCloudContainerEngine
    private lateinit var netDevOpsEngine: NetDevOpsEngine

    @Before
    fun setUp() {
        activeSessionRegistry = mock(ActiveSessionRegistry::class.java)
        credentialVault = mock(CredentialVault::class.java)
        writeGateController = object : WriteGateController {
            override suspend fun requestConfirmation(action: WriteGateAction): WriteGateResult {
                return WriteGateResult.Approved
            }
        }
        okHttpClient = OkHttpClient()

        terminalEngine = TerminalEngine(
            activeSessionRegistry,
            credentialVault,
            mock(HostKeyFingerprintDao::class.java),
            mock(TelnetClientEngine::class.java),
            mock(`in`.enterweb.slinger.core.data.repository.AuditLogRepository::class.java)
        )
        batchAutomationEngine = BatchAutomationEngine(
            terminalEngine,
            writeGateController,
            mock(`in`.enterweb.slinger.core.data.repository.AuditLogRepository::class.java)
        )
        mikroTikVncEngine = MikroTikVncEngine(okHttpClient)
        fileManagerStagingEngine = FileManagerStagingEngine(activeSessionRegistry, okHttpClient)
        val auditLogRepo = mock(`in`.enterweb.slinger.core.data.repository.AuditLogRepository::class.java)
        activeDirectoryEngine = ActiveDirectoryEngine(writeGateController, auditLogRepo)
        val snmpEngine = mock(`in`.enterweb.slinger.core.network.snmp.SnmpClientEngine::class.java)
        serverAdminEngine = ServerAdminEngine(terminalEngine, writeGateController, okHttpClient, auditLogRepo, snmpEngine)
        val awsSigV4Signer = `in`.enterweb.slinger.core.network.cloud.AwsSigV4Signer()
        bmcCloudContainerEngine = BmcCloudContainerEngine(writeGateController, okHttpClient, auditLogRepo, awsSigV4Signer)
        val coapClient = `in`.enterweb.slinger.core.network.iot.CoapClient()
        netDevOpsEngine = NetDevOpsEngine(terminalEngine, okHttpClient, coapClient, auditLogRepo)
    }

    // =========================================================================
    // OPR-01 & OPR-02: Cisco Output Parsers & Rommon Break
    // =========================================================================

    @Test
    fun testParseShowIpInterfaceBrief() {
        val sampleOutput = """
            Interface                  IP-Address      OK? Method Status                Protocol
            GigabitEthernet0/0/0       10.0.10.1       YES manual up                    up      
            GigabitEthernet0/0/1       unassigned      YES unset  administratively down down    
            Loopback0                  192.168.100.1   YES manual up                    up      
        """.trimIndent()

        val parsed = terminalEngine.parseShowIpInterfaceBrief(sampleOutput)
        assertEquals(3, parsed.size)
        assertEquals("GigabitEthernet0/0/0", parsed[0].interfaceName)
        assertEquals("10.0.10.1", parsed[0].ipAddress)
        assertTrue(parsed[0].ok)
        assertEquals("up", parsed[0].status)
        assertEquals("up", parsed[0].protocol)

        assertEquals("GigabitEthernet0/0/1", parsed[1].interfaceName)
        assertEquals("administratively down", parsed[1].status)
    }

    @Test
    fun testParseShowVlanBrief() {
        val sampleOutput = """
            VLAN Name                             Status    Ports
            ---- -------------------------------- --------- -------------------------------
            1    default                          active    Gi0/1, Gi0/2, Gi0/3
            10   VOICE                            active    Gi0/4
            20   DATA                             active    
        """.trimIndent()

        val vlans = terminalEngine.parseShowVlanBrief(sampleOutput)
        assertEquals(3, vlans.size)
        assertEquals(1, vlans[0].vlanId)
        assertEquals("default", vlans[0].name)
        assertEquals(listOf("Gi0/1", "Gi0/2", "Gi0/3"), vlans[0].ports)

        assertEquals(10, vlans[1].vlanId)
        assertEquals("VOICE", vlans[1].name)
        assertEquals(listOf("Gi0/4"), vlans[1].ports)
    }

    @Test
    fun testParseShowVersion() {
        val sampleOutput = """
            Cisco IOS Software, C2960 Software (C2960-LANBASEK9-M), Version 15.0(2)SE4, RELEASE SOFTWARE (fc1)
            cisco WS-C2960-24TT-L (PowerPC405) processor with 65536K bytes of memory.
            Processor board ID FOC1440W0DZ
            Switch uptime is 4 weeks, 2 days, 15 hours, 32 minutes
        """.trimIndent()

        val info = terminalEngine.parseShowVersion(sampleOutput)
        assertTrue(info.osVersion.contains("Cisco IOS Software"))
        assertEquals("FOC1440W0DZ", info.serialNumber)
        assertEquals("4 weeks, 2 days, 15 hours, 32 minutes", info.uptime)
    }

    @Test
    fun testSendRommonBreakBytes() = runBlocking {
        val breakBytes = terminalEngine.sendRommonBreak()
        assertEquals(1, breakBytes.size)
        assertEquals(0x00.toByte(), breakBytes[0])
    }

    // =========================================================================
    // OPR-03: Jinja2 Templates & Myers Diff
    // =========================================================================

    @Test
    fun testRenderJinjaTemplate() {
        val template = "hostname {{ host }}\nvlan {{ vlan }}\n{% if enabled %}state active{% endif %}"
        val vars = mapOf("host" to "sw-core-01", "vlan" to "10", "enabled" to "true")
        val rendered = batchAutomationEngine.renderJinjaTemplate(template, vars)
        assertEquals("hostname sw-core-01\nvlan 10\nstate active", rendered)

        val disabledVars = mapOf("host" to "sw-core-01", "vlan" to "10", "enabled" to "false")
        val disabledRendered = batchAutomationEngine.renderJinjaTemplate(template, disabledVars)
        assertEquals("hostname sw-core-01\nvlan 10\n", disabledRendered)
    }

    @Test
    fun testComputeMyersDiff() {
        val orig = "vlan 1\n name default\nstate active"
        val newText = "vlan 1\n name GUEST_WIFI\n description Guest Access\nstate active"

        val diff = batchAutomationEngine.computeMyersDiff(orig, newText)
        assertTrue(diff.hasChanges)
        assertEquals(2, diff.addedCount)
        assertEquals(1, diff.removedCount)

        val added = diff.lines.filter { it.type == DiffLineType.ADDED }
        assertEquals(2, added.size)
        assertTrue(added.any { it.text.contains("GUEST_WIFI") })
        assertTrue(added.any { it.text.contains("Guest Access") })
    }

    // =========================================================================
    // OPR-04 & OPR-05: RouterOS API, MNDP & VNC DES
    // =========================================================================

    @Test
    fun testRouterOsLengthEncodingAndDecoding() {
        val testLengths = listOf(5, 127, 128, 1024, 16383, 16384, 100000)
        for (len in testLengths) {
            val bos = ByteArrayOutputStream()
            mikroTikVncEngine.writeLength(bos, len)
            val bis = ByteArrayInputStream(bos.toByteArray())
            val decoded = mikroTikVncEngine.readLength(bis)
            assertEquals("Failed for length $len", len, decoded)
        }
    }

    @Test
    fun testParseMndpPacket() {
        // Construct synthetic MNDP packet
        val buffer = ByteBuffer.allocate(128).order(ByteOrder.BIG_ENDIAN)
        buffer.putInt(0x00000001) // header

        // TLV 1: MAC
        buffer.putShort(0x0001.toShort())
        buffer.putShort(6.toShort())
        buffer.put(byteArrayOf(0x00, 0x0C, 0x42.toByte(), 0x11, 0x22, 0x33))

        // TLV 5: Identity
        val identity = "MikroTik-CCR".toByteArray(Charsets.UTF_8)
        buffer.putShort(0x0005.toShort())
        buffer.putShort(identity.size.toShort())
        buffer.put(identity)

        // TLV 7: Version
        val version = "7.12.1".toByteArray(Charsets.UTF_8)
        buffer.putShort(0x0007.toShort())
        buffer.putShort(version.size.toShort())
        buffer.put(version)

        val packet = buffer.array().copyOf(buffer.position())
        val neighbor = mikroTikVncEngine.parseMndpPacket(packet)

        assertNotNull(neighbor)
        assertEquals("00:0C:42:11:22:33", neighbor!!.macAddress)
        assertEquals("MikroTik-CCR", neighbor.identity)
        assertEquals("7.12.1", neighbor.version)
    }

    @Test
    fun testVncDesChallengeEncryption() {
        val challenge = ByteArray(16) { it.toByte() }
        val password = "secret"
        val response = mikroTikVncEngine.encryptVncChallenge(password, challenge)
        assertNotNull(response)
        assertEquals(16, response.size)
    }

    // =========================================================================
    // OPR-06, OPR-07 & OPR-08: WoL & Staging
    // =========================================================================

    @Test
    fun testGenerateWolMagicPacket() {
        val mac = "00:11:22:33:44:55"
        val packet = fileManagerStagingEngine.generateWolMagicPacket(mac)
        assertEquals(102, packet.size)

        // First 6 bytes are 0xFF
        for (i in 0..5) {
            assertEquals(0xFF.toByte(), packet[i])
        }

        // Check MAC repetitions
        val expectedMacBytes = byteArrayOf(0x00, 0x11, 0x22, 0x33, 0x44, 0x55)
        for (i in 1..16) {
            val offset = i * 6
            for (j in 0..5) {
                assertEquals(expectedMacBytes[j], packet[offset + j])
            }
        }
    }

    @Test
    fun testGenerateWolMagicPacketWithSecureOn() {
        val mac = "00:11:22:33:44:55"
        val secureOn = "AABBCCDDEEFF"
        val packet = fileManagerStagingEngine.generateWolMagicPacket(mac, secureOn)
        assertEquals(108, packet.size)

        val expectedPass = byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0xFF.toByte())
        for (i in 0..5) {
            assertEquals(expectedPass[i], packet[102 + i])
        }
    }

    // =========================================================================
    // OPR-09: Active Directory UTF-16LE Password
    // =========================================================================

    @Test
    fun testEncodeUnicodePwd() {
        val pwd = "Password123!"
        val encoded = activeDirectoryEngine.encodeUnicodePwd(pwd)

        val expectedString = "\"Password123!\""
        val decoded = String(encoded, Charsets.UTF_16LE)
        assertEquals(expectedString, decoded)
    }

    // =========================================================================
    // OPR-10: Linux ss Socket Parser
    // =========================================================================

    @Test
    fun testParseSsSocketTable() {
        val sampleSs = """
            Netid State  Recv-Q Send-Q Local Address:Port  Peer Address:PortProcess                                                                         
            tcp   LISTEN 0      128          0.0.0.0:22         0.0.0.0:*    users:(("sshd",pid=982,fd=3))                                              
            tcp   LISTEN 0      511        127.0.0.1:6379       0.0.0.0:*    users:(("redis-server",pid=1120,fd=6))                                     
            udp   UNCONN 0      0            0.0.0.0:5678       0.0.0.0:*    users:(("mndp",pid=2201,fd=4))                                             
        """.trimIndent()

        val sockets = serverAdminEngine.parseSsSocketTable(sampleSs)
        assertEquals(3, sockets.size)

        assertEquals("tcp", sockets[0].protocol)
        assertEquals("0.0.0.0", sockets[0].localAddress)
        assertEquals(22, sockets[0].localPort)
        assertEquals("sshd", sockets[0].processName)
        assertEquals(982, sockets[0].pid)

        assertEquals(6379, sockets[1].localPort)
        assertEquals("redis-server", sockets[1].processName)

        assertEquals("udp", sockets[2].protocol)
        assertEquals(5678, sockets[2].localPort)
        assertEquals("mndp", sockets[2].processName)
    }

    // =========================================================================
    // OPR-14: Database CSV Exporter
    // =========================================================================

    @Test
    fun testExportRowsToCsv() {
        val cols = listOf("id", "username", "notes")
        val rows = listOf(
            listOf("1", "admin", "System, Superuser"),
            listOf("2", "operator", "Standard \"NOC\" user\nShift 1")
        )

        val csv = bmcCloudContainerEngine.exportRowsToCsv(cols, rows)
        assertTrue(csv.startsWith("id,username,notes\n"))
        assertTrue(csv.contains("\"System, Superuser\""))
        assertTrue(csv.contains("\"Standard \"\"NOC\"\" user\nShift 1\""))
    }

    // =========================================================================
    // OPR-09: Active Directory UAC Bitmask Decoding
    // =========================================================================

    @Test
    fun testAdUserAccountControlFlagsDecoding() {
        // Disabled + Lockout + Normal Account = 0x0002 or 0x0010 or 0x0200 = 0x0212 = 530
        val uacValue = `in`.enterweb.slinger.feature.operate.engine.AdUserAccountControlFlags.ACCOUNTDISABLE or
            `in`.enterweb.slinger.feature.operate.engine.AdUserAccountControlFlags.LOCKOUT or
            `in`.enterweb.slinger.feature.operate.engine.AdUserAccountControlFlags.NORMAL_ACCOUNT

        val flags = `in`.enterweb.slinger.feature.operate.engine.AdUserAccountControlFlags.decodeFlags(uacValue)
        assertTrue(flags.contains("ACCOUNTDISABLE"))
        assertTrue(flags.contains("LOCKOUT"))
        assertTrue(flags.contains("NORMAL_ACCOUNT"))
        assertFalse(flags.contains("DONT_EXPIRE_PASSWORD"))

        // Test Password Expired
        val uacExpired = `in`.enterweb.slinger.feature.operate.engine.AdUserAccountControlFlags.PASSWORD_EXPIRED or
            `in`.enterweb.slinger.feature.operate.engine.AdUserAccountControlFlags.DONT_EXPIRE_PASSWORD
        val flagsExpired = `in`.enterweb.slinger.feature.operate.engine.AdUserAccountControlFlags.decodeFlags(uacExpired)
        assertTrue(flagsExpired.contains("PASSWORD_EXPIRED"))
        assertTrue(flagsExpired.contains("DONT_EXPIRE_PASSWORD"))
    }

    // =========================================================================
    // OPR-04: MikroTik MNDP TLV Packet Parsing
    // =========================================================================

    @Test
    fun testMndpTlvPacketParsing() {
        val macBytes = byteArrayOf(0x48.toByte(), 0x8F.toByte(), 0x5A.toByte(), 0x12.toByte(), 0x34.toByte(), 0x56.toByte())
        val identity = "MikroTik-CCR".toByteArray(Charsets.UTF_8)
        val version = "7.14".toByteArray(Charsets.UTF_8)
        val platform = "RouterOS".toByteArray(Charsets.UTF_8)
        val iface = "ether1".toByteArray(Charsets.UTF_8)
        val ipBytes = byteArrayOf(192.toByte(), 168.toByte(), 88.toByte(), 1.toByte())

        val buffer = ByteBuffer.allocate(512).order(ByteOrder.BIG_ENDIAN)
        // 4 bytes MNDP header
        buffer.putInt(0)
        // Type 1: MAC
        buffer.putShort(1).putShort(macBytes.size.toShort()).put(macBytes)
        // Type 5: Identity
        buffer.putShort(5).putShort(identity.size.toShort()).put(identity)
        // Type 7: Version
        buffer.putShort(7).putShort(version.size.toShort()).put(version)
        // Type 8: Platform
        buffer.putShort(8).putShort(platform.size.toShort()).put(platform)
        // Type 10 (0x000A): Uptime (4 bytes = 3600s, little-endian)
        buffer.putShort(10).putShort(4)
        buffer.put((3600 and 0xFF).toByte())
        buffer.put(((3600 shr 8) and 0xFF).toByte())
        buffer.put(((3600 shr 16) and 0xFF).toByte())
        buffer.put(((3600 shr 24) and 0xFF).toByte())
        // Type 16 (0x0010): Interface
        buffer.putShort(16).putShort(iface.size.toShort()).put(iface)
        // Type 17 (0x0011): IPv4 Address
        buffer.putShort(17).putShort(ipBytes.size.toShort()).put(ipBytes)

        val packet = buffer.array().copyOf(buffer.position())
        val neighbor = mikroTikVncEngine.parseMndpPacket(packet, packet.size)

        assertNotNull(neighbor)
        assertEquals("48:8F:5A:12:34:56", neighbor?.macAddress)
        assertEquals("MikroTik-CCR", neighbor?.identity)
        assertEquals("7.14", neighbor?.version)
        assertEquals("RouterOS", neighbor?.platform)
        assertEquals(3600L, neighbor?.uptimeSeconds)
        assertEquals("ether1", neighbor?.interfaceName)
        assertEquals("192.168.88.1", neighbor?.ipAddress)
    }

    // =========================================================================
    // OPR-10: WinRM Windows Services JSON Parser
    // =========================================================================

    @Test
    fun testParseWindowsServicesJson() {
        val sampleJson = """
            [
                {"Name": "Spooler", "DisplayName": "Print Spooler", "Status": "Running", "StartType": "Automatic"},
                {"Name": "wuauserv", "DisplayName": "Windows Update", "Status": "Stopped", "StartType": "Manual"}
            ]
        """.trimIndent()

        val svcs = serverAdminEngine.parseWindowsServicesJson(sampleJson)
        assertEquals(2, svcs.size)
        assertEquals("Spooler", svcs[0].name)
        assertEquals("Print Spooler", svcs[0].displayName)
        assertEquals("Running", svcs[0].status)
        assertEquals("Automatic", svcs[0].startType)

        assertEquals("wuauserv", svcs[1].name)
        assertEquals("Windows Update", svcs[1].displayName)
        assertEquals("Stopped", svcs[1].status)
        assertEquals("Manual", svcs[1].startType)
    }

    // =========================================================================
    // OPR-11: Switch Port Matrix CSV Exporter
    // =========================================================================

    @Test
    fun testExportSwitchPortMatrixToCsv() {
        val matrix = listOf(
            `in`.enterweb.slinger.feature.operate.engine.SwitchPortMatrixEntry(
                portIndex = "1",
                portName = "Gi0/1",
                alias = "Uplink to Core",
                adminStatus = "Up",
                operStatus = "Up",
                speedMbps = 1000,
                inErrors = 0,
                outErrors = 0,
                inOctets = 1048576,
                outOctets = 2097152,
                vlanId = 10,
                poeWatts = 15.4f,
                neighborDevice = "Core-SW01",
                neighborPort = "Te1/0/1"
            )
        )

        val csv = serverAdminEngine.exportSwitchPortMatrixToCsv(matrix)
        assertTrue(csv.startsWith("Index,PortName,Alias,AdminStatus,OperStatus,SpeedMbps,InErrors,OutErrors,InOctets,OutOctets,Vlan,Neighbor\n"))
        assertTrue(csv.contains("Gi0/1"))
        assertTrue(csv.contains("\"Uplink to Core\""))
        assertTrue(csv.contains("Core-SW01"))
    }
}

