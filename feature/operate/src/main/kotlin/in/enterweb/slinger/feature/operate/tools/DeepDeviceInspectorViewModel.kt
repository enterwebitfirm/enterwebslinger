package `in`.enterweb.slinger.feature.operate.tools

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.core.network.snmp.SnmpAuthProtocol
import `in`.enterweb.slinger.core.network.snmp.SnmpCredentials
import `in`.enterweb.slinger.core.network.snmp.SnmpPrivProtocol
import `in`.enterweb.slinger.core.network.snmp.SnmpSecurityLevel
import `in`.enterweb.slinger.core.network.snmp.SnmpVersion
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.VaultCredential
import `in`.enterweb.slinger.core.sessions.model.EntityContextManager
import `in`.enterweb.slinger.feature.operate.engine.DeviceDossier
import `in`.enterweb.slinger.feature.operate.engine.DeviceInterrogationEngine
import `in`.enterweb.slinger.feature.operate.engine.InterrogationStage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeepInspectorUiState(
    val targetHost: String = "192.168.1.1",
    val selectedCredentialId: String? = null,
    val availableCredentials: List<VaultCredential> = emptyList(),
    val snmpVersion: SnmpVersion = SnmpVersion.V2C,
    val snmpCommunity: String = "public",
    val snmpV3User: String = "",
    val snmpV3AuthPass: String = "",
    val snmpV3PrivPass: String = "",
    val legacySshCompatibility: Boolean = false,
    val isInterrogating: Boolean = false,
    val currentStage: InterrogationStage = InterrogationStage.STAGE_A_ZERO_AUTH,
    val statusMessage: String = "Ready to interrogate network target.",
    val dossier: DeviceDossier? = null,
    val selectedTabIndex: Int = 0,
    val exportNotification: String? = null
)

@HiltViewModel
class DeepDeviceInspectorViewModel @Inject constructor(
    private val interrogationEngine: DeviceInterrogationEngine,
    private val credentialVault: CredentialVault,
    private val safReportExporter: SafReportExporter,
    private val entityContextManager: EntityContextManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(DeepInspectorUiState())
    val uiState: StateFlow<DeepInspectorUiState> = _uiState.asStateFlow()

    init {
        loadCredentials()
        observeSelectedEntity()
    }

    private fun loadCredentials() {
        viewModelScope.launch {
            try {
                val creds = credentialVault.listCredentials()
                _uiState.update { it.copy(availableCredentials = creds) }
            } catch (_: Exception) {}
        }
    }

    private fun observeSelectedEntity() {
        viewModelScope.launch {
            entityContextManager.selectedEntity.collect { entity ->
                if (entity is `in`.enterweb.slinger.core.sessions.model.NetworkEntity.Ipv4 ||
                    entity is `in`.enterweb.slinger.core.sessions.model.NetworkEntity.Ipv6 ||
                    entity is `in`.enterweb.slinger.core.sessions.model.NetworkEntity.Domain) {
                    _uiState.update { it.copy(targetHost = entity.rawValue) }
                }
            }
        }
    }

    fun setTargetHost(host: String) {
        _uiState.update { it.copy(targetHost = host) }
    }

    fun setSelectedCredentialId(credId: String?) {
        _uiState.update { it.copy(selectedCredentialId = credId) }
    }

    fun setSnmpVersion(version: SnmpVersion) {
        _uiState.update { it.copy(snmpVersion = version) }
    }

    fun setSnmpCommunity(community: String) {
        _uiState.update { it.copy(snmpCommunity = community) }
    }

    fun setSnmpV3Config(user: String, authPass: String, privPass: String) {
        _uiState.update {
            it.copy(snmpV3User = user, snmpV3AuthPass = authPass, snmpV3PrivPass = privPass)
        }
    }

    fun toggleLegacySsh(enabled: Boolean) {
        _uiState.update { it.copy(legacySshCompatibility = enabled) }
    }

    fun setSelectedTab(index: Int) {
        _uiState.update { it.copy(selectedTabIndex = index) }
    }

    fun clearNotification() {
        _uiState.update { it.copy(exportNotification = null) }
    }

    fun startInterrogation() {
        val state = _uiState.value
        val host = state.targetHost.trim()
        if (host.isEmpty()) return

        val snmpCreds = if (state.snmpVersion == SnmpVersion.V3) {
            SnmpCredentials(
                version = SnmpVersion.V3,
                securityName = state.snmpV3User,
                securityLevel = if (state.snmpV3PrivPass.isNotEmpty()) SnmpSecurityLevel.AUTH_PRIV else SnmpSecurityLevel.AUTH_NO_PRIV,
                authProtocol = SnmpAuthProtocol.SHA256,
                authPassphrase = state.snmpV3AuthPass,
                privProtocol = if (state.snmpV3PrivPass.isNotEmpty()) SnmpPrivProtocol.AES128 else SnmpPrivProtocol.NONE,
                privPassphrase = state.snmpV3PrivPass
            )
        } else {
            SnmpCredentials(
                version = state.snmpVersion,
                community = state.snmpCommunity
            )
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isInterrogating = true, statusMessage = "Starting pipeline...") }
            try {
                interrogationEngine.interrogateHost(
                    host = host,
                    credentialId = state.selectedCredentialId,
                    snmpCreds = snmpCreds,
                    legacySsh = state.legacySshCompatibility
                ).collect { progress ->
                    _uiState.update {
                        it.copy(
                            currentStage = progress.stage,
                            statusMessage = progress.statusMessage,
                            dossier = progress.dossier,
                            isInterrogating = progress.stage != InterrogationStage.COMPLETED && progress.stage != InterrogationStage.FAILED
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isInterrogating = false,
                        currentStage = InterrogationStage.FAILED,
                        statusMessage = "Interrogation failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun exportDossierReport(uri: Uri, format: ExportFormat) {
        val dossier = _uiState.value.dossier ?: return
        viewModelScope.launch {
            val content = when (format) {
                ExportFormat.JSON -> buildJsonExport(dossier)
                else -> buildMarkdownExport(dossier)
            }
            val title = "Dossier_${dossier.targetHost.replace(".", "_")}"
            val success = safReportExporter.exportReport(uri, format, title, content)
            _uiState.update {
                it.copy(
                    exportNotification = if (success) "Report exported successfully to SAF destination." else "Failed to write report to storage."
                )
            }
        }
    }

    private fun buildMarkdownExport(dossier: DeviceDossier): String {
        val b = StringBuilder()
        b.append("# Deep Device Audit Dossier: ${dossier.targetHost}\n\n")
        b.append("**Vendor / Platform:** ${dossier.vendorFamily.displayName}\n")
        b.append("**Audit Confidence:** ${(dossier.confidenceScore * 100).toInt()}%\n")
        b.append("**Generated:** ${java.util.Date(dossier.timestampEpochMs)}\n\n")

        b.append("## Stage A — Zero-Auth Fingerprint\n")
        b.append("- SSH Banner: `${dossier.zeroAuth.sshBanner ?: "N/A"}`\n")
        b.append("- Telnet Banner: `${dossier.zeroAuth.telnetBanner ?: "N/A"}`\n")
        b.append("- TLS Subject CN: `${dossier.zeroAuth.tlsCertSubject ?: "N/A"}`\n")
        b.append("- TLS SHA-256: `${dossier.zeroAuth.tlsCertSha256 ?: "N/A"}`\n")
        b.append("- OUI Vendor: `${dossier.zeroAuth.ouiVendor ?: "N/A"}`\n\n")

        if (dossier.snmpDossier != null) {
            val snmp = dossier.snmpDossier
            b.append("## Stage B — SNMP Hardware & Network Telemetry\n")
            b.append("- System Name: `${snmp.sysName ?: "N/A"}`\n")
            b.append("- System Uptime: `${snmp.sysUpTime ?: "N/A"}`\n")
            b.append("- System Location: `${snmp.sysLocation ?: "N/A"}`\n")
            b.append("- Description: `${snmp.sysDescr ?: "N/A"}`\n\n")

            b.append("### Interfaces (${snmp.interfaces.size})\n\n")
            b.append("| Port | Admin | Oper | Speed | MAC | In Octets | Out Octets | Errors |\n")
            b.append("| --- | --- | --- | --- | --- | --- | --- | --- |\n")
            for (intf in snmp.interfaces) {
                b.append("| ${intf.name} | ${intf.adminStatus} | ${intf.operStatus} | ${intf.speedMbps} Mbps | ${intf.macAddress ?: "-"} | ${intf.inOctets} | ${intf.outOctets} | ${intf.inErrors}/${intf.outErrors} |\n")
            }
            b.append("\n")

            if (snmp.cdpNeighbors.isNotEmpty() || snmp.lldpNeighbors.isNotEmpty()) {
                b.append("### Discovered L2 Neighbors\n\n")
                for (cdp in snmp.cdpNeighbors) {
                    b.append("- **CDP:** Local `${cdp.localPort}` -> Remote `${cdp.remoteDeviceName}` (${cdp.remotePlatform}) on port `${cdp.remotePort}`\n")
                }
                for (lldp in snmp.lldpNeighbors) {
                    b.append("- **LLDP:** Local `${lldp.localPort}` -> Remote `${lldp.systemName}` on port `${lldp.remotePort}`\n")
                }
                b.append("\n")
            }
        }

        if (dossier.authTelemetry != null && dossier.authTelemetry.commandOutputs.isNotEmpty()) {
            b.append("## Stage C — Authenticated CLI Command Telemetry\n\n")
            for ((cmd, out) in dossier.authTelemetry.commandOutputs) {
                b.append("### `$cmd`\n```text\n$out\n```\n\n")
            }
        }

        return b.toString()
    }

    private fun buildJsonExport(dossier: DeviceDossier): String {
        return """
        {
          "targetHost": "${dossier.targetHost}",
          "vendor": "${dossier.vendorFamily.displayName}",
          "confidenceScore": ${dossier.confidenceScore},
          "timestampEpochMs": ${dossier.timestampEpochMs},
          "zeroAuth": {
            "sshBanner": "${dossier.zeroAuth.sshBanner ?: ""}",
            "tlsCertSubject": "${dossier.zeroAuth.tlsCertSubject ?: ""}",
            "tlsCertSha256": "${dossier.zeroAuth.tlsCertSha256 ?: ""}",
            "ouiVendor": "${dossier.zeroAuth.ouiVendor ?: ""}"
          },
          "snmp": {
            "sysName": "${dossier.snmpDossier?.sysName ?: ""}",
            "interfacesCount": ${dossier.snmpDossier?.interfaces?.size ?: 0},
            "cdpNeighborsCount": ${dossier.snmpDossier?.cdpNeighbors?.size ?: 0},
            "lldpNeighborsCount": ${dossier.snmpDossier?.lldpNeighbors?.size ?: 0}
          }
        }
        """.trimIndent()
    }
}
