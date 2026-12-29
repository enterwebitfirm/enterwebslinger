package `in`.enterweb.slinger.feature.defend.tools

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.local.VpnProfileEntity
import `in`.enterweb.slinger.core.network.vpn.VpnStateTracker
import `in`.enterweb.slinger.core.network.vpn.VpnTunnelState
import `in`.enterweb.slinger.feature.defend.data.DefendRepository
import `in`.enterweb.slinger.feature.defend.engine.DnsLeakResult
import `in`.enterweb.slinger.feature.defend.engine.IkeProbeResult
import `in`.enterweb.slinger.feature.defend.engine.SslVpnPortalProbeResult
import `in`.enterweb.slinger.feature.defend.engine.SslVpnProtocolEngine
import `in`.enterweb.slinger.feature.defend.engine.UnifiedVpnProfile
import `in`.enterweb.slinger.feature.defend.engine.VpnProtocolType
import `in`.enterweb.slinger.feature.defend.engine.WireGuardConfig
import `in`.enterweb.slinger.feature.defend.engine.WireGuardKeyPair
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean = false
)

data class VpnGatewayProbesUiState(
    val currentTab: Int = 0, // 0: VPN Workbench, 1: Gateway Probes
    val tunnelState: VpnTunnelState = VpnTunnelState(),
    val savedProfiles: List<VpnProfileEntity> = emptyList(),
    val keyPair: WireGuardKeyPair? = null,
    val generatedConfigText: String = "",
    val isQrScannerOpen: Boolean = false,
    val showEditorDialog: Boolean = false,
    val editingProfile: UnifiedVpnProfile? = null,
    val editingSecret: String? = null,
    val deleteConfirmProfileId: String? = null,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val publicExitIp: String = "Pending Check",
    val isCheckingPublicIp: Boolean = false,
    val handshakeLogLines: List<String> = emptyList(),
    val isDnsLeakTesting: Boolean = false,
    val dnsLeakResults: List<DnsLeakResult> = emptyList(),
    // Gateway Probes State
    val probeTargetHost: String = "vpn.enterweb.in",
    val isProbingIke: Boolean = false,
    val ikeProbeResult: IkeProbeResult? = null,
    val isProbingSslVpn: Boolean = false,
    val sslVpnResult: SslVpnPortalProbeResult? = null,
    val otpPromptVisible: Boolean = false,
    val pendingSslProfile: VpnProfileEntity? = null,
    val otpInput: String = "",
    // Pinned Self-Signed Certificate Approval State
    val pinnedCertPromptVisible: Boolean = false,
    val pendingCertHost: String = "",
    val pendingCertFingerprint: String = "",
    val pendingCertSubject: String = "",
    val pendingCertProfile: VpnProfileEntity? = null
)

@HiltViewModel
class VpnGatewayProbesViewModel @Inject constructor(
    private val defendRepository: DefendRepository,
    private val vpnStateTracker: VpnStateTracker,
    private val sslVpnProtocolEngine: SslVpnProtocolEngine,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(VpnGatewayProbesUiState())
    val uiState: StateFlow<VpnGatewayProbesUiState> = _uiState.asStateFlow()

    @Volatile
    private var keyPairRevision: Int = 0

    init {
        loadPersistedWireGuardKeyPair()
        observeSavedProfiles()
        observeTunnelState()
        observeLogLines()
        loadInstalledApps()
    }

    private fun observeSavedProfiles() {
        viewModelScope.launch {
            defendRepository.activeWorkspaceVpnProfiles.collect { list ->
                _uiState.update { it.copy(savedProfiles = list) }
            }
        }
    }

    private fun observeTunnelState() {
        viewModelScope.launch {
            vpnStateTracker.state.collect { state ->
                _uiState.update { it.copy(tunnelState = state) }
            }
        }
    }

    private fun observeLogLines() {
        viewModelScope.launch {
            vpnStateTracker.logLines.collect { lines ->
                _uiState.update { it.copy(handshakeLogLines = lines) }
            }
        }
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun setQrScannerVisible(visible: Boolean) {
        _uiState.update { it.copy(isQrScannerOpen = visible) }
    }

    fun openAddProfileDialog(protocol: VpnProtocolType = VpnProtocolType.WIREGUARD) {
        val initialPort = when (protocol) {
            VpnProtocolType.WIREGUARD -> 51820
            VpnProtocolType.OPENVPN -> 1194
            VpnProtocolType.SSL_VPN -> 443
            VpnProtocolType.IKEV2 -> 500
            VpnProtocolType.L2TP_IPSEC -> 1701
            VpnProtocolType.PPTP -> 1723
        }

        val emptyProfile = UnifiedVpnProfile(
            profileName = "New ${protocol.name} Tunnel",
            protocol = protocol,
            remoteHost = "vpn.example.com",
            remotePort = initialPort,
            configJson = "{}"
        )
        _uiState.update {
            it.copy(
                showEditorDialog = true,
                editingProfile = emptyProfile,
                editingSecret = ""
            )
        }
    }

    fun openEditProfileDialog(profile: VpnProfileEntity) {
        viewModelScope.launch {
            val secret = defendRepository.getProfileSecret(profile.secretVaultAlias).orEmpty()
            val protocol = try {
                VpnProtocolType.valueOf(profile.protocol)
            } catch (_: Exception) {
                VpnProtocolType.WIREGUARD
            }

            val packages = try {
                val arr = JSONArray(profile.splitTunnelPackagesJson)
                val list = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    list.add(arr.getString(i))
                }
                list
            } catch (_: Exception) {
                emptyList()
            }

            val notes = try {
                JSONObject(profile.configJson).optString("notes", "")
            } catch (_: Exception) {
                ""
            }

            val unified = UnifiedVpnProfile(
                id = profile.id,
                workspaceId = profile.workspaceId,
                profileName = profile.profileName,
                protocol = protocol,
                remoteHost = profile.remoteHost,
                remotePort = profile.remotePort,
                configJson = profile.configJson,
                secretVaultAlias = profile.secretVaultAlias,
                secretPayload = secret,
                splitTunnelMode = profile.splitTunnelMode,
                splitTunnelPackages = packages,
                customDns = profile.customDns,
                customMtu = profile.customMtu,
                lanBypass = profile.lanBypass,
                autoReconnect = profile.autoReconnect,
                notes = notes,
                createdAtEpochMs = profile.createdAtEpochMs,
                lastUsedEpochMs = profile.lastUsedEpochMs
            )

            _uiState.update {
                it.copy(
                    showEditorDialog = true,
                    editingProfile = unified,
                    editingSecret = secret
                )
            }
        }
    }

    fun closeEditorDialog() {
        _uiState.update { it.copy(showEditorDialog = false, editingProfile = null, editingSecret = null) }
    }

    fun saveEditingProfile(profile: UnifiedVpnProfile, secretPayload: String?) {
        viewModelScope.launch {
            try {
                val toSave = profile.copy(secretPayload = secretPayload)
                defendRepository.saveVpnProfile(toSave)
                appendLog("[Profile Manager] Saved profile '${profile.profileName}' (${profile.protocol})")
                closeEditorDialog()
            } catch (t: Throwable) {
                appendLog("[Profile Error] Failed to save profile: ${t.message}")
            }
        }
    }

    fun confirmDeleteProfile(id: String?) {
        _uiState.update { it.copy(deleteConfirmProfileId = id) }
    }

    fun executeDeleteProfile(id: String) {
        viewModelScope.launch {
            try {
                defendRepository.deleteVpnProfile(id)
                appendLog("[Profile Manager] Deleted profile ID $id and wiped Vault secret.")
                confirmDeleteProfile(null)
            } catch (t: Throwable) {
                appendLog("[Profile Error] Delete failed: ${t.message}")
            }
        }
    }

    fun duplicateProfile(id: String) {
        viewModelScope.launch {
            try {
                val newId = defendRepository.duplicateVpnProfile(id)
                if (newId != null) {
                    appendLog("[Profile Manager] Duplicated profile into new ID $newId")
                }
            } catch (t: Throwable) {
                appendLog("[Profile Error] Duplicate failed: ${t.message}")
            }
        }
    }

    fun exportProfile(profile: VpnProfileEntity, onReady: (String, String) -> Unit) {
        viewModelScope.launch {
            try {
                val content = defendRepository.exportVpnConfig(profile)
                val ext = when (profile.protocol.uppercase()) {
                    "WIREGUARD" -> "conf"
                    "OPENVPN" -> "ovpn"
                    else -> "txt"
                }
                val safeName = profile.profileName.replace(Regex("[^a-zA-Z0-9_-]"), "_").lowercase()
                onReady("$safeName.$ext", content)
                appendLog("[Export] Prepared export for ${profile.profileName}")
            } catch (t: Throwable) {
                appendLog("[Export Error] Failed to export config: ${t.message}")
            }
        }
    }

    fun importConfigText(text: String, fallbackName: String = "Imported Profile", saveDirectly: Boolean = false) {
        viewModelScope.launch {
            try {
                val profile = defendRepository.autoDetectAndParse(text, fallbackName)
                if (saveDirectly) {
                    defendRepository.saveVpnProfile(profile)
                    appendLog("[Import] Successfully imported ${profile.protocol} profile '${profile.profileName}'")
                } else {
                    _uiState.update {
                        it.copy(
                            showEditorDialog = true,
                            editingProfile = profile,
                            editingSecret = profile.secretPayload.orEmpty()
                        )
                    }
                    appendLog("[Import] Parsed ${profile.protocol} profile '${profile.profileName}'. Reviewing in editor.")
                }
            } catch (t: Throwable) {
                appendLog("[Import Error] Import failed: ${t.message}")
            }
        }
    }

    fun importConfigFromQr(qrPayload: String) {
        setQrScannerVisible(false)
        importConfigText(qrPayload, "Imported QR Profile", saveDirectly = false)
    }

    fun updateOtpInput(text: String) {
        _uiState.update { it.copy(otpInput = text) }
    }

    fun submitOtpAndConnect() {
        val profile = _uiState.value.pendingSslProfile
        val otp = _uiState.value.otpInput
        _uiState.update { it.copy(otpPromptVisible = false, pendingSslProfile = null, otpInput = "") }
        if (profile != null && otp.isNotBlank()) {
            connectSslProfileWithOtp(profile, otp)
        }
    }

    fun dismissOtpPrompt() {
        _uiState.update { it.copy(otpPromptVisible = false, pendingSslProfile = null, otpInput = "") }
        appendLog("[SSL VPN] OTP/MFA input cancelled.")
    }

    fun approvePinnedCertificate() {
        val profile = _uiState.value.pendingCertProfile
        val host = _uiState.value.pendingCertHost
        val fingerprint = _uiState.value.pendingCertFingerprint
        _uiState.update {
            it.copy(
                pinnedCertPromptVisible = false,
                pendingCertProfile = null,
                pendingCertHost = "",
                pendingCertFingerprint = "",
                pendingCertSubject = ""
            )
        }
        if (profile != null && host.isNotBlank() && fingerprint.isNotBlank()) {
            defendRepository.pinSslVpnCertificate(host, fingerprint)
            appendLog("[SSL VPN] User pinned certificate ($fingerprint) for $host. Reconnecting...")
            connectProfile(profile)
        }
    }

    fun dismissPinnedCertificate() {
        _uiState.update {
            it.copy(
                pinnedCertPromptVisible = false,
                pendingCertProfile = null,
                pendingCertHost = "",
                pendingCertFingerprint = "",
                pendingCertSubject = ""
            )
        }
        appendLog("[SSL VPN] Untrusted certificate was rejected by user. Connection aborted.")
    }

    fun clearTunnelError() {
        val currentState = vpnStateTracker.state.value.connectionState
        if (currentState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR) {
            vpnStateTracker.transitionTo(
                targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTED,
                profileId = null,
                profileName = "",
                statusMessage = "Disconnected"
            )
        }
    }

    fun connectProfile(profile: VpnProfileEntity) {
        val currentState = vpnStateTracker.state.value.connectionState
        if (currentState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.CONNECTING ||
            currentState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTING
        ) {
            val busyMsg = "Connection transition already in progress ($currentState)."
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                hub = "DEFEND",
                module = "VPN",
                message = busyMsg,
                protocol = profile.protocol
            )
            appendLog("[Tunnel Engine] $busyMsg")
            return
        }

        viewModelScope.launch {
            val startedMs = System.currentTimeMillis()
            try {
                appendLog("[Tunnel Engine] Preparing connection to ${profile.profileName} via ${profile.protocol}...")
                val secret = defendRepository.getProfileSecret(profile.secretVaultAlias).orEmpty()
                val validationError = validateProfileForConnect(profile, secret)
                if (validationError != null) {
                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError(
                        "DEFEND",
                        "VPN",
                        validationError,
                        System.currentTimeMillis() - startedMs
                    )
                    vpnStateTracker.transitionTo(
                        targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
                        profileId = profile.id,
                        profileName = profile.profileName,
                        protocol = profile.protocol,
                        remoteEndpoint = "${profile.remoteHost}:${profile.remotePort}",
                        statusMessage = validationError.userMessage,
                        error = validationError
                    )
                    appendLog("[Validation Error] [${validationError.code}] ${validationError.userMessage}")
                    return@launch
                }

                // Enforce Play-policy data-plane gate before any handshake/probe or foreground service launch
                if (!hasVerifiedEncryptedDataPlane(profile.protocol)) {
                    failDataPlaneUnavailable(profile, System.currentTimeMillis() - startedMs)
                    return@launch
                }

                vpnStateTracker.transitionTo(
                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.CONNECTING,
                    profileId = profile.id,
                    profileName = profile.profileName,
                    protocol = profile.protocol,
                    remoteEndpoint = "${profile.remoteHost}:${profile.remotePort}",
                    statusMessage = "Negotiating ${profile.protocol} handshake..."
                )

                val timedOut = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                    when (profile.protocol.uppercase()) {
                        "SSL_VPN" -> {
                            val configObj = try { JSONObject(profile.configJson) } catch (e: Exception) {
                                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w("DEFEND", "VPN", "Malformed SSL VPN configJson: ${e.message}", "SSL_VPN")
                                JSONObject()
                            }
                            val portalUrl = configObj.optString("portalUrl", "https://${profile.remoteHost}:${profile.remotePort}")
                            val dialect = configObj.optString("vendorDialect", "ANYCONNECT")
                            val group = configObj.optString("groupRealm", "")
                            val username = configObj.optString("username", "admin")

                            appendLog("[SSL VPN] Initiating portal pre-auth to $portalUrl ($dialect)...")
                            val authResult = sslVpnProtocolEngine.authenticatePortal(
                                portalUrl = portalUrl,
                                vendorDialect = dialect,
                                groupRealm = group.ifBlank { null },
                                username = username,
                                passwordVaultSecret = secret
                            )
                            appendLog(authResult.statusLog)

                            if (authResult.pinnedCertRequired) {
                                _uiState.update {
                                    it.copy(
                                        pinnedCertPromptVisible = true,
                                        pendingCertHost = profile.remoteHost,
                                        pendingCertFingerprint = authResult.certFingerprintSha256.orEmpty(),
                                        pendingCertSubject = authResult.certSubject.orEmpty(),
                                        pendingCertProfile = profile
                                    )
                                }
                                vpnStateTracker.transitionTo(
                                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTED,
                                    statusMessage = "Awaiting operator certificate pinning approval."
                                )
                            } else if (authResult.mfaRequired) {
                                _uiState.update {
                                    it.copy(
                                        otpPromptVisible = true,
                                        pendingSslProfile = profile,
                                        otpInput = ""
                                    )
                                }
                                vpnStateTracker.transitionTo(
                                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTED,
                                    statusMessage = "Awaiting MFA / OTP input."
                                )
                            } else if (authResult.isAuthenticated) {
                                startVpnServiceIntent(
                                    profile,
                                    virtualIp = authResult.assignedVirtualIp,
                                    dnsServers = authResult.dnsServers.toTypedArray(),
                                    mtu = authResult.mtu
                                )
                            } else {
                                val authErr = `in`.enterweb.slinger.core.security.errors.SlingerError.AuthFailure(
                                    code = "ERR_SSL_VPN_AUTH",
                                    userMessage = "SSL VPN portal rejected authentication. Verify credentials and realm.",
                                    technicalCause = "authenticatePortal returned isAuthenticated=false for $portalUrl",
                                    protocol = "SSL_VPN"
                                )
                                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "VPN", authErr, System.currentTimeMillis() - startedMs)
                                vpnStateTracker.transitionTo(
                                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
                                    statusMessage = authErr.userMessage,
                                    error = authErr
                                )
                                appendLog("[SSL VPN] Portal authentication rejected: verify credentials or realm.")
                            }
                        }
                        "L2TP_IPSEC" -> {
                            appendLog("[L2TP] Negotiating Phase 1/Phase 2 ISAKMP & L2TPv2...")
                            val l2tpResult = defendRepository.testL2tpIpsecHandshake(
                                host = profile.remoteHost,
                                psk = secret,
                                user = "user",
                                pass = secret
                            )
                            l2tpResult.logMessages.forEach { appendLog(it) }
                            if (l2tpResult.phase1IsakmpOk) {
                                startVpnServiceIntent(profile, virtualIp = l2tpResult.assignedTunnelIp)
                            } else {
                                val err = `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                                    code = "ERR_L2TP_PHASE1",
                                    userMessage = "L2TP/IPsec Phase 1 handshake failed. Check PSK, NAT-T, and gateway reachability.",
                                    technicalCause = "phase1IsakmpOk=false for ${profile.remoteHost}",
                                    protocol = "L2TP_IPSEC"
                                )
                                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "VPN", err, System.currentTimeMillis() - startedMs)
                                vpnStateTracker.transitionTo(
                                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
                                    statusMessage = err.userMessage,
                                    error = err
                                )
                                appendLog("[L2TP Error] Phase 1 handshake failed.")
                            }
                        }
                        "PPTP" -> {
                            appendLog("[PPTP] Handshaking TCP 1723 control channel...")
                            val pptpResult = defendRepository.testPptpHandshake(
                                host = profile.remoteHost,
                                user = "user",
                                pass = secret
                            )
                            pptpResult.logMessages.forEach { appendLog(it) }
                            if (pptpResult.companionRelayRecommended) {
                                appendLog("[PPTP Warning] ${pptpResult.warningMessage}")
                            }
                            if (pptpResult.tcpControlHandshakeOk) {
                                startVpnServiceIntent(profile)
                            } else {
                                val err = `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                                    code = "ERR_PPTP_CTRL",
                                    userMessage = "PPTP control handshake failed on TCP 1723.",
                                    technicalCause = "tcpControlHandshakeOk=false for ${profile.remoteHost}",
                                    protocol = "PPTP"
                                )
                                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "VPN", err, System.currentTimeMillis() - startedMs)
                                vpnStateTracker.transitionTo(
                                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
                                    statusMessage = err.userMessage,
                                    error = err
                                )
                                appendLog("[PPTP Error] TCP 1723 control handshake failed.")
                            }
                        }
                        "IKEV2" -> {
                            val configObj = try { JSONObject(profile.configJson) } catch (e: Exception) {
                                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w("DEFEND", "VPN", "Malformed IKEv2 configJson: ${e.message}", "IKEV2")
                                JSONObject()
                            }
                            val remoteId = configObj.optString("remoteIdentity", profile.remoteHost)
                            val provResult = defendRepository.provisionIkev2Profile(
                                serverAddress = profile.remoteHost,
                                userIdentity = remoteId,
                                psk = secret,
                                mtu = profile.customMtu
                            )
                            if (provResult.isSuccess) {
                                appendLog("[IKEv2] Profile provisioned in Android VpnManager.")
                            } else {
                                appendLog("[IKEv2 Notice] ${provResult.errorMessage}")
                            }
                            startVpnServiceIntent(profile)
                        }
                        else -> {
                            // WIREGUARD / OPENVPN
                            startVpnServiceIntent(profile)
                        }
                    }
                    true
                }

                if (timedOut == null) {
                    val timeoutErr = `in`.enterweb.slinger.core.security.errors.SlingerError.NetworkTimeout(
                        code = "ERR_VPN_HANDSHAKE_TIMEOUT",
                        userMessage = "${profile.protocol} handshake timed out after 15 seconds. Restored default route.",
                        technicalCause = "connectProfile timed out for ${profile.remoteHost}:${profile.remotePort}",
                        protocol = profile.protocol
                    )
                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "VPN", timeoutErr, System.currentTimeMillis() - startedMs)
                    vpnStateTracker.transitionTo(
                        targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
                        statusMessage = timeoutErr.userMessage,
                        error = timeoutErr
                    )
                    appendLog("[Tunnel Timeout] Handshake exceeded 15s for ${profile.profileName}; aborting cleanly.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                vpnStateTracker.transitionTo(
                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTED,
                    statusMessage = "Connection cancelled."
                )
                throw e
            } catch (t: Throwable) {
                val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                    t, protocol = profile.protocol, operation = "connect ${profile.profileName}"
                )
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "VPN", mapped, System.currentTimeMillis() - startedMs)
                vpnStateTracker.transitionTo(
                    targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
                    statusMessage = mapped.userMessage,
                    error = mapped
                )
                appendLog("[Tunnel Error] [${mapped.code}] ${mapped.userMessage}")
            }
        }
    }

    private fun connectSslProfileWithOtp(profile: VpnProfileEntity, otpToken: String) {
        viewModelScope.launch {
            try {
                val secret = defendRepository.getProfileSecret(profile.secretVaultAlias).orEmpty()
                val configObj = try { JSONObject(profile.configJson) } catch (_: Exception) { JSONObject() }
                val portalUrl = configObj.optString("portalUrl", "https://${profile.remoteHost}:${profile.remotePort}")
                val dialect = configObj.optString("vendorDialect", "ANYCONNECT")
                val group = configObj.optString("groupRealm", "")
                val username = configObj.optString("username", "admin")

                appendLog("[SSL VPN] Submitting MFA token to $portalUrl...")
                val authResult = sslVpnProtocolEngine.authenticatePortal(
                    portalUrl = portalUrl,
                    vendorDialect = dialect,
                    groupRealm = group.ifBlank { null },
                    username = username,
                    passwordVaultSecret = secret,
                    otpToken = otpToken
                )
                appendLog(authResult.statusLog)

                if (authResult.isAuthenticated) {
                    startVpnServiceIntent(
                        profile,
                        virtualIp = authResult.assignedVirtualIp,
                        dnsServers = authResult.dnsServers.toTypedArray(),
                        mtu = authResult.mtu
                    )
                } else {
                    appendLog("[SSL VPN Error] Second factor authentication failed.")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                appendLog("[SSL VPN Error] ${t.message}")
            }
        }
    }

    private fun failDataPlaneUnavailable(profile: VpnProfileEntity, durationMs: Long = 0L) {
        val err = buildDataPlaneUnavailableError(profile.protocol, profile.profileName)
        `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError(
            "DEFEND",
            "VPN",
            err,
            durationMs
        )
        vpnStateTracker.transitionTo(
            targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
            profileId = profile.id,
            profileName = profile.profileName,
            protocol = err.protocol ?: profile.protocol,
            remoteEndpoint = "${profile.remoteHost}:${profile.remotePort}",
            statusMessage = err.userMessage,
            error = err
        )
        appendLog("[Data-Plane Gate] [${err.code}] ${err.technicalCause}")
    }

    private fun startVpnServiceIntent(
        profile: VpnProfileEntity,
        virtualIp: String = "10.66.0.2",
        dnsServers: Array<String>? = null,
        mtu: Int? = null
    ) {
        // Defense-in-depth gate: never launch SlingerVpnService without a verified encrypted TUN data plane
        if (!hasVerifiedEncryptedDataPlane(profile.protocol)) {
            failDataPlaneUnavailable(profile)
            return
        }

        val dnsArray = dnsServers ?: profile.customDns.split(",").map { it.trim() }.filter { it.isNotBlank() }.toTypedArray()

        val packages = try {
            val arr = JSONArray(profile.splitTunnelPackagesJson)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                list.add(arr.getString(i))
            }
            list.toTypedArray()
        } catch (_: Exception) {
            emptyArray()
        }

        val intent = Intent("in.enterweb.slinger.action.VPN_CONNECT").apply {
            setPackage(context.packageName)
            putExtra("extra_profile_id", profile.id)
            putExtra("extra_profile_name", profile.profileName)
            putExtra("extra_profile_protocol", profile.protocol)
            putExtra("extra_remote_endpoint", "${profile.remoteHost}:${profile.remotePort}")
            putExtra("extra_dns_servers", dnsArray)
            putExtra("extra_mtu", mtu ?: profile.customMtu)
            putExtra("extra_split_mode", profile.splitTunnelMode)
            putExtra("extra_split_packages", packages)
            putExtra("extra_virtual_ipv4", virtualIp)
            putExtra("extra_lan_bypass", profile.lanBypass)
        }

        try {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.i(
                hub = "DEFEND",
                module = "VPN",
                message = "Starting SlingerVpnService for '${profile.profileName}' (${profile.protocol} -> ${profile.remoteHost}:${profile.remotePort})",
                protocol = profile.protocol
            )
            context.startForegroundService(intent)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                t, protocol = profile.protocol, operation = "start VpnService for ${profile.profileName}"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "VPN", mapped)
            vpnStateTracker.transitionTo(
                targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR,
                profileId = profile.id,
                profileName = profile.profileName,
                protocol = profile.protocol,
                statusMessage = mapped.userMessage,
                error = mapped
            )
            appendLog("[Service Error] [${mapped.code}] Failed to start VpnService: ${mapped.userMessage}")
        }
    }

    fun disconnectVpn() {
        val intent = Intent("in.enterweb.slinger.action.VPN_DISCONNECT").apply {
            setPackage(context.packageName)
        }
        try {
            context.startService(intent)
        } catch (t: Throwable) {
            appendLog("[Service Error] Failed to stop VpnService: ${t.message}")
        }
    }

    fun onVpnPermissionResult(granted: Boolean, profile: VpnProfileEntity? = null) {
        if (granted) {
            if (profile != null) {
                connectProfile(profile)
            }
            return
        }
        val activeProtocol = profile?.protocol ?: vpnStateTracker.state.value.protocol.ifBlank { "VPN" }
        val denialMessage = "VPN permission denied/cancelled by user"
        `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
            hub = "DEFEND",
            module = "VPN",
            message = denialMessage,
            protocol = activeProtocol,
            errorCode = "ERR_VPN_CONSENT_DENIED"
        )
        vpnStateTracker.appendLog("[VPN System] $denialMessage")
        val currentState = vpnStateTracker.state.value.connectionState
        if (currentState != `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.CONNECTED) {
            vpnStateTracker.transitionTo(
                targetState = `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTED,
                statusMessage = denialMessage
            )
        }
    }

    fun appendLog(line: String) {
        if (line.contains("VPN permission was denied", ignoreCase = true) ||
            line.contains("VPN permission denied", ignoreCase = true)
        ) {
            onVpnPermissionResult(granted = false)
            return
        }
        vpnStateTracker.appendLog(line)
    }

    fun clearLogs() {
        vpnStateTracker.clearLogs()
    }

    private fun loadPersistedWireGuardKeyPair() {
        val revisionAtStart = keyPairRevision
        viewModelScope.launch {
            val kp = defendRepository.getOrCreateWireGuardPreviewKeyPair()
            if (keyPairRevision == revisionAtStart) {
                applyWireGuardKeyPair(kp)
            }
        }
    }

    fun generateNewWireGuardKeyPair() {
        val myRevision = ++keyPairRevision
        viewModelScope.launch {
            val kp = defendRepository.regenerateWireGuardPreviewKeyPair()
            if (keyPairRevision == myRevision) {
                applyWireGuardKeyPair(kp)
            }
        }
    }

    private fun applyWireGuardKeyPair(kp: WireGuardKeyPair) {
        val conf = WireGuardConfig(
            interfaceAddress = "10.66.0.2/32",
            dnsServers = listOf("1.1.1.1", "9.9.9.9"),
            privateKey = kp.privateKeyBase64,
            peerPublicKey = "",
            peerEndpoint = "",
            allowedIps = listOf("0.0.0.0/0", "::/0"),
            persistentKeepalive = 25
        )
        val text = defendRepository.buildWireGuardConfigText(conf)
        _uiState.update { it.copy(keyPair = kp, generatedConfigText = text) }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val resolveInfos = pm.queryIntentActivities(intent, 0)
                val apps = resolveInfos.mapNotNull { ri ->
                    val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                    val label = ri.loadLabel(pm).toString()
                    val isSys = (ri.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    InstalledAppInfo(packageName = pkg, appName = label, isSystemApp = isSys)
                }.distinctBy { it.packageName }.sortedBy { it.appName.lowercase() }

                _uiState.update { it.copy(installedApps = apps) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "DEFEND", "VPN", "Failed enumerating installed apps for split tunneling: ${e.message}", "VPN"
                )
            }
        }
    }

    fun runDnsLeakTest() {
        viewModelScope.launch {
            _uiState.update { it.copy(isDnsLeakTesting = true) }
            val res = defendRepository.runDnsLeakTest(listOf("1.1.1.1", "8.8.8.8", "9.9.9.9"))
            _uiState.update { it.copy(isDnsLeakTesting = false, dnsLeakResults = res) }
            appendLog("[DNS Leak Test] Completed test on ${res.size} resolvers.")
        }
    }

    fun checkPublicExitIp() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingPublicIp = true) }
            val ip = defendRepository.checkPublicExitIp()
            _uiState.update { it.copy(isCheckingPublicIp = false, publicExitIp = ip) }
            appendLog("[IP Check] Active Public Exit IP: $ip")
        }
    }

    fun updateTargetHost(host: String) {
        _uiState.update { it.copy(probeTargetHost = host) }
    }

    fun probeIkeGateway(useIke2: Boolean, port: Int = 500) {
        val host = _uiState.value.probeTargetHost
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingIke = true) }
            val res = defendRepository.probeIkeGateway(host, port, useIke2)
            _uiState.update { it.copy(isProbingIke = false, ikeProbeResult = res) }
            appendLog("[IKE Probe] Probed $host:$port (${res.ikeVersion}) -> ${res.statusMessage}")
        }
    }

    fun probeSslVpnPortal() {
        val host = _uiState.value.probeTargetHost
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingSslVpn = true) }
            val res = defendRepository.probeSslVpnPortal(host, 443)
            _uiState.update { it.copy(isProbingSslVpn = false, sslVpnResult = res) }
            val err = res.error
            if (err != null) {
                appendLog("[SSL Portal Probe] Probed $host:443 -> [${err.code}] ${err.userMessage}")
            } else {
                appendLog("[SSL Portal Probe] Probed $host:443 -> ${res.vendorDetected} (HTTP ${res.httpStatusCode})")
            }
        }
    }

    companion object {
        private val SUPPORTED_PROTOCOLS = setOf("WIREGUARD", "OPENVPN", "SSL_VPN", "IKEV2", "L2TP_IPSEC", "PPTP")

        /**
         * Protocols backed by an active, verified end-to-end encrypted TUN data plane in SlingerVpnService.
         * Currently empty: SlingerVpnService refuses to call VpnService.Builder.establish() for any
         * protocol until a verified encrypted transport backend is wired in.
         */
        internal val VERIFIED_DATA_PLANE_PROTOCOLS: Set<String> = emptySet()

        internal fun hasVerifiedEncryptedDataPlane(protocol: String): Boolean {
            val normalized = protocol.trim().uppercase()
            return normalized in VERIFIED_DATA_PLANE_PROTOCOLS
        }

        internal fun buildDataPlaneUnavailableError(
            protocol: String,
            profileName: String
        ): `in`.enterweb.slinger.core.security.errors.SlingerError.UnsupportedDevice {
            val normalized = protocol.trim().uppercase().ifBlank { "UNKNOWN" }
            val causeDetail = when (normalized) {
                "PPTP" -> "PPTP is cryptographically deprecated and unrooted Android blocks raw GRE (IP Proto 47) sockets."
                "L2TP_IPSEC" -> "L2TP/IPsec userspace ESP/PPP encrypted data plane is not implemented in this build."
                else -> "No active end-to-end encrypted TUN data plane is wired for $normalized in this build."
            }
            return `in`.enterweb.slinger.core.security.errors.SlingerError.UnsupportedDevice(
                code = "ERR_VPN_DATA_PLANE_UNAVAILABLE",
                userMessage = "Full-device $normalized tunnel routing is unavailable in this build. No VPN service was started.",
                recoveryAction = `in`.enterweb.slinger.core.security.errors.RecoveryAction.VIEW_LOGS,
                technicalCause = "$causeDetail Refused to start SlingerVpnService for profile '$profileName'.",
                protocol = normalized
            )
        }

        internal fun validateProfileForConnect(
            profile: VpnProfileEntity,
            secret: String
        ): `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch? {
            val proto = profile.protocol.trim().uppercase()
            if (proto !in SUPPORTED_PROTOCOLS) {
                return `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                    code = "ERR_VPN_UNSUPPORTED_PROTOCOL",
                    userMessage = "Unsupported VPN protocol '${profile.protocol}'. Select a supported protocol before connecting.",
                    technicalCause = "Unsupported protocol '$proto' for profile '${profile.id}'",
                    protocol = proto.ifBlank { "UNKNOWN" }
                )
            }
            if (profile.remoteHost.isBlank()) {
                return `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                    code = "ERR_VPN_MISSING_HOST",
                    userMessage = "Remote gateway host/IP is required before connecting. Edit the profile and add a gateway address.",
                    technicalCause = "Blank remoteHost for $proto profile '${profile.profileName}'",
                    protocol = proto
                )
            }
            if (profile.remotePort !in 1..65535) {
                return `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                    code = "ERR_VPN_INVALID_PORT",
                    userMessage = "Remote port ${profile.remotePort} is invalid. Enter a port between 1 and 65535.",
                    technicalCause = "Out-of-range remotePort=${profile.remotePort} for $proto profile '${profile.profileName}'",
                    protocol = proto
                )
            }

            val configJsonObj = try {
                if (profile.configJson.isBlank()) {
                    null
                } else {
                    kotlinx.serialization.json.Json.parseToJsonElement(profile.configJson)
                        as? kotlinx.serialization.json.JsonObject
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            return when (proto) {
                "WIREGUARD" -> {
                    val configPrivateKey = (configJsonObj?.get("privateKey") as? kotlinx.serialization.json.JsonPrimitive)
                        ?.takeIf { it.isString }
                        ?.content
                        .orEmpty()
                    val hasPrivateKey = secret.isNotBlank() || configPrivateKey.isNotBlank()
                    if (!hasPrivateKey) {
                        `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                            code = "ERR_VPN_INCOMPLETE_PROFILE",
                            userMessage = "WireGuard profile is missing a private key. Edit '${profile.profileName}' and tap '1-TAP KEYGEN' or paste your key before connecting.",
                            technicalCause = "Missing WireGuard private key in Vault alias '${profile.secretVaultAlias}' and configJson",
                            protocol = proto
                        )
                    } else null
                }
                "OPENVPN" -> {
                    val hasConfig = profile.configJson.isNotBlank() && profile.configJson.trim() != "{}"
                    if (secret.isBlank() && !hasConfig) {
                        `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                            code = "ERR_VPN_INCOMPLETE_PROFILE",
                            userMessage = "OpenVPN profile is missing credentials or .ovpn configuration. Edit '${profile.profileName}' before connecting.",
                            technicalCause = "Blank secret and empty configJson for OpenVPN profile '${profile.profileName}'",
                            protocol = proto
                        )
                    } else null
                }
                "SSL_VPN" -> {
                    if (secret.isBlank()) {
                        `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                            code = "ERR_VPN_INCOMPLETE_PROFILE",
                            userMessage = "SSL VPN profile is missing password/credentials. Edit '${profile.profileName}' and add credentials before connecting.",
                            technicalCause = "Blank SSL VPN secret for Vault alias '${profile.secretVaultAlias}'",
                            protocol = proto
                        )
                    } else null
                }
                "IKEV2", "L2TP_IPSEC", "PPTP" -> {
                    if (secret.isBlank()) {
                        `in`.enterweb.slinger.core.security.errors.SlingerError.ProtocolMismatch(
                            code = "ERR_VPN_INCOMPLETE_PROFILE",
                            userMessage = "$proto profile is missing a PSK/password. Edit '${profile.profileName}' and add credentials before connecting.",
                            technicalCause = "Blank $proto secret for Vault alias '${profile.secretVaultAlias}'",
                            protocol = proto
                        )
                    } else null
                }
                else -> null
            }
        }
    }
}
