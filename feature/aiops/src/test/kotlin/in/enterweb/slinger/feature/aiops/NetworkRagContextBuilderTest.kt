package `in`.enterweb.slinger.feature.aiops

import android.content.Context
import `in`.enterweb.slinger.core.data.local.FirewallDeviceDao
import `in`.enterweb.slinger.core.data.local.FirewallDeviceEntity
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.data.local.IncidentCaseDao
import `in`.enterweb.slinger.core.data.local.IncidentCaseEntity
import `in`.enterweb.slinger.core.data.local.IncidentEvidenceEntity
import `in`.enterweb.slinger.core.data.local.RunbookDao
import `in`.enterweb.slinger.core.data.local.RunbookEntity
import `in`.enterweb.slinger.core.data.local.SpeedTestDao
import `in`.enterweb.slinger.core.data.local.SpeedTestResultEntity
import `in`.enterweb.slinger.core.data.repository.KbSnippet
import `in`.enterweb.slinger.core.data.repository.LocalKbRetriever
import `in`.enterweb.slinger.feature.aiops.engine.NetworkRagContextBuilder
import `in`.enterweb.slinger.feature.aiops.engine.RagContextSources
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetworkRagContextBuilderTest {

    private val context = android.content.ContextWrapper(null)

    private val fakeRunbookDao = object : RunbookDao {
        override fun getAllRunbooks(): Flow<List<RunbookEntity>> = emptyFlow()
        override suspend fun getRunbooksList(): List<RunbookEntity> = emptyList()
        override fun getRunbooksByWorkspace(workspaceId: String): Flow<List<RunbookEntity>> = emptyFlow()
        override suspend fun getRunbooksListByWorkspace(workspaceId: String): List<RunbookEntity> = emptyList()
        override suspend fun insertOrUpdate(runbook: RunbookEntity) {}
        override suspend fun deleteById(runbookId: String) {}
        override suspend fun deleteByWorkspace(workspaceId: String) {}
        override suspend fun countByWorkspace(workspaceId: String): Int = 0
    }

    private val fakeHostDao = object : HostProfileDao {
        override fun getAllHostProfiles(): Flow<List<HostProfileEntity>> = emptyFlow()
        override suspend fun getHostProfiles(): List<HostProfileEntity> = emptyList()
        override fun getHostProfilesByWorkspace(workspaceId: String): Flow<List<HostProfileEntity>> = emptyFlow()
        override suspend fun getHostProfilesListByWorkspace(workspaceId: String): List<HostProfileEntity> = listOf(
            HostProfileEntity(
                ipAddress = "192.168.1.50",
                macAddress = "aa:bb:cc:dd:ee:01",
                nickname = "Core Switch",
                vendor = "Cisco",
                lastSeenEpochMs = System.currentTimeMillis(),
                isFavorite = true,
                workspaceId = workspaceId
            )
        )
        override suspend fun insertOrUpdate(profile: HostProfileEntity) {}
        override suspend fun deleteByIp(ipAddress: String) {}
        override suspend fun deleteByIpAndWorkspace(ipAddress: String, workspaceId: String) {}
        override suspend fun deleteByWorkspace(workspaceId: String) {}
        override suspend fun countByWorkspace(workspaceId: String): Int = 1
    }

    private val fakeFirewallDao = object : FirewallDeviceDao {
        override fun getFirewallsForWorkspace(workspaceId: String): Flow<List<FirewallDeviceEntity>> = emptyFlow()
        override suspend fun getFirewallsListForWorkspace(workspaceId: String): List<FirewallDeviceEntity> = listOf(
            FirewallDeviceEntity(
                name = "HQ-FortiGate-100F",
                vendor = "FORTINET_FORTIOS",
                host = "192.168.1.1",
                cpuPercent = 14,
                memoryPercent = 48,
                lastStatus = "ONLINE",
                haState = "PRIMARY_ACTIVE"
            )
        )
        override fun getAllFirewalls(): Flow<List<FirewallDeviceEntity>> = emptyFlow()
        override suspend fun getFirewallById(id: String): FirewallDeviceEntity? = null
        override suspend fun insertOrUpdate(device: FirewallDeviceEntity) {}
        override suspend fun deleteById(id: String) {}
        override suspend fun deleteByWorkspace(workspaceId: String) {}
        override suspend fun countByWorkspace(workspaceId: String): Int = 1
    }

    private val fakeIncidentDao = object : IncidentCaseDao {
        override fun getAllCasesFlow(): Flow<List<IncidentCaseEntity>> = emptyFlow()
        override suspend fun getAllCases(): List<IncidentCaseEntity> = emptyList()
        override suspend fun getCaseById(caseId: String): IncidentCaseEntity = IncidentCaseEntity(
            id = caseId,
            title = "WAN Flapping Incident",
            severity = "P1",
            status = "OPEN",
            summaryNotes = "BGP session reset on WAN interface",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        override suspend fun insertOrUpdateCase(caseEntity: IncidentCaseEntity) {}
        override suspend fun deleteCaseById(caseId: String) {}
        override fun getEvidenceForCaseFlow(caseId: String): Flow<List<IncidentEvidenceEntity>> = emptyFlow()
        override suspend fun getEvidenceForCase(caseId: String): List<IncidentEvidenceEntity> = listOf(
            IncidentEvidenceEntity(
                id = "ev_1",
                caseId = caseId,
                sourceTool = "ping",
                title = "Loss 40% to gateway",
                structuredJsonOrText = "RTT avg=150ms packet loss=40%",
                capturedAt = System.currentTimeMillis()
            )
        )
        override suspend fun insertEvidence(evidence: IncidentEvidenceEntity) {}
    }

    private val fakeSpeedDao = object : SpeedTestDao {
        override fun getRecentSpeedTests(): Flow<List<SpeedTestResultEntity>> = emptyFlow()
        override fun getRecentSpeedTestsByWorkspace(workspaceId: String): Flow<List<SpeedTestResultEntity>> = emptyFlow()
        override suspend fun getLatestSpeedTestForWorkspace(workspaceId: String): SpeedTestResultEntity = SpeedTestResultEntity(
            timestampEpochMs = System.currentTimeMillis(),
            downloadMbps = 940.5f,
            uploadMbps = 880.2f,
            unloadedLatencyMs = 4,
            downloadLoadedLatencyMs = 6,
            uploadLoadedLatencyMs = 8,
            deltaMs = 2,
            grade = "A+",
            publicIp = "1.2.3.4",
            ispName = "FiberISP",
            asn = "AS12345",
            location = "Chicago",
            networkInterface = "eth0",
            jitterMs = 0.5f,
            packetLossPercent = 0.0f
        )
        override suspend fun getLatestSpeedTest(): SpeedTestResultEntity? = null
        override suspend fun insertSpeedTest(result: SpeedTestResultEntity): Long = 1L
        override suspend fun clearHistoryByWorkspace(workspaceId: String) {}
        override suspend fun clearAllHistory() {}
        override suspend fun countByWorkspace(workspaceId: String): Int = 1
    }

    private val fakeLocalKbRetriever = object : LocalKbRetriever(context, fakeRunbookDao) {
        override suspend fun retrieveRelevantSnippets(query: String, maxCount: Int, workspaceId: String?): List<KbSnippet> = listOf(
            KbSnippet(
                source = "CLI Knowledge Base: Cisco",
                vendor = "Cisco",
                category = "Interfaces",
                title = "Display summary status",
                content = "show ip interface brief",
                score = 3.0
            )
        )
    }

    private lateinit var ragBuilder: NetworkRagContextBuilder

    @Before
    fun setUp() {
        ragBuilder = NetworkRagContextBuilder(
            context = context,
            hostProfileDao = fakeHostDao,
            firewallDeviceDao = fakeFirewallDao,
            incidentCaseDao = fakeIncidentDao,
            speedTestDao = fakeSpeedDao,
            localKbRetriever = fakeLocalKbRetriever
        )
    }

    @Test
    fun testBuildRagContextContainsAllActiveProviders() = runBlocking {
        val contextText = ragBuilder.buildRagContext(
            query = "Check Cisco switch interfaces",
            sources = RagContextSources(
                activeNetwork = false, // disabled in test since context is mock
                lanHosts = true,
                firewallFleet = true,
                recentDiagnostics = true,
                activeIncident = true,
                localKb = true
            ),
            workspaceId = "lab_workspace",
            pinnedIncidentId = "case_101",
            recentDiagnosticsSummary = "Ping to 192.168.1.1: UP (1ms)"
        )

        assertTrue(contextText.contains("192.168.1.50"))
        assertTrue(contextText.contains("Core Switch"))
        assertTrue(contextText.contains("HQ-FortiGate-100F"))
        assertTrue(contextText.contains("WAN Flapping Incident"))
        assertTrue(contextText.contains("Ping to 192.168.1.1: UP (1ms)"))
        assertTrue(contextText.contains("show ip interface brief"))
    }

    @Test
    fun testRagContextHonorsToggles() = runBlocking {
        val contextText = ragBuilder.buildRagContext(
            query = "Check switch",
            sources = RagContextSources(
                activeNetwork = false,
                lanHosts = false,
                firewallFleet = false,
                recentDiagnostics = false,
                activeIncident = false,
                localKb = true
            ),
            workspaceId = "lab_workspace"
        )

        assertFalse(contextText.contains("192.168.1.50"))
        assertFalse(contextText.contains("HQ-FortiGate-100F"))
        assertTrue(contextText.contains("Relevant Vendor CLI Reference"))
    }

    @Test
    fun testRagContextTruncatesToBudget() = runBlocking {
        val contextText = ragBuilder.buildRagContext(
            query = "Check Cisco switch",
            sources = RagContextSources(
                activeNetwork = false,
                lanHosts = true,
                firewallFleet = true,
                recentDiagnostics = true,
                activeIncident = true,
                localKb = true
            ),
            workspaceId = "lab_workspace",
            pinnedIncidentId = "case_101",
            maxCharBudget = 300
        )

        assertTrue(contextText.length <= 300)
        assertTrue(contextText.contains("truncated"))
    }

    @Test
    fun testRagContextIncludesRedactedDiagnosticLogs() = runBlocking {
        `in`.enterweb.slinger.core.security.logging.SlingerLogger.e(
            hub = "DEFEND",
            module = "VPN",
            message = "WireGuard handshake failed password=TopSecretWgPassword endpoint=203.0.113.7:51820",
            protocol = "WIREGUARD",
            errorCode = "ERR_VPN_HANDSHAKE_TIMEOUT"
        )

        val included = ragBuilder.buildRagContext(
            query = "Why did WireGuard fail?",
            sources = RagContextSources(
                activeNetwork = false,
                lanHosts = false,
                firewallFleet = false,
                recentDiagnostics = false,
                activeIncident = false,
                localKb = false,
                diagnosticLogs = true
            ),
            workspaceId = "lab_workspace"
        )

        assertTrue(included.contains("ERR_VPN_HANDSHAKE_TIMEOUT"))
        assertTrue(included.contains("203.0.113.7:51820"))
        assertFalse(included.contains("TopSecretWgPassword"))

        val excluded = ragBuilder.buildRagContext(
            query = "Why did WireGuard fail?",
            sources = RagContextSources(
                activeNetwork = false,
                lanHosts = false,
                firewallFleet = false,
                recentDiagnostics = false,
                activeIncident = false,
                localKb = false,
                diagnosticLogs = false
            ),
            workspaceId = "lab_workspace"
        )
        assertFalse(excluded.contains("Recent Diagnostic Logs"))
    }
}
