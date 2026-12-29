package `in`.enterweb.slinger.feature.defend.data

import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import `in`.enterweb.slinger.core.sessions.model.EntityContextManager
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.feature.defend.engine.AaaIdentityEngine
import `in`.enterweb.slinger.feature.defend.engine.AttackSurfaceReconEngine
import `in`.enterweb.slinger.feature.defend.engine.CloudControllerEngine
import `in`.enterweb.slinger.feature.defend.engine.CloudControllerPlatform
import `in`.enterweb.slinger.feature.defend.engine.CloudControllerStatus
import `in`.enterweb.slinger.feature.defend.engine.DecodedJwt
import `in`.enterweb.slinger.feature.defend.engine.DiscoveredPort
import `in`.enterweb.slinger.feature.defend.engine.DnsLeakResult
import `in`.enterweb.slinger.core.network.firewall.model.FirewallDropLog
import `in`.enterweb.slinger.feature.defend.engine.FirewallHubEngine
import `in`.enterweb.slinger.feature.defend.engine.IkeProbeResult
import `in`.enterweb.slinger.feature.defend.engine.KnockStep
import `in`.enterweb.slinger.feature.defend.engine.OnvifCameraDevice
import `in`.enterweb.slinger.feature.defend.engine.PolicyMatchResult
import `in`.enterweb.slinger.feature.defend.engine.PortScannerEngine
import `in`.enterweb.slinger.feature.defend.engine.RadiusExchangeResult
import `in`.enterweb.slinger.feature.defend.engine.ReconHostSummary
import `in`.enterweb.slinger.feature.defend.engine.RogueApAnomaly
import `in`.enterweb.slinger.feature.defend.engine.SslVpnPortalProbeResult
import `in`.enterweb.slinger.feature.defend.engine.SubnetExposurePort
import `in`.enterweb.slinger.feature.defend.engine.VpnGatewayProbeEngine
import `in`.enterweb.slinger.core.data.local.VpnProfileEntity
import `in`.enterweb.slinger.feature.defend.engine.Ikev2ProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.L2tpIpsecProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.PptpProtocolEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import `in`.enterweb.slinger.feature.defend.engine.UnifiedVpnProfile
import `in`.enterweb.slinger.feature.defend.engine.VpnProfileManager
import `in`.enterweb.slinger.feature.defend.engine.VpnWorkbenchEngine
import `in`.enterweb.slinger.feature.defend.engine.WireGuardConfig
import `in`.enterweb.slinger.feature.defend.engine.WireGuardKeyPair
import `in`.enterweb.slinger.feature.defend.engine.WirelessAuditEngine
import `in`.enterweb.slinger.feature.defend.engine.ZeroHitRuleReport
import `in`.enterweb.slinger.core.data.local.FirewallDeviceDao
import `in`.enterweb.slinger.core.data.local.FirewallDeviceEntity
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.tls.SecureClientFactory
import `in`.enterweb.slinger.feature.defend.engine.DeviceLiveState
import `in`.enterweb.slinger.feature.defend.engine.SslVpnProtocolEngine
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefendRepository @Inject constructor(
    private val vpnWorkbenchEngine: VpnWorkbenchEngine,
    private val vpnGatewayProbeEngine: VpnGatewayProbeEngine,
    private val vpnProfileManager: VpnProfileManager,
    private val ikev2ProtocolEngine: Ikev2ProtocolEngine,
    private val l2tpIpsecProtocolEngine: L2tpIpsecProtocolEngine,
    private val pptpProtocolEngine: PptpProtocolEngine,
    private val sslVpnProtocolEngine: SslVpnProtocolEngine,
    private val firewallHubEngine: FirewallHubEngine,
    private val firewallDeviceDao: FirewallDeviceDao,
    private val auditLogRepository: AuditLogRepository,
    private val workspaceManager: WorkspaceManager,
    private val secureClientFactory: SecureClientFactory,
    private val cloudControllerEngine: CloudControllerEngine,
    private val portScannerEngine: PortScannerEngine,
    private val attackSurfaceReconEngine: AttackSurfaceReconEngine,
    private val wirelessAuditEngine: WirelessAuditEngine,
    private val aaaIdentityEngine: AaaIdentityEngine,
    private val credentialVault: CredentialVault,
    private val writeGateController: WriteGateController,
    private val entityContextManager: EntityContextManager
) {

    // 1. Multi-Protocol VPN Workbench & Profile Manager
    val activeWorkspaceVpnProfiles = vpnProfileManager.activeWorkspaceProfiles

    suspend fun saveVpnProfile(profile: UnifiedVpnProfile): String = vpnProfileManager.saveProfile(profile)

    suspend fun duplicateVpnProfile(id: String): String? = vpnProfileManager.duplicateProfile(id)

    suspend fun deleteVpnProfile(id: String) = vpnProfileManager.deleteProfile(id)

    suspend fun exportVpnConfig(profile: VpnProfileEntity): String = vpnProfileManager.exportConfig(profile)

    suspend fun getProfileSecret(secretVaultAlias: String?): String? = vpnProfileManager.getProfileSecret(secretVaultAlias)

    fun autoDetectAndParse(content: String, fallbackName: String = "Imported Profile"): UnifiedVpnProfile =
        vpnProfileManager.autoDetectAndParse(content, fallbackName)

    fun parseWireGuardConfText(confText: String, name: String) = vpnProfileManager.parseWireGuardConfText(confText, name)

    fun parseOpenVpnText(ovpnText: String, name: String) = vpnProfileManager.parseOpenVpnText(ovpnText, name)

    suspend fun testL2tpIpsecHandshake(host: String, psk: String, user: String, pass: String) =
        l2tpIpsecProtocolEngine.negotiateL2tpIpsecTunnel(host, psk, user, pass)

    suspend fun testPptpHandshake(host: String, user: String, pass: String) =
        pptpProtocolEngine.performPptpHandshake(host, user, pass)

    private val previewKeyPairLock = Any()

    @Volatile
    private var cachedPreviewKeyPair: WireGuardKeyPair? = null

    fun generateWireGuardKeyPair(): WireGuardKeyPair = vpnWorkbenchEngine.generateCurve25519KeyPair()

    suspend fun getOrCreateWireGuardPreviewKeyPair(): WireGuardKeyPair = withContext(Dispatchers.IO) {
        cachedPreviewKeyPair?.let { return@withContext it }

        val restored = try {
            val priv = credentialVault.getSecret(WG_PREVIEW_PRIV_KEY_ALIAS)
            val pub = credentialVault.getSecret(WG_PREVIEW_PUB_KEY_ALIAS)
            if (!priv.isNullOrBlank() && !pub.isNullOrBlank()) {
                WireGuardKeyPair(privateKeyBase64 = priv, publicKeyBase64 = pub)
            } else {
                null
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "DEFEND", "VPN",
                "Failed loading persisted WireGuard preview keypair from vault: ${e.javaClass.simpleName}",
                "WIREGUARD"
            )
            null
        }

        if (restored != null) {
            synchronized(previewKeyPairLock) {
                if (cachedPreviewKeyPair == null) {
                    cachedPreviewKeyPair = restored
                }
            }
            return@withContext cachedPreviewKeyPair!!
        }

        val generated = vpnWorkbenchEngine.generateCurve25519KeyPair()
        val chosen = synchronized(previewKeyPairLock) {
            cachedPreviewKeyPair ?: generated.also { cachedPreviewKeyPair = it }
        }
        if (chosen === generated) {
            persistPreviewKeyPairSafely(chosen)
        }
        chosen
    }

    suspend fun regenerateWireGuardPreviewKeyPair(): WireGuardKeyPair = withContext(Dispatchers.IO) {
        val regenerated = vpnWorkbenchEngine.generateCurve25519KeyPair()
        synchronized(previewKeyPairLock) {
            cachedPreviewKeyPair = regenerated
        }
        persistPreviewKeyPairSafely(regenerated)
        regenerated
    }

    private suspend fun persistPreviewKeyPairSafely(keyPair: WireGuardKeyPair) {
        try {
            credentialVault.storeSecret(WG_PREVIEW_PRIV_KEY_ALIAS, keyPair.privateKeyBase64)
            credentialVault.storeSecret(WG_PREVIEW_PUB_KEY_ALIAS, keyPair.publicKeyBase64)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "DEFEND", "VPN",
                "Failed persisting WireGuard preview keypair to vault: ${e.javaClass.simpleName}",
                "WIREGUARD"
            )
        }
    }

    fun buildWireGuardConfigText(config: WireGuardConfig): String = vpnWorkbenchEngine.buildWireGuardConfigText(config)

    fun parseWireGuardConfig(text: String): WireGuardConfig = vpnWorkbenchEngine.parseWireGuardConfig(text)

    suspend fun runDnsLeakTest(resolvers: List<String>): List<DnsLeakResult> = vpnWorkbenchEngine.runDnsLeakTest(resolvers)

    fun provisionIkev2Profile(
        serverAddress: String,
        userIdentity: String,
        psk: String?,
        mtu: Int = 1400,
        authMethod: String = "PSK",
        username: String? = null,
        lanBypass: Boolean = true
    ) = ikev2ProtocolEngine.provisionIkev2Profile(serverAddress, userIdentity, psk, mtu, authMethod, username, lanBypass)

    fun startIkev2ProvisionedSession(): Boolean = ikev2ProtocolEngine.startProvisionedProfile()

    fun stopIkev2ProvisionedSession() = ikev2ProtocolEngine.stopProvisionedProfile()

    fun pinSslVpnCertificate(portalHost: String, sha256Fingerprint: String) =
        sslVpnProtocolEngine.pinCertificate(portalHost, sha256Fingerprint)

    fun validateIkev2Config(serverAddress: String, remoteIdentity: String, mtu: Int, authMethod: String, username: String? = null, passwordOrPsk: String? = null) =
        ikev2ProtocolEngine.validateIkev2Config(serverAddress, remoteIdentity, mtu, authMethod, username, passwordOrPsk)

    suspend fun checkPublicExitIp(): String = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://api.ipify.org")
                .build()
            val client = OkHttpClient.Builder()
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(4, TimeUnit.SECONDS)
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    response.body?.string()?.trim() ?: "No IP returned"
                } else {
                    "HTTP ${response.code}"
                }
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (t: Throwable) {
            "Failed: ${t.javaClass.simpleName}"
        }
    }

    // 2. Enterprise VPN Gateway Probes
    suspend fun probeIkeGateway(host: String, port: Int = 500, useIke2: Boolean = true): IkeProbeResult =
        vpnGatewayProbeEngine.probeIkeGateway(host, port, useIke2)

    suspend fun probeSslVpnPortal(host: String, port: Int = 443): SslVpnPortalProbeResult =
        vpnGatewayProbeEngine.probeSslVpnPortal(host, port)

    // 3. Multi-Vendor Firewall Hub & Fleet Management
    val activeWorkspaceId = workspaceManager.activeWorkspaceId

    fun getFirewallDevicesForActiveWorkspace(): Flow<List<FirewallDeviceEntity>> {
        val wsId = workspaceManager.activeWorkspaceId.value
        return firewallDeviceDao.getFirewallsForWorkspace(wsId)
    }

    suspend fun getFirewallsListForWorkspace(workspaceId: String): List<FirewallDeviceEntity> =
        firewallDeviceDao.getFirewallsListForWorkspace(workspaceId)

    suspend fun saveFirewallDevice(device: FirewallDeviceEntity) =
        firewallDeviceDao.insertOrUpdate(device)

    suspend fun deleteFirewallDevice(id: String) =
        firewallDeviceDao.deleteById(id)

    suspend fun pollFleet(devices: List<FirewallDeviceEntity>): Map<String, DeviceLiveState> =
        firewallHubEngine.pollFleet(devices)

    suspend fun pollSingleDevice(device: FirewallDeviceEntity): DeviceLiveState =
        firewallHubEngine.pollSingleDevice(device)

    fun getDeviceLiveState(deviceId: String): DeviceLiveState? =
        firewallHubEngine.getDeviceLiveState(deviceId)

    suspend fun toggleRuleGated(
        device: FirewallDeviceEntity,
        rule: FirewallRule,
        enable: Boolean
    ): Pair<WriteGateResult, Boolean> = firewallHubEngine.toggleRuleGated(device, rule, enable)

    suspend fun restartServiceGated(
        device: FirewallDeviceEntity,
        service: FirewallServiceStatus
    ): Pair<WriteGateResult, Boolean> = firewallHubEngine.restartServiceGated(device, service)

    suspend fun exportConfigBackupGated(
        device: FirewallDeviceEntity
    ): Pair<WriteGateResult, FirewallConfigBackup?> = firewallHubEngine.exportConfigBackupGated(device)

    suspend fun pinCertificate(host: String, port: Int, fingerprint: String, cn: String, issuer: String) {
        secureClientFactory.pinCertificate(host, port, fingerprint, cn, issuer)
    }

    fun getAllAuditEntriesFlow() = auditLogRepository.getAllAuditEntriesFlow()

    fun getFirewallRules(): List<FirewallRule> = firewallHubEngine.getRules()

    fun testPolicyMatch(srcIp: String, dstIp: String, proto: String, port: Int): PolicyMatchResult =
        firewallHubEngine.testPolicyMatch(srcIp, dstIp, proto, port)

    fun auditZeroHitRules(): ZeroHitRuleReport = firewallHubEngine.auditZeroHitRules()

    fun translateCiscoAcl(acl: String) = firewallHubEngine.translateCiscoAcl(acl)

    suspend fun fetchLiveDropLogs(maxEntries: Int = 10): List<FirewallDropLog> = firewallHubEngine.fetchLiveDropLogs(maxEntries)

    fun generateRulePushDiff(newRule: FirewallRule): String = firewallHubEngine.generateRulePushDiff(newRule)

    suspend fun pushFirewallRuleGated(newRule: FirewallRule): WriteGateResult {
        val diff = generateRulePushDiff(newRule)
        val action = WriteGateAction(
            actionId = "FW_PUSH_RULE_${newRule.ruleId}",
            title = "Push Firewall Policy Rule",
            targetDescription = "Rule ${newRule.name} (${newRule.action}) on active perimeter firewall",
            proposedDiff = diff,
            isHighRisk = true
        )
        val gateResult = writeGateController.requestConfirmation(action)
        if (gateResult is WriteGateResult.Approved) {
            firewallHubEngine.applyRule(newRule)
        }
        return gateResult
    }

    // 4. Vendor Cloud Controller Connectors
    suspend fun queryControllerStatus(platform: CloudControllerPlatform): CloudControllerStatus {
        val token = credentialVault.getSecret("CONTROLLER_${platform.name}")
        val url = credentialVault.getSecret("CONTROLLER_${platform.name}_URL")
        return cloudControllerEngine.queryControllerStatus(platform, customEndpoint = url, apiToken = token)
    }

    suspend fun listAllControllerStatuses(): List<CloudControllerStatus> = cloudControllerEngine.listAllControllerStatuses()

    suspend fun saveControllerCredentials(
        platform: CloudControllerPlatform,
        token: String,
        customUrl: String? = null
    ) {
        credentialVault.storeSecret("CONTROLLER_${platform.name}", token)
        if (!customUrl.isNullOrBlank()) {
            credentialVault.storeSecret("CONTROLLER_${platform.name}_URL", customUrl)
        }
    }

    suspend fun storeVaultSecret(alias: String, secret: String) {
        credentialVault.storeSecret(alias, secret)
    }

    suspend fun getVaultSecret(alias: String): String? = credentialVault.getSecret(alias)

    // 5. Port Scanner & Banner Grabber
    suspend fun scanTargetPorts(
        host: String,
        ports: List<Int>,
        concurrency: Int = 48,
        timeoutMs: Int = 1200,
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> },
        onPortFound: (DiscoveredPort) -> Unit = {}
    ): List<DiscoveredPort> = portScannerEngine.scanTarget(
        host = host,
        portsToScan = ports,
        concurrency = concurrency,
        timeoutMs = timeoutMs,
        onProgress = onProgress,
        onPortFound = onPortFound
    )

    // 6. External Attack-Surface Recon
    suspend fun queryReconShodan(ip: String): ReconHostSummary {
        val key = credentialVault.getSecret("SHODAN_API_KEY")
        return attackSurfaceReconEngine.queryShodan(ip, key)
    }

    suspend fun queryReconAbuseIpdb(ip: String): ReconHostSummary {
        val key = credentialVault.getSecret("ABUSEIPDB_API_KEY")
        return attackSurfaceReconEngine.queryAbuseIpdb(ip, key)
    }

    suspend fun queryReconCensys(ip: String): ReconHostSummary {
        val id = credentialVault.getSecret("CENSYS_API_ID")
        val secret = credentialVault.getSecret("CENSYS_API_SECRET")
        return attackSurfaceReconEngine.queryCensys(ip, id, secret)
    }

    suspend fun queryReconVirusTotal(target: String): ReconHostSummary {
        val key = credentialVault.getSecret("VIRUSTOTAL_API_KEY")
        return attackSurfaceReconEngine.queryVirusTotal(target, key)
    }

    suspend fun queryReconViewDns(target: String): ReconHostSummary {
        val key = credentialVault.getSecret("VIEWDNS_API_KEY")
        return attackSurfaceReconEngine.queryViewDns(target, key)
    }

    suspend fun queryRdapOrDns(target: String): ReconHostSummary =
        attackSurfaceReconEngine.queryRdapOrDns(target)

    suspend fun queryCertificateTransparency(domain: String): ReconHostSummary =
        attackSurfaceReconEngine.queryCertificateTransparency(domain)

    // 7. Wireless, ONVIF & LAN Security Audits
    fun scanAndDetectRogueAps(trustedSsidPrefix: String = "CORP_ENTERPRISE"): List<RogueApAnomaly> =
        wirelessAuditEngine.scanAndDetectRogueAps(trustedSsidPrefix)

    fun detectRogueAps(scannedAps: List<Map<String, String>>): List<RogueApAnomaly> =
        wirelessAuditEngine.detectRogueAps(scannedAps)

    suspend fun discoverOnvifCameras(): List<OnvifCameraDevice> = wirelessAuditEngine.discoverOnvifCameras()

    suspend fun dispatchPortKnockSequence(host: String, knocks: List<KnockStep>): String =
        wirelessAuditEngine.dispatchPortKnockSequence(host, knocks)

    suspend fun auditSubnetExposure(gateway: String): List<SubnetExposurePort> =
        wirelessAuditEngine.auditSubnetExposure(gateway)

    // 8. AAA & 802.1X Identity Lab
    suspend fun testRadiusAuth(server: String, user: String, secret: String): RadiusExchangeResult =
        aaaIdentityEngine.testRadiusAuth(server, 1812, user, secret)

    suspend fun testRadiusAccounting(server: String, user: String, secret: String, statusType: Int = 1): RadiusExchangeResult =
        aaaIdentityEngine.testRadiusAccounting(server, 1813, user, secret, statusType)

    suspend fun testRadSecAuth(server: String, user: String, secret: String = "radsec"): RadiusExchangeResult =
        aaaIdentityEngine.testRadSecAuth(server, 2083, user, secret)

    suspend fun testRadiusEapIdentity(server: String, user: String, secret: String): RadiusExchangeResult =
        aaaIdentityEngine.testRadiusEapIdentity(server, 1812, user, secret)

    suspend fun sendRadiusCoaDisconnectGated(
        server: String,
        user: String,
        framedIp: String,
        secret: String
    ): Pair<WriteGateResult, RadiusExchangeResult?> {
        val diff = "DISCONNECT-REQUEST (RFC 3576)\nTarget User: $user\nFramed-IP: $framedIp\nAction: Terminate active NAS session"
        val action = WriteGateAction(
            actionId = "AAA_COA_DISCONNECT",
            title = "RADIUS Session Disconnect (CoA)",
            targetDescription = "$server:3799 for user $user ($framedIp)",
            proposedDiff = diff,
            isHighRisk = true
        )
        val gateResult = writeGateController.requestConfirmation(action)
        return if (gateResult is WriteGateResult.Approved) {
            val res = aaaIdentityEngine.sendRadiusCoaDisconnect(server, 3799, user, framedIp, secret)
            Pair(gateResult, res)
        } else {
            Pair(gateResult, null)
        }
    }

    suspend fun testTacacsAuth(server: String, user: String, secret: String) =
        aaaIdentityEngine.testTacacsAuth(server, 49, user, secret)

    suspend fun testDiameterCer(server: String) = aaaIdentityEngine.testDiameterCer(server, 3868)

    suspend fun probeKerberosKdc(kdcHost: String, realm: String) = aaaIdentityEngine.probeKerberosKdc(kdcHost, 88, realm)

    fun decodeJwt(jwt: String, secret: String? = null): DecodedJwt = aaaIdentityEngine.decodeJwt(jwt, secret)

    // Entity chaining
    fun publishEntity(type: String, value: String) {
        val entity = when (type.uppercase()) {
            "IP" -> NetworkEntity.Ipv4(value)
            "DOMAIN" -> NetworkEntity.Domain(value)
            "MAC" -> NetworkEntity.MacAddress(value)
            "CIDR" -> NetworkEntity.Cidr(value)
            else -> NetworkEntity.Domain(value)
        }
        entityContextManager.recordEntity("Hub 4: Defend", entity)
    }

    companion object {
        internal const val WG_PREVIEW_PRIV_KEY_ALIAS = "vpn_wg_preview_private_key"
        internal const val WG_PREVIEW_PUB_KEY_ALIAS = "vpn_wg_preview_public_key"
    }
}
