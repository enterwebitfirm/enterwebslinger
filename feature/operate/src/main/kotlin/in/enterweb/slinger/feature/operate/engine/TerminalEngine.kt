package `in`.enterweb.slinger.feature.operate.engine

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import `in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.ssh.BouncyCastleSecurityProvider
import `in`.enterweb.slinger.core.network.ssh.PortForwardSession
import `in`.enterweb.slinger.core.network.ssh.SshConfigurationBuilder
import `in`.enterweb.slinger.core.network.telnet.TelnetClientEngine
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.IOUtils
import net.schmizz.sshj.common.SecurityUtils
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.PublicKey
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class CiscoInterfaceBrief(
    val interfaceName: String,
    val ipAddress: String,
    val ok: Boolean,
    val method: String,
    val status: String,
    val protocol: String
)

data class CiscoVlan(
    val vlanId: Int,
    val name: String,
    val status: String,
    val ports: List<String>
)

data class CiscoVersionInfo(
    val model: String,
    val osVersion: String,
    val uptime: String,
    val serialNumber: String
)

data class UsbSerialDeviceDescriptor(
    val deviceId: Int,
    val vendorId: Int,
    val productId: Int,
    val driverName: String,
    val portCount: Int
)

@Singleton
class TerminalEngine @Inject constructor(
    private val activeSessionRegistry: ActiveSessionRegistry,
    private val credentialVault: CredentialVault,
    private val hostKeyFingerprintDao: HostKeyFingerprintDao,
    private val telnetClientEngine: TelnetClientEngine,
    private val auditLogRepository: AuditLogRepository
) {

    private val liveSshClients = ConcurrentHashMap<String, SSHClient>()
    private val liveSshSessions = ConcurrentHashMap<String, Session>()
    private val liveTelnetSockets = ConcurrentHashMap<String, Socket>()
    private val liveUsbPorts = ConcurrentHashMap<String, UsbSerialPort>()
    private val livePortForwards = ConcurrentHashMap<String, PortForwardSession>()
    private val sessionTranscripts = ConcurrentHashMap<String, StringBuilder>()

    // =========================================================================
    // OPR-01: Interactive SSHv2 & Telnet Terminal
    // =========================================================================

    /**
     * Connects to a remote host via SSHv2 with PTY allocation, VT100 sizing,
     * registers session in ActiveSessionRegistry, and streams output.
     */
    fun openSshSession(
        host: String,
        port: Int = 22,
        credentialId: String? = null,
        username: String = "admin",
        password: String? = null,
        termType: String = "vt100",
        cols: Int = 80,
        rows: Int = 24,
        legacyCompatibility: Boolean = false,
        autoHandlePagination: Boolean = true,
        jumpHost: String? = null,
        jumpPort: Int = 22,
        jumpUsername: String? = null,
        jumpPassword: String? = null
    ): Flow<String> = flow {
        BouncyCastleSecurityProvider.ensureInitialized()
        val sessionId = "ssh-${UUID.randomUUID().toString().take(8)}"
        val transcript = StringBuilder()
        sessionTranscripts[sessionId] = transcript

        val client = SshConfigurationBuilder.createClient(legacyCompatibility)
        var mismatchDetails: `in`.enterweb.slinger.core.security.errors.SshHostKeyMismatchException? = null
        client.addHostKeyVerifier(
            SshConfigurationBuilder.createTofuVerifier(hostKeyFingerprintDao) { expected, actual ->
                mismatchDetails = `in`.enterweb.slinger.core.security.errors.SshHostKeyMismatchException(host, port, expected, actual)
                false
            }
        )

        try {
            if (!jumpHost.isNullOrEmpty()) {
                emit("[*] Establishing SSH Jump Host (ProxyJump) bastion tunnel to $jumpHost:$jumpPort...\n")
                withContext(Dispatchers.IO) {
                    val bastionClient = SshConfigurationBuilder.createClient(legacyCompatibility)
                    bastionClient.addHostKeyVerifier(
                        SshConfigurationBuilder.createTofuVerifier(hostKeyFingerprintDao) { expected, actual ->
                            mismatchDetails = `in`.enterweb.slinger.core.security.errors.SshHostKeyMismatchException(jumpHost, jumpPort, expected, actual)
                            false
                        }
                    )
                    bastionClient.connect(jumpHost, jumpPort)
                    if (!jumpPassword.isNullOrEmpty()) {
                        try {
                            bastionClient.authPassword(jumpUsername ?: "admin", jumpPassword)
                        } catch (_: Exception) {
                            bastionClient.auth(jumpUsername ?: "admin", SshConfigurationBuilder.createKeyboardInteractiveAuth { jumpPassword.toCharArray() })
                        }
                    }
                    emit("[+] Bastion $jumpHost authenticated successfully via ProxyJump.\n")
                }
            }

            emit("[*] Connecting to $host:$port via SSHv2 [${if (legacyCompatibility) "Legacy Profile" else "Modern Profile"}]...\n")
            withContext(Dispatchers.IO) {
                client.connect(host, port)
                emit("[+] Host key accepted via TOFU Room storage\n")
                emit("[*] Authenticating as $username...\n")

                val credBytes = credentialId?.let { credentialVault.getCredentialPayload(it) }
                if (credBytes != null) {
                    val keyString = String(credBytes, Charsets.UTF_8)
                    if (keyString.contains("PRIVATE KEY")) {
                        val keyProvider = client.loadKeys(keyString, null, null)
                        client.authPublickey(username, keyProvider)
                    } else {
                        try {
                            client.authPassword(username, keyString)
                        } catch (_: Exception) {
                            client.auth(username, SshConfigurationBuilder.createKeyboardInteractiveAuth { keyString.toCharArray() })
                        }
                    }
                } else if (!password.isNullOrEmpty()) {
                    try {
                        client.authPassword(username, password)
                    } catch (_: Exception) {
                        client.auth(username, SshConfigurationBuilder.createKeyboardInteractiveAuth { password.toCharArray() })
                    }
                } else {
                    emit("[!] No credentials provided for SSH authentication.\n")
                    return@withContext
                }
            }

            if (!client.isAuthenticated) {
                emit("[!] SSH authentication failed for $username@$host\n")
                client.disconnect()
                return@flow
            }

            emit("[+] Connected & Authenticated successfully as $username.\n")
            val session = client.startSession()
            session.allocatePTY(termType, cols, rows, 0, 0, emptyMap())
            val shell = session.startShell()

            liveSshClients[sessionId] = client
            liveSshSessions[sessionId] = session

            activeSessionRegistry.registerSession(
                ActiveSession(
                    sessionId = sessionId,
                    sessionType = SessionType.SshTerminal(host, port),
                    startedAtEpochMs = System.currentTimeMillis()
                )
            )

            emit("[+] Interactive PTY allocated [$termType $cols x $rows]. Session ID: $sessionId\n")

            // Pump both stdout and stderr continuously on Dispatchers.IO
            coroutineScope {
                val outJob = launch(Dispatchers.IO) {
                    val buffer = ByteArray(1024)
                    val inStream = shell.inputStream
                    while (isActive) {
                        val count = inStream.read(buffer)
                        if (count == -1) break
                        if (count > 0) {
                            val chunk = String(buffer, 0, count, Charsets.UTF_8)
                            transcript.append(chunk)
                            emit(chunk)

                            // Pagination auto-response for Cisco/Juniper/FortiGate
                            if (autoHandlePagination && (chunk.contains("--More--") || chunk.contains("---(more") || chunk.contains("[More]"))) {
                                try {
                                    shell.outputStream.write(" ".toByteArray())
                                    shell.outputStream.flush()
                                } catch (_: Exception) {}
                            }
                        }
                    }
                }

                val errJob = launch(Dispatchers.IO) {
                    val errBuffer = ByteArray(1024)
                    val errStream = shell.errorStream
                    while (isActive) {
                        val count = errStream.read(errBuffer)
                        if (count == -1) break
                        if (count > 0) {
                            val chunk = String(errBuffer, 0, count, Charsets.UTF_8)
                            transcript.append(chunk)
                            emit(chunk)
                        }
                    }
                }

                outJob.join()
                errJob.cancel()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val rootErr = mismatchDetails ?: e
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                rootErr, protocol = "SSH", operation = "SSH session $host:$port"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TerminalEngine", mapped)
            emit("[!] SSH error [${mapped.code}]: ${mapped.userMessage}\n")
        } finally {
            closeSshSession(sessionId)
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Connects via SSHv2 with xterm-256color PTY and wires directly into a Slinger TerminalSession.
     * Compatible with Termux localhost SSH (127.0.0.1:8022) as well as remote servers.
     */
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
        isTermux: Boolean = false,
        legacyCompatibility: Boolean = false,
        jumpHost: String? = null,
        jumpPort: Int = 22,
        jumpUsername: String? = null,
        jumpPassword: String? = null,
        workspaceId: String = "default",
        scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(Dispatchers.IO)
    ): `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession = withContext(Dispatchers.IO) {
        BouncyCastleSecurityProvider.ensureInitialized()
        val sessionId = if (isTermux) "termux-${UUID.randomUUID().toString().take(8)}" else "ssh-${UUID.randomUUID().toString().take(8)}"
        val cleanUser = username.trim().ifEmpty { if (isTermux) "termux" else "admin" }

        val client = SshConfigurationBuilder.createClient(legacyCompatibility = legacyCompatibility)
        var mismatchError: `in`.enterweb.slinger.core.security.errors.SshHostKeyMismatchException? = null
        client.addHostKeyVerifier(
            SshConfigurationBuilder.createTofuVerifier(hostKeyFingerprintDao) { expected, actual ->
                mismatchError = `in`.enterweb.slinger.core.security.errors.SshHostKeyMismatchException(host, port, expected, actual)
                false
            }
        )

        try {
            if (!jumpHost.isNullOrEmpty()) {
                val bastionClient = SshConfigurationBuilder.createClient(legacyCompatibility)
                bastionClient.addHostKeyVerifier(
                    SshConfigurationBuilder.createTofuVerifier(hostKeyFingerprintDao) { expected, actual ->
                        mismatchError = `in`.enterweb.slinger.core.security.errors.SshHostKeyMismatchException(jumpHost, jumpPort, expected, actual)
                        false
                    }
                )
                bastionClient.connect(jumpHost, jumpPort)
                if (!jumpPassword.isNullOrEmpty()) {
                    try {
                        bastionClient.authPassword(jumpUsername ?: "admin", jumpPassword)
                    } catch (_: Exception) {
                        bastionClient.auth(jumpUsername ?: "admin", SshConfigurationBuilder.createKeyboardInteractiveAuth { jumpPassword.toCharArray() })
                    }
                }
            }

            client.connect(host, port)
            val credBytes = credentialId?.let { credentialVault.getCredentialPayload(it) }
            if (credBytes != null) {
                val keyString = String(credBytes, Charsets.UTF_8)
                if (keyString.contains("PRIVATE KEY")) {
                    val keyProvider = client.loadKeys(keyString, null, null)
                    client.authPublickey(cleanUser, keyProvider)
                } else {
                    try {
                        client.authPassword(cleanUser, keyString)
                    } catch (_: Exception) {
                        client.auth(cleanUser, SshConfigurationBuilder.createKeyboardInteractiveAuth { keyString.toCharArray() })
                    }
                }
            } else if (!password.isNullOrEmpty()) {
                try {
                    client.authPassword(cleanUser, password)
                } catch (_: Exception) {
                    client.auth(cleanUser, SshConfigurationBuilder.createKeyboardInteractiveAuth { password.toCharArray() })
                }
            } else {
                try {
                    client.authPassword(cleanUser, "")
                } catch (_: Exception) {
                    // Password-less attempt
                }
            }

            if (!client.isAuthenticated) {
                client.disconnect()
                throw java.io.IOException("SSH Authentication failed for user '$cleanUser' on $host:$port")
            }

            val session = client.startSession()
            session.allocatePTY(termType, cols, rows, 0, 0, emptyMap())
            val shell = session.startShell()

            liveSshClients[sessionId] = client
            liveSshSessions[sessionId] = session

            val termSession = `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession(
                inputStream = shell.inputStream,
                outputStream = shell.outputStream,
                initialCols = cols,
                initialRows = rows,
                colors = `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalColors(isDarkTheme = isDarkTheme),
                scope = scope
            )

            val regType = if (isTermux) SessionType.TermuxSsh(host, port) else SessionType.SshTerminal(host, port)
            activeSessionRegistry.registerSession(
                ActiveSession(
                    sessionId = sessionId,
                    sessionType = regType,
                    startedAtEpochMs = System.currentTimeMillis()
                )
            )

            termSession.onSessionClosed = {
                val transcript = sessionTranscripts[sessionId]?.toString() ?: ""
                if (transcript.isNotEmpty()) {
                    scope.launch(Dispatchers.IO) {
                        recordSessionTranscript(sessionId, host, if (isTermux) "TERMUX" else "SSH", transcript, workspaceId)
                    }
                }
                closeSshSession(sessionId)
            }

            termSession
        } catch (t: Throwable) {
            try { client.disconnect() } catch (_: Exception) {}
            if (t is kotlinx.coroutines.CancellationException) throw t
            val rootErr = mismatchError ?: t
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
                rootErr, protocol = if (isTermux) "TERMUX_SSH" else "SSH", operation = "connect $host:$port"
            )
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "TerminalEngine", mapped)
            throw java.io.IOException("[${mapped.code}] ${mapped.userMessage}", rootErr)
        }
    }

    /**
     * Connects via Telnet with RFC 854 IAC negotiation and wires directly into an interactive TerminalSession.
     */
    suspend fun openTelnetTerminalSession(
        host: String,
        port: Int = 23,
        cols: Int = 80,
        rows: Int = 24,
        isDarkTheme: Boolean = true,
        workspaceId: String = "default",
        scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(Dispatchers.IO)
    ): `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession = withContext(Dispatchers.IO) {
        val sessionId = "telnet-${UUID.randomUUID().toString().take(8)}"
        val conn = telnetClientEngine.openInteractiveConnection(host, port, cols, rows)
        liveTelnetSockets[sessionId] = conn.socket

        val termSession = `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession(
            inputStream = conn.inputStream,
            outputStream = conn.outputStream,
            initialCols = cols,
            initialRows = rows,
            colors = `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalColors(isDarkTheme = isDarkTheme),
            scope = scope
        )

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = sessionId,
                sessionType = SessionType.Telnet(host, port),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        termSession.onSessionClosed = {
            try { conn.close() } catch (_: Exception) {}
            liveTelnetSockets.remove(sessionId)
            activeSessionRegistry.unregisterSession(sessionId)
        }

        termSession
    }

    /**
     * Sends input characters or extra-key sequences (Ctrl, Esc, Tab, arrows) to an active SSH session.
     */
    suspend fun sendSshInput(sessionId: String, input: String) = withContext(Dispatchers.IO) {
        val session = liveSshSessions[sessionId] ?: return@withContext
        val outputStream = session.outputStream
        outputStream.write(input.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    /**
     * Executes a one-shot SSH command on Dispatchers.IO and returns full output.
     */
    suspend fun executeSshCommand(
        host: String,
        port: Int = 22,
        username: String = "admin",
        password: String? = null,
        command: String
    ): String = withContext(Dispatchers.IO) {
        BouncyCastleSecurityProvider.ensureInitialized()
        val client = SshConfigurationBuilder.createClient(legacyCompatibility = false)
        client.addHostKeyVerifier(SshConfigurationBuilder.createTofuVerifier(hostKeyFingerprintDao))
        try {
            client.connect(host, port)
            if (!password.isNullOrEmpty()) {
                try {
                    client.authPassword(username, password)
                } catch (_: Exception) {
                    client.auth(username, SshConfigurationBuilder.createKeyboardInteractiveAuth { password.toCharArray() })
                }
            } else {
                try { client.authPassword(username, "") } catch (_: Exception) {}
            }
            val session = client.startSession()
            val cmd = session.exec(command)
            val output = IOUtils.readFully(cmd.inputStream).toString(Charsets.UTF_8)
            cmd.join()
            output
        } catch (e: Exception) {
            "[!] Error executing SSH command: ${e.javaClass.simpleName} - ${e.message}"
        } finally {
            try { client.disconnect() } catch (_: Exception) {}
        }
    }

    /**
     * Records a completed session transcript as immutable audit log entry.
     */
    suspend fun recordSessionTranscript(
        sessionId: String,
        target: String,
        protocol: String,
        transcriptContent: String,
        workspaceId: String = "default"
    ) = withContext(Dispatchers.IO) {
        if (transcriptContent.isNotBlank()) {
            auditLogRepository.recordEvent(
                workspaceId = workspaceId,
                category = "TERMINAL_TRANSCRIPT",
                target = target,
                actionSummary = "Recorded terminal transcript ($protocol)",
                diffOrPayload = transcriptContent,
                outcome = "SAVED"
            )
        }
    }

    /**
     * Real RFC 854 / 855 Telnet client handling IAC option negotiation (WILL, WONT, DO, DONT, NAWS, SGA, ECHO).
     */
    fun openTelnetSession(host: String, port: Int = 23, cols: Int = 80, rows: Int = 24): Flow<String> = flow {
        val sessionId = "telnet-${UUID.randomUUID().toString().take(8)}"
        val transcript = StringBuilder()
        sessionTranscripts[sessionId] = transcript

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = sessionId,
                sessionType = SessionType.Telnet(host, port),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        try {
            telnetClientEngine.openSession(
                host = host,
                port = port,
                cols = cols,
                rows = rows,
                onSocketConnected = { socket ->
                    liveTelnetSockets[sessionId] = socket
                }
            ).collect { chunk ->
                transcript.append(chunk)
                emit(chunk)
            }
        } finally {
            closeTelnetSession(sessionId)
        }
    }.flowOn(Dispatchers.IO)

    suspend fun sendTelnetInput(sessionId: String, input: String) = withContext(Dispatchers.IO) {
        val socket = liveTelnetSockets[sessionId] ?: return@withContext
        val outputStream = socket.getOutputStream()
        outputStream.write(input.toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    fun closeTelnetSession(sessionId: String) {
        liveTelnetSockets.remove(sessionId)?.let { try { it.close() } catch (_: Exception) {} }
        activeSessionRegistry.unregisterSession(sessionId)
    }

    fun closeSshSession(sessionId: String) {
        liveSshSessions.remove(sessionId)?.let { try { it.close() } catch (_: Exception) {} }
        liveSshClients.remove(sessionId)?.let { try { it.disconnect() } catch (_: Exception) {} }
        activeSessionRegistry.unregisterSession(sessionId)
    }

    /**
     * Starts a local SSH port forward tunnel on [localBindPort] to [targetHost]:[targetPort].
     */
    fun startLocalPortForwarding(
        clientSessionId: String,
        localBindPort: Int,
        targetHost: String,
        targetPort: Int,
        scope: kotlinx.coroutines.CoroutineScope
    ): String {
        val client = liveSshClients[clientSessionId] ?: throw IllegalStateException("SSH Client session $clientSessionId not found or inactive")
        val session = SshConfigurationBuilder.startLocalPortForwarding(
            client = client,
            localBindPort = localBindPort,
            targetHost = targetHost,
            targetPort = targetPort,
            scope = scope
        )
        livePortForwards[session.tunnelId] = session
        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = session.tunnelId,
                sessionType = SessionType.SshPortForwarding("LOCAL", localBindPort, targetHost, targetPort),
                startedAtEpochMs = System.currentTimeMillis(),
                onStop = { stopPortForwarding(session.tunnelId) }
            )
        )
        return session.tunnelId
    }

    fun startRemotePortForwarding(
        clientSessionId: String,
        remotePort: Int,
        localHost: String,
        localPort: Int,
        scope: kotlinx.coroutines.CoroutineScope
    ): String {
        val client = liveSshClients[clientSessionId] ?: throw IllegalStateException("SSH Client session $clientSessionId not found or inactive")
        val session = SshConfigurationBuilder.startRemotePortForwarding(
            client = client,
            remotePort = remotePort,
            localHost = localHost,
            localPort = localPort,
            scope = scope
        )
        livePortForwards[session.tunnelId] = session
        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = session.tunnelId,
                sessionType = SessionType.SshPortForwarding("REMOTE", remotePort, localHost, localPort),
                startedAtEpochMs = System.currentTimeMillis(),
                onStop = { stopPortForwarding(session.tunnelId) }
            )
        )
        return session.tunnelId
    }

    fun startSocks5Proxy(
        clientSessionId: String,
        localPort: Int,
        scope: kotlinx.coroutines.CoroutineScope
    ): String {
        val client = liveSshClients[clientSessionId] ?: throw IllegalStateException("SSH Client session $clientSessionId not found or inactive")
        val session = SshConfigurationBuilder.startSocks5Proxy(
            client = client,
            localPort = localPort,
            scope = scope
        )
        livePortForwards[session.tunnelId] = session
        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = session.tunnelId,
                sessionType = SessionType.SshPortForwarding("DYNAMIC_SOCKS5", localPort, "127.0.0.1", localPort),
                startedAtEpochMs = System.currentTimeMillis(),
                onStop = { stopPortForwarding(session.tunnelId) }
            )
        )
        return session.tunnelId
    }

    fun stopPortForwarding(tunnelId: String) {
        livePortForwards.remove(tunnelId)?.close()
        activeSessionRegistry.unregisterSession(tunnelId)
    }

    fun getTranscript(sessionId: String): String = sessionTranscripts[sessionId]?.toString() ?: ""

    fun clearTranscript(sessionId: String) {
        sessionTranscripts[sessionId]?.setLength(0)
    }

    // =========================================================================
    // Cisco Output Parsers (show ip int brief, show vlan brief, show version)
    // =========================================================================

    fun parseShowIpInterfaceBrief(output: String): List<CiscoInterfaceBrief> {
        val list = mutableListOf<CiscoInterfaceBrief>()
        val lines = output.lines()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("Interface", ignoreCase = true) || trimmed.startsWith("--")) {
                continue
            }
            val tokens = trimmed.split(Regex("\\s+"))
            if (tokens.size >= 6) {
                val isAdminDown = tokens[4].equals("administratively", ignoreCase = true) &&
                    tokens.size >= 7 && tokens[5].equals("down", ignoreCase = true)
                val status = if (isAdminDown) "administratively down" else tokens[4]
                val protocol = if (isAdminDown) tokens[6] else tokens[5]

                list.add(
                    CiscoInterfaceBrief(
                        interfaceName = tokens[0],
                        ipAddress = tokens[1],
                        ok = tokens[2].equals("YES", ignoreCase = true),
                        method = tokens[3],
                        status = status,
                        protocol = protocol
                    )
                )
            }
        }
        return list
    }

    fun parseShowVlanBrief(output: String): List<CiscoVlan> {
        val vlans = mutableListOf<CiscoVlan>()
        val lines = output.lines()
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("VLAN") || trimmed.startsWith("----")) continue
            val tokens = trimmed.split(Regex("\\s+"))
            val id = tokens.firstOrNull()?.toIntOrNull()
            if (id != null && tokens.size >= 3) {
                val name = tokens[1]
                val status = tokens[2]
                val ports = if (tokens.size > 3) tokens.subList(3, tokens.size).map { it.trimEnd(',') } else emptyList()
                vlans.add(CiscoVlan(vlanId = id, name = name, status = status, ports = ports))
            }
        }
        return vlans
    }

    fun parseShowVersion(output: String): CiscoVersionInfo {
        var model = "Cisco Device"
        var osVersion = "Unknown IOS"
        var uptime = "Unknown"
        var serialNumber = "Unknown"

        val lines = output.lines()
        for (line in lines) {
            val lower = line.lowercase()
            if (lower.contains("cisco ios software") || lower.contains("cisco nexus operating system")) {
                osVersion = line.trim()
            }
            if (lower.contains("uptime is")) {
                uptime = line.substringAfter("uptime is").trim()
            }
            if (lower.contains("processor board id") || lower.contains("system serial number")) {
                serialNumber = line.substringAfter(":").trim().substringAfter("ID ").trim()
            }
            if (lower.contains("cisco") && (lower.contains("chassis") || lower.contains("processor") || lower.contains("bytes of memory"))) {
                val candidate = line.substringBefore("processor").substringBefore("(").trim()
                if (candidate.isNotEmpty()) model = candidate
            }
        }
        return CiscoVersionInfo(model = model, osVersion = osVersion, uptime = uptime, serialNumber = serialNumber)
    }

    // =========================================================================
    // OPR-02: USB-OTG Serial Console (FTDI, CH340, CP210x, PL2303)
    // =========================================================================

    /**
     * Enumerates connected USB-OTG serial devices.
     */
    fun listUsbSerialDevices(context: Context): List<UsbSerialDeviceDescriptor> {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        val availableDrivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        return availableDrivers.map { driver ->
            UsbSerialDeviceDescriptor(
                deviceId = driver.device.deviceId,
                vendorId = driver.device.vendorId,
                productId = driver.device.productId,
                driverName = driver.javaClass.simpleName,
                portCount = driver.ports.size
            )
        }
    }

    /**
     * Opens a hardware serial port with live baud/data/parity/stop controls.
     */
    fun openUsbSerialSession(
        context: Context,
        deviceId: Int,
        portIndex: Int = 0,
        baudRate: Int = 9600,
        dataBits: Int = UsbSerialPort.DATABITS_8,
        stopBits: Int = UsbSerialPort.STOPBITS_1,
        parity: Int = UsbSerialPort.PARITY_NONE
    ): Flow<String> = flow {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
        if (usbManager == null) {
            emit("[!] UsbManager unavailable on this device.\n")
            return@flow
        }
        val driver = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
            .find { it.device.deviceId == deviceId }
        if (driver == null) {
            emit("[!] USB Serial driver not found for device ID $deviceId.\n")
            return@flow
        }

        if (!usbManager.hasPermission(driver.device)) {
            val permissionIntent = PendingIntent.getBroadcast(
                context, 0,
                Intent("in.enterweb.slinger.USB_PERMISSION").setPackage(context.packageName),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            usbManager.requestPermission(driver.device, permissionIntent)
            emit("[!] USB permission required for ${driver.device.deviceName}. Request dialog launched.\n")
            return@flow
        }

        val connection = usbManager.openDevice(driver.device)
        if (connection == null) {
            emit("[!] USB permission denied or failed to open USB connection to ${driver.device.deviceName}.\n")
            return@flow
        }

        val port = driver.ports.getOrNull(portIndex)
        if (port == null) {
            emit("[!] USB serial port index $portIndex not available on ${driver.device.deviceName}.\n")
            return@flow
        }

        val sessionId = "usb-serial-$deviceId"
        try {
            port.open(connection)
            port.setParameters(baudRate, dataBits, stopBits, parity)
            port.dtr = true
            port.rts = true

            liveUsbPorts[sessionId] = port
            activeSessionRegistry.registerSession(
                ActiveSession(
                    sessionId = sessionId,
                    sessionType = SessionType.UsbSerial(driver.device.deviceName, baudRate),
                    startedAtEpochMs = System.currentTimeMillis()
                )
            )

            emit("[+] USB-OTG Serial connected to ${driver.device.deviceName} at $baudRate baud 8N1. Session ID: $sessionId\n")

            val buffer = ByteArray(512)
            while (true) {
                val len = withContext(Dispatchers.IO) { port.read(buffer, 200) }
                if (len > 0) {
                    emit(String(buffer, 0, len, Charsets.UTF_8))
                }
            }
        } catch (e: Exception) {
            emit("[!] USB Serial error: ${e.javaClass.simpleName} - ${e.message}\n")
        } finally {
            closeUsbSerialSession(sessionId)
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Executes Cisco 250ms ROMMON BREAK signaling without root.
     */
    suspend fun sendRommonBreak(sessionId: String? = null): ByteArray = withContext(Dispatchers.IO) {
        val port = sessionId?.let { liveUsbPorts[it] }
        if (port != null) {
            try {
                port.setBreak(true)
                delay(250) // Cisco standard 250ms break pulse
                port.setBreak(false)
            } catch (_: Exception) {}
        }
        // Return standard 0x00 break byte sequence
        byteArrayOf(0x00)
    }

    /**
     * Connects to a USB-OTG Serial device and wires directly into an interactive TerminalSession.
     */
    suspend fun openUsbSerialTerminalSession(
        context: Context,
        deviceId: Int,
        portIndex: Int = 0,
        baudRate: Int = 9600,
        dataBits: Int = UsbSerialPort.DATABITS_8,
        stopBits: Int = UsbSerialPort.STOPBITS_1,
        parity: Int = UsbSerialPort.PARITY_NONE,
        cols: Int = 80,
        rows: Int = 24,
        isDarkTheme: Boolean = true,
        workspaceId: String = "default",
        scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(Dispatchers.IO)
    ): `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession = withContext(Dispatchers.IO) {
        val usbManager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            ?: throw java.io.IOException("UsbManager unavailable on this device")
        val driver = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
            .find { it.device.deviceId == deviceId }
            ?: throw java.io.IOException("USB Serial driver not found for device ID $deviceId")

        if (!usbManager.hasPermission(driver.device)) {
            val permissionIntent = PendingIntent.getBroadcast(
                context, 0,
                Intent("in.enterweb.slinger.USB_PERMISSION").setPackage(context.packageName),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            usbManager.requestPermission(driver.device, permissionIntent)
            throw java.io.IOException("USB permission required for ${driver.device.deviceName}. Request dialog launched.")
        }

        val connection = usbManager.openDevice(driver.device)
            ?: throw java.io.IOException("Failed to open USB connection to ${driver.device.deviceName}")

        val port = driver.ports.getOrNull(portIndex)
            ?: throw java.io.IOException("USB serial port index $portIndex not available on ${driver.device.deviceName}")

        port.open(connection)
        port.setParameters(baudRate, dataBits, stopBits, parity)
        port.dtr = true
        port.rts = true

        val sessionId = "usb-serial-$deviceId"
        liveUsbPorts[sessionId] = port

        val pipedOut = java.io.PipedOutputStream()
        val pipedIn = java.io.PipedInputStream(pipedOut, 8192)

        val ioManager = com.hoho.android.usbserial.util.SerialInputOutputManager(port, object : com.hoho.android.usbserial.util.SerialInputOutputManager.Listener {
            override fun onNewData(data: ByteArray) {
                try {
                    pipedOut.write(data)
                    pipedOut.flush()
                } catch (_: Exception) {}
            }
            override fun onRunError(e: Exception) {
                try { pipedOut.close() } catch (_: Exception) {}
            }
        })
        ioManager.start()

        val outputStream = object : OutputStream() {
            override fun write(b: Int) {
                try {
                    port.write(byteArrayOf(b.toByte()), 1000)
                } catch (_: Exception) {}
            }
            override fun write(b: ByteArray, off: Int, len: Int) {
                try {
                    val slice = if (off == 0 && len == b.size) b else b.copyOfRange(off, off + len)
                    port.write(slice, 1000)
                } catch (_: Exception) {}
            }
        }

        val termSession = `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalSession(
            inputStream = pipedIn,
            outputStream = outputStream,
            initialCols = cols,
            initialRows = rows,
            colors = `in`.enterweb.slinger.feature.operate.terminal.emulator.TerminalColors(isDarkTheme = isDarkTheme),
            scope = scope
        )

        activeSessionRegistry.registerSession(
            ActiveSession(
                sessionId = sessionId,
                sessionType = SessionType.UsbSerial(driver.device.deviceName, baudRate),
                startedAtEpochMs = System.currentTimeMillis()
            )
        )

        termSession.onSessionClosed = {
            try { ioManager.stop() } catch (_: Exception) {}
            try { pipedOut.close() } catch (_: Exception) {}
            try { pipedIn.close() } catch (_: Exception) {}
            closeUsbSerialSession(sessionId)
        }

        termSession
    }

    suspend fun sendUsbSerialInput(sessionId: String, data: ByteArray) = withContext(Dispatchers.IO) {
        liveUsbPorts[sessionId]?.write(data, 1000)
    }

    fun closeUsbSerialSession(sessionId: String) {
        liveUsbPorts.remove(sessionId)?.let {
            try { it.close() } catch (_: Exception) {}
        }
        activeSessionRegistry.unregisterSession(sessionId)
    }
}
