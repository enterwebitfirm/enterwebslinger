package `in`.enterweb.slinger.shell

import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.system.measureTimeMillis

class OmniSearchEngineTest {

    private lateinit var searchEngine: OmniSearchEngine
    private val stubHostDao = object : HostProfileDao {
        override fun getAllHostProfiles(): Flow<List<HostProfileEntity>> = emptyFlow()
        override suspend fun getHostProfiles(): List<HostProfileEntity> = listOf(
            HostProfileEntity("10.0.10.1", "00:11:22:33:44:55", "Gateway Admin", "Cisco", 1000L),
            HostProfileEntity("192.168.1.254", "AA:BB:CC:DD:EE:FF", "MikroTik Core", "MikroTik", 2000L)
        )
        override fun getHostProfilesByWorkspace(workspaceId: String): Flow<List<HostProfileEntity>> = emptyFlow()
        override suspend fun getHostProfilesListByWorkspace(workspaceId: String): List<HostProfileEntity> = getHostProfiles()
        override suspend fun insertOrUpdate(profile: HostProfileEntity) {}
        override suspend fun deleteByIp(ipAddress: String) {}
        override suspend fun deleteByIpAndWorkspace(ipAddress: String, workspaceId: String) {}
        override suspend fun deleteByWorkspace(workspaceId: String) {}
        override suspend fun countByWorkspace(workspaceId: String): Int = 2
    }

    @Before
    fun setUp() {
        searchEngine = OmniSearchEngine(stubHostDao)
    }

    @Test
    fun testFuzzySearchTools() {
        val results = searchEngine.search("terminal")
        assertTrue(results.any { it.route == "operate_terminal" })

        val pingResults = searchEngine.search("ping")
        assertTrue(pingResults.any { it.route == "probe_ping_mtr" })
    }

    @Test
    fun testSlashCommands() {
        val sshResults = searchEngine.search("/ssh")
        assertTrue(sshResults.any { it.category == "SLASH COMMAND" && it.route == "operate_terminal" })

        val vpnResults = searchEngine.search("/vpn")
        assertTrue(vpnResults.any { it.category == "SLASH COMMAND" && it.route == "defend_vpn" })
    }

    @Test
    fun testEntityRegexDirectActions() {
        val ipResults = searchEngine.search("10.0.10.50")
        assertTrue(ipResults.any { it.category == "DIRECT ACTION" && it.title.contains("10.0.10.50") })

        val domainResults = searchEngine.search("enterweb.in")
        assertTrue(domainResults.any { it.category == "DIRECT ACTION" && it.title.contains("enterweb.in") })

        val asnResults = searchEngine.search("AS15169")
        assertTrue(asnResults.any { it.category == "DIRECT ACTION" && it.title.contains("AS15169") })
    }

    @Test
    fun testRoomSavedProfiles() {
        val profiles = listOf(
            HostProfileEntity("10.0.10.1", "00:11:22:33:44:55", "Gateway Admin", "Cisco", 1000L)
        )
        val results = searchEngine.search("Gateway", profiles)
        assertTrue(results.any { it.category == "HOST PROFILE" && it.title.contains("Gateway Admin") })
    }

    @Test
    fun testNewlyWiredToolsPresentInRegistry() {
        val all = searchEngine.search("")
        assertTrue(all.any { it.route == "probe_captive_portal" && it.category == "PROBE" })
        assertTrue(all.any { it.route == "probe_physical_rack" && it.category == "PROBE" })
        assertTrue(all.any { it.route == "defend_zerotrust" && it.category == "DEFEND" })
        assertTrue(all.any { it.route == "defend_audit_log" && it.category == "DEFEND" })
    }

    @Test
    fun testRelocatedHubEntries() {
        val all = searchEngine.search("")
        val intrusion = all.firstOrNull { it.route == "pulse_intrusion" }
        assertEquals("DEFEND", intrusion?.category)

        val companion = all.firstOrNull { it.route == "aiops_companion" }
        assertEquals("OPERATE", companion?.category)
    }

    @Test
    fun testSub30MsPerformance() {
        val durationMs = measureTimeMillis {
            repeat(100) {
                searchEngine.search("192.168.1.1")
            }
        }
        val avgMs = durationMs / 100.0
        assertTrue("Expected average search time under 30ms, was ${avgMs}ms", avgMs < 30.0)
    }
}
