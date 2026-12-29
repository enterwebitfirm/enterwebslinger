package `in`.enterweb.slinger.feature.defend.tools

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.core.data.local.FirewallDeviceEntity
import `in`.enterweb.slinger.core.network.firewall.model.FirewallConfigBackup
import `in`.enterweb.slinger.core.network.firewall.model.FirewallDropLog
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallServiceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateResult
import `in`.enterweb.slinger.feature.defend.data.DefendRepository
import `in`.enterweb.slinger.feature.defend.engine.AclTranslationResult
import `in`.enterweb.slinger.feature.defend.engine.CloudControllerStatus
import `in`.enterweb.slinger.feature.defend.engine.DeviceLiveState
import `in`.enterweb.slinger.feature.defend.engine.PolicyMatchResult
import `in`.enterweb.slinger.feature.defend.engine.ZeroHitRuleReport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class UntrustedCertPrompt(
    val host: String,
    val port: Int,
    val sha256Fingerprint: String,
    val commonName: String,
    val issuer: String
)

data class FirewallControllersUiState(
    val currentTab: Int = 0, // 0: Fleet Inventory & Management, 1: Cloud Controllers
    // Fleet state
    val devices: List<FirewallDeviceEntity> = emptyList(),
    val liveStates: Map<String, DeviceLiveState> = emptyMap(),
    val isPollingFleet: Boolean = false,
    val autoRefreshIntervalSeconds: Int = 30, // 10, 30, 60, 0 (Off)
    val selectedDevice: FirewallDeviceEntity? = null,
    val selectedDetailTab: Int = 0, // 0: Health, 1: Interfaces, 2: VPN, 3: Rules, 4: Logs & Export
    // Add/Edit Dialog
    val isAddEditDialogOpen: Boolean = false,
    val editingDevice: FirewallDeviceEntity? = null,
    // TLS Pinned Cert Prompt
    val pendingUntrustedCert: UntrustedCertPrompt? = null,
    // Policy match inputs & result
    val testSrcIp: String = "192.168.1.100",
    val testDstIp: String = "1.1.1.1",
    val testProtocol: String = "TCP",
    val testPort: Int = 443,
    val matchResult: PolicyMatchResult? = null,
    // Audit & Logs
    val zeroHitReport: ZeroHitRuleReport? = null,
    val dropLogs: List<FirewallDropLog> = emptyList(),
    val isFetchingLogs: Boolean = false,
    // ACL Translation
    val ciscoAclInput: String = "access-list OUTBOUND extended permit tcp 192.168.1.0 255.255.255.0 host 10.0.0.5 eq 443",
    val aclTranslationResult: AclTranslationResult? = null,
    // Biometric Write-Gate State
    val activeWriteGateAction: WriteGateAction? = null,
    val lastGateMessage: String? = null,
    // Cloud Controllers
    val controllerStatuses: List<CloudControllerStatus> = emptyList(),
    val isQueryingControllers: Boolean = false,
    val activeConfiguringPlatform: `in`.enterweb.slinger.feature.defend.engine.CloudControllerPlatform? = null,
    // Staged Config Backup
    val lastExportedBackup: FirewallConfigBackup? = null,
    val lastExportedReportSummary: String? = null
)

@HiltViewModel
class FirewallControllersViewModel @Inject constructor(
    private val defendRepository: DefendRepository,
    private val safReportExporter: SafReportExporter
) : ViewModel() {

    private val _uiState = MutableStateFlow(FirewallControllersUiState())
    val uiState: StateFlow<FirewallControllersUiState> = _uiState.asStateFlow()

    private var autoRefreshJob: Job? = null
    private var isAppInForeground: Boolean = true

    private val processLifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> {
                isAppInForeground = true
                restartAutoRefresh()
            }
            Lifecycle.Event.ON_STOP -> {
                isAppInForeground = false
                autoRefreshJob?.cancel()
            }
            else -> Unit
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(processLifecycleObserver)
        loadFleet()
        loadControllers()
        translateAcl()
        fetchDropLogs()
        restartAutoRefresh()
    }

    fun selectTab(tab: Int) {
        _uiState.value = _uiState.value.copy(currentTab = tab)
    }

    fun selectDetailTab(tabIndex: Int) {
        _uiState.value = _uiState.value.copy(selectedDetailTab = tabIndex)
    }

    fun selectDevice(device: FirewallDeviceEntity?) {
        _uiState.value = _uiState.value.copy(selectedDevice = device, selectedDetailTab = 0)
        if (device != null) {
            viewModelScope.launch {
                val live = defendRepository.pollSingleDevice(device)
                val updatedMap = _uiState.value.liveStates.toMutableMap()
                updatedMap[device.id] = live
                _uiState.value = _uiState.value.copy(
                    liveStates = updatedMap,
                    pendingUntrustedCert = _uiState.value.pendingUntrustedCert ?: extractUntrustedPrompt(live)
                )
            }
        }
    }

    fun setAutoRefreshInterval(seconds: Int) {
        _uiState.value = _uiState.value.copy(autoRefreshIntervalSeconds = seconds)
        restartAutoRefresh()
    }

    private fun restartAutoRefresh() {
        autoRefreshJob?.cancel()
        val intervalSec = _uiState.value.autoRefreshIntervalSeconds
        if (intervalSec <= 0 || !isAppInForeground) return

        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(intervalSec * 1000L)
                if (isAppInForeground) {
                    pollFleetInternal()
                }
            }
        }
    }

    fun refreshAll() {
        if (_uiState.value.isPollingFleet) return
        viewModelScope.launch {
            pollFleetInternal()
        }
    }

    private suspend fun pollFleetInternal() {
        val currentDevices = _uiState.value.devices
        if (currentDevices.isEmpty() || _uiState.value.isPollingFleet) return
        _uiState.value = _uiState.value.copy(isPollingFleet = true)
        try {
            val states = defendRepository.pollFleet(currentDevices)
            val certPrompt = _uiState.value.pendingUntrustedCert
                ?: states.values.firstNotNullOfOrNull { extractUntrustedPrompt(it) }
            _uiState.value = _uiState.value.copy(
                isPollingFleet = false,
                liveStates = states,
                pendingUntrustedCert = certPrompt
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            _uiState.value = _uiState.value.copy(isPollingFleet = false)
            throw e
        } catch (e: Exception) {
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                e, protocol = "FIREWALL", operation = "pollFleet"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("DEFEND", "FirewallControllers", mapped)
            _uiState.value = _uiState.value.copy(
                isPollingFleet = false,
                lastGateMessage = "${mapped.userMessage} [${mapped.code}]"
            )
        }
    }

    private fun extractUntrustedPrompt(state: DeviceLiveState): UntrustedCertPrompt? {
        val err = state.untrustedCert ?: return null
        val host = err.hostPort.substringBeforeLast(':', err.hostPort)
        val port = err.hostPort.substringAfterLast(':', "443").toIntOrNull() ?: 443
        return UntrustedCertPrompt(
            host = host,
            port = port,
            sha256Fingerprint = err.sha256Fingerprint,
            commonName = err.commonName,
            issuer = err.issuer
        )
    }

    override fun onCleared() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processLifecycleObserver)
        autoRefreshJob?.cancel()
        super.onCleared()
    }

    fun loadFleet() {
        viewModelScope.launch {
            val wsId = defendRepository.activeWorkspaceId.value
            val existing = defendRepository.getFirewallsListForWorkspace(wsId)
            _uiState.value = _uiState.value.copy(devices = existing)
            if (existing.isNotEmpty()) {
                pollFleetInternal()
            } else {
                _uiState.value = _uiState.value.copy(liveStates = emptyMap(), selectedDevice = null)
            }
        }
    }

    fun openAddDeviceDialog() {
        val wsId = defendRepository.activeWorkspaceId.value
        _uiState.value = _uiState.value.copy(
            isAddEditDialogOpen = true,
            editingDevice = FirewallDeviceEntity(
                id = UUID.randomUUID().toString(),
                workspaceId = wsId,
                name = "",
                vendor = FirewallVendor.FORTINET_FORTIOS.name,
                host = "",
                managementPort = 443
            )
        )
    }

    fun openEditDeviceDialog(device: FirewallDeviceEntity) {
        _uiState.value = _uiState.value.copy(
            isAddEditDialogOpen = true,
            editingDevice = device
        )
    }

    fun dismissAddEditDialog() {
        _uiState.value = _uiState.value.copy(
            isAddEditDialogOpen = false,
            editingDevice = null
        )
    }

    fun saveEditingDevice(device: FirewallDeviceEntity) {
        viewModelScope.launch {
            defendRepository.saveFirewallDevice(device)
            _uiState.value = _uiState.value.copy(
                isAddEditDialogOpen = false,
                editingDevice = null
            )
            loadFleet()
        }
    }

    fun deleteDevice(deviceId: String) {
        viewModelScope.launch {
            defendRepository.deleteFirewallDevice(deviceId)
            if (_uiState.value.selectedDevice?.id == deviceId) {
                _uiState.value = _uiState.value.copy(selectedDevice = null)
            }
            loadFleet()
        }
    }

    fun toggleRule(rule: FirewallRule, enable: Boolean) {
        val device = _uiState.value.selectedDevice ?: return
        viewModelScope.launch {
            val (gateResult, success) = defendRepository.toggleRuleGated(device, rule, enable)
            val msg = when (gateResult) {
                is WriteGateResult.Approved -> {
                    if (success) "Rule '${rule.name}' updated to ${if (enable) "ENABLED" else "DISABLED"}."
                    else "Failed to update rule on appliance."
                }
                is WriteGateResult.Rejected -> "Biometric verification failed: ${gateResult.reason}"
                is WriteGateResult.Cancelled -> "Rule update cancelled by operator."
            }
            _uiState.value = _uiState.value.copy(lastGateMessage = msg)
            // Refresh device state
            val live = defendRepository.pollSingleDevice(device)
            val updatedMap = _uiState.value.liveStates.toMutableMap()
            updatedMap[device.id] = live
            _uiState.value = _uiState.value.copy(liveStates = updatedMap)
        }
    }

    fun restartService(service: FirewallServiceStatus) {
        val device = _uiState.value.selectedDevice ?: return
        viewModelScope.launch {
            val (gateResult, success) = defendRepository.restartServiceGated(device, service)
            val msg = when (gateResult) {
                is WriteGateResult.Approved -> {
                    if (success) "Service '${service.name}' restarted successfully."
                    else "Failed to restart service."
                }
                is WriteGateResult.Rejected -> "Biometric verification failed: ${gateResult.reason}"
                is WriteGateResult.Cancelled -> "Action cancelled."
            }
            _uiState.value = _uiState.value.copy(lastGateMessage = msg)
        }
    }

    fun exportConfigBackup() {
        val device = _uiState.value.selectedDevice ?: return
        viewModelScope.launch {
            val (gateResult, backup) = defendRepository.exportConfigBackupGated(device)
            val msg = when (gateResult) {
                is WriteGateResult.Approved -> {
                    if (backup != null) {
                        _uiState.value = _uiState.value.copy(lastExportedBackup = backup)
                        "Backup exported: ${backup.filename} (${backup.content.size} bytes)"
                    } else "Failed to retrieve backup."
                }
                is WriteGateResult.Rejected -> "Biometric verification failed: ${gateResult.reason}"
                is WriteGateResult.Cancelled -> "Export cancelled."
            }
            _uiState.value = _uiState.value.copy(lastGateMessage = msg)
        }
    }

    fun approveUntrustedCert(prompt: UntrustedCertPrompt) {
        viewModelScope.launch {
            defendRepository.pinCertificate(
                host = prompt.host,
                port = prompt.port,
                fingerprint = prompt.sha256Fingerprint,
                cn = prompt.commonName,
                issuer = prompt.issuer
            )
            _uiState.value = _uiState.value.copy(
                pendingUntrustedCert = null,
                lastGateMessage = "Pinned TLS cert approved for ${prompt.host}:${prompt.port}"
            )
            pollFleetInternal()
        }
    }

    fun dismissUntrustedCert() {
        _uiState.value = _uiState.value.copy(pendingUntrustedCert = null)
    }

    fun testPolicyMatch(srcIp: String, dstIp: String, proto: String, port: Int) {
        val activeRules = _uiState.value.selectedDevice?.let { dev ->
            _uiState.value.liveStates[dev.id]?.rules
        } ?: defendRepository.getFirewallRules()

        val result = defendRepository.testPolicyMatch(srcIp, dstIp, proto, port)
        _uiState.value = _uiState.value.copy(
            testSrcIp = srcIp,
            testDstIp = dstIp,
            testProtocol = proto,
            testPort = port,
            matchResult = result
        )
    }

    fun runZeroHitAudit() {
        val activeRules = _uiState.value.selectedDevice?.let { dev ->
            _uiState.value.liveStates[dev.id]?.rules
        } ?: defendRepository.getFirewallRules()
        val report = defendRepository.auditZeroHitRules()
        _uiState.value = _uiState.value.copy(zeroHitReport = report)
    }

    fun fetchDropLogs() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isFetchingLogs = true)
            val logs = defendRepository.fetchLiveDropLogs(15)
            _uiState.value = _uiState.value.copy(isFetchingLogs = false, dropLogs = logs)
        }
    }

    fun updateAclInput(input: String) {
        _uiState.value = _uiState.value.copy(ciscoAclInput = input)
        translateAcl()
    }

    fun translateAcl() {
        val res = defendRepository.translateCiscoAcl(_uiState.value.ciscoAclInput)
        _uiState.value = _uiState.value.copy(aclTranslationResult = res)
    }

    fun loadControllers() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isQueryingControllers = true)
            val list = defendRepository.listAllControllerStatuses()
            _uiState.value = _uiState.value.copy(isQueryingControllers = false, controllerStatuses = list)
        }
    }

    fun openControllerConfig(platform: `in`.enterweb.slinger.feature.defend.engine.CloudControllerPlatform) {
        _uiState.value = _uiState.value.copy(activeConfiguringPlatform = platform)
    }

    fun closeControllerConfig() {
        _uiState.value = _uiState.value.copy(activeConfiguringPlatform = null)
    }

    fun saveControllerCredentials(platform: `in`.enterweb.slinger.feature.defend.engine.CloudControllerPlatform, token: String, customUrl: String? = null) {
        viewModelScope.launch {
            defendRepository.saveControllerCredentials(platform, token, customUrl)
            closeControllerConfig()
            loadControllers()
        }
    }

    fun exportFirewallReport(format: ExportFormat, destinationUri: android.net.Uri) {
        val dev = _uiState.value.selectedDevice ?: return
        val live = _uiState.value.liveStates[dev.id] ?: return
        viewModelScope.launch {
            val content = buildString {
                appendLine("# Firewall Health & Fleet Report")
                appendLine("Device: ${dev.name} [${dev.vendor}]")
                appendLine("Host: ${dev.host}:${dev.managementPort}")
                appendLine("Model: ${live.telemetry.model} | Firmware: ${live.telemetry.firmwareVersion}")
                appendLine("Serial: ${live.telemetry.serialNumber} | Uptime: ${live.telemetry.uptimeSeconds}s")
                appendLine("HA Cluster State: ${live.telemetry.haRole.label}")
                appendLine("CPU: ${live.telemetry.cpuPercent}% | Memory: ${live.telemetry.memoryPercent}% | Disk: ${live.telemetry.diskPercent}%")
                appendLine("Active Connections: ${live.telemetry.activeConnections}")
                appendLine("\n## Interfaces (${live.interfaces.size})")
                live.interfaces.forEach {
                    appendLine("- ${it.name}: ${if (it.isUp) "UP" else "DOWN"} (${it.speedMbps} Mbps) IP: ${it.ipv4Cidr ?: "N/A"} RX Rate: ${it.rxRateBps / 1_000_000} Mbps TX Rate: ${it.txRateBps / 1_000_000} Mbps")
                }
                appendLine("\n## VPN Tunnels (${live.vpnTunnels.size})")
                live.vpnTunnels.forEach {
                    appendLine("- ${it.name} [${it.type}]: ${it.status} Remote: ${it.remotePeer} Clients: ${it.connectedClients}")
                }
                appendLine("\n## Firewall Rules (${live.rules.size})")
                live.rules.forEach {
                    appendLine("- [Rule ${it.ruleId}] ${it.name}: ${it.action} ${it.sourceCidr} -> ${it.destCidr} (Enabled: ${it.isEnabled}) Hits: ${it.hitCount}")
                }
            }

            val ok = safReportExporter.exportReport(
                destinationUri = destinationUri,
                format = format,
                title = "Firewall_Report_${dev.name}",
                content = content
            )
            val summary = if (ok) "Successfully exported report to $format" else "Export failed"
            _uiState.value = _uiState.value.copy(lastExportedReportSummary = summary)
        }
    }

    fun publishTargetEntity(host: String) {
        defendRepository.publishEntity("IP", host)
    }
}
