package `in`.enterweb.slinger.feature.operate.data

import android.content.Context
import com.unboundid.asn1.ASN1OctetString
import com.unboundid.ldap.sdk.LDAPConnection
import `in`.enterweb.slinger.core.network.rdp.RdpClientEngine
import `in`.enterweb.slinger.core.network.rdp.RdpFrameUpdate
import `in`.enterweb.slinger.core.network.rdp.RdpSessionConfig
import `in`.enterweb.slinger.core.network.snmp.SnmpCredentials
import `in`.enterweb.slinger.core.data.local.CommandSnippetEntity
import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupEntity
import `in`.enterweb.slinger.core.data.local.OperateDeviceEntity
import `in`.enterweb.slinger.core.network.iot.CoapMethod
import `in`.enterweb.slinger.core.network.iot.CoapResponse
import `in`.enterweb.slinger.feature.operate.engine.ActiveDirectoryEngine
import `in`.enterweb.slinger.feature.operate.engine.AdDirectoryObject
import `in`.enterweb.slinger.feature.operate.engine.AdDomainInfo
import `in`.enterweb.slinger.feature.operate.engine.AdFsmoRoles
import `in`.enterweb.slinger.feature.operate.engine.AdObjectCategory
import `in`.enterweb.slinger.feature.operate.engine.AdOuNode
import `in`.enterweb.slinger.feature.operate.engine.AdPagedSearchResult
import `in`.enterweb.slinger.feature.operate.engine.AdUserObject
import `in`.enterweb.slinger.feature.operate.engine.BackupDiffComparison
import `in`.enterweb.slinger.feature.operate.engine.BatchAutomationEngine
import `in`.enterweb.slinger.feature.operate.engine.BatchHostTarget
import `in`.enterweb.slinger.feature.operate.engine.BatchPushResult
import `in`.enterweb.slinger.feature.operate.engine.BmcCloudContainerEngine
import `in`.enterweb.slinger.feature.operate.engine.CiscoInterfaceBrief
import `in`.enterweb.slinger.feature.operate.engine.CiscoVersionInfo
import `in`.enterweb.slinger.feature.operate.engine.CiscoVlan
import `in`.enterweb.slinger.feature.operate.engine.CloudResourceItem
import `in`.enterweb.slinger.feature.operate.engine.CommandSnippetEngine
import `in`.enterweb.slinger.feature.operate.engine.ConfigBackupEngine
import `in`.enterweb.slinger.feature.operate.engine.ConfigDiffResult
import `in`.enterweb.slinger.feature.operate.engine.ContainerInfo
import `in`.enterweb.slinger.feature.operate.engine.CucmClusterStatus
import `in`.enterweb.slinger.feature.operate.engine.DatabaseAdminEngine
import `in`.enterweb.slinger.feature.operate.engine.DatabaseQueryResult
import `in`.enterweb.slinger.feature.operate.engine.DcimItsmEngine
import `in`.enterweb.slinger.feature.operate.engine.DockerContainerStats
import `in`.enterweb.slinger.feature.operate.engine.FileEntry
import `in`.enterweb.slinger.feature.operate.engine.FileManagerStagingEngine
import `in`.enterweb.slinger.feature.operate.engine.FileTransferJob
import `in`.enterweb.slinger.feature.operate.engine.GitStatusSummary
import `in`.enterweb.slinger.feature.operate.engine.HttpWorkbenchResponse
import `in`.enterweb.slinger.feature.operate.engine.HypervisorVmInfo
import `in`.enterweb.slinger.feature.operate.engine.IpmiChassisStatus
import `in`.enterweb.slinger.feature.operate.engine.ItsmIncident
import `in`.enterweb.slinger.feature.operate.engine.KubeNamespaceInfo
import `in`.enterweb.slinger.feature.operate.engine.KubeNodeInfo
import `in`.enterweb.slinger.feature.operate.engine.KubePodInfo
import `in`.enterweb.slinger.feature.operate.engine.LinuxSocketEntry
import `in`.enterweb.slinger.feature.operate.engine.LinuxSystemTelemetry
import `in`.enterweb.slinger.feature.operate.engine.LinuxSystemdUnit
import `in`.enterweb.slinger.feature.operate.engine.LocalShellEngine
import `in`.enterweb.slinger.feature.operate.engine.MikroTikVncEngine
import `in`.enterweb.slinger.feature.operate.engine.MndpNeighbor
import `in`.enterweb.slinger.feature.operate.engine.MqttEventMessage
import `in`.enterweb.slinger.feature.operate.engine.NetBoxDevice
import `in`.enterweb.slinger.feature.operate.engine.NetBoxGitEngine
import `in`.enterweb.slinger.feature.operate.engine.NetBoxIpAddress
import `in`.enterweb.slinger.feature.operate.engine.NetBoxPrefix
import `in`.enterweb.slinger.feature.operate.engine.NetBoxRack
import `in`.enterweb.slinger.feature.operate.engine.NetDevOpsEngine
import `in`.enterweb.slinger.feature.operate.engine.OperateInventoryEngine
import `in`.enterweb.slinger.feature.operate.engine.ParsedKubeconfig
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
import `in`.enterweb.slinger.feature.operate.engine.ScannedAssetPayload
import `in`.enterweb.slinger.feature.operate.engine.ServerAdminEngine
import `in`.enterweb.slinger.feature.operate.engine.StagingServerLog
import `in`.enterweb.slinger.feature.operate.engine.SwitchPortAudit
import `in`.enterweb.slinger.feature.operate.engine.SwitchPortMatrixEntry
import `in`.enterweb.slinger.feature.operate.engine.TerminalEngine
import `in`.enterweb.slinger.feature.operate.engine.UsbSerialDeviceDescriptor
import `in`.enterweb.slinger.feature.operate.engine.VncServerInfo
import `in`.enterweb.slinger.feature.operate.engine.WebSocketFrame
import `in`.enterweb.slinger.feature.operate.engine.WindowsEventLogEntry
import `in`.enterweb.slinger.feature.operate.engine.WindowsServiceInfo
import `in`.enterweb.slinger.feature.operate.engine.WolDeliveryResult
import `in`.enterweb.slinger.feature.operate.engine.WolProfile
import `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OperateRepository @Inject constructor(
    private val terminalEngine: TerminalEngine,
    private val localShellEngine: LocalShellEngine,
    private val batchAutomationEngine: BatchAutomationEngine,
    private val mikroTikVncEngine: MikroTikVncEngine,
    private val fileManagerStagingEngine: FileManagerStagingEngine,
    private val activeDirectoryEngine: ActiveDirectoryEngine,
    private val serverAdminEngine: ServerAdminEngine,
    private val bmcCloudContainerEngine: BmcCloudContainerEngine,
    private val netDevOpsEngine: NetDevOpsEngine,
    private val rdpClientEngine: RdpClientEngine,
    private val databaseAdminEngine: DatabaseAdminEngine,
    private val netBoxGitEngine: NetBoxGitEngine,
    private val dcimItsmEngine: DcimItsmEngine,
    private val operateInventoryEngine: OperateInventoryEngine,
    private val commandSnippetEngine: CommandSnippetEngine,
    private val configBackupEngine: ConfigBackupEngine
) {

    fun connectRdpSession(config: RdpSessionConfig): Flow<RdpFrameUpdate> =
        rdpClientEngine.connectRdpSession(config)

    // =========================================================================
    // OPR-01 & OPR-02: Terminal & USB Serial
    // =========================================================================

    fun openSshSession(
        host: String,
        port: Int = 22,
        credentialId: String? = null,
        username: String = "admin",
        password: String? = null,
        jumpHost: String? = null,
        jumpPort: Int = 22,
        jumpUsername: String? = null,
        jumpPassword: String? = null
    ): Flow<String> = terminalEngine.openSshSession(
        host, port, credentialId, username, password,
        jumpHost = jumpHost, jumpPort = jumpPort, jumpUsername = jumpUsername, jumpPassword = jumpPassword
    )

    fun startLocalPortForwarding(
        clientSessionId: String, localBindPort: Int, targetHost: String, targetPort: Int, scope: kotlinx.coroutines.CoroutineScope
    ): String = terminalEngine.startLocalPortForwarding(clientSessionId, localBindPort, targetHost, targetPort, scope)

    fun startRemotePortForwarding(
        clientSessionId: String, remotePort: Int, localHost: String, localPort: Int, scope: kotlinx.coroutines.CoroutineScope
    ): String = terminalEngine.startRemotePortForwarding(clientSessionId, remotePort, localHost, localPort, scope)

    fun startSocks5Proxy(
        clientSessionId: String, localPort: Int, scope: kotlinx.coroutines.CoroutineScope
    ): String = terminalEngine.startSocks5Proxy(clientSessionId, localPort, scope)

    suspend fun sendSshInput(sessionId: String, input: String) =
        terminalEngine.sendSshInput(sessionId, input)

    suspend fun executeSshCommand(
        host: String,
        port: Int = 22,
        username: String = "admin",
        password: String? = null,
        command: String
    ): String = terminalEngine.executeSshCommand(host, port, username, password, command)

    fun openTelnetSession(host: String, port: Int = 23): Flow<String> =
        terminalEngine.openTelnetSession(host, port)

    suspend fun sendTelnetInput(sessionId: String, input: String) =
        terminalEngine.sendTelnetInput(sessionId, input)

    fun openUsbSerialSession(
        context: Context,
        deviceId: Int,
        baudRate: Int = 9600
    ): Flow<String> = terminalEngine.openUsbSerialSession(context, deviceId, baudRate = baudRate)

    suspend fun sendUsbSerialInput(sessionId: String, data: ByteArray) =
        terminalEngine.sendUsbSerialInput(sessionId, data)

    fun closeTerminalSession(sessionId: String) {
        when {
            sessionId.startsWith("ssh-") || sessionId.startsWith("termux-") -> terminalEngine.closeSshSession(sessionId)
            sessionId.startsWith("telnet-") -> terminalEngine.closeTelnetSession(sessionId)
            sessionId.startsWith("usb-serial-") -> terminalEngine.closeUsbSerialSession(sessionId)
            sessionId.startsWith("sh-") -> localShellEngine.closeSession(sessionId)
        }
    }

    suspend fun openLocalShell(
        shellPath: String = "/system/bin/sh",
        initialCols: Int = 80,
        initialRows: Int = 24,
        isDarkTheme: Boolean = true
    ): TerminalSession = localShellEngine.openLocalShell(
        shellPath = shellPath,
        initialCols = initialCols,
        initialRows = initialRows,
        isDarkTheme = isDarkTheme
    )

    suspend fun openSshTerminalSession(
        host: String,
        port: Int = 22,
        credentialId: String? = null,
        username: String = "admin",
        password: String? = null,
        termType: String = "xterm-256color",
        cols: Int = 80,
        rows: Int = 24,
        isDarkTheme: Boolean = true,
        isTermux: Boolean = false
    ): TerminalSession = terminalEngine.openSshTerminalSession(
        host = host,
        port = port,
        credentialId = credentialId,
        username = username,
        password = password,
        termType = termType,
        cols = cols,
        rows = rows,
        isDarkTheme = isDarkTheme,
        isTermux = isTermux
    )

    suspend fun openTelnetTerminalSession(
        host: String,
        port: Int = 23,
        cols: Int = 80,
        rows: Int = 24,
        isDarkTheme: Boolean = true,
        workspaceId: String = "default",
        scope: kotlinx.coroutines.CoroutineScope
    ): TerminalSession = terminalEngine.openTelnetTerminalSession(
        host = host,
        port = port,
        cols = cols,
        rows = rows,
        isDarkTheme = isDarkTheme,
        workspaceId = workspaceId,
        scope = scope
    )

    suspend fun openUsbSerialTerminalSession(
        context: Context,
        deviceId: Int,
        portIndex: Int = 0,
        baudRate: Int = 9600,
        cols: Int = 80,
        rows: Int = 24,
        isDarkTheme: Boolean = true,
        workspaceId: String = "default",
        scope: kotlinx.coroutines.CoroutineScope
    ): TerminalSession = terminalEngine.openUsbSerialTerminalSession(
        context = context,
        deviceId = deviceId,
        portIndex = portIndex,
        baudRate = baudRate,
        cols = cols,
        rows = rows,
        isDarkTheme = isDarkTheme,
        workspaceId = workspaceId,
        scope = scope
    )

    fun parseShowIpInterfaceBrief(output: String): List<CiscoInterfaceBrief> =
        terminalEngine.parseShowIpInterfaceBrief(output)

    fun parseShowVlanBrief(output: String): List<CiscoVlan> =
        terminalEngine.parseShowVlanBrief(output)

    fun parseShowVersion(output: String): CiscoVersionInfo =
        terminalEngine.parseShowVersion(output)

    fun listUsbSerialDevices(context: Context): List<UsbSerialDeviceDescriptor> =
        terminalEngine.listUsbSerialDevices(context)

    suspend fun sendRommonBreak(sessionId: String? = null): ByteArray =
        terminalEngine.sendRommonBreak(sessionId)

    // =========================================================================
    // OPR-03: Concurrent SSH Batch Automation
    // =========================================================================

    fun renderJinja(template: String, vars: Map<String, String>): String =
        batchAutomationEngine.renderJinjaTemplate(template, vars)

    fun computeMyersDiff(orig: String, newText: String): ConfigDiffResult =
        batchAutomationEngine.computeMyersDiff(orig, newText)

    suspend fun executeBatchPush(
        targets: List<BatchHostTarget>,
        commandTemplate: String,
        commonVars: Map<String, String> = emptyMap()
    ): List<BatchPushResult> = batchAutomationEngine.executeBatchPush(targets, commandTemplate, commonVars)

    // =========================================================================
    // OPR-04 & OPR-05: MikroTik & VNC Remote Desktop
    // =========================================================================

    suspend fun queryRouterOsResources(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): RouterOsResourceInfo = mikroTikVncEngine.queryRouterOsResources(host, port, username, password)

    suspend fun queryRouterOsInterfaces(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsInterface> = mikroTikVncEngine.queryRouterOsInterfaces(host, port, username, password)

    suspend fun queryRouterOsIpAddresses(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsIpAddress> = mikroTikVncEngine.queryRouterOsIpAddresses(host, port, username, password)

    suspend fun queryRouterOsRoutes(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsRoute> = mikroTikVncEngine.queryRouterOsRoutes(host, port, username, password)

    suspend fun queryRouterOsBgpPeers(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsBgpPeer> = mikroTikVncEngine.queryRouterOsBgpPeers(host, port, username, password)

    suspend fun queryRouterOsDhcpLeases(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsDhcpLease> = mikroTikVncEngine.queryRouterOsDhcpLeases(host, port, username, password)

    suspend fun queryRouterOsWifiClients(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsWifiClient> = mikroTikVncEngine.queryRouterOsWifiClients(host, port, username, password)

    suspend fun queryRouterOsFirewallRules(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsFirewallRule> = mikroTikVncEngine.queryRouterOsFirewallRules(host, port, username, password)

    suspend fun queryRouterOsRest(
        host: String,
        endpoint: String,
        username: String = "admin",
        password: String = "",
        useHttps: Boolean = true
    ): String = mikroTikVncEngine.queryRouterOsRest(host, endpoint, username, password, useHttps)

    fun listenMndpNeighbors(bindPort: Int = 5678): Flow<MndpNeighbor> =
        mikroTikVncEngine.listenMndpNeighbors(bindPort)

    fun parseMndpPacket(payload: ByteArray): MndpNeighbor? =
        mikroTikVncEngine.parseMndpPacket(payload)

    suspend fun connectVnc(
        host: String,
        port: Int = 5900,
        password: String? = null
    ): VncServerInfo = mikroTikVncEngine.connectVnc(host, port, password)

    // =========================================================================
    // OPR-06, OPR-07 & OPR-08: Files, Staging Servers & WoL
    // =========================================================================

    suspend fun listSftpDirectory(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        privateKeyPem: String? = null,
        passphrase: String? = null,
        remotePath: String = "/"
    ): List<FileEntry> = fileManagerStagingEngine.listSftpDirectory(host, port, user, pass, privateKeyPem, passphrase, remotePath)

    suspend fun readSftpTextFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        privateKeyPem: String? = null,
        passphrase: String? = null,
        remotePath: String
    ): String = fileManagerStagingEngine.readSftpTextFile(host, port, user, pass, privateKeyPem, passphrase, remotePath)

    suspend fun writeSftpTextFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        privateKeyPem: String? = null,
        passphrase: String? = null,
        remotePath: String,
        content: String
    ): Boolean = fileManagerStagingEngine.writeSftpTextFile(host, port, user, pass, privateKeyPem, passphrase, remotePath, content)

    suspend fun deleteSftpFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        remotePath: String,
        isDirectory: Boolean = false
    ): Boolean = fileManagerStagingEngine.deleteSftpFile(host, port, user, pass, remotePath, isDirectory)

    suspend fun renameSftpFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        oldPath: String,
        newPath: String
    ): Boolean = fileManagerStagingEngine.renameSftpFile(host, port, user, pass, oldPath, newPath)

    suspend fun chmodSftpFile(
        host: String,
        port: Int = 22,
        user: String,
        pass: String? = null,
        remotePath: String,
        permissions: Int
    ): Boolean = fileManagerStagingEngine.chmodSftpFile(host, port, user, pass, remotePath, permissions)

    suspend fun listSmbDirectory(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        folderPath: String = ""
    ): List<FileEntry> = fileManagerStagingEngine.listSmbDirectory(host, shareName, domain, user, pass, folderPath)

    suspend fun readSmbTextFile(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        filePath: String
    ): String = fileManagerStagingEngine.readSmbTextFile(host, shareName, domain, user, pass, filePath)

    suspend fun writeSmbTextFile(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        filePath: String,
        content: String
    ): Boolean = fileManagerStagingEngine.writeSmbTextFile(host, shareName, domain, user, pass, filePath, content)

    suspend fun deleteSmbFile(
        host: String,
        shareName: String,
        domain: String = "",
        user: String,
        pass: String,
        filePath: String
    ): Boolean = fileManagerStagingEngine.deleteSmbFile(host, shareName, domain, user, pass, filePath)

    suspend fun listFtpDirectory(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String = "/",
        useFtps: Boolean = false,
        implicitTls: Boolean = false
    ): List<FileEntry> = fileManagerStagingEngine.listFtpDirectory(host, port, user, pass, remotePath, useFtps, implicitTls)

    suspend fun readFtpTextFile(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String,
        useFtps: Boolean = false
    ): String = fileManagerStagingEngine.readFtpTextFile(host, port, user, pass, remotePath, useFtps)

    suspend fun writeFtpTextFile(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String,
        content: String,
        useFtps: Boolean = false
    ): Boolean = fileManagerStagingEngine.writeFtpTextFile(host, port, user, pass, remotePath, content, useFtps)

    suspend fun deleteFtpFile(
        host: String,
        port: Int = 21,
        user: String,
        pass: String,
        remotePath: String,
        useFtps: Boolean = false
    ): Boolean = fileManagerStagingEngine.deleteFtpFile(host, port, user, pass, remotePath, useFtps)

    suspend fun listWebDavDirectory(url: String, authHeader: String? = null): List<FileEntry> =
        fileManagerStagingEngine.listWebDavDirectory(url, authHeader)

    suspend fun readWebDavTextFile(url: String, authHeader: String? = null): String =
        fileManagerStagingEngine.readWebDavTextFile(url, authHeader)

    suspend fun writeWebDavTextFile(url: String, content: String, authHeader: String? = null): Boolean =
        fileManagerStagingEngine.writeWebDavTextFile(url, content, authHeader)

    suspend fun deleteWebDavFile(url: String, authHeader: String? = null): Boolean =
        fileManagerStagingEngine.deleteWebDavFile(url, authHeader)

    suspend fun createWebDavFolder(url: String, authHeader: String? = null): Boolean =
        fileManagerStagingEngine.createWebDavFolder(url, authHeader)

    suspend fun listLocalFiles(directoryPath: String): List<FileEntry> =
        fileManagerStagingEngine.listLocalFiles(directoryPath)

    suspend fun readLocalTextFile(path: String): String =
        fileManagerStagingEngine.readLocalTextFile(path)

    suspend fun writeLocalTextFile(path: String, content: String): Boolean =
        fileManagerStagingEngine.writeLocalTextFile(path, content)

    val activeTransfersFlow: Flow<List<FileTransferJob>> = fileManagerStagingEngine.activeTransfersFlow

    fun enqueueTransfer(job: FileTransferJob) = fileManagerStagingEngine.enqueueTransfer(job)

    fun cancelTransfer(jobId: String) = fileManagerStagingEngine.cancelTransfer(jobId)

    suspend fun startTftpServer(port: Int = 6969, files: Map<String, ByteArray> = emptyMap()) =
        fileManagerStagingEngine.startTftpServer(port, files)

    suspend fun startHttpStagingServer(port: Int = 8080, files: Map<String, ByteArray> = emptyMap()) =
        fileManagerStagingEngine.startHttpStagingServer(port, files)

    suspend fun startFtpServer(port: Int = 2121, files: Map<String, ByteArray> = emptyMap()) =
        fileManagerStagingEngine.startFtpServer(port, files)

    suspend fun startDhcpServer(port: Int = 1067, serverIp: String = "192.168.1.1", offeredIp: String = "192.168.1.150") =
        fileManagerStagingEngine.startDhcpServer(port, serverIp, offeredIp)

    fun isStagingServerRunning(serverKey: String): Boolean =
        fileManagerStagingEngine.isServerRunning(serverKey)

    fun getRunningStagingServerKeys(): Set<String> =
        fileManagerStagingEngine.getRunningServerKeys()

    fun stopStagingServer(serverKey: String) =
        fileManagerStagingEngine.stopServer(serverKey)

    val stagingLogsFlow: Flow<StagingServerLog> = fileManagerStagingEngine.stagingLogsFlow

    fun generateWolPacket(mac: String, secureOn: String? = null): ByteArray =
        fileManagerStagingEngine.generateWolMagicPacket(mac, secureOn)

    suspend fun sendWakeOnLan(profile: WolProfile): WolDeliveryResult =
        fileManagerStagingEngine.sendWakeOnLan(profile)

    // =========================================================================
    // OPR-09: Active Directory (AD DS) Management Suite
    // =========================================================================

    suspend fun createLdapConnection(
        host: String,
        port: Int = 636,
        bindDn: String,
        bindPass: String,
        useSsl: Boolean = true,
        useStartTls: Boolean = false
    ): LDAPConnection = activeDirectoryEngine.createLdapConnection(host, port, bindDn, bindPass, useSsl, useStartTls)

    suspend fun discoverDomainInfo(connection: LDAPConnection): AdDomainInfo =
        activeDirectoryEngine.discoverDomainInfo(connection)

    suspend fun browseOUs(connection: LDAPConnection, baseDn: String): List<AdOuNode> =
        activeDirectoryEngine.browseOUs(connection, baseDn)

    suspend fun searchObjectsPaged(
        connection: LDAPConnection,
        baseDn: String,
        category: AdObjectCategory = AdObjectCategory.USER,
        query: String = "*",
        pageSize: Int = 50,
        cookie: ASN1OctetString? = null
    ): AdPagedSearchResult = activeDirectoryEngine.searchObjectsPaged(connection, baseDn, category, query, pageSize, cookie)

    suspend fun searchUsers(connection: LDAPConnection, baseDn: String, query: String = "*"): List<AdUserObject> =
        activeDirectoryEngine.searchUsers(connection, baseDn, query)

    suspend fun unlockAccount(connection: LDAPConnection, userDn: String, sam: String): Boolean =
        activeDirectoryEngine.unlockAccount(connection, userDn, sam)

    suspend fun setUserEnabled(connection: LDAPConnection, userDn: String, sam: String, enabled: Boolean): Boolean =
        activeDirectoryEngine.setUserEnabled(connection, userDn, sam, enabled)

    suspend fun modifyGroupMembership(connection: LDAPConnection, groupDn: String, userDn: String, add: Boolean): Boolean =
        activeDirectoryEngine.modifyGroupMembership(connection, groupDn, userDn, add)

    fun encodeUnicodePwd(pwd: String): ByteArray =
        activeDirectoryEngine.encodeUnicodePwd(pwd)

    suspend fun resetPassword(connection: LDAPConnection, userDn: String, sam: String, newPass: String, isEncrypted: Boolean = true): Boolean =
        activeDirectoryEngine.resetPassword(connection, userDn, sam, newPass, isEncrypted)

    suspend fun queryFsmoRoles(connection: LDAPConnection): AdFsmoRoles =
        activeDirectoryEngine.queryFsmoRoles(connection)

    suspend fun queryLapsAndBitLocker(connection: LDAPConnection, computerDn: String): Pair<String?, String?> =
        activeDirectoryEngine.queryLapsAndBitLocker(connection, computerDn)

    fun exportToLdif(entries: List<AdDirectoryObject>): String =
        activeDirectoryEngine.exportToLdif(entries)

    // =========================================================================
    // OPR-10 & OPR-11: Windows/Linux Server Admin & SNMP Audit
    // =========================================================================

    suspend fun executeWinRmPowerShell(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        command: String,
        useHttps: Boolean = (port == 5986)
    ): String = serverAdminEngine.executeWinRmPowerShell(host, port, user, pass, command, useHttps)

    suspend fun listWindowsServices(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        useHttps: Boolean = (port == 5986)
    ): List<WindowsServiceInfo> = serverAdminEngine.listWindowsServices(host, port, user, pass, useHttps)

    suspend fun controlWindowsService(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        serviceName: String,
        action: String,
        useHttps: Boolean = (port == 5986)
    ): Boolean = serverAdminEngine.controlWindowsService(host, port, user, pass, serviceName, action, useHttps)

    suspend fun queryWindowsEventLogs(
        host: String,
        port: Int = 5985,
        user: String,
        pass: String,
        logName: String = "System",
        maxEvents: Int = 50,
        levelFilter: String? = null,
        useHttps: Boolean = (port == 5986)
    ): List<WindowsEventLogEntry> = serverAdminEngine.queryWindowsEventLogs(host, port, user, pass, logName, maxEvents, levelFilter, useHttps)

    suspend fun listSystemdUnits(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null
    ): List<LinuxSystemdUnit> = serverAdminEngine.listSystemdUnits(host, port, user, pass)

    suspend fun controlSystemdUnit(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null,
        unitName: String,
        action: String
    ): Boolean = serverAdminEngine.controlSystemdUnit(host, port, user, pass, unitName, action)

    fun streamJournalctl(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null,
        unit: String? = null,
        lines: Int = 100
    ): Flow<String> = serverAdminEngine.streamJournalctl(host, port, user, pass, unit, lines)

    fun parseSsSocketTable(output: String): List<LinuxSocketEntry> =
        serverAdminEngine.parseSsSocketTable(output)

    suspend fun getLinuxSystemTelemetry(
        host: String,
        port: Int = 22,
        user: String = "root",
        pass: String? = null
    ): LinuxSystemTelemetry = serverAdminEngine.getLinuxSystemTelemetry(host, port, user, pass)

    suspend fun auditSwitchPortMatrix(
        host: String,
        port: Int = 161,
        creds: SnmpCredentials = SnmpCredentials()
    ): List<SwitchPortMatrixEntry> = serverAdminEngine.auditSwitchPortMatrix(host, port, creds)

    suspend fun setSnmpVariable(
        host: String,
        port: Int = 161,
        oid: String,
        value: String,
        syntax: String = "OCTET_STRING",
        creds: SnmpCredentials = SnmpCredentials()
    ): Boolean = serverAdminEngine.setSnmpVariable(host, port, oid, value, syntax, creds)

    fun exportSwitchPortMatrixToCsv(matrix: List<SwitchPortMatrixEntry>): String =
        serverAdminEngine.exportSwitchPortMatrixToCsv(matrix)

    suspend fun auditPort(portName: String, targetHost: String = "127.0.0.1", community: String = "public"): SwitchPortAudit =
        serverAdminEngine.auditSwitchPort(portName, targetHost, community)

    // =========================================================================
    // OPR-12, OPR-13 & OPR-14: BMC, Hypervisors, Containers & DB
    // =========================================================================

    suspend fun getRedfishThermals(
        host: String = "127.0.0.1",
        port: Int = 443,
        username: String = "root",
        password: String = "",
        useHttps: Boolean = true
    ): RedfishThermalStatus = bmcCloudContainerEngine.getRedfishThermals(host, port, username, password, useHttps)

    suspend fun controlBmcPower(
        host: String,
        port: Int = 443,
        username: String,
        password: String,
        action: String
    ): Boolean = bmcCloudContainerEngine.controlBmcPower(host, port, username, password, action)

    suspend fun setBmcPxeBoot(host: String, port: Int = 443, user: String, pass: String): Boolean =
        bmcCloudContainerEngine.setBmcPxeBoot(host, port, user, pass)

    suspend fun queryIpmiChassisStatus(host: String, port: Int = 623): IpmiChassisStatus =
        bmcCloudContainerEngine.queryIpmiChassisStatus(host, port)

    suspend fun getProxmoxVms(
        host: String,
        port: Int = 8006,
        node: String = "pve",
        apiToken: String
    ): List<HypervisorVmInfo> = bmcCloudContainerEngine.getProxmoxVms(host, port, node, apiToken)

    suspend fun controlProxmoxVm(
        host: String,
        port: Int = 8006,
        node: String = "pve",
        vmId: String,
        isLxc: Boolean,
        action: String,
        apiToken: String
    ): Boolean = bmcCloudContainerEngine.controlProxmoxVm(host, port, node, vmId, isLxc, action, apiToken)

    suspend fun getVmwareVms(
        host: String,
        port: Int = 443,
        sessionToken: String
    ): List<HypervisorVmInfo> = bmcCloudContainerEngine.getVmwareVms(host, port, sessionToken)

    suspend fun queryCucmAxlStatus(
        host: String,
        port: Int = 8443,
        username: String = "",
        password: String = ""
    ): CucmClusterStatus = bmcCloudContainerEngine.queryCucmAxlStatus(host, port, username, password)

    suspend fun listDockerContainers(host: String, port: Int = 2375): List<ContainerInfo> =
        bmcCloudContainerEngine.listDockerContainers(host, port)

    suspend fun executeRedisCommand(
        host: String,
        port: Int = 6379,
        password: String? = null,
        command: String,
        vararg args: String
    ): RedisCommandResult = bmcCloudContainerEngine.executeRedisCommand(host, port, password, command, *args)

    fun exportRowsToCsv(columns: List<String>, rows: List<List<String>>): String =
        bmcCloudContainerEngine.exportRowsToCsv(columns, rows)

    // =========================================================================
    // OPR-15, OPR-16 & OPR-17: NetBox DCIM, NetDevOps & ITSM
    // =========================================================================

    suspend fun getNetBoxDevice(deviceName: String, netboxUrl: String, apiToken: String): NetBoxDevice =
        netBoxGitEngine.getNetBoxDevices(netboxUrl, apiToken, deviceName).firstOrNull()
            ?: NetBoxDevice(id = 0, name = deviceName, primaryIp = "N/A", rackName = "Unracked", tenantName = "Default", deviceType = "Generic", siteName = "Default", status = "Active")

    suspend fun getDockerContainerLogs(
        host: String,
        port: Int = 2375,
        containerId: String,
        tail: Int = 100,
        useHttps: Boolean = false
    ): String = bmcCloudContainerEngine.getDockerContainerLogs(host, port, containerId, tail, useHttps)

    suspend fun getDockerContainerStats(
        host: String,
        port: Int = 2375,
        containerId: String,
        useHttps: Boolean = false
    ): DockerContainerStats = bmcCloudContainerEngine.getDockerContainerStats(host, port, containerId, useHttps)

    suspend fun controlDockerContainer(
        host: String,
        port: Int = 2375,
        containerId: String,
        containerName: String,
        action: String
    ): Boolean = bmcCloudContainerEngine.controlDockerContainer(host, port, containerId, containerName, action)

    fun parseKubeconfig(content: String): ParsedKubeconfig =
        bmcCloudContainerEngine.parseKubeconfig(content)

    suspend fun getKubeNamespaces(serverUrl: String, token: String?): List<KubeNamespaceInfo> =
        bmcCloudContainerEngine.getKubeNamespaces(serverUrl, token)

    suspend fun getKubePods(serverUrl: String, token: String?, namespace: String = "default"): List<KubePodInfo> =
        bmcCloudContainerEngine.getKubePods(serverUrl, token, namespace)

    suspend fun getKubePodLogs(serverUrl: String, token: String?, namespace: String, podName: String, tail: Int = 100): String =
        bmcCloudContainerEngine.getKubePodLogs(serverUrl, token, namespace, podName, tail)

    suspend fun getKubeNodes(serverUrl: String, token: String?): List<KubeNodeInfo> =
        bmcCloudContainerEngine.getKubeNodes(serverUrl, token)

    suspend fun queryAwsEc2Status(accessKey: String, secretKey: String, region: String = "us-east-1"): List<CloudResourceItem> =
        bmcCloudContainerEngine.queryAwsEc2Status(accessKey, secretKey, region)

    suspend fun queryAzureVms(tenantId: String, clientId: String, clientSecret: String, subscriptionId: String): List<CloudResourceItem> =
        bmcCloudContainerEngine.queryAzureVms(tenantId, clientId, clientSecret, subscriptionId)

    suspend fun queryCloudflareZones(apiToken: String): List<CloudResourceItem> =
        bmcCloudContainerEngine.queryCloudflareZones(apiToken)

    // =========================================================================
    // Database Quick-Admin (PostgreSQL, MySQL, Redis, Safety & Exports)
    // =========================================================================

    suspend fun executePostgreSqlQuery(
        host: String,
        port: Int = 5432,
        user: String = "postgres",
        password: String = "",
        database: String = "postgres",
        sql: String,
        readOnlyMode: Boolean = true,
        useSsl: Boolean = false
    ): DatabaseQueryResult = databaseAdminEngine.executePostgreSqlQuery(host, port, user, password, database, sql, readOnlyMode, useSsl)

    suspend fun queryPostgreSqlCatalog(
        host: String,
        port: Int = 5432,
        user: String = "postgres",
        password: String = "",
        database: String = "postgres",
        useSsl: Boolean = false
    ): DatabaseQueryResult = databaseAdminEngine.queryPostgreSqlCatalog(host, port, user, password, database, useSsl)

    suspend fun queryPostgreSqlActiveLocks(
        host: String,
        port: Int = 5432,
        user: String = "postgres",
        password: String = "",
        database: String = "postgres",
        useSsl: Boolean = false
    ): DatabaseQueryResult = databaseAdminEngine.queryPostgreSqlActiveLocks(host, port, user, password, database, useSsl)

    suspend fun executeMySqlQuery(
        host: String,
        port: Int = 3306,
        user: String = "root",
        password: String = "",
        database: String = "",
        sql: String,
        readOnlyMode: Boolean = true
    ): DatabaseQueryResult = databaseAdminEngine.executeMySqlQuery(host, port, user, password, database, sql, readOnlyMode)

    suspend fun executeRedisCommandGuarded(
        host: String,
        port: Int = 6379,
        password: String? = null,
        command: String,
        vararg args: String,
        useTls: Boolean = false,
        readOnlyMode: Boolean = true
    ): DatabaseQueryResult = databaseAdminEngine.executeRedisCommand(host, port, password, command, *args, useTls = useTls, readOnlyMode = readOnlyMode)

    fun exportDatabaseToCsv(columns: List<String>, rows: List<List<String>>): String =
        databaseAdminEngine.exportToCsv(columns, rows)

    fun exportDatabaseToJson(columns: List<String>, rows: List<List<String>>): String =
        databaseAdminEngine.exportToJson(columns, rows)

    // =========================================================================
    // NetDevOps Workbench: HTTP, WebSocket, MQTT, CoAP, NETCONF
    // =========================================================================

    suspend fun executeHttpRequest(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        contentType: String = "application/json"
    ): HttpWorkbenchResponse = netDevOpsEngine.executeHttpRequest(method, url, headers, body, contentType)

    fun connectWebSocket(url: String): Flow<WebSocketFrame> =
        netDevOpsEngine.connectWebSocket(url)

    fun subscribeMqtt(brokerUrl: String, topic: String, user: String? = null, pass: String? = null): Flow<MqttEventMessage> =
        netDevOpsEngine.subscribeMqtt(brokerUrl, topic, user, pass)

    suspend fun publishMqttMessage(
        brokerUrl: String,
        topic: String,
        payload: String,
        qos: Int = 1,
        retained: Boolean = false,
        user: String? = null,
        pass: String? = null
    ): Boolean = netDevOpsEngine.publishMqttMessage(brokerUrl, topic, payload, qos, retained, user, pass)

    suspend fun executeCoapRequest(
        host: String,
        port: Int = 5683,
        method: CoapMethod = CoapMethod.GET,
        path: String = ".well-known/core",
        payload: String? = null
    ): CoapResponse = netDevOpsEngine.executeCoapRequest(host, port, method, path, payload)

    suspend fun executeNetconfRpc(host: String, port: Int = 830, user: String, pass: String, xmlRpc: String): String =
        netDevOpsEngine.executeNetconfRpc(host, port, user, pass, xmlRpc)

    // =========================================================================
    // NetBox & Git Config Vault
    // =========================================================================

    suspend fun getNetBoxDevices(netboxUrl: String, apiToken: String, query: String = ""): List<NetBoxDevice> =
        netBoxGitEngine.getNetBoxDevices(netboxUrl, apiToken, query)

    suspend fun getNetBoxIpAddresses(netboxUrl: String, apiToken: String, query: String = ""): List<NetBoxIpAddress> =
        netBoxGitEngine.getNetBoxIpAddresses(netboxUrl, apiToken, query)

    suspend fun getNetBoxPrefixes(netboxUrl: String, apiToken: String): List<NetBoxPrefix> =
        netBoxGitEngine.getNetBoxPrefixes(netboxUrl, apiToken)

    suspend fun getNetBoxRacks(netboxUrl: String, apiToken: String): List<NetBoxRack> =
        netBoxGitEngine.getNetBoxRacks(netboxUrl, apiToken)

    suspend fun cloneOrInitGitRepo(remoteUrl: String, user: String, token: String, repoName: String = "network_configs"): Boolean =
        netBoxGitEngine.cloneOrInitRepo(remoteUrl, user, token, repoName)

    suspend fun getGitStatus(repoName: String = "network_configs"): GitStatusSummary =
        netBoxGitEngine.getGitStatus(repoName)

    suspend fun commitAndPushConfig(
        fileName: String,
        content: String,
        commitMessage: String,
        author: String = "Enterweb Slinger",
        email: String = "slinger@enterweb.in",
        username: String = "",
        token: String = "",
        remoteUrl: String = "",
        repoName: String = "network_configs"
    ): Boolean = netBoxGitEngine.commitAndPushConfig(fileName, content, commitMessage, author, email, username, token, remoteUrl, repoName)

    // =========================================================================
    // DCIM Asset Scanner & ITSM Console
    // =========================================================================

    fun parseScannedBarcode(raw: String): ScannedAssetPayload =
        dcimItsmEngine.parseScannedBarcode(raw)

    fun readNdefTagPayload(tag: android.nfc.Tag): String? =
        dcimItsmEngine.readNdefTagPayload(tag)

    suspend fun writeNdefTagPayload(tag: android.nfc.Tag, assetPayload: String): Boolean =
        dcimItsmEngine.writeNdefTagPayload(tag, assetPayload)

    suspend fun getPagerDutyIncidents(apiToken: String, limit: Int = 25): List<ItsmIncident> =
        dcimItsmEngine.getPagerDutyIncidents(apiToken, limit)

    suspend fun acknowledgePagerDutyIncident(incidentId: String, apiToken: String, fromEmail: String): Boolean =
        dcimItsmEngine.acknowledgePagerDutyIncident(incidentId, apiToken, fromEmail)

    suspend fun getJiraIncidents(jiraUrl: String, user: String, token: String): List<ItsmIncident> =
        dcimItsmEngine.getJiraIncidents(jiraUrl, user, token)

    suspend fun getServiceNowIncidents(instanceUrl: String, user: String, pass: String): List<ItsmIncident> =
        dcimItsmEngine.getServiceNowIncidents(instanceUrl, user, pass)

    // =========================================================================
    // Gap-Fill 1: Central Host & Device Directory (OperateInventory)
    // =========================================================================

    fun getInventoryDevices(workspaceId: String): Flow<List<OperateDeviceEntity>> =
        operateInventoryEngine.getDevices(workspaceId)

    suspend fun getInventoryDevice(id: String): OperateDeviceEntity? =
        operateInventoryEngine.getDevice(id)

    fun searchInventoryDevices(workspaceId: String, query: String): Flow<List<OperateDeviceEntity>> =
        operateInventoryEngine.searchDevices(workspaceId, query)

    suspend fun saveInventoryDevice(
        id: String? = null,
        workspaceId: String = "default_workspace",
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
    ): OperateDeviceEntity = operateInventoryEngine.saveDevice(
        id, workspaceId, name, hostOrIp, vendor, osType, deviceType, credentialId, enabledProtocols, portOverrides, tags, notes
    )

    suspend fun deleteInventoryDevice(id: String) =
        operateInventoryEngine.deleteDevice(id)

    fun parseProtocols(entity: OperateDeviceEntity): List<String> =
        operateInventoryEngine.parseProtocols(entity)

    fun parsePortOverrides(entity: OperateDeviceEntity): Map<String, Int> =
        operateInventoryEngine.parsePortOverrides(entity)

    // =========================================================================
    // Gap-Fill 2: Command Snippet & Macro Library
    // =========================================================================

    suspend fun ensureSnippetPresetsLoaded() =
        commandSnippetEngine.ensurePresetsLoaded()

    fun getCommandSnippets(workspaceId: String): Flow<List<CommandSnippetEntity>> =
        commandSnippetEngine.getSnippets(workspaceId)

    fun getCommandSnippetsByCategory(workspaceId: String, category: String): Flow<List<CommandSnippetEntity>> =
        commandSnippetEngine.getSnippetsByCategory(workspaceId, category)

    fun searchCommandSnippets(workspaceId: String, query: String): Flow<List<CommandSnippetEntity>> =
        commandSnippetEngine.searchSnippets(workspaceId, query)

    suspend fun saveCommandSnippet(
        id: String? = null,
        workspaceId: String = "default_workspace",
        title: String,
        category: String,
        commandTemplate: String,
        description: String = ""
    ): CommandSnippetEntity = commandSnippetEngine.saveSnippet(id, workspaceId, title, category, commandTemplate, description)

    suspend fun deleteCommandSnippet(id: String) =
        commandSnippetEngine.deleteSnippet(id)

    fun extractSnippetVariables(template: String): List<String> =
        commandSnippetEngine.extractVariables(template)

    fun renderSnippet(template: String, values: Map<String, String>): String =
        commandSnippetEngine.renderSnippet(template, values)

    // =========================================================================
    // Gap-Fill 3: Device Config Backup & Golden Diff Runner
    // =========================================================================

    fun getDeviceConfigBackups(workspaceId: String, deviceId: String): Flow<List<DeviceConfigBackupEntity>> =
        configBackupEngine.getBackupsForDevice(workspaceId, deviceId)

    suspend fun captureDeviceConfigViaSsh(
        workspaceId: String = "default_workspace",
        deviceId: String,
        deviceName: String,
        vendor: String,
        host: String,
        port: Int = 22,
        user: String = "admin",
        password: String? = null,
        command: String = "show running-config"
    ): DeviceConfigBackupEntity = configBackupEngine.captureDeviceConfigViaSsh(
        workspaceId, deviceId, deviceName, vendor, host, port, user, password, command
    )

    suspend fun compareConfigWithGolden(
        workspaceId: String,
        deviceId: String,
        currentBackupId: String
    ): BackupDiffComparison? = configBackupEngine.compareWithGolden(workspaceId, deviceId, currentBackupId)

    suspend fun setBackupAsGolden(workspaceId: String, deviceId: String, backupId: String) =
        configBackupEngine.setBackupAsGolden(workspaceId, deviceId, backupId)

    suspend fun deleteDeviceBackup(backupId: String) =
        configBackupEngine.deleteBackup(backupId)
}
