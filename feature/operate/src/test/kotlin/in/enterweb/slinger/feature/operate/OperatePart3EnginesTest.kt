package `in`.enterweb.slinger.feature.operate

import android.content.Context
import `in`.enterweb.slinger.core.data.local.CommandSnippetDao
import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupDao
import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupEntity
import `in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao
import `in`.enterweb.slinger.core.data.local.OperateDeviceDao
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.cloud.AwsSigV4Signer
import `in`.enterweb.slinger.core.network.database.MySqlWireClient
import `in`.enterweb.slinger.core.network.database.PostgreSqlWireClient
import `in`.enterweb.slinger.core.network.iot.CoapClient
import `in`.enterweb.slinger.core.network.telnet.TelnetClientEngine
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.feature.operate.engine.BatchAutomationEngine
import `in`.enterweb.slinger.feature.operate.engine.BmcCloudContainerEngine
import `in`.enterweb.slinger.feature.operate.engine.CommandSnippetEngine
import `in`.enterweb.slinger.feature.operate.engine.ConfigBackupEngine
import `in`.enterweb.slinger.feature.operate.engine.DatabaseAdminEngine
import `in`.enterweb.slinger.feature.operate.engine.DcimItsmEngine
import `in`.enterweb.slinger.feature.operate.engine.NetBoxGitEngine
import `in`.enterweb.slinger.feature.operate.engine.NetDevOpsEngine
import `in`.enterweb.slinger.feature.operate.engine.TerminalEngine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class OperatePart3EnginesTest {

    private lateinit var writeGateController: WriteGateController
    private lateinit var auditLogRepo: AuditLogRepository
    private lateinit var okHttpClient: OkHttpClient
    private lateinit var terminalEngine: TerminalEngine
    private lateinit var batchAutomationEngine: BatchAutomationEngine

    private lateinit var bmcCloudContainerEngine: BmcCloudContainerEngine
    private lateinit var databaseAdminEngine: DatabaseAdminEngine
    private lateinit var netDevOpsEngine: NetDevOpsEngine
    private lateinit var netBoxGitEngine: NetBoxGitEngine
    private lateinit var dcimItsmEngine: DcimItsmEngine
    private lateinit var commandSnippetEngine: CommandSnippetEngine
    private lateinit var configBackupEngine: ConfigBackupEngine

    private lateinit var snippetDao: CommandSnippetDao
    private lateinit var backupDao: DeviceConfigBackupDao
    private lateinit var deviceDao: OperateDeviceDao

    @Before
    fun setUp() {
        writeGateController = object : WriteGateController {
            override suspend fun requestConfirmation(action: WriteGateAction): WriteGateResult {
                return WriteGateResult.Approved
            }
        }
        auditLogRepo = mock(AuditLogRepository::class.java)
        okHttpClient = OkHttpClient()

        terminalEngine = TerminalEngine(
            mock(ActiveSessionRegistry::class.java),
            mock(CredentialVault::class.java),
            mock(HostKeyFingerprintDao::class.java),
            mock(TelnetClientEngine::class.java),
            auditLogRepo
        )
        batchAutomationEngine = BatchAutomationEngine(terminalEngine, writeGateController, auditLogRepo)

        bmcCloudContainerEngine = BmcCloudContainerEngine(writeGateController, okHttpClient, auditLogRepo, AwsSigV4Signer())
        databaseAdminEngine = DatabaseAdminEngine(
            postgreSqlWireClient = PostgreSqlWireClient(),
            mySqlWireClient = MySqlWireClient(),
            writeGateController = writeGateController,
            auditLogRepository = auditLogRepo
        )
        netDevOpsEngine = NetDevOpsEngine(
            terminalEngine = terminalEngine,
            okHttpClient = okHttpClient,
            coapClient = CoapClient(),
            auditLogRepository = auditLogRepo
        )

        val context = mock(Context::class.java)
        netBoxGitEngine = NetBoxGitEngine(context, okHttpClient, batchAutomationEngine, auditLogRepo)
        dcimItsmEngine = DcimItsmEngine(writeGateController, okHttpClient, auditLogRepo)

        snippetDao = mock(CommandSnippetDao::class.java)
        commandSnippetEngine = CommandSnippetEngine(snippetDao)

        backupDao = mock(DeviceConfigBackupDao::class.java)
        configBackupEngine = ConfigBackupEngine(backupDao, terminalEngine, batchAutomationEngine, auditLogRepo)

        deviceDao = mock(OperateDeviceDao::class.java)
    }

    // =========================================================================
    // 1. Containers & Cloud Quick-Ops Tests (Docker & K8s)
    // =========================================================================

    @Test
    fun testKubeconfigYamlParser() {
        val kubeconfig = """
            apiVersion: v1
            clusters:
            - cluster:
                server: https://10.0.0.100:6443
              name: prod-cluster
            contexts:
            - context:
                cluster: prod-cluster
                namespace: kube-system
                user: admin
              name: prod-ctx
            current-context: prod-ctx
            users:
            - name: admin
              user:
                token: eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.dummy_token
        """.trimIndent()

        val parsed = bmcCloudContainerEngine.parseKubeconfig(kubeconfig)
        assertEquals("https://10.0.0.100:6443", parsed.serverUrl)
        assertEquals("prod-ctx", parsed.currentContext)
        assertEquals("kube-system", parsed.defaultNamespace)
        assertTrue(parsed.token?.startsWith("eyJhbGciOiJSUzI1Ni") == true)
    }

    // =========================================================================
    // 2. Database Quick-Admin Tests (Mutating SQL, Read-Only & Serialization)
    // =========================================================================

    @Test
    fun testMutatingSqlDetection() {
        assertTrue(databaseAdminEngine.isMutatingQuery("INSERT INTO users VALUES (1, 'alice');"))
        assertTrue(databaseAdminEngine.isMutatingQuery("UPDATE accounts SET balance = 0;"))
        assertTrue(databaseAdminEngine.isMutatingQuery("DELETE FROM sessions;"))
        assertTrue(databaseAdminEngine.isMutatingQuery("DROP TABLE audit_trail;"))
        assertTrue(databaseAdminEngine.isMutatingQuery("TRUNCATE TABLE logs;"))
        assertTrue(databaseAdminEngine.isMutatingQuery("ALTER TABLE network_interfaces ADD COLUMN vlan INT;"))
        assertTrue(databaseAdminEngine.isMutatingQuery("FLUSHDB"))

        assertFalse(databaseAdminEngine.isMutatingQuery("SELECT * FROM pg_stat_activity;"))
        assertFalse(databaseAdminEngine.isMutatingQuery("SHOW TABLES;"))
        assertFalse(databaseAdminEngine.isMutatingQuery("EXPLAIN SELECT 1;"))
    }

    @Test
    fun testDatabaseCsvAndJsonExport() {
        val cols = listOf("id", "hostname", "ip_address")
        val rows = listOf(
            listOf("1", "sw-core-01", "10.0.0.1"),
            listOf("2", "fw-edge-01", "10.0.0.254")
        )

        val csv = databaseAdminEngine.exportToCsv(cols, rows)
        assertTrue(csv.contains("id,hostname,ip_address"))
        assertTrue(csv.contains("1,sw-core-01,10.0.0.1"))

        val json = databaseAdminEngine.exportToJson(cols, rows)
        assertTrue(json.contains("\"hostname\": \"sw-core-01\""))
        assertTrue(json.contains("\"ip_address\": \"10.0.0.254\""))
    }

    @Test
    fun testReadOnlyModeRejection() = runBlocking {
        val result = databaseAdminEngine.executePostgreSqlQuery(
            host = "127.0.0.1",
            port = 5432,
            user = "postgres",
            password = "secret",
            database = "prod",
            sql = "DROP TABLE routers;",
            readOnlyMode = true
        )
        assertFalse("Mutating query in read-only mode must fail", result.isSuccess)
        assertTrue(result.errorMessage?.contains("Read-Only Query Mode is ACTIVE") == true)
    }

    // =========================================================================
    // 3. DCIM Asset Scanner & ITSM Tests
    // =========================================================================

    @Test
    fun testBarcodeDetectionTypes() {
        val ipBarcode = dcimItsmEngine.parseScannedBarcode("192.168.1.1")
        assertEquals("IP_ADDRESS", ipBarcode.type)
        assertEquals("192.168.1.1", ipBarcode.detectedIdentifier)

        val macBarcode = dcimItsmEngine.parseScannedBarcode("00:1B:44:11:3A:B7")
        assertEquals("MAC_ADDRESS", macBarcode.type)
        assertEquals("00:1B:44:11:3A:B7", macBarcode.detectedIdentifier)

        val urlBarcode = dcimItsmEngine.parseScannedBarcode("https://netbox.enterweb.in/dcim/devices/12/")
        assertEquals("URL", urlBarcode.type)

        val assetBarcode = dcimItsmEngine.parseScannedBarcode("AST-0091823")
        assertEquals("ASSET_TAG", assetBarcode.type)
        assertEquals("AST-0091823", assetBarcode.detectedIdentifier)
    }

    // =========================================================================
    // 4. Gap-Fill 2: Command Snippet & Macro Library Tests
    // =========================================================================

    @Test
    fun testCommandSnippetInterpolation() {
        val template = "interface {{interface}}\n ip address {{ip}} {{netmask}}\n no shutdown"
        val vars = mapOf(
            "interface" to "GigabitEthernet0/1",
            "ip" to "10.0.10.1",
            "netmask" to "255.255.255.0"
        )
        val rendered = commandSnippetEngine.renderSnippet(template, vars)
        assertTrue(rendered.contains("interface GigabitEthernet0/1"))
        assertTrue(rendered.contains("ip address 10.0.10.1 255.255.255.0"))
        assertTrue(rendered.contains("no shutdown"))
    }

    // =========================================================================
    // 5. Gap-Fill 3: Device Config Backup & Golden Myers Diff Tests
    // =========================================================================

    @Test
    fun testGoldenConfigDiffComparison() = runBlocking {
        val goldenConfig = """
            hostname sw-core-01
            vlan 10
             name USERS
            vlan 20
             name SERVERS
            interface Vlan10
             ip address 10.10.0.1 255.255.255.0
        """.trimIndent()

        val driftedConfig = """
            hostname sw-core-01
            vlan 10
             name USERS
            vlan 20
             name SERVERS
            vlan 30
             name GUESTS
            interface Vlan10
             ip address 10.10.0.1 255.255.255.0
        """.trimIndent()

        val goldenEntity = DeviceConfigBackupEntity(
            id = "golden-1",
            workspaceId = "default",
            deviceId = "sw-core-01",
            deviceName = "sw-core-01",
            vendor = "Cisco",
            configContent = goldenConfig,
            checksumSha256 = "sha-golden",
            isGolden = true
        )

        val currentEntity = DeviceConfigBackupEntity(
            id = "current-2",
            workspaceId = "default",
            deviceId = "sw-core-01",
            deviceName = "sw-core-01",
            vendor = "Cisco",
            configContent = driftedConfig,
            checksumSha256 = "sha-drifted",
            isGolden = false
        )

        `when`(backupDao.getGoldenBackupForDevice("default", "sw-core-01")).thenReturn(goldenEntity)
        `when`(backupDao.getLatestBackupForDevice("default", "sw-core-01")).thenReturn(currentEntity)
        `when`(backupDao.getBackupsByDevice("default", "sw-core-01")).thenReturn(flowOf(listOf(goldenEntity, currentEntity)))

        val comparison = configBackupEngine.compareWithGolden("default", "sw-core-01", currentEntity.id)
        assertNotNull(comparison)
        assertTrue("Drift must be detected", comparison!!.diffResult.hasChanges)
        assertEquals(2, comparison.diffResult.addedCount) // "vlan 30" and " name GUESTS"
        assertEquals(0, comparison.diffResult.removedCount)
    }
}
