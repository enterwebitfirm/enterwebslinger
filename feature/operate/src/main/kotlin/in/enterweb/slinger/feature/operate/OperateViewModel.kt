package `in`.enterweb.slinger.feature.operate

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.feature.operate.data.OperateRepository
import `in`.enterweb.slinger.core.network.snmp.SnmpCredentials
import `in`.enterweb.slinger.core.data.local.CommandSnippetEntity
import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupEntity
import `in`.enterweb.slinger.core.data.local.OperateDeviceEntity
import `in`.enterweb.slinger.core.network.iot.CoapMethod
import `in`.enterweb.slinger.core.network.iot.CoapResponse
import `in`.enterweb.slinger.feature.operate.engine.BackupDiffComparison
import `in`.enterweb.slinger.feature.operate.engine.CloudResourceItem
import `in`.enterweb.slinger.feature.operate.engine.DatabaseQueryResult
import `in`.enterweb.slinger.feature.operate.engine.DockerContainerStats
import `in`.enterweb.slinger.feature.operate.engine.GitStatusSummary
import `in`.enterweb.slinger.feature.operate.engine.HttpWorkbenchResponse
import `in`.enterweb.slinger.feature.operate.engine.ItsmIncident
import `in`.enterweb.slinger.feature.operate.engine.KubeNamespaceInfo
import `in`.enterweb.slinger.feature.operate.engine.KubeNodeInfo
import `in`.enterweb.slinger.feature.operate.engine.KubePodInfo
import `in`.enterweb.slinger.feature.operate.engine.ParsedKubeconfig
import `in`.enterweb.slinger.feature.operate.engine.MqttEventMessage
import `in`.enterweb.slinger.feature.operate.engine.NetBoxIpAddress
import `in`.enterweb.slinger.feature.operate.engine.NetBoxPrefix
import `in`.enterweb.slinger.feature.operate.engine.NetBoxRack
import `in`.enterweb.slinger.feature.operate.engine.ScannedAssetPayload
import `in`.enterweb.slinger.feature.operate.engine.WebSocketFrame
import `in`.enterweb.slinger.feature.operate.engine.AdDirectoryObject
import `in`.enterweb.slinger.feature.operate.engine.AdDomainInfo
import `in`.enterweb.slinger.feature.operate.engine.AdObjectCategory
import `in`.enterweb.slinger.feature.operate.engine.AdOuNode
import `in`.enterweb.slinger.feature.operate.engine.AdUserObject
import `in`.enterweb.slinger.feature.operate.engine.BatchHostTarget
import `in`.enterweb.slinger.feature.operate.engine.BatchPushResult
import `in`.enterweb.slinger.feature.operate.engine.CiscoInterfaceBrief
import `in`.enterweb.slinger.feature.operate.engine.ConfigDiffResult
import `in`.enterweb.slinger.feature.operate.engine.ContainerInfo
import `in`.enterweb.slinger.feature.operate.engine.CucmClusterStatus
import `in`.enterweb.slinger.feature.operate.engine.FileEntry
import `in`.enterweb.slinger.feature.operate.engine.FileTransferJob
import `in`.enterweb.slinger.feature.operate.engine.HypervisorVmInfo
import `in`.enterweb.slinger.feature.operate.engine.IpmiChassisStatus
import `in`.enterweb.slinger.feature.operate.engine.LinuxSocketEntry
import `in`.enterweb.slinger.feature.operate.engine.LinuxSystemTelemetry
import `in`.enterweb.slinger.feature.operate.engine.LinuxSystemdUnit
import `in`.enterweb.slinger.feature.operate.engine.MndpNeighbor
import `in`.enterweb.slinger.feature.operate.engine.NetBoxDevice
import `in`.enterweb.slinger.feature.operate.engine.RedfishThermalStatus
import `in`.enterweb.slinger.feature.operate.engine.RedisCommandResult
import `in`.enterweb.slinger.feature.operate.engine.RouterOsBgpPeer
import `in`.enterweb.slinger.feature.operate.engine.RouterOsDhcpLease
import `in`.enterweb.slinger.feature.operate.engine.RouterOsFirewallRule
import `in`.enterweb.slinger.feature.operate.engine.RouterOsInterface
import `in`.enterweb.slinger.feature.operate.engine.RouterOsIpAddress
import `in`.enterweb.slinger.feature.operate.engine.RouterOsResourceInfo
import `in`.enterweb.slinger.feature.operate.engine.RouterOsRoute
import `in`.enterweb.slinger.feature.operate.engine.RouterOsWifiClient
import `in`.enterweb.slinger.feature.operate.engine.StagingServerLog
import `in`.enterweb.slinger.feature.operate.engine.SwitchPortAudit
import `in`.enterweb.slinger.feature.operate.engine.SwitchPortMatrixEntry
import `in`.enterweb.slinger.feature.operate.engine.UsbSerialDeviceDescriptor
import `in`.enterweb.slinger.feature.operate.engine.VncServerInfo
import `in`.enterweb.slinger.feature.operate.engine.WindowsEventLogEntry
import `in`.enterweb.slinger.feature.operate.engine.WindowsServiceInfo
import `in`.enterweb.slinger.feature.operate.engine.WolProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OperateHubUiState(
    val terminalOutput: String = "",
    val ciscoInterfaces: List<CiscoInterfaceBrief> = emptyList(),
    val usbDevices: List<UsbSerialDeviceDescriptor> = emptyList(),
    val batchDiff: ConfigDiffResult? = null,
    val batchResults: List<BatchPushResult> = emptyList(),
    val routerOsResources: RouterOsResourceInfo? = null,
    val routerOsInterfaces: List<RouterOsInterface> = emptyList(),
    val routerOsIpAddresses: List<RouterOsIpAddress> = emptyList(),
    val routerOsRoutes: List<RouterOsRoute> = emptyList(),
    val routerOsBgpPeers: List<RouterOsBgpPeer> = emptyList(),
    val routerOsDhcpLeases: List<RouterOsDhcpLease> = emptyList(),
    val routerOsWifiClients: List<RouterOsWifiClient> = emptyList(),
    val routerOsFirewallRules: List<RouterOsFirewallRule> = emptyList(),
    val mndpNeighbors: List<MndpNeighbor> = emptyList(),
    val vncServerInfo: VncServerInfo? = null,
    val rdpFrameUpdate: `in`.enterweb.slinger.core.network.rdp.RdpFrameUpdate? = null,
    val fileEntries: List<FileEntry> = emptyList(),
    val activeTransfers: List<FileTransferJob> = emptyList(),
    val editingFileContent: String? = null,
    val editingFilePath: String? = null,
    val stagingLogs: List<StagingServerLog> = emptyList(),
    val adDomainInfo: AdDomainInfo? = null,
    val adPagedObjects: List<AdDirectoryObject> = emptyList(),
    val adOus: List<AdOuNode> = emptyList(),
    val adUsers: List<AdUserObject> = emptyList(),
    val revealedSecrets: Map<String, String> = emptyMap(),
    val winRmOutput: String = "",
    val windowsServices: List<WindowsServiceInfo> = emptyList(),
    val windowsEventLogs: List<WindowsEventLogEntry> = emptyList(),
    val systemdUnits: List<LinuxSystemdUnit> = emptyList(),
    val linuxSockets: List<LinuxSocketEntry> = emptyList(),
    val linuxTelemetry: LinuxSystemTelemetry? = null,
    val switchPortMatrix: List<SwitchPortMatrixEntry> = emptyList(),
    val switchPortAudit: SwitchPortAudit? = null,
    val redfishThermals: RedfishThermalStatus? = null,
    val ipmiStatus: IpmiChassisStatus? = null,
    val hypervisorVms: List<HypervisorVmInfo> = emptyList(),
    val cucmStatus: CucmClusterStatus? = null,
    val dockerContainers: List<ContainerInfo> = emptyList(),
    val dockerContainerLogs: String = "",
    val dockerContainerStats: DockerContainerStats? = null,
    val kubeNamespaces: List<KubeNamespaceInfo> = emptyList(),
    val kubePods: List<KubePodInfo> = emptyList(),
    val kubePodLogs: String = "",
    val kubeNodes: List<KubeNodeInfo> = emptyList(),
    val cloudResources: List<CloudResourceItem> = emptyList(),
    val redisResult: RedisCommandResult? = null,
    val dbQueryResult: DatabaseQueryResult? = null,
    val isDbReadOnlyMode: Boolean = true,
    val httpWorkbenchResponse: HttpWorkbenchResponse? = null,
    val webSocketFrames: List<WebSocketFrame> = emptyList(),
    val mqttMessages: List<MqttEventMessage> = emptyList(),
    val coapResponse: CoapResponse? = null,
    val netconfOutput: String = "",
    val netBoxDevice: NetBoxDevice? = null,
    val netBoxDevices: List<NetBoxDevice> = emptyList(),
    val netBoxIpAddresses: List<NetBoxIpAddress> = emptyList(),
    val netBoxPrefixes: List<NetBoxPrefix> = emptyList(),
    val netBoxRacks: List<NetBoxRack> = emptyList(),
    val gitStatus: GitStatusSummary? = null,
    val gitMyersDiff: ConfigDiffResult? = null,
    val scannedAssetPayload: ScannedAssetPayload? = null,
    val itsmIncidents: List<ItsmIncident> = emptyList(),
    val inventoryDevices: List<OperateDeviceEntity> = emptyList(),
    val commandSnippets: List<CommandSnippetEntity> = emptyList(),
    val deviceBackups: List<DeviceConfigBackupEntity> = emptyList(),
    val goldenDiffComparison: BackupDiffComparison? = null,
    val lastOperationStatus: String = "IDLE",
    val activeTerminalSessionId: String? = null,
    val localTerminalSession: `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession? = null,
    val isTerminalConnected: Boolean = false,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null,
    val permissionStatus: `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus = `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus.NOT_REQUIRED,
    val runningStagingServers: Set<String> = emptySet(),
    val activeWorkspaceId: String = "default"
)

@HiltViewModel
class OperateViewModel @Inject constructor(
    private val operateRepository: OperateRepository,
    private val activeSessionRegistry: ActiveSessionRegistry,
    private val credentialVault: CredentialVault,
    private val localNetworkGate: `in`.enterweb.slinger.core.network.LocalNetworkGate,
    private val globalNetworkRoutingManager: `in`.enterweb.slinger.core.network.routing.GlobalNetworkRoutingManager,
    private val workspaceManager: `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
) : ViewModel() {

    val activeSessions: StateFlow<List<ActiveSession>> = activeSessionRegistry.activeSessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(OperateHubUiState())
    val uiState: StateFlow<OperateHubUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            operateRepository.stagingLogsFlow.collect { log ->
                _uiState.value = _uiState.value.copy(
                    stagingLogs = (_uiState.value.stagingLogs + log).takeLast(50)
                )
            }
        }
        viewModelScope.launch {
            operateRepository.activeTransfersFlow.collect { transfers ->
                _uiState.value = _uiState.value.copy(activeTransfers = transfers)
            }
        }
        viewModelScope.launch {
            workspaceManager.activeWorkspaceId.collect { wsId ->
                _uiState.value = _uiState.value.copy(activeWorkspaceId = wsId)
                loadInventoryDevices(wsId)
                loadCommandSnippets(wsId)
            }
        }
        viewModelScope.launch {
            operateRepository.ensureSnippetPresetsLoaded()
        }
        viewModelScope.launch {
            val status = localNetworkGate.checkPermissionStatus()
            _uiState.value = _uiState.value.copy(permissionStatus = status)
        }
    }

    fun getRequiredPermissions(): List<String> = localNetworkGate.getRequiredPermissions()

    fun checkPermissionOnResume() {
        val status = localNetworkGate.checkPermissionStatus()
        _uiState.value = _uiState.value.copy(permissionStatus = status)
    }

    // =========================================================================
    // OPR-01 & OPR-02: SSHv2, Telnet & USB-OTG Serial
    // =========================================================================

    private var terminalJob: kotlinx.coroutines.Job? = null

    fun connectSsh(
        host: String,
        port: Int = 22,
        user: String = "admin",
        pass: String? = null,
        jumpHost: String? = null,
        jumpPort: Int = 22,
        jumpUser: String? = null,
        jumpPass: String? = null
    ) {
        terminalJob?.cancel()
        terminalJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                terminalOutput = _uiState.value.terminalOutput + "\n[*] Initiating SSHv2 connection to $host:$port${if (!jumpHost.isNullOrEmpty()) " via Jump Host $jumpHost" else ""}...\n",
                errorMessage = null
            )
            operateRepository.openSshSession(
                host = host, port = port, username = user, password = pass,
                jumpHost = jumpHost, jumpPort = jumpPort, jumpUsername = jumpUser, jumpPassword = jumpPass
            ).collect { chunk ->
                val sessionId = Regex("""Session ID:\s*([a-zA-Z0-9_\-]+)""").find(chunk)?.groupValues?.get(1)
                _uiState.value = _uiState.value.copy(
                    terminalOutput = _uiState.value.terminalOutput + chunk,
                    isLoading = false,
                    isTerminalConnected = true,
                    activeTerminalSessionId = sessionId ?: _uiState.value.activeTerminalSessionId
                )
            }
            _uiState.value = _uiState.value.copy(isTerminalConnected = false, activeTerminalSessionId = null)
        }
    }

    fun startLocalPortForwarding(localPort: Int, destHost: String, destPort: Int) {
        val sessionId = _uiState.value.activeTerminalSessionId ?: return
        try {
            operateRepository.startLocalPortForwarding(sessionId, localPort, destHost, destPort, viewModelScope)
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(errorMessage = "Port forwarding error: ${e.message}")
        }
    }

    fun startRemotePortForwarding(remotePort: Int, localHost: String, localPort: Int) {
        val sessionId = _uiState.value.activeTerminalSessionId ?: return
        try {
            operateRepository.startRemotePortForwarding(sessionId, remotePort, localHost, localPort, viewModelScope)
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(errorMessage = "Remote forwarding error: ${e.message}")
        }
    }

    fun startSocks5Proxy(localPort: Int) {
        val sessionId = _uiState.value.activeTerminalSessionId ?: return
        try {
            operateRepository.startSocks5Proxy(sessionId, localPort, viewModelScope)
            globalNetworkRoutingManager.setRoutingMode(
                `in`.enterweb.slinger.core.network.routing.RoutingMode.ActiveSshSocks5(localPort, sessionId)
            )
            _uiState.value = _uiState.value.copy(lastOperationStatus = "SOCKS5 Proxy active on 127.0.0.1:$localPort")
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(errorMessage = "SOCKS5 proxy error: ${e.message}")
        }
    }

    fun connectTelnet(host: String, port: Int = 23) {
        terminalJob?.cancel()
        terminalJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                terminalOutput = _uiState.value.terminalOutput + "\n[*] Connecting Telnet socket to $host:$port...\n",
                errorMessage = null
            )
            operateRepository.openTelnetSession(host, port).collect { chunk ->
                val sessionId = Regex("""Session ID:\s*([a-zA-Z0-9_\-]+)""").find(chunk)?.groupValues?.get(1)
                _uiState.value = _uiState.value.copy(
                    terminalOutput = _uiState.value.terminalOutput + chunk,
                    isLoading = false,
                    isTerminalConnected = true,
                    activeTerminalSessionId = sessionId ?: _uiState.value.activeTerminalSessionId
                )
            }
            _uiState.value = _uiState.value.copy(isTerminalConnected = false, activeTerminalSessionId = null)
        }
    }

    fun connectUsbSerial(context: Context, deviceId: Int, baudRate: Int = 9600) {
        terminalJob?.cancel()
        terminalJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                terminalOutput = _uiState.value.terminalOutput + "\n[*] Opening USB-OTG Serial device $deviceId at $baudRate baud...\n",
                errorMessage = null
            )
            val sessionId = "usb-serial-$deviceId"
            _uiState.value = _uiState.value.copy(activeTerminalSessionId = sessionId, isTerminalConnected = true)
            operateRepository.openUsbSerialSession(context, deviceId, baudRate).collect { chunk ->
                _uiState.value = _uiState.value.copy(
                    terminalOutput = _uiState.value.terminalOutput + chunk,
                    isLoading = false
                )
            }
            _uiState.value = _uiState.value.copy(isTerminalConnected = false, activeTerminalSessionId = null)
        }
    }

    fun connectLocalShell(isDarkTheme: Boolean = true) {
        viewModelScope.launch {
            try {
                val session = operateRepository.openLocalShell(isDarkTheme = isDarkTheme)
                _uiState.value = _uiState.value.copy(
                    isTerminalConnected = true,
                    activeTerminalSessionId = "sh-local",
                    localTerminalSession = session,
                    terminalOutput = _uiState.value.terminalOutput + "\n[+] Local Android Shell (/system/bin/sh) started.\n"
                )
                session.onSessionClosed = {
                    _uiState.value = _uiState.value.copy(
                        isTerminalConnected = false,
                        activeTerminalSessionId = null,
                        localTerminalSession = null
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "Failed to open local shell: ${e.message}"
                )
            }
        }
    }

    fun connectSshInteractive(
        host: String,
        port: Int = 22,
        user: String = "admin",
        pass: String? = null,
        isDarkTheme: Boolean = true
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val session = operateRepository.openSshTerminalSession(
                    host = host,
                    port = port,
                    username = user,
                    password = pass,
                    isDarkTheme = isDarkTheme
                )
                _uiState.value = _uiState.value.copy(
                    isTerminalConnected = true,
                    activeTerminalSessionId = "ssh-$host",
                    localTerminalSession = session,
                    isLoading = false
                )
                session.onSessionClosed = {
                    _uiState.value = _uiState.value.copy(
                        isTerminalConnected = false,
                        activeTerminalSessionId = null,
                        localTerminalSession = null
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "SSH interactive connection failed: ${e.message}"
                )
            }
        }
    }

    fun connectTelnetInteractive(
        host: String,
        port: Int = 23,
        isDarkTheme: Boolean = true
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val session = operateRepository.openTelnetTerminalSession(
                    host = host,
                    port = port,
                    isDarkTheme = isDarkTheme,
                    scope = viewModelScope
                )
                _uiState.value = _uiState.value.copy(
                    isTerminalConnected = true,
                    activeTerminalSessionId = "telnet-$host",
                    localTerminalSession = session,
                    isLoading = false
                )
                session.onSessionClosed = {
                    _uiState.value = _uiState.value.copy(
                        isTerminalConnected = false,
                        activeTerminalSessionId = null,
                        localTerminalSession = null
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "Telnet interactive connection failed: ${e.message}"
                )
            }
        }
    }

    fun connectUsbSerialInteractive(
        context: Context,
        deviceId: Int,
        baudRate: Int = 9600,
        isDarkTheme: Boolean = true
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val session = operateRepository.openUsbSerialTerminalSession(
                    context = context,
                    deviceId = deviceId,
                    baudRate = baudRate,
                    isDarkTheme = isDarkTheme,
                    scope = viewModelScope
                )
                _uiState.value = _uiState.value.copy(
                    isTerminalConnected = true,
                    activeTerminalSessionId = "usb-serial-$deviceId",
                    localTerminalSession = session,
                    isLoading = false
                )
                session.onSessionClosed = {
                    _uiState.value = _uiState.value.copy(
                        isTerminalConnected = false,
                        activeTerminalSessionId = null,
                        localTerminalSession = null
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "USB Serial interactive connection failed: ${e.message}"
                )
            }
        }
    }

    fun toggleTftpServer(port: Int = 6969) {
        val key = "tftp-$port"
        viewModelScope.launch {
            if (_uiState.value.runningStagingServers.contains(key)) {
                operateRepository.stopStagingServer(key)
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers - key)
            } else {
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers + key)
                try {
                    operateRepository.startTftpServer(port)
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(
                        runningStagingServers = _uiState.value.runningStagingServers - key,
                        errorMessage = "TFTP server error: ${e.message}"
                    )
                }
            }
        }
    }

    fun toggleHttpServer(port: Int = 8080) {
        val key = "http-$port"
        viewModelScope.launch {
            if (_uiState.value.runningStagingServers.contains(key)) {
                operateRepository.stopStagingServer(key)
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers - key)
            } else {
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers + key)
                try {
                    operateRepository.startHttpStagingServer(port)
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(
                        runningStagingServers = _uiState.value.runningStagingServers - key,
                        errorMessage = "HTTP staging error: ${e.message}"
                    )
                }
            }
        }
    }

    fun toggleFtpServer(port: Int = 2121) {
        val key = "ftp-$port"
        viewModelScope.launch {
            if (_uiState.value.runningStagingServers.contains(key)) {
                operateRepository.stopStagingServer(key)
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers - key)
            } else {
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers + key)
                try {
                    operateRepository.startFtpServer(port)
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(
                        runningStagingServers = _uiState.value.runningStagingServers - key,
                        errorMessage = "FTP staging error: ${e.message}"
                    )
                }
            }
        }
    }

    fun toggleDhcpServer(port: Int = 1067) {
        val key = "dhcp-$port"
        viewModelScope.launch {
            if (_uiState.value.runningStagingServers.contains(key)) {
                operateRepository.stopStagingServer(key)
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers - key)
            } else {
                _uiState.value = _uiState.value.copy(runningStagingServers = _uiState.value.runningStagingServers + key)
                try {
                    operateRepository.startDhcpServer(port)
                } catch (e: Exception) {
                    _uiState.value = _uiState.value.copy(
                        runningStagingServers = _uiState.value.runningStagingServers - key,
                        errorMessage = "DHCP staging error: ${e.message}"
                    )
                }
            }
        }
    }

    fun disconnectTerminal() {
        _uiState.value.localTerminalSession?.close()
        val sessionId = _uiState.value.activeTerminalSessionId
        if (sessionId != null) {
            operateRepository.closeTerminalSession(sessionId)
        }
        globalNetworkRoutingManager.setRoutingMode(`in`.enterweb.slinger.core.network.routing.RoutingMode.Direct)
        terminalJob?.cancel()
        terminalJob = null
        _uiState.value = _uiState.value.copy(
            isTerminalConnected = false,
            activeTerminalSessionId = null,
            localTerminalSession = null,
            terminalOutput = _uiState.value.terminalOutput + "\n[!] Session disconnected.\n"
        )
    }

    fun sendTerminalInput(text: String) {
        val sessionId = _uiState.value.activeTerminalSessionId ?: return
        viewModelScope.launch {
            when {
                sessionId.startsWith("ssh-") -> {
                    operateRepository.sendSshInput(sessionId, text + "\r\n")
                }
                sessionId.startsWith("telnet-") -> {
                    operateRepository.sendTelnetInput(sessionId, text + "\r\n")
                }
                sessionId.startsWith("usb-serial-") -> {
                    operateRepository.sendUsbSerialInput(sessionId, (text + "\r\n").toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    fun sendSpecialKey(key: String) {
        val sessionId = _uiState.value.activeTerminalSessionId
        viewModelScope.launch {
            when (key.uppercase()) {
                "ESC" -> sendRawKeySequence("\u001B")
                "TAB" -> sendRawKeySequence("\t")
                "CTRL-C" -> sendRawKeySequence("\u0003")
                "CTRL-Z" -> sendRawKeySequence("\u001A")
                "↑" -> sendRawKeySequence("\u001B[A")
                "↓" -> sendRawKeySequence("\u001B[B")
                "←" -> sendRawKeySequence("\u001B[D")
                "→" -> sendRawKeySequence("\u001B[C")
                "BREAK" -> {
                    operateRepository.sendRommonBreak(sessionId)
                    _uiState.value = _uiState.value.copy(
                        terminalOutput = _uiState.value.terminalOutput + "\n[+] 250ms Cisco ROMMON BREAK signal sent.\n"
                    )
                }
                else -> sendRawKeySequence(key)
            }
        }
    }

    private suspend fun sendRawKeySequence(sequence: String) {
        val sessionId = _uiState.value.activeTerminalSessionId ?: return
        when {
            sessionId.startsWith("ssh-") -> operateRepository.sendSshInput(sessionId, sequence)
            sessionId.startsWith("telnet-") -> operateRepository.sendTelnetInput(sessionId, sequence)
            sessionId.startsWith("usb-serial-") -> operateRepository.sendUsbSerialInput(sessionId, sequence.toByteArray(Charsets.UTF_8))
        }
    }

    fun clearTerminal() {
        _uiState.value = _uiState.value.copy(terminalOutput = "")
    }

    fun startSshTerminalSession(host: String, port: Int = 22, user: String = "admin", pass: String? = null) {
        connectSsh(host, port, user, pass)
    }

    fun executeOneShotCiscoCommand(host: String, user: String = "admin", pass: String? = null, command: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val output = operateRepository.executeSshCommand(host, 22, user, pass, command)
            val parsedBrief = if (command.contains("show ip int", ignoreCase = true)) {
                operateRepository.parseShowIpInterfaceBrief(output)
            } else emptyList()

            _uiState.value = _uiState.value.copy(
                terminalOutput = output,
                ciscoInterfaces = parsedBrief,
                isLoading = false
            )
        }
    }

    fun enumerateUsbSerial(context: Context) {
        val devices = operateRepository.listUsbSerialDevices(context)
        _uiState.value = _uiState.value.copy(usbDevices = devices)
    }

    fun triggerCiscoRommonBreak(sessionId: String? = null) {
        viewModelScope.launch {
            operateRepository.sendRommonBreak(sessionId)
            _uiState.value = _uiState.value.copy(
                terminalOutput = _uiState.value.terminalOutput + "\n[+] 250ms Cisco ROMMON BREAK signal sent."
            )
        }
    }

    // =========================================================================
    // OPR-03: Batch Automation
    // =========================================================================

    fun previewBatchDiff(original: String, template: String, vars: Map<String, String>) {
        val rendered = operateRepository.renderJinja(template, vars)
        val diff = operateRepository.computeMyersDiff(original, rendered)
        _uiState.value = _uiState.value.copy(batchDiff = diff)
    }

    fun executeBatchPush(targets: List<BatchHostTarget>, template: String, vars: Map<String, String>) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val results = operateRepository.executeBatchPush(targets, template, vars)
            _uiState.value = _uiState.value.copy(
                batchResults = results,
                isLoading = false,
                lastOperationStatus = "Batch Push Completed (${results.count { it.isSuccess }}/${results.size} successful)"
            )
        }
    }

    // =========================================================================
    // OPR-04 & OPR-05: MikroTik & VNC
    // =========================================================================

    fun queryRouterOs(host: String, user: String = "admin", pass: String = "") {
        queryRouterOsFull(host, 8728, user, pass)
    }

    fun queryRouterOsFull(host: String, port: Int = 8728, user: String = "admin", pass: String = "") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.queryRouterOsResources(host, port, user, pass)
                val ifaces = operateRepository.queryRouterOsInterfaces(host, port, user, pass)
                val ips = operateRepository.queryRouterOsIpAddresses(host, port, user, pass)
                val routes = operateRepository.queryRouterOsRoutes(host, port, user, pass)
                val bgp = operateRepository.queryRouterOsBgpPeers(host, port, user, pass)
                val dhcp = operateRepository.queryRouterOsDhcpLeases(host, port, user, pass)
                val wifi = operateRepository.queryRouterOsWifiClients(host, port, user, pass)
                val fw = operateRepository.queryRouterOsFirewallRules(host, port, user, pass)

                _uiState.value = _uiState.value.copy(
                    routerOsResources = res,
                    routerOsInterfaces = ifaces,
                    routerOsIpAddresses = ips,
                    routerOsRoutes = routes,
                    routerOsBgpPeers = bgp,
                    routerOsDhcpLeases = dhcp,
                    routerOsWifiClients = wifi,
                    routerOsFirewallRules = fw,
                    isLoading = false,
                    lastOperationStatus = "RouterOS Connected (${res.boardName} v${res.version})"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "RouterOS API Error: ${e.message}"
                )
            }
        }
    }

    fun queryRouterOsRest(host: String, endpoint: String, user: String, pass: String, useHttps: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val resp = operateRepository.queryRouterOsRest(host, endpoint, user, pass, useHttps)
                _uiState.value = _uiState.value.copy(lastOperationStatus = "REST Response (${resp.length} bytes)", isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "RouterOS REST Error: ${e.message}")
            }
        }
    }

    fun listenMndpNeighbors() {
        viewModelScope.launch {
            operateRepository.listenMndpNeighbors().collect { neighbor ->
                val current = _uiState.value.mndpNeighbors.filterNot { it.macAddress == neighbor.macAddress }
                _uiState.value = _uiState.value.copy(mndpNeighbors = current + neighbor)
            }
        }
    }

    fun connectVnc(host: String, port: Int = 5900, pass: String? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            try {
                val info = operateRepository.connectVnc(host, port, pass)
                _uiState.value = _uiState.value.copy(vncServerInfo = info, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = e.message)
            }
        }
    }

    fun connectRdp(config: `in`.enterweb.slinger.core.network.rdp.RdpSessionConfig) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            operateRepository.connectRdpSession(config).collect { update ->
                _uiState.value = _uiState.value.copy(
                    rdpFrameUpdate = update,
                    isLoading = false
                )
            }
        }
    }

    // =========================================================================
    // OPR-06, 07 & 08: Unified File Manager, Staging Servers & WoL
    // =========================================================================

    fun browseDirectory(
        protocol: String,
        host: String,
        port: Int,
        user: String,
        pass: String? = null,
        path: String = "/",
        shareName: String = "",
        domain: String = "",
        authHeader: String? = null,
        useFtps: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val files = when (protocol.uppercase()) {
                    "SFTP" -> operateRepository.listSftpDirectory(host, port, user, pass, remotePath = path)
                    "SMB", "SMB3" -> operateRepository.listSmbDirectory(host, shareName, domain, user, pass ?: "", path)
                    "FTP", "FTPS" -> operateRepository.listFtpDirectory(host, port, user, pass ?: "", path, useFtps = useFtps)
                    "WEBDAV" -> operateRepository.listWebDavDirectory(host, authHeader)
                    "LOCAL" -> operateRepository.listLocalFiles(path)
                    else -> emptyList()
                }
                _uiState.value = _uiState.value.copy(
                    fileEntries = files,
                    isLoading = false,
                    lastOperationStatus = "Loaded ${files.size} items via $protocol"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "$protocol error: ${e.message}"
                )
            }
        }
    }

    fun openTextEditor(
        protocol: String,
        host: String,
        port: Int,
        user: String,
        pass: String? = null,
        path: String,
        shareName: String = "",
        domain: String = "",
        authHeader: String? = null
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val text = when (protocol.uppercase()) {
                    "SFTP" -> operateRepository.readSftpTextFile(host, port, user, pass, remotePath = path)
                    "SMB", "SMB3" -> operateRepository.readSmbTextFile(host, shareName, domain, user, pass ?: "", path)
                    "FTP", "FTPS" -> operateRepository.readFtpTextFile(host, port, user, pass ?: "", path)
                    "WEBDAV" -> operateRepository.readWebDavTextFile(host, authHeader)
                    "LOCAL" -> operateRepository.readLocalTextFile(path)
                    else -> ""
                }
                _uiState.value = _uiState.value.copy(
                    editingFileContent = text,
                    editingFilePath = path,
                    isLoading = false
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "Failed to open $path: ${e.message}"
                )
            }
        }
    }

    fun saveTextEditor(
        protocol: String,
        host: String,
        port: Int,
        user: String,
        pass: String? = null,
        path: String,
        content: String,
        shareName: String = "",
        domain: String = "",
        authHeader: String? = null
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val isSuccess = when (protocol.uppercase()) {
                    "SFTP" -> operateRepository.writeSftpTextFile(host, port, user, pass, remotePath = path, content = content)
                    "SMB", "SMB3" -> operateRepository.writeSmbTextFile(host, shareName, domain, user, pass ?: "", path, content)
                    "FTP", "FTPS" -> operateRepository.writeFtpTextFile(host, port, user, pass ?: "", path, content)
                    "WEBDAV" -> operateRepository.writeWebDavTextFile(host, content, authHeader)
                    "LOCAL" -> operateRepository.writeLocalTextFile(path, content)
                    else -> false
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (isSuccess) "Saved $path" else "Failed to save $path",
                    errorMessage = if (!isSuccess) "Failed to save $path" else null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Save error: ${e.message}")
            }
        }
    }

    fun closeTextEditor() {
        _uiState.value = _uiState.value.copy(editingFileContent = null, editingFilePath = null)
    }

    fun deleteFile(
        protocol: String,
        host: String,
        port: Int,
        user: String,
        pass: String? = null,
        path: String,
        isDir: Boolean = false,
        shareName: String = "",
        domain: String = "",
        authHeader: String? = null
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = when (protocol.uppercase()) {
                    "SFTP" -> operateRepository.deleteSftpFile(host, port, user, pass, path, isDir)
                    "SMB", "SMB3" -> operateRepository.deleteSmbFile(host, shareName, domain, user, pass ?: "", path)
                    "FTP", "FTPS" -> operateRepository.deleteFtpFile(host, port, user, pass ?: "", path)
                    "WEBDAV" -> operateRepository.deleteWebDavFile(host, authHeader)
                    else -> false
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Deleted $path" else "Delete failed: $path",
                    fileEntries = _uiState.value.fileEntries.filterNot { it.path == path }
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Delete error: ${e.message}")
            }
        }
    }

    fun cancelFileTransfer(jobId: String) {
        operateRepository.cancelTransfer(jobId)
    }

    fun listSftp(host: String, user: String, pass: String, path: String = "/") {
        browseDirectory("SFTP", host, 22, user, pass, path)
    }

    fun dispatchWakeOnLan(mac: String, broadcastIp: String = "255.255.255.255", port: Int = 9) {
        viewModelScope.launch {
            val result = operateRepository.sendWakeOnLan(
                WolProfile(
                    id = "wol-${System.currentTimeMillis()}",
                    name = "Quick WoL",
                    macAddress = mac,
                    broadcastIp = broadcastIp,
                    port = port
                )
            )
            _uiState.value = _uiState.value.copy(
                lastOperationStatus = result.details,
                errorMessage = if (!result.isSuccess) result.details else null
            )
        }
    }

    // =========================================================================
    // OPR-09: Active Directory Suite
    // =========================================================================

    fun discoverAdDomain(host: String, port: Int = 636, bindDn: String, bindPass: String, useSsl: Boolean = true, useStartTls: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val conn = operateRepository.createLdapConnection(host, port, bindDn, bindPass, useSsl, useStartTls)
                val domainInfo = operateRepository.discoverDomainInfo(conn)
                val ous = operateRepository.browseOUs(conn, domainInfo.defaultNamingContext)
                conn.close()
                _uiState.value = _uiState.value.copy(
                    adDomainInfo = domainInfo,
                    adOus = ous,
                    isLoading = false,
                    lastOperationStatus = "Domain Discovered: ${domainInfo.defaultNamingContext}"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "AD Discovery Error: ${e.message}")
            }
        }
    }

    fun searchAdPaged(
        host: String,
        port: Int = 636,
        bindDn: String,
        bindPass: String,
        baseDn: String,
        category: AdObjectCategory = AdObjectCategory.USER,
        query: String = "*",
        useSsl: Boolean = true,
        useStartTls: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val conn = operateRepository.createLdapConnection(host, port, bindDn, bindPass, useSsl, useStartTls)
                val paged = operateRepository.searchObjectsPaged(conn, baseDn, category, query)
                val users = operateRepository.searchUsers(conn, baseDn, query)
                conn.close()
                _uiState.value = _uiState.value.copy(
                    adPagedObjects = paged.objects,
                    adUsers = users,
                    isLoading = false,
                    lastOperationStatus = "Found ${paged.objects.size} objects in $baseDn"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "AD Search Error: ${e.message}")
            }
        }
    }

    fun unlockAdAccount(host: String, port: Int = 636, bindDn: String, bindPass: String, userDn: String, sam: String, useSsl: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val conn = operateRepository.createLdapConnection(host, port, bindDn, bindPass, useSsl)
                val ok = operateRepository.unlockAccount(conn, userDn, sam)
                conn.close()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Account $sam Unlocked" else "Unlock rejected",
                    errorMessage = if (!ok) "Unlock operation cancelled or rejected" else null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Unlock error: ${e.message}")
            }
        }
    }

    fun toggleAdAccountEnabled(host: String, port: Int = 636, bindDn: String, bindPass: String, userDn: String, sam: String, enabled: Boolean, useSsl: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val conn = operateRepository.createLdapConnection(host, port, bindDn, bindPass, useSsl)
                val ok = operateRepository.setUserEnabled(conn, userDn, sam, enabled)
                conn.close()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Account $sam ${if (enabled) "Enabled" else "Disabled"}" else "Mutation rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Account toggle error: ${e.message}")
            }
        }
    }

    fun resetAdPassword(host: String, port: Int = 636, bindDn: String, bindPass: String, userDn: String, sam: String, newPass: String, useSsl: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val conn = operateRepository.createLdapConnection(host, port, bindDn, bindPass, useSsl)
                val ok = operateRepository.resetPassword(conn, userDn, sam, newPass, useSsl)
                conn.close()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Password reset for $sam" else "Password reset rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Password reset error: ${e.message}")
            }
        }
    }

    fun revealSecret(id: String, secret: String) {
        _uiState.value = _uiState.value.copy(
            revealedSecrets = _uiState.value.revealedSecrets + (id to secret)
        )
    }

    fun exportAdLdif(): String {
        return operateRepository.exportToLdif(_uiState.value.adPagedObjects)
    }

    fun searchAdUsers(host: String, bindDn: String, bindPass: String, baseDn: String, query: String = "*") {
        searchAdPaged(host, 636, bindDn, bindPass, baseDn, AdObjectCategory.USER, query)
    }

    // =========================================================================
    // OPR-10 & 11: Server Admin & SNMP
    // =========================================================================

    fun queryWinRmServices(host: String, port: Int = 5985, user: String, pass: String, useHttps: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val svcs = operateRepository.listWindowsServices(host, port, user, pass, useHttps)
                _uiState.value = _uiState.value.copy(
                    windowsServices = svcs,
                    isLoading = false,
                    lastOperationStatus = "Loaded ${svcs.size} Windows services"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "WinRM Services Error: ${e.message}")
            }
        }
    }

    fun controlWinRmService(host: String, port: Int = 5985, user: String, pass: String, serviceName: String, action: String, useHttps: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.controlWindowsService(host, port, user, pass, serviceName, action, useHttps)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Windows Service $serviceName: $action completed" else "Action rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "WinRM Mutation Error: ${e.message}")
            }
        }
    }

    fun queryWinRmEventLogs(host: String, port: Int = 5985, user: String, pass: String, logName: String = "System", maxEvents: Int = 50, level: String? = null, useHttps: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val logs = operateRepository.queryWindowsEventLogs(host, port, user, pass, logName, maxEvents, level, useHttps)
                _uiState.value = _uiState.value.copy(
                    windowsEventLogs = logs,
                    isLoading = false,
                    lastOperationStatus = "Loaded ${logs.size} $logName event logs"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "WinRM Event Log Error: ${e.message}")
            }
        }
    }

    fun queryLinuxSystemd(host: String, port: Int = 22, user: String = "root", pass: String? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val units = operateRepository.listSystemdUnits(host, port, user, pass)
                _uiState.value = _uiState.value.copy(
                    systemdUnits = units,
                    isLoading = false,
                    lastOperationStatus = "Loaded ${units.size} systemd units"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "systemd Error: ${e.message}")
            }
        }
    }

    fun controlLinuxSystemd(host: String, port: Int = 22, user: String = "root", pass: String? = null, unitName: String, action: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.controlSystemdUnit(host, port, user, pass, unitName, action)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "systemctl $action $unitName completed" else "Action rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "systemctl Error: ${e.message}")
            }
        }
    }

    fun queryLinuxTelemetry(host: String, port: Int = 22, user: String = "root", pass: String? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val telem = operateRepository.getLinuxSystemTelemetry(host, port, user, pass)
                _uiState.value = _uiState.value.copy(
                    linuxTelemetry = telem,
                    isLoading = false,
                    lastOperationStatus = "Linux Telemetry: ${telem.uptime}"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Linux Telemetry Error: ${e.message}")
            }
        }
    }

    fun auditSwitchPortMatrix(host: String = "127.0.0.1", port: Int = 161, community: String = "public") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val matrix = operateRepository.auditSwitchPortMatrix(host, port, SnmpCredentials(community = community))
                _uiState.value = _uiState.value.copy(
                    switchPortMatrix = matrix,
                    isLoading = false,
                    lastOperationStatus = "Audited ${matrix.size} switch ports via SNMP"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "SNMP Switch Port Error: ${e.message}")
            }
        }
    }

    fun setSnmpVariable(host: String, port: Int = 161, oid: String, value: String, syntax: String = "OCTET_STRING", community: String = "public") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.setSnmpVariable(host, port, oid, value, syntax, SnmpCredentials(community = community))
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "SNMP SET $oid succeeded" else "SNMP SET rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "SNMP SET Error: ${e.message}")
            }
        }
    }

    fun exportSwitchPortMatrixCsv(): String {
        return operateRepository.exportSwitchPortMatrixToCsv(_uiState.value.switchPortMatrix)
    }

    fun auditSwitchPort(portName: String, targetHost: String = "127.0.0.1", community: String = "public") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val audit = operateRepository.auditPort(portName, targetHost, community)
                _uiState.value = _uiState.value.copy(switchPortAudit = audit, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    fun parseLinuxSockets(ssOutput: String) {
        val sockets = operateRepository.parseSsSocketTable(ssOutput)
        _uiState.value = _uiState.value.copy(linuxSockets = sockets)
    }

    // =========================================================================
    // OPR-12, 13, 14: BMC, Hypervisors, Cloud, DB & Cisco UC
    // =========================================================================

    fun queryRedfishThermals(host: String = "127.0.0.1", port: Int = 443, user: String = "root", pass: String = "", useHttps: Boolean = true) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val therm = operateRepository.getRedfishThermals(host, port, user, pass, useHttps)
                _uiState.value = _uiState.value.copy(redfishThermals = therm, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Redfish Error: ${e.message}")
            }
        }
    }

    fun controlBmcPower(host: String, port: Int = 443, user: String, pass: String, action: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.controlBmcPower(host, port, user, pass, action)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "BMC Power Action ($action) Sent" else "Action Rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "BMC Action Error: ${e.message}")
            }
        }
    }

    fun setBmcPxeBoot(host: String, port: Int = 443, user: String, pass: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.setBmcPxeBoot(host, port, user, pass)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "PXE One-Time Boot Armed" else "Action Rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "BMC PXE Error: ${e.message}")
            }
        }
    }

    fun queryIpmiChassisStatus(host: String, port: Int = 623) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val status = operateRepository.queryIpmiChassisStatus(host, port)
                _uiState.value = _uiState.value.copy(
                    ipmiStatus = status,
                    isLoading = false,
                    lastOperationStatus = "IPMI: ${status.lastPowerEvent}"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "IPMI Error: ${e.message}")
            }
        }
    }

    fun queryProxmoxVms(host: String, port: Int = 8006, node: String = "pve", token: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val vms = operateRepository.getProxmoxVms(host, port, node, token)
                _uiState.value = _uiState.value.copy(
                    hypervisorVms = vms,
                    isLoading = false,
                    lastOperationStatus = "Loaded ${vms.size} Proxmox VMs"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Proxmox Error: ${e.message}")
            }
        }
    }

    fun controlProxmoxVm(host: String, port: Int = 8006, node: String = "pve", vmId: String, isLxc: Boolean, action: String, token: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.controlProxmoxVm(host, port, node, vmId, isLxc, action, token)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Proxmox $action $vmId dispatched" else "Action rejected"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Proxmox Action Error: ${e.message}")
            }
        }
    }

    fun queryVmwareVms(host: String, port: Int = 443, sessionToken: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val vms = operateRepository.getVmwareVms(host, port, sessionToken)
                _uiState.value = _uiState.value.copy(
                    hypervisorVms = vms,
                    isLoading = false,
                    lastOperationStatus = "Loaded ${vms.size} VMware VMs"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "VMware Error: ${e.message}")
            }
        }
    }

    fun queryCucmStatus(host: String = "", port: Int = 8443, user: String = "", pass: String = "") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val status = operateRepository.queryCucmAxlStatus(host, port, user, pass)
                _uiState.value = _uiState.value.copy(
                    cucmStatus = status,
                    isLoading = false,
                    lastOperationStatus = if (status.isConfigured) "CUCM Connected (${status.registeredPhones} phones)" else "CUCM Not Configured"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "CUCM Error: ${e.message}")
            }
        }
    }

    fun runRedisCommand(host: String, port: Int = 6379, command: String, vararg args: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val dbRes = operateRepository.executeRedisCommandGuarded(
                    host = host,
                    port = port,
                    password = null,
                    command = command,
                    args = args,
                    useTls = false
                )
                val output = if (dbRes.isSuccess) {
                    dbRes.rows.flatten().joinToString("\n").ifBlank { dbRes.rawOutput }
                } else {
                    dbRes.errorMessage ?: dbRes.rawOutput
                }
                val res = `in`.enterweb.slinger.feature.operate.engine.RedisCommandResult(
                    isSuccess = dbRes.isSuccess,
                    output = output
                )
                _uiState.value = _uiState.value.copy(redisResult = res, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    // =========================================================================
    // OPR-15, 16, 17: NetBox, NetDevOps, ITSM
    // =========================================================================

    fun queryNetBoxDevice(deviceName: String, url: String = "https://netbox.local", token: String = "") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val dev = operateRepository.getNetBoxDevice(deviceName, url, token)
                _uiState.value = _uiState.value.copy(netBoxDevice = dev, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    fun generateWol(mac: String): ByteArray = operateRepository.generateWolPacket(mac)

    fun refresh() {
        _uiState.value = _uiState.value.copy(
            isRefreshing = true,
            errorMessage = null,
            lastRefreshedAt = System.currentTimeMillis()
        )
        _uiState.value = _uiState.value.copy(isRefreshing = false)
    }

    // =========================================================================
    // Docker Engine REST API
    // =========================================================================

    fun fetchDockerContainers(host: String = "127.0.0.1", port: Int = 2375, useHttps: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val containers = operateRepository.listDockerContainers(host, port)
                _uiState.value = _uiState.value.copy(
                    dockerContainers = containers,
                    isLoading = false,
                    lastOperationStatus = "Loaded ${containers.size} Docker containers"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Docker error: ${e.message}")
            }
        }
    }

    fun fetchDockerContainerLogs(host: String = "127.0.0.1", port: Int = 2375, containerId: String, tail: Int = 100, useHttps: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val logs = operateRepository.getDockerContainerLogs(host, port, containerId, tail, useHttps)
                _uiState.value = _uiState.value.copy(dockerContainerLogs = logs, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Docker logs error: ${e.message}")
            }
        }
    }

    fun fetchDockerContainerStats(host: String = "127.0.0.1", port: Int = 2375, containerId: String, useHttps: Boolean = false) {
        viewModelScope.launch {
            try {
                val stats = operateRepository.getDockerContainerStats(host, port, containerId, useHttps)
                _uiState.value = _uiState.value.copy(dockerContainerStats = stats)
            } catch (_: Exception) {}
        }
    }

    fun controlDockerContainer(host: String = "127.0.0.1", port: Int = 2375, containerId: String, containerName: String, action: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.controlDockerContainer(host, port, containerId, containerName, action)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Docker $action $containerName succeeded" else "Action rejected"
                )
                if (ok) fetchDockerContainers(host, port)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Docker action error: ${e.message}")
            }
        }
    }

    // =========================================================================
    // Kubernetes API
    // =========================================================================

    fun parseKubeconfig(content: String): ParsedKubeconfig = operateRepository.parseKubeconfig(content)

    fun fetchKubeNamespaces(serverUrl: String, token: String?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ns = operateRepository.getKubeNamespaces(serverUrl, token)
                _uiState.value = _uiState.value.copy(kubeNamespaces = ns, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "K8s error: ${e.message}")
            }
        }
    }

    fun fetchKubePods(serverUrl: String, token: String?, namespace: String = "default") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val pods = operateRepository.getKubePods(serverUrl, token, namespace)
                _uiState.value = _uiState.value.copy(kubePods = pods, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "K8s Pods error: ${e.message}")
            }
        }
    }

    fun fetchKubePodLogs(serverUrl: String, token: String?, namespace: String, podName: String, tail: Int = 100) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val logs = operateRepository.getKubePodLogs(serverUrl, token, namespace, podName, tail)
                _uiState.value = _uiState.value.copy(kubePodLogs = logs, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "K8s Log error: ${e.message}")
            }
        }
    }

    fun fetchKubeNodes(serverUrl: String, token: String?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val nodes = operateRepository.getKubeNodes(serverUrl, token)
                _uiState.value = _uiState.value.copy(kubeNodes = nodes, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "K8s Nodes error: ${e.message}")
            }
        }
    }

    // =========================================================================
    // Cloud Quick-Ops: AWS, Azure, Cloudflare
    // =========================================================================

    fun queryAwsEc2(accessKey: String, secretKey: String, region: String = "us-east-1") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.queryAwsEc2Status(accessKey, secretKey, region)
                _uiState.value = _uiState.value.copy(cloudResources = res, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "AWS Error: ${e.message}")
            }
        }
    }

    fun queryAzureVms(tenantId: String, clientId: String, clientSecret: String, subscriptionId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.queryAzureVms(tenantId, clientId, clientSecret, subscriptionId)
                _uiState.value = _uiState.value.copy(cloudResources = res, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Azure Error: ${e.message}")
            }
        }
    }

    fun queryCloudflareZones(apiToken: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.queryCloudflareZones(apiToken)
                _uiState.value = _uiState.value.copy(cloudResources = res, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Cloudflare Error: ${e.message}")
            }
        }
    }

    // =========================================================================
    // Database Quick-Admin
    // =========================================================================

    fun setDbReadOnlyMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isDbReadOnlyMode = enabled)
    }

    fun executePostgreSqlQuery(host: String, port: Int = 5432, user: String, pass: String, database: String, sql: String, useSsl: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.executePostgreSqlQuery(host, port, user, pass, database, sql, _uiState.value.isDbReadOnlyMode, useSsl)
                _uiState.value = _uiState.value.copy(dbQueryResult = res, isLoading = false, errorMessage = if (!res.isSuccess) res.errorMessage else null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Postgres Error: ${e.message}")
            }
        }
    }

    fun queryPostgreSqlCatalog(host: String, port: Int = 5432, user: String, pass: String, database: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.queryPostgreSqlCatalog(host, port, user, pass, database)
                _uiState.value = _uiState.value.copy(dbQueryResult = res, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Catalog Error: ${e.message}")
            }
        }
    }

    fun queryPostgreSqlActiveLocks(host: String, port: Int = 5432, user: String, pass: String, database: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.queryPostgreSqlActiveLocks(host, port, user, pass, database)
                _uiState.value = _uiState.value.copy(dbQueryResult = res, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Locks Error: ${e.message}")
            }
        }
    }

    fun executeMySqlQuery(host: String, port: Int = 3306, user: String, pass: String, database: String, sql: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.executeMySqlQuery(host, port, user, pass, database, sql, _uiState.value.isDbReadOnlyMode)
                _uiState.value = _uiState.value.copy(dbQueryResult = res, isLoading = false, errorMessage = if (!res.isSuccess) res.errorMessage else null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "MySQL Error: ${e.message}")
            }
        }
    }

    fun executeRedisCommand(host: String, port: Int = 6379, pass: String? = null, command: String, vararg args: String, useTls: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.executeRedisCommandGuarded(host, port, pass, command, *args, useTls = useTls, readOnlyMode = _uiState.value.isDbReadOnlyMode)
                _uiState.value = _uiState.value.copy(dbQueryResult = res, isLoading = false, errorMessage = if (!res.isSuccess) res.errorMessage else null)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Redis Error: ${e.message}")
            }
        }
    }

    fun exportDatabaseCsv(): String {
        val res = _uiState.value.dbQueryResult ?: return ""
        return operateRepository.exportDatabaseToCsv(res.columns, res.rows)
    }

    fun exportDatabaseJson(): String {
        val res = _uiState.value.dbQueryResult ?: return ""
        return operateRepository.exportDatabaseToJson(res.columns, res.rows)
    }

    // =========================================================================
    // NetDevOps Workbench: HTTP, WebSocket, MQTT, CoAP, NETCONF
    // =========================================================================

    fun executeHttpRequest(method: String, url: String, headers: Map<String, String> = emptyMap(), body: String? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val resp = operateRepository.executeHttpRequest(method, url, headers, body)
                _uiState.value = _uiState.value.copy(httpWorkbenchResponse = resp, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "HTTP Error: ${e.message}")
            }
        }
    }

    private var webSocketJob: kotlinx.coroutines.Job? = null
    fun connectWebSocket(url: String) {
        webSocketJob?.cancel()
        webSocketJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(webSocketFrames = emptyList())
            operateRepository.connectWebSocket(url).collect { frame ->
                _uiState.value = _uiState.value.copy(
                    webSocketFrames = (_uiState.value.webSocketFrames + frame).takeLast(50)
                )
            }
        }
    }

    private var mqttJob: kotlinx.coroutines.Job? = null
    fun subscribeMqtt(brokerUrl: String, topic: String, user: String? = null, pass: String? = null) {
        mqttJob?.cancel()
        mqttJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(mqttMessages = emptyList())
            operateRepository.subscribeMqtt(brokerUrl, topic, user, pass).collect { msg ->
                _uiState.value = _uiState.value.copy(
                    mqttMessages = (_uiState.value.mqttMessages + msg).takeLast(50)
                )
            }
        }
    }

    fun publishMqtt(brokerUrl: String, topic: String, payload: String, qos: Int = 1, retained: Boolean = false, user: String? = null, pass: String? = null) {
        viewModelScope.launch {
            try {
                val ok = operateRepository.publishMqttMessage(brokerUrl, topic, payload, qos, retained, user, pass)
                _uiState.value = _uiState.value.copy(
                    lastOperationStatus = if (ok) "MQTT Message Published to $topic" else "MQTT Publish Failed"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = "MQTT Publish Error: ${e.message}")
            }
        }
    }

    fun executeCoap(host: String, port: Int = 5683, method: CoapMethod = CoapMethod.GET, path: String = ".well-known/core", payload: String? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val res = operateRepository.executeCoapRequest(host, port, method, path, payload)
                _uiState.value = _uiState.value.copy(coapResponse = res, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "CoAP Error: ${e.message}")
            }
        }
    }

    fun executeNetconf(host: String, port: Int = 830, user: String, pass: String, xmlRpc: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val out = operateRepository.executeNetconfRpc(host, port, user, pass, xmlRpc)
                _uiState.value = _uiState.value.copy(netconfOutput = out, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "NETCONF Error: ${e.message}")
            }
        }
    }

    // =========================================================================
    // NetBox & Git Config Vault
    // =========================================================================

    fun fetchNetBoxDevices(url: String, token: String, query: String = "") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val devs = operateRepository.getNetBoxDevices(url, token, query)
                _uiState.value = _uiState.value.copy(netBoxDevices = devs, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "NetBox Error: ${e.message}")
            }
        }
    }

    fun fetchNetBoxIpAddresses(url: String, token: String, query: String = "") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ips = operateRepository.getNetBoxIpAddresses(url, token, query)
                _uiState.value = _uiState.value.copy(netBoxIpAddresses = ips, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "NetBox IPAM Error: ${e.message}")
            }
        }
    }

    fun fetchNetBoxPrefixes(url: String, token: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val prefixes = operateRepository.getNetBoxPrefixes(url, token)
                _uiState.value = _uiState.value.copy(netBoxPrefixes = prefixes, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "NetBox Prefixes Error: ${e.message}")
            }
        }
    }

    fun fetchNetBoxRacks(url: String, token: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val racks = operateRepository.getNetBoxRacks(url, token)
                _uiState.value = _uiState.value.copy(netBoxRacks = racks, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "NetBox Racks Error: ${e.message}")
            }
        }
    }

    fun cloneOrPullGitRepo(remoteUrl: String, user: String, token: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.cloneOrInitGitRepo(remoteUrl, user, token)
                val status = operateRepository.getGitStatus()
                _uiState.value = _uiState.value.copy(
                    gitStatus = status,
                    isLoading = false,
                    lastOperationStatus = if (ok) "Git Vault Synced" else "Git Sync Failed"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Git Error: ${e.message}")
            }
        }
    }

    fun commitAndPushConfig(fileName: String, content: String, message: String, user: String = "", token: String = "", remoteUrl: String = "") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.commitAndPushConfig(fileName, content, message, username = user, token = token, remoteUrl = remoteUrl)
                val status = operateRepository.getGitStatus()
                _uiState.value = _uiState.value.copy(
                    gitStatus = status,
                    isLoading = false,
                    lastOperationStatus = if (ok) "Config Committed & Pushed to Git" else "Commit Failed"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Git Commit Error: ${e.message}")
            }
        }
    }

    // =========================================================================
    // DCIM Asset Scanner & ITSM Console
    // =========================================================================

    fun processScannedBarcode(raw: String) {
        val payload = operateRepository.parseScannedBarcode(raw)
        _uiState.value = _uiState.value.copy(scannedAssetPayload = payload)
    }

    fun writeNfcTag(tag: android.nfc.Tag, assetPayload: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.writeNdefTagPayload(tag, assetPayload)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "NFC Tag Programmed Successfully" else "NFC Write Failed"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "NFC Write Error: ${e.message}")
            }
        }
    }

    fun fetchPagerDutyIncidents(apiToken: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val incs = operateRepository.getPagerDutyIncidents(apiToken)
                _uiState.value = _uiState.value.copy(itsmIncidents = incs, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "PagerDuty Error: ${e.message}")
            }
        }
    }

    fun ackPagerDutyIncident(incidentId: String, apiToken: String, fromEmail: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val ok = operateRepository.acknowledgePagerDutyIncident(incidentId, apiToken, fromEmail)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    lastOperationStatus = if (ok) "Incident #$incidentId Acknowledged" else "Action Rejected"
                )
                if (ok) fetchPagerDutyIncidents(apiToken)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Ack Error: ${e.message}")
            }
        }
    }

    fun fetchJiraIncidents(jiraUrl: String, user: String, token: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val incs = operateRepository.getJiraIncidents(jiraUrl, user, token)
                _uiState.value = _uiState.value.copy(itsmIncidents = incs, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Jira SM Error: ${e.message}")
            }
        }
    }

    fun fetchServiceNowIncidents(instanceUrl: String, user: String, pass: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val incs = operateRepository.getServiceNowIncidents(instanceUrl, user, pass)
                _uiState.value = _uiState.value.copy(itsmIncidents = incs, isLoading = false)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "ServiceNow Error: ${e.message}")
            }
        }
    }

    // =========================================================================
    // Gap-Fill 1: Central Host & Device Directory (OperateInventory)
    // =========================================================================

    fun loadInventoryDevices(workspaceId: String = _uiState.value.activeWorkspaceId) {
        viewModelScope.launch {
            operateRepository.getInventoryDevices(workspaceId).collect { devices ->
                _uiState.value = _uiState.value.copy(inventoryDevices = devices)
            }
        }
    }

    fun saveInventoryDevice(
        id: String? = null,
        name: String,
        hostOrIp: String,
        vendor: String = "Generic",
        osType: String = "Linux",
        deviceType: String = "SERVER",
        credentialId: String? = null,
        enabledProtocols: List<String> = listOf("SSH"),
        portOverrides: Map<String, Int> = emptyMap(),
        tags: List<String> = emptyList(),
        notes: String = ""
    ) {
        viewModelScope.launch {
            operateRepository.saveInventoryDevice(
                id = id,
                workspaceId = _uiState.value.activeWorkspaceId,
                name = name,
                hostOrIp = hostOrIp,
                vendor = vendor,
                osType = osType,
                deviceType = deviceType,
                credentialId = credentialId,
                enabledProtocols = enabledProtocols,
                portOverrides = portOverrides,
                tags = tags,
                notes = notes
            )
        }
    }

    fun deleteInventoryDevice(id: String) {
        viewModelScope.launch {
            operateRepository.deleteInventoryDevice(id)
        }
    }

    // =========================================================================
    // Gap-Fill 2: Command Snippet & Macro Library
    // =========================================================================

    fun loadCommandSnippets(workspaceId: String = _uiState.value.activeWorkspaceId) {
        viewModelScope.launch {
            operateRepository.getCommandSnippets(workspaceId).collect { snippets ->
                _uiState.value = _uiState.value.copy(commandSnippets = snippets)
            }
        }
    }

    fun saveCommandSnippet(id: String? = null, title: String, category: String, template: String, desc: String = "") {
        viewModelScope.launch {
            operateRepository.saveCommandSnippet(id, _uiState.value.activeWorkspaceId, title, category, template, desc)
        }
    }

    fun deleteCommandSnippet(id: String) {
        viewModelScope.launch {
            operateRepository.deleteCommandSnippet(id)
        }
    }

    fun renderSnippet(template: String, variables: Map<String, String>): String =
        operateRepository.renderSnippet(template, variables)

    // =========================================================================
    // Gap-Fill 3: Device Config Backup & Golden Diff Runner
    // =========================================================================

    fun loadDeviceBackups(deviceId: String) {
        viewModelScope.launch {
            operateRepository.getDeviceConfigBackups(_uiState.value.activeWorkspaceId, deviceId).collect { backups ->
                _uiState.value = _uiState.value.copy(deviceBackups = backups)
            }
        }
    }

    fun captureDeviceConfig(deviceId: String, deviceName: String, vendor: String, host: String, port: Int = 22, user: String, pass: String? = null, command: String = "show running-config") {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            try {
                val backup = operateRepository.captureDeviceConfigViaSsh(
                    _uiState.value.activeWorkspaceId, deviceId, deviceName, vendor, host, port, user, pass, command
                )
                val comparison = operateRepository.compareConfigWithGolden(_uiState.value.activeWorkspaceId, deviceId, backup.id)
                _uiState.value = _uiState.value.copy(
                    goldenDiffComparison = comparison,
                    isLoading = false,
                    lastOperationStatus = "Captured Config (${backup.checksumSha256.take(8)}...)"
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Config Capture Error: ${e.message}")
            }
        }
    }

    fun setBackupAsGolden(deviceId: String, backupId: String) {
        viewModelScope.launch {
            operateRepository.setBackupAsGolden(_uiState.value.activeWorkspaceId, deviceId, backupId)
            loadDeviceBackups(deviceId)
        }
    }

    fun compareConfigWithGolden(deviceId: String, backupId: String) {
        viewModelScope.launch {
            try {
                val comparison = operateRepository.compareConfigWithGolden(_uiState.value.activeWorkspaceId, deviceId, backupId)
                _uiState.value = _uiState.value.copy(goldenDiffComparison = comparison)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(errorMessage = "Diff comparison error: ${e.message}")
            }
        }
    }

    fun deleteDeviceBackup(backupId: String) {
        viewModelScope.launch {
            operateRepository.deleteDeviceBackup(backupId)
        }
    }
}
