package `in`.enterweb.slinger.feature.defend

import android.content.Context
import android.content.pm.PackageManager
import `in`.enterweb.slinger.core.network.vpn.VpnConnectionState
import `in`.enterweb.slinger.core.network.vpn.VpnStateTracker
import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.VaultCredential
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.logging.LogSeverity
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import `in`.enterweb.slinger.core.data.local.FirewallDeviceDao
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.network.tls.SecureClientFactory
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.sessions.model.EntityContextManager
import `in`.enterweb.slinger.feature.defend.data.DefendRepository
import `in`.enterweb.slinger.feature.defend.engine.AaaIdentityEngine
import `in`.enterweb.slinger.feature.defend.engine.AttackSurfaceReconEngine
import `in`.enterweb.slinger.feature.defend.engine.CloudControllerEngine
import `in`.enterweb.slinger.feature.defend.engine.FirewallHubEngine
import `in`.enterweb.slinger.feature.defend.engine.Ikev2ProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.L2tpIpsecProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.PortScannerEngine
import `in`.enterweb.slinger.feature.defend.engine.PptpProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.SslVpnProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.VpnGatewayProbeEngine
import `in`.enterweb.slinger.feature.defend.engine.VpnProfileManager
import `in`.enterweb.slinger.feature.defend.engine.VpnWorkbenchEngine
import `in`.enterweb.slinger.feature.defend.engine.WireGuardConfig
import `in`.enterweb.slinger.feature.defend.engine.WirelessAuditEngine
import `in`.enterweb.slinger.feature.defend.tools.VpnGatewayProbesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
class VpnWorkbenchTest {

    private lateinit var engine: VpnWorkbenchEngine

    private class InMemoryVault : CredentialVault {
        val secrets = mutableMapOf<String, String>()
        override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray = plaintext
        override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray = ciphertext
        override suspend fun storeSecret(alias: String, secret: String) { secrets[alias] = secret }
        override suspend fun getSecret(alias: String): String? = secrets[alias]
        override suspend fun deleteSecret(alias: String) { secrets.remove(alias) }
        override suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray) {}
        override suspend fun getCredentialPayload(id: String): ByteArray? = null
        override suspend fun listCredentials(type: CredentialType?, workspaceId: String?): List<VaultCredential> = emptyList()
        override suspend fun deleteCredential(id: String) {}
        override fun isHardwareBacked(): Boolean = false
    }

    @Before
    fun setup() {
        engine = VpnWorkbenchEngine()
    }

    private fun createDefendRepository(vault: CredentialVault): DefendRepository {
        val profileManager = mock(VpnProfileManager::class.java)
        `when`(profileManager.activeWorkspaceProfiles).thenReturn(MutableStateFlow(emptyList()))
        runBlocking {
            `when`(profileManager.getProfileSecret(org.mockito.ArgumentMatchers.any()))
                .thenAnswer { inv ->
                    val alias = inv.getArgument<String?>(0)
                    if (alias.isNullOrBlank()) null else runBlocking { vault.getSecret(alias) }
                }
        }
        return DefendRepository(
            vpnWorkbenchEngine = VpnWorkbenchEngine(),
            vpnGatewayProbeEngine = VpnGatewayProbeEngine(),
            vpnProfileManager = profileManager,
            ikev2ProtocolEngine = mock(Ikev2ProtocolEngine::class.java),
            l2tpIpsecProtocolEngine = mock(L2tpIpsecProtocolEngine::class.java),
            pptpProtocolEngine = mock(PptpProtocolEngine::class.java),
            sslVpnProtocolEngine = mock(SslVpnProtocolEngine::class.java),
            firewallHubEngine = mock(FirewallHubEngine::class.java),
            firewallDeviceDao = mock(FirewallDeviceDao::class.java),
            auditLogRepository = mock(AuditLogRepository::class.java),
            workspaceManager = mock(WorkspaceManager::class.java),
            secureClientFactory = mock(SecureClientFactory::class.java),
            cloudControllerEngine = mock(CloudControllerEngine::class.java),
            portScannerEngine = mock(PortScannerEngine::class.java),
            attackSurfaceReconEngine = mock(AttackSurfaceReconEngine::class.java),
            wirelessAuditEngine = mock(WirelessAuditEngine::class.java),
            aaaIdentityEngine = mock(AaaIdentityEngine::class.java),
            credentialVault = vault,
            writeGateController = mock(WriteGateController::class.java),
            entityContextManager = mock(EntityContextManager::class.java)
        )
    }

    private fun createMockContext(): Context {
        val ctx = mock(Context::class.java)
        val pm = mock(PackageManager::class.java)
        `when`(ctx.packageManager).thenReturn(pm)
        `when`(pm.queryIntentActivities(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt()))
            .thenReturn(emptyList())
        return ctx
    }

    @Test
    fun generateCurve25519KeyPair_returnsValidBase64Strings() {
        val kp = engine.generateCurve25519KeyPair()
        assertNotNull(kp.privateKeyBase64)
        assertNotNull(kp.publicKeyBase64)
        assertTrue(kp.privateKeyBase64.isNotBlank())
        assertTrue(kp.publicKeyBase64.isNotBlank())
    }

    @Test
    fun buildAndParseWireGuardConfig_roundTripsCorrectly() {
        val original = WireGuardConfig(
            interfaceAddress = "10.0.0.2/24",
            dnsServers = listOf("1.1.1.1", "8.8.8.8"),
            privateKey = "aW52YWxpZFByaXZhdGVLZXlGb3JUZXN0aW5nMTIzNDU2Nw==",
            peerPublicKey = "dmFsaWRQdWJsaWNLZXlGb3JUZXN0aW5nMTIzNDU2Nzg5MDE=",
            peerEndpoint = "vpn.example.com:51820",
            allowedIps = listOf("0.0.0.0/0", "::/0"),
            persistentKeepalive = 25
        )

        val confText = engine.buildWireGuardConfigText(original)
        assertTrue(confText.contains("[Interface]"))
        assertTrue(confText.contains("Address = 10.0.0.2/24"))
        assertTrue(confText.contains("[Peer]"))
        assertTrue(confText.contains("Endpoint = vpn.example.com:51820"))

        val parsed = engine.parseWireGuardConfig(confText)
        assertEquals(original.interfaceAddress, parsed.interfaceAddress)
        assertEquals(original.peerEndpoint, parsed.peerEndpoint)
        assertEquals(original.persistentKeepalive, parsed.persistentKeepalive)
    }

    @Test
    fun parseOpenVpnConfig_extractsParameters() {
        val sampleOvpn = """
            client
            dev tun
            proto udp
            remote vpn.corp.in 1194 udp
            cipher AES-256-GCM
            auth SHA512
            <ca>
            -----BEGIN CERTIFICATE-----
            MIIB...
            -----END CERTIFICATE-----
            </ca>
        """.trimIndent()

        val parsed = engine.parseOpenVpnConfig(sampleOvpn)
        assertEquals("vpn.corp.in", parsed.remoteHost)
        assertEquals(1194, parsed.remotePort)
        assertEquals("udp", parsed.protocol)
        assertEquals("AES-256-GCM", parsed.cipher)
        assertTrue(parsed.caCertPresent)
    }

    @Test
    fun probeSslVpnPortal_stalledHandshakeTimesOutFastWithTypedError() = runBlocking {
        val probeEngine = VpnGatewayProbeEngine()
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = 5_000
            val serverThread = thread(isDaemon = true) {
                try {
                    server.accept().use {
                        Thread.sleep(3_000L)
                    }
                } catch (_: Exception) {
                }
            }

            val startMs = System.currentTimeMillis()
            val result = probeEngine.probeSslVpnPortal(
                host = "127.0.0.1",
                port = server.localPort,
                connectTimeoutMs = 800,
                soTimeoutMs = 800
            )
            val elapsedMs = System.currentTimeMillis() - startMs
            serverThread.interrupt()

            assertFalse(result.isReachable)
            assertTrue("Expected timeout well under 10s, took ${elapsedMs}ms", elapsedMs < 10_000L)
            assertTrue("Expected SlingerError.NetworkTimeout, got ${result.error}", result.error is SlingerError.NetworkTimeout)
        }
    }

    @Test
    fun probeSslVpnPortal_unreachableTestNetCompletesUnderEightSeconds() = runBlocking {
        val probeEngine = VpnGatewayProbeEngine()
        val startMs = System.currentTimeMillis()
        val result = probeEngine.probeSslVpnPortal(host = "192.0.2.1", port = 443)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertFalse(result.isReachable)
        assertTrue("Expected probe to abort within 8s, took ${elapsedMs}ms", elapsedMs <= 8_000L)
        assertNotNull("Expected typed SlingerError for unreachable host", result.error)
    }

    @Test
    fun wireGuardPreviewKeyPair_persistsAcrossViewModelRecreationAndChangesOnlyOnRegenerate() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val sharedVault = InMemoryVault()
            val repo1 = createDefendRepository(sharedVault)
            val tracker = VpnStateTracker()
            val ctx = createMockContext()

            val vm1 = VpnGatewayProbesViewModel(repo1, tracker, SslVpnProtocolEngine(tracker), ctx)
            awaitCondition(testScheduler) { vm1.uiState.value.keyPair != null }
            val initialKeyPair = vm1.uiState.value.keyPair
            assertNotNull(initialKeyPair)

            // Recreate both Repository (simulating process restart) and ViewModel (simulating navigation return)
            val repo2 = createDefendRepository(sharedVault)
            val vm2 = VpnGatewayProbesViewModel(repo2, tracker, SslVpnProtocolEngine(tracker), ctx)
            awaitCondition(testScheduler) { vm2.uiState.value.keyPair != null }
            assertEquals(initialKeyPair, vm2.uiState.value.keyPair)

            // Explicit regenerate rotates and persists a new keypair
            vm2.generateNewWireGuardKeyPair()
            awaitCondition(testScheduler) {
                val kp = vm2.uiState.value.keyPair
                kp != null && kp.publicKeyBase64 != initialKeyPair!!.publicKeyBase64
            }
            val regeneratedKeyPair = vm2.uiState.value.keyPair
            assertNotNull(regeneratedKeyPair)
            assertNotEquals(initialKeyPair!!.publicKeyBase64, regeneratedKeyPair!!.publicKeyBase64)

            val vm3 = VpnGatewayProbesViewModel(createDefendRepository(sharedVault), tracker, SslVpnProtocolEngine(tracker), ctx)
            awaitCondition(testScheduler) { vm3.uiState.value.keyPair != null }
            assertEquals(regeneratedKeyPair, vm3.uiState.value.keyPair)
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun awaitCondition(
        scheduler: kotlinx.coroutines.test.TestCoroutineScheduler,
        timeoutMs: Long = 5_000L,
        predicate: () -> Boolean
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            scheduler.advanceUntilIdle()
            if (predicate()) return
            Thread.sleep(10L)
        }
        scheduler.advanceUntilIdle()
    }

    @Test
    fun vpnConsentCancellation_logsWarnAndResetsStateToDisconnected() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val tracker = VpnStateTracker()
            val vm = VpnGatewayProbesViewModel(
                defendRepository = createDefendRepository(InMemoryVault()),
                vpnStateTracker = tracker,
                sslVpnProtocolEngine = SslVpnProtocolEngine(tracker),
                context = createMockContext()
            )
            awaitCondition(testScheduler) { vm.uiState.value.keyPair != null }

            tracker.transitionTo(
                targetState = VpnConnectionState.CONNECTING,
                profileName = "HQ-WG",
                protocol = "WIREGUARD",
                statusMessage = "Waiting for consent..."
            )
            assertEquals(VpnConnectionState.CONNECTING, tracker.state.value.connectionState)

            vm.onVpnPermissionResult(granted = false)
            assertEquals(VpnConnectionState.DISCONNECTED, tracker.state.value.connectionState)
            assertTrue(tracker.logLines.value.any { it.contains("VPN permission denied/cancelled by user") })

            val warnEntry = SlingerLogger.entriesFlow.value.lastOrNull {
                it.hub == "DEFEND" &&
                    it.severity == LogSeverity.WARN &&
                    it.message.contains("VPN permission denied/cancelled by user")
            }
            assertNotNull("Expected WARN log in SlingerLogger for DEFEND hub", warnEntry)

            // Also verify legacy Screen string path resets CONNECTING -> DISCONNECTED
            tracker.transitionTo(
                targetState = VpnConnectionState.CONNECTING,
                profileName = "HQ-WG",
                protocol = "WIREGUARD"
            )
            vm.appendLog("[VPN System] VPN permission was denied by the user.")
            assertEquals(VpnConnectionState.DISCONNECTED, tracker.state.value.connectionState)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun connectProfile_incompleteWireGuardProfile_transitionsToErrorLogsWarningAndSkipsService() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val tracker = VpnStateTracker()
            val ctx = createMockContext()
            val vm = VpnGatewayProbesViewModel(
                defendRepository = createDefendRepository(InMemoryVault()),
                vpnStateTracker = tracker,
                sslVpnProtocolEngine = SslVpnProtocolEngine(tracker),
                context = ctx
            )
            awaitCondition(testScheduler) { vm.uiState.value.keyPair != null }

            val incompleteProfile = `in`.enterweb.slinger.core.data.local.VpnProfileEntity(
                id = "vpn_incomplete_wg",
                workspaceId = "default",
                profileName = "Incomplete WG",
                protocol = "WIREGUARD",
                remoteHost = "vpn.example.com",
                remotePort = 51820,
                secretVaultAlias = "alias_empty",
                configJson = "{}"
            )

            vm.connectProfile(incompleteProfile)
            awaitCondition(testScheduler) {
                tracker.state.value.connectionState == VpnConnectionState.ERROR
            }

            assertEquals(VpnConnectionState.ERROR, tracker.state.value.connectionState)
            assertEquals("ERR_VPN_INCOMPLETE_PROFILE", tracker.state.value.lastError?.code)
            assertTrue(tracker.state.value.statusMessage.contains("missing a private key"))
            assertTrue(tracker.logLines.value.any { it.contains("[Validation Error] [ERR_VPN_INCOMPLETE_PROFILE]") })

            val loggedErr = SlingerLogger.entriesFlow.value.lastOrNull {
                it.hub == "DEFEND" && it.errorCode == "ERR_VPN_INCOMPLETE_PROFILE"
            }
            assertNotNull("Expected ERR_VPN_INCOMPLETE_PROFILE in SlingerLogger", loggedErr)

            org.mockito.Mockito.verify(ctx, org.mockito.Mockito.never())
                .startForegroundService(org.mockito.ArgumentMatchers.any())

            vm.clearTunnelError()
            assertEquals(VpnConnectionState.DISCONNECTED, tracker.state.value.connectionState)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun validateProfileForConnect_checksHostPortProtocolAndWireGuardKey() {
        val base = `in`.enterweb.slinger.core.data.local.VpnProfileEntity(
            id = "vpn_val",
            workspaceId = "default",
            profileName = "Test WG",
            protocol = "WIREGUARD",
            remoteHost = "vpn.example.com",
            remotePort = 51820,
            secretVaultAlias = "alias_val",
            configJson = "{}"
        )

        assertEquals("ERR_VPN_MISSING_HOST", VpnGatewayProbesViewModel.validateProfileForConnect(base.copy(remoteHost = "  "), "abc")?.code)
        assertEquals("ERR_VPN_INVALID_PORT", VpnGatewayProbesViewModel.validateProfileForConnect(base.copy(remotePort = 0), "abc")?.code)
        assertEquals("ERR_VPN_INVALID_PORT", VpnGatewayProbesViewModel.validateProfileForConnect(base.copy(remotePort = 70000), "abc")?.code)
        assertEquals("ERR_VPN_UNSUPPORTED_PROTOCOL", VpnGatewayProbesViewModel.validateProfileForConnect(base.copy(protocol = "FOOVPN"), "abc")?.code)
        assertEquals("ERR_VPN_INCOMPLETE_PROFILE", VpnGatewayProbesViewModel.validateProfileForConnect(base, "")?.code)
        assertEquals(null, VpnGatewayProbesViewModel.validateProfileForConnect(base, "syntheticPrivateKeyBase64="))
        assertEquals(
            null,
            VpnGatewayProbesViewModel.validateProfileForConnect(base.copy(configJson = """{"privateKey":"syntheticJsonKey="}"""), "")
        )
    }

    @Test
    fun connectProfile_pptpWithValidCredentials_blocksServiceStartAndTransitionsToError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val vault = InMemoryVault().apply {
                secrets["alias_pptp_valid"] = "syntheticPptpPassword"
            }
            val tracker = VpnStateTracker()
            val ctx = createMockContext()
            val vm = VpnGatewayProbesViewModel(
                defendRepository = createDefendRepository(vault),
                vpnStateTracker = tracker,
                sslVpnProtocolEngine = SslVpnProtocolEngine(tracker),
                context = ctx
            )
            awaitCondition(testScheduler) { vm.uiState.value.keyPair != null }

            val pptpProfile = `in`.enterweb.slinger.core.data.local.VpnProfileEntity(
                id = "vpn_pptp_valid",
                workspaceId = "default",
                profileName = "Legacy PPTP",
                protocol = "PPTP",
                remoteHost = "pptp.example.com",
                remotePort = 1723,
                secretVaultAlias = "alias_pptp_valid",
                configJson = "{}"
            )

            vm.connectProfile(pptpProfile)
            awaitCondition(testScheduler) {
                tracker.state.value.connectionState == VpnConnectionState.ERROR
            }

            assertEquals(VpnConnectionState.ERROR, tracker.state.value.connectionState)
            val err = tracker.state.value.lastError
            assertTrue("Expected SlingerError.UnsupportedDevice, got $err", err is SlingerError.UnsupportedDevice)
            assertEquals("ERR_VPN_DATA_PLANE_UNAVAILABLE", err?.code)
            assertEquals("PPTP", err?.protocol)
            assertTrue(tracker.logLines.value.any { it.contains("[Data-Plane Gate] [ERR_VPN_DATA_PLANE_UNAVAILABLE]") })

            val loggedErr = SlingerLogger.entriesFlow.value.lastOrNull {
                it.hub == "DEFEND" &&
                    it.module == "VPN" &&
                    it.errorCode == "ERR_VPN_DATA_PLANE_UNAVAILABLE" &&
                    it.protocol == "PPTP" &&
                    it.message.contains("Legacy PPTP")
            }
            assertNotNull("Expected ERR_VPN_DATA_PLANE_UNAVAILABLE log for PPTP in SlingerLogger", loggedErr)

            org.mockito.Mockito.verify(ctx, org.mockito.Mockito.never())
                .startForegroundService(org.mockito.ArgumentMatchers.any())

            vm.clearTunnelError()
            assertEquals(VpnConnectionState.DISCONNECTED, tracker.state.value.connectionState)
            assertEquals(null, tracker.state.value.lastError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun connectProfile_l2tpIpsecWithValidCredentials_blocksServiceStartAndTransitionsToError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val vault = InMemoryVault().apply {
                secrets["alias_l2tp_valid"] = "syntheticL2tpPsk"
            }
            val tracker = VpnStateTracker()
            val ctx = createMockContext()
            val vm = VpnGatewayProbesViewModel(
                defendRepository = createDefendRepository(vault),
                vpnStateTracker = tracker,
                sslVpnProtocolEngine = SslVpnProtocolEngine(tracker),
                context = ctx
            )
            awaitCondition(testScheduler) { vm.uiState.value.keyPair != null }

            val l2tpProfile = `in`.enterweb.slinger.core.data.local.VpnProfileEntity(
                id = "vpn_l2tp_valid",
                workspaceId = "default",
                profileName = "Office L2TP",
                protocol = "L2TP_IPSEC",
                remoteHost = "l2tp.example.com",
                remotePort = 500,
                secretVaultAlias = "alias_l2tp_valid",
                configJson = "{}"
            )

            vm.connectProfile(l2tpProfile)
            awaitCondition(testScheduler) {
                tracker.state.value.connectionState == VpnConnectionState.ERROR
            }

            assertEquals(VpnConnectionState.ERROR, tracker.state.value.connectionState)
            val err = tracker.state.value.lastError
            assertTrue("Expected SlingerError.UnsupportedDevice, got $err", err is SlingerError.UnsupportedDevice)
            assertEquals("ERR_VPN_DATA_PLANE_UNAVAILABLE", err?.code)
            assertEquals("L2TP_IPSEC", err?.protocol)
            assertTrue(tracker.logLines.value.any { it.contains("[Data-Plane Gate] [ERR_VPN_DATA_PLANE_UNAVAILABLE]") })

            val loggedErr = SlingerLogger.entriesFlow.value.lastOrNull {
                it.hub == "DEFEND" &&
                    it.module == "VPN" &&
                    it.errorCode == "ERR_VPN_DATA_PLANE_UNAVAILABLE" &&
                    it.protocol == "L2TP_IPSEC" &&
                    it.message.contains("Office L2TP")
            }
            assertNotNull("Expected ERR_VPN_DATA_PLANE_UNAVAILABLE log for L2TP_IPSEC in SlingerLogger", loggedErr)

            org.mockito.Mockito.verify(ctx, org.mockito.Mockito.never())
                .startForegroundService(org.mockito.ArgumentMatchers.any())

            vm.clearTunnelError()
            assertEquals(VpnConnectionState.DISCONNECTED, tracker.state.value.connectionState)
            assertEquals(null, tracker.state.value.lastError)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun connectProfile_unimplementedBackendsWithValidCredentials_blockServiceStart() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val vault = InMemoryVault().apply {
                secrets["alias_backend_valid"] = "syntheticValidSecret="
            }
            val tracker = VpnStateTracker()
            val ctx = createMockContext()
            val vm = VpnGatewayProbesViewModel(
                defendRepository = createDefendRepository(vault),
                vpnStateTracker = tracker,
                sslVpnProtocolEngine = SslVpnProtocolEngine(tracker),
                context = ctx
            )
            awaitCondition(testScheduler) { vm.uiState.value.keyPair != null }

            val profiles = listOf(
                Triple("WIREGUARD", 51820, """{"privateKey":"syntheticPrivateKeyBase64="}"""),
                Triple("OPENVPN", 1194, """{"cipher":"AES-256-GCM"}"""),
                Triple("SSL_VPN", 443, """{"vendorDialect":"ANYCONNECT"}"""),
                Triple("IKEV2", 500, """{"remoteIdentity":"vpn.example.com"}""")
            )

            for ((protocol, port, configJson) in profiles) {
                val profileName = "Valid $protocol"
                val profile = `in`.enterweb.slinger.core.data.local.VpnProfileEntity(
                    id = "vpn_valid_${protocol.lowercase()}",
                    workspaceId = "default",
                    profileName = profileName,
                    protocol = protocol,
                    remoteHost = "vpn.example.com",
                    remotePort = port,
                    secretVaultAlias = "alias_backend_valid",
                    configJson = configJson
                )

                vm.connectProfile(profile)
                awaitCondition(testScheduler) {
                    tracker.state.value.connectionState == VpnConnectionState.ERROR &&
                        tracker.state.value.protocol == protocol
                }

                assertEquals(VpnConnectionState.ERROR, tracker.state.value.connectionState)
                val err = tracker.state.value.lastError
                assertTrue("Expected UnsupportedDevice for $protocol, got $err", err is SlingerError.UnsupportedDevice)
                assertEquals("ERR_VPN_DATA_PLANE_UNAVAILABLE", err?.code)
                assertEquals(protocol, err?.protocol)

                val loggedErr = SlingerLogger.entriesFlow.value.lastOrNull {
                    it.hub == "DEFEND" &&
                        it.module == "VPN" &&
                        it.errorCode == "ERR_VPN_DATA_PLANE_UNAVAILABLE" &&
                        it.protocol == protocol &&
                        it.message.contains(profileName)
                }
                assertNotNull("Expected ERR_VPN_DATA_PLANE_UNAVAILABLE log for $protocol", loggedErr)

                vm.clearTunnelError()
                assertEquals(VpnConnectionState.DISCONNECTED, tracker.state.value.connectionState)
            }

            org.mockito.Mockito.verify(ctx, org.mockito.Mockito.never())
                .startForegroundService(org.mockito.ArgumentMatchers.any())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun connectProfile_pptpWithBlankSecret_stillReturnsIncompleteProfileBeforeDataPlaneGate() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val tracker = VpnStateTracker()
            val ctx = createMockContext()
            val vm = VpnGatewayProbesViewModel(
                defendRepository = createDefendRepository(InMemoryVault()),
                vpnStateTracker = tracker,
                sslVpnProtocolEngine = SslVpnProtocolEngine(tracker),
                context = ctx
            )
            awaitCondition(testScheduler) { vm.uiState.value.keyPair != null }

            val incompletePptp = `in`.enterweb.slinger.core.data.local.VpnProfileEntity(
                id = "vpn_pptp_empty",
                workspaceId = "default",
                profileName = "Incomplete PPTP",
                protocol = "PPTP",
                remoteHost = "pptp.example.com",
                remotePort = 1723,
                secretVaultAlias = "alias_missing",
                configJson = "{}"
            )

            vm.connectProfile(incompletePptp)
            awaitCondition(testScheduler) {
                tracker.state.value.connectionState == VpnConnectionState.ERROR
            }

            assertEquals("ERR_VPN_INCOMPLETE_PROFILE", tracker.state.value.lastError?.code)
            org.mockito.Mockito.verify(ctx, org.mockito.Mockito.never())
                .startForegroundService(org.mockito.ArgumentMatchers.any())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun hasVerifiedEncryptedDataPlane_rejectsAllUnimplementedProtocols() {
        listOf("PPTP", "L2TP_IPSEC", "WIREGUARD", "OPENVPN", "SSL_VPN", "IKEV2", "pptp", " l2tp_ipsec ", "UNKNOWN")
            .forEach { proto ->
                assertFalse(
                    "Expected $proto to be gated without verified encrypted TUN data plane",
                    VpnGatewayProbesViewModel.hasVerifiedEncryptedDataPlane(proto)
                )
            }
    }
}
