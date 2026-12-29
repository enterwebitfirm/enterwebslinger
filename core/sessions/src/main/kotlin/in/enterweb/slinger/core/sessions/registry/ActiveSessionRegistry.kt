package `in`.enterweb.slinger.core.sessions.registry

import kotlinx.coroutines.flow.StateFlow

sealed interface SessionType {
    data class SshTerminal(val host: String, val port: Int) : SessionType
    data class Telnet(val host: String, val port: Int) : SessionType
    data class RemoteDesktop(val protocol: String, val host: String, val port: Int) : SessionType
    data class SshPortForwarding(val tunnelType: String, val bindPort: Int, val destHost: String, val destPort: Int) : SessionType
    data class UsbSerial(val deviceName: String, val baudRate: Int) : SessionType
    data class LocalShell(val shellPath: String) : SessionType
    data class TermuxSsh(val host: String, val port: Int) : SessionType
    data class ContinuousMtr(val target: String) : SessionType
    data class IPerf3Run(val server: String, val mode: String) : SessionType
    data class PcapCapture(val interfaceName: String) : SessionType
    data class VpnTunnel(val configName: String) : SessionType
    data class StagingServer(val serverType: String, val port: Int) : SessionType
    data class TelemetryListener(val listenerType: String, val port: Int) : SessionType
}

data class ActiveSession(
    val sessionId: String,
    val sessionType: SessionType,
    val startedAtEpochMs: Long,
    val isBackground: Boolean = false,
    val onStop: (() -> Unit)? = null
)

interface ActiveSessionRegistry {
    val activeSessions: StateFlow<List<ActiveSession>>
    val sessions: StateFlow<List<ActiveSession>> get() = activeSessions
    fun registerSession(session: ActiveSession)
    fun unregisterSession(sessionId: String)
    fun getSession(sessionId: String): ActiveSession?
    fun killSession(sessionId: String) {
        unregisterSession(sessionId)
    }
}
