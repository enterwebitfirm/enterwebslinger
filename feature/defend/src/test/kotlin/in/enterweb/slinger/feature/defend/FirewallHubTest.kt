package `in`.enterweb.slinger.feature.defend

import `in`.enterweb.slinger.core.data.local.AuditLogDao
import `in`.enterweb.slinger.core.data.local.AuditLogEntryEntity
import `in`.enterweb.slinger.core.data.local.FirewallDeviceEntity
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.firewall.adapter.FirewallAdapterRegistry
import `in`.enterweb.slinger.core.network.firewall.adapter.FirewallVendorAdapter
import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallDeviceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallHealthTelemetry
import `in`.enterweb.slinger.core.network.firewall.model.FirewallInterfaceStats
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVpnTunnel
import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.VaultCredential
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import `in`.enterweb.slinger.feature.defend.engine.FirewallHubEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FirewallHubTest {

    private lateinit var engine: FirewallHubEngine
    private lateinit var fakeDao: FakeAuditLogDao
    private lateinit var fakeWriteGate: FakeWriteGateController
    private lateinit var fakeVault: FakeCredentialVault
    private lateinit var fakeAdapterRegistry: FirewallAdapterRegistry

    @Before
    fun setup() {
        fakeDao = FakeAuditLogDao()
        val auditRepo = AuditLogRepository(fakeDao)
        fakeWriteGate = FakeWriteGateController(shouldApprove = true)
        fakeVault = FakeCredentialVault()

        val mockAdapter = FakeFirewallAdapter(FirewallVendor.FORTINET_FORTIOS)
        val adapterMap = FirewallVendor.entries.associateWith { mockAdapter }
        fakeAdapterRegistry = FirewallAdapterRegistry(adapterMap)

        engine = FirewallHubEngine(
            adapterRegistry = fakeAdapterRegistry,
            credentialVault = fakeVault,
            writeGateController = fakeWriteGate,
            auditLogRepository = auditRepo
        )
    }

    @Test
    fun testPolicyMatch_matchesExplicitAllowHttps() {
        val result = engine.testPolicyMatch(
            sourceIp = "192.168.1.100",
            destIp = "1.1.1.1",
            protocol = "TCP",
            destPort = 443
        )

        assertEquals("PERMIT", result.evaluatedAction)
        assertNotNull(result.matchedRule)
        assertEquals("ALLOW_HTTPS_OUTBOUND", result.matchedRule?.name)
    }

    @Test
    fun testPolicyMatch_blocksGuestInternalTraffic() {
        val result = engine.testPolicyMatch(
            sourceIp = "192.168.100.55",
            destIp = "10.0.0.1",
            protocol = "TCP",
            destPort = 80
        )

        assertEquals("DENY", result.evaluatedAction)
        assertEquals("GUEST_BLOCK_INTERNAL", result.matchedRule?.name)
    }

    @Test
    fun auditZeroHitRules_flagsZeroHitAndStaleRules() {
        val report = engine.auditZeroHitRules()
        assertTrue(report.totalRulesAudited > 0)
        assertTrue(report.zeroHitRules.any { it.ruleId == "103" })
        assertTrue(report.recommendedCleanups > 0)
    }

    @Test
    fun translateCiscoAcl_generatesPanAndFortinetSyntax() {
        val ciscoAcl = "access-list OUTBOUND extended permit tcp 192.168.1.0 255.255.255.0 host 10.0.0.5 eq 443"
        val translation = engine.translateCiscoAcl(ciscoAcl)

        assertTrue(translation.paloAltoXml.contains("<action>allow</action>"))
        assertTrue(translation.paloAltoXml.contains("<member>service-tcp-443</member>"))
        assertTrue(translation.fortinetCli.contains("config firewall policy"))
        assertTrue(translation.fortinetCli.contains("set action accept"))
        assertTrue(translation.pfSenseXml.contains("<type>pass</type>"))
    }

    @Test
    fun testToggleRuleGated_approved_enforcesWriteGateAndRecordsAuditLog() = runBlocking {
        fakeWriteGate.shouldApprove = true

        val device = FirewallDeviceEntity(
            id = "dev_1",
            name = "FortiGate Edge",
            vendor = FirewallVendor.FORTINET_FORTIOS.name,
            host = "192.168.1.99"
        )
        val rule = FirewallRule("10", "LAN_OUTBOUND", isEnabled = true)

        val (gateResult, success) = engine.toggleRuleGated(device, rule, enable = false)

        assertTrue(gateResult is WriteGateResult.Approved)
        assertTrue(success)

        // Verify audit log entry was recorded
        assertEquals(1, fakeDao.entries.size)
        val audit = fakeDao.entries.first()
        assertEquals("WRITE_GATE", audit.category)
        assertTrue(audit.target.contains("FortiGate Edge"))
        assertTrue(audit.actionSummary.contains("DISABLED"))
        assertEquals("SUCCESS", audit.outcome)
        assertTrue(audit.entryHash.isNotBlank())
    }

    @Test
    fun testToggleRuleGated_rejected_blocksExecutionAndRecordsAuditLog() = runBlocking {
        fakeWriteGate.shouldApprove = false

        val device = FirewallDeviceEntity(
            id = "dev_2",
            name = "Sophos Edge",
            vendor = FirewallVendor.SOPHOS_SFOS.name,
            host = "192.168.1.1"
        )
        val rule = FirewallRule("20", "BLOCK_SUSPICIOUS", isEnabled = false)

        val (gateResult, success) = engine.toggleRuleGated(device, rule, enable = true)

        assertTrue(gateResult is WriteGateResult.Rejected)
        assertFalse(success)

        // Verify rejection was recorded as cancelled in audit trail
        assertEquals(1, fakeDao.entries.size)
        val audit = fakeDao.entries.first()
        assertEquals("CANCELLED", audit.outcome)
    }

    @Test
    fun testPollFleet_concurrentlyPollsMultipleAppliances() = runBlocking {
        val devices = listOf(
            FirewallDeviceEntity(id = "fw1", name = "FW 1", vendor = FirewallVendor.FORTINET_FORTIOS.name, host = "10.0.0.1"),
            FirewallDeviceEntity(id = "fw2", name = "FW 2", vendor = FirewallVendor.FORTINET_FORTIOS.name, host = "10.0.0.2")
        )

        val states = engine.pollFleet(devices)
        assertEquals(2, states.size)
        assertEquals(FirewallDeviceStatus.ONLINE, states["fw1"]?.status)
        assertEquals(FirewallDeviceStatus.ONLINE, states["fw2"]?.status)
    }

    // Fakes and Helpers
    class FakeAuditLogDao : AuditLogDao {
        val entries = mutableListOf<AuditLogEntryEntity>()

        override suspend fun insertEntry(entry: AuditLogEntryEntity): Long {
            entries.add(entry)
            return entries.size.toLong()
        }

        override fun getAllAuditEntriesFlow(): Flow<List<AuditLogEntryEntity>> = flowOf(entries)

        override suspend fun getAllAuditEntries(): List<AuditLogEntryEntity> = entries

        override suspend fun getAuditEntriesByWorkspace(workspaceId: String): List<AuditLogEntryEntity> =
            entries.filter { it.workspaceId == workspaceId }

        override suspend fun getLatestEntry(): AuditLogEntryEntity? = entries.lastOrNull()

        override suspend fun getEntryCount(): Long = entries.size.toLong()
    }

    class FakeWriteGateController(var shouldApprove: Boolean = true) : WriteGateController {
        override suspend fun requestConfirmation(action: WriteGateAction): WriteGateResult {
            return if (shouldApprove) WriteGateResult.Approved else WriteGateResult.Rejected("Biometric failed")
        }
    }

    class FakeCredentialVault : CredentialVault {
        override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray = plaintext
        override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray = ciphertext
        override suspend fun storeSecret(alias: String, secret: String) {}
        override suspend fun getSecret(alias: String): String? = "mock_token"
        override suspend fun deleteSecret(alias: String) {}
        override suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray) {}
        override suspend fun getCredentialPayload(id: String): ByteArray? = null
        override suspend fun listCredentials(type: CredentialType?, workspaceId: String?): List<VaultCredential> = emptyList()
        override suspend fun deleteCredential(id: String) {}
        override fun isHardwareBacked(): Boolean = false
    }

    class FakeFirewallAdapter(override val vendor: FirewallVendor) : FirewallVendorAdapter {
        override suspend fun fetchHealth(host: String, port: Int, authSecret: String?, snmpCommunity: String?): FirewallHealthTelemetry =
            FirewallHealthTelemetry(cpuPercent = 20, memoryPercent = 40, diskPercent = 30, activeConnections = 1000L)

        override suspend fun fetchInterfaces(host: String, port: Int, authSecret: String?, snmpCommunity: String?): List<FirewallInterfaceStats> =
            listOf(FirewallInterfaceStats("port1", rxBytes = 1000L, txBytes = 2000L))

        override suspend fun fetchVpnTunnels(host: String, port: Int, authSecret: String?, snmpCommunity: String?): List<FirewallVpnTunnel> = emptyList()

        override suspend fun fetchRules(host: String, port: Int, authSecret: String?): List<FirewallRule> =
            listOf(FirewallRule("10", "LAN_OUTBOUND", isEnabled = true))

        override suspend fun fetchServices(host: String, port: Int, authSecret: String?): List<FirewallServiceStatus> = emptyList()

        override suspend fun toggleRule(host: String, port: Int, authSecret: String?, ruleId: String, enable: Boolean): Boolean = true

        override suspend fun restartService(host: String, port: Int, authSecret: String?, serviceId: String): Boolean = true

        override suspend fun exportConfigBackup(host: String, port: Int, authSecret: String?): FirewallConfigBackup =
            FirewallConfigBackup(vendor, "backup.conf", byteArrayOf(1, 2, 3))
    }
}
