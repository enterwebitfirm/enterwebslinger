package `in`.enterweb.slinger.feature.pulse

import android.content.ContextWrapper
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.feature.pulse.engine.LanScannerEngine
import `in`.enterweb.slinger.feature.pulse.engine.MdnsProbe
import `in`.enterweb.slinger.feature.pulse.engine.NetBiosProbe
import `in`.enterweb.slinger.feature.pulse.engine.OnvifDiscoveryProbe
import `in`.enterweb.slinger.feature.pulse.engine.OuiVendorLookup
import `in`.enterweb.slinger.feature.pulse.engine.SsdpProbe
import `in`.enterweb.slinger.feature.pulse.tools.LanScanState
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LanScannerStateMachineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createEngine(): LanScannerEngine {
        val fakeDao = object : HostProfileDao {
            override fun getAllHostProfiles(): Flow<List<HostProfileEntity>> = emptyFlow()
            override suspend fun getHostProfiles(): List<HostProfileEntity> = emptyList()
            override fun getHostProfilesByWorkspace(workspaceId: String): Flow<List<HostProfileEntity>> = emptyFlow()
            override suspend fun getHostProfilesListByWorkspace(workspaceId: String): List<HostProfileEntity> = emptyList()
            override suspend fun insertOrUpdate(profile: HostProfileEntity) {}
            override suspend fun deleteByIp(ipAddress: String) {}
            override suspend fun deleteByIpAndWorkspace(ipAddress: String, workspaceId: String) {}
            override suspend fun deleteByWorkspace(workspaceId: String) {}
            override suspend fun countByWorkspace(workspaceId: String): Int = 0
        }
        val safeContext = object : ContextWrapper(null) {
            override fun getSystemService(name: String): Any? = null
        }
        return LanScannerEngine(
            hostProfileDao = fakeDao,
            ouiVendorLookup = OuiVendorLookup(),
            netBiosProbe = NetBiosProbe(),
            ssdpProbe = SsdpProbe(),
            onvifProbe = OnvifDiscoveryProbe(),
            mdnsProbe = MdnsProbe(safeContext)
        )
    }

    @Test
    fun readNeighborEntriesSafe_missingFileFallsBackToEmptyMap() {
        val engine = createEngine()
        val missing = File(tempFolder.root, "nonexistent_arp")
        val map = engine.readNeighborEntriesSafe(missing)
        assertTrue(map.isEmpty())
    }

    @Test
    fun readNeighborEntriesSafe_parsesValidEntriesAndIgnoresZeroMac() {
        val engine = createEngine()
        val arpFile = tempFolder.newFile("arp_sample")
        arpFile.writeText(
            """
            IP address       HW type     Flags       HW address            Mask     Device
            192.168.1.1      0x1         0x2         AA:BB:CC:DD:EE:01     *        wlan0
            192.168.1.50     0x1         0x0         00:00:00:00:00:00     *        wlan0
            """.trimIndent()
        )
        val map = engine.readNeighborEntriesSafe(arpFile)
        assertEquals(1, map.size)
        assertEquals("aa:bb:cc:dd:ee:01", map["192.168.1.1"])
    }

    @Test
    fun lanScanState_sealedHierarchyCoversAllStates() {
        val states: List<LanScanState> = listOf(
            LanScanState.Idle,
            LanScanState.Scanning(progress = 0.5f, scannedCount = 12, total = 24),
            LanScanState.Success(hostCount = 3),
            LanScanState.Empty("No hosts"),
            LanScanState.Error(SlingerError.PermissionDenied(technicalCause = "EPERM"))
        )
        assertEquals(5, states.size)
    }

    @Test
    fun calculateTotalHosts_enforcesSafetyCapAtSlash22() {
        val engine = createEngine()
        assertEquals(1022, engine.calculateTotalHosts(16))
        assertEquals(1022, engine.calculateTotalHosts(22))
        assertEquals(254, engine.calculateTotalHosts(24))
        assertEquals(2, engine.calculateTotalHosts(31))
        assertEquals(1, engine.calculateTotalHosts(32))
    }

    @Test
    fun scanSubnetFlow_invalidIpReturnsEmptyWithoutCrashing() = runBlocking {
        val engine = createEngine()
        val results = mutableListOf<String>()
        engine.scanSubnetFlow("not-an-ip", 24).collect { results.add(it.ip) }
        assertTrue(results.isEmpty())
    }

    @Test
    fun scanSubnetFlow_cancellationStopsCleanly() = runBlocking {
        val engine = createEngine()
        val job = launch {
            engine.scanSubnetFlow("192.0.2.0", 24).collect { }
        }
        job.cancel()
        job.join()
        assertTrue(job.isCancelled)
    }
}
