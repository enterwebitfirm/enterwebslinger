package `in`.enterweb.slinger.core.network.vpn

import `in`.enterweb.slinger.core.security.PiiRedactor
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.logging.LogSeverity
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.DatagramSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

interface VpnSocketProtector {
    fun protect(socket: Socket): Boolean
    fun protect(socket: DatagramSocket): Boolean
    fun protect(socketFd: Int): Boolean
}

/**
 * Strict multi-protocol VPN lifecycle state machine across WireGuard, OpenVPN, L2TP, PPTP, IKEv2, and SSL VPN.
 */
enum class VpnConnectionState(val label: String) {
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting"),
    DISCONNECTING("Disconnecting"),
    ERROR("Error")
}

object VpnStateMachine {
    private val allowedTransitions: Map<VpnConnectionState, Set<VpnConnectionState>> = mapOf(
        VpnConnectionState.DISCONNECTED to setOf(
            VpnConnectionState.CONNECTING,
            VpnConnectionState.ERROR,
            VpnConnectionState.DISCONNECTED
        ),
        VpnConnectionState.CONNECTING to setOf(
            VpnConnectionState.CONNECTED,
            VpnConnectionState.RECONNECTING,
            VpnConnectionState.DISCONNECTING,
            VpnConnectionState.ERROR,
            VpnConnectionState.DISCONNECTED
        ),
        VpnConnectionState.CONNECTED to setOf(
            VpnConnectionState.RECONNECTING,
            VpnConnectionState.DISCONNECTING,
            VpnConnectionState.ERROR,
            VpnConnectionState.DISCONNECTED
        ),
        VpnConnectionState.RECONNECTING to setOf(
            VpnConnectionState.CONNECTED,
            VpnConnectionState.DISCONNECTING,
            VpnConnectionState.ERROR,
            VpnConnectionState.DISCONNECTED
        ),
        VpnConnectionState.DISCONNECTING to setOf(
            VpnConnectionState.DISCONNECTED,
            VpnConnectionState.ERROR
        ),
        VpnConnectionState.ERROR to setOf(
            VpnConnectionState.CONNECTING,
            VpnConnectionState.RECONNECTING,
            VpnConnectionState.DISCONNECTING,
            VpnConnectionState.DISCONNECTED,
            VpnConnectionState.ERROR
        )
    )

    fun canTransition(from: VpnConnectionState, to: VpnConnectionState): Boolean {
        return allowedTransitions[from]?.contains(to) ?: false
    }
}

data class VpnTunnelState(
    val isConnected: Boolean = false,
    val connectionState: VpnConnectionState = if (isConnected) VpnConnectionState.CONNECTED else VpnConnectionState.DISCONNECTED,
    val profileId: String? = null,
    val profileName: String = "",
    val protocol: String = "",
    val virtualIp: String = "10.66.0.2",
    val virtualIpv6: String? = null,
    val remoteEndpoint: String = "",
    val startedAtEpochMs: Long = 0L,
    val totalTxBytes: Long = 0L,
    val totalRxBytes: Long = 0L,
    val txRateKbps: Double = 0.0,
    val rxRateKbps: Double = 0.0,
    val lastHandshakeEpochMs: Long = 0L,
    val statusMessage: String = "Disconnected",
    val lastError: SlingerError? = null,
    val activeNetworkType: String = "UNKNOWN",
    val reconnectAttempt: Int = 0,
    val captivePortalDetected: Boolean = false
)

@Singleton
class VpnStateTracker @Inject constructor() : VpnSocketProtector {

    private val lock = Any()

    @Volatile
    var socketProtector: VpnSocketProtector? = null

    override fun protect(socket: Socket): Boolean = socketProtector?.protect(socket) ?: false
    override fun protect(socket: DatagramSocket): Boolean = socketProtector?.protect(socket) ?: false
    override fun protect(socketFd: Int): Boolean = socketProtector?.protect(socketFd) ?: false

    private val _state = MutableStateFlow(VpnTunnelState())
    val state: StateFlow<VpnTunnelState> = _state.asStateFlow()

    private val _logLines = MutableStateFlow<List<String>>(
        listOf("[VPN Workbench] Standby. Select profile to initiate tunnel.")
    )
    val logLines: StateFlow<List<String>> = _logLines.asStateFlow()

    /**
     * Validates and applies a state transition according to [VpnStateMachine].
     * Returns `true` if the transition succeeded, or `false` if rejected as invalid.
     */
    fun transitionTo(
        targetState: VpnConnectionState,
        profileId: String? = _state.value.profileId,
        profileName: String = _state.value.profileName,
        protocol: String = _state.value.protocol,
        remoteEndpoint: String = _state.value.remoteEndpoint,
        virtualIp: String = _state.value.virtualIp,
        statusMessage: String = targetState.label,
        error: SlingerError? = null,
        activeNetworkType: String = _state.value.activeNetworkType,
        reconnectAttempt: Int = if (targetState == VpnConnectionState.CONNECTED || targetState == VpnConnectionState.DISCONNECTED) 0 else _state.value.reconnectAttempt,
        captivePortalDetected: Boolean = _state.value.captivePortalDetected
    ): Boolean {
        val current: VpnTunnelState
        val next: VpnTunnelState
        synchronized(lock) {
            current = _state.value
            if (!VpnStateMachine.canTransition(current.connectionState, targetState)) {
                SlingerLogger.w(
                    hub = "DEFEND",
                    module = "VpnStateMachine",
                    message = "Rejected invalid VPN transition ${current.connectionState} -> $targetState",
                    protocol = protocol.ifBlank { null },
                    errorCode = "ERR_VPN_INVALID_TRANSITION"
                )
                return false
            }

            val safeMessage = PiiRedactor.redact(statusMessage)
            next = current.copy(
                isConnected = targetState == VpnConnectionState.CONNECTED,
                connectionState = targetState,
                profileId = profileId,
                profileName = profileName,
                protocol = protocol,
                remoteEndpoint = remoteEndpoint,
                virtualIp = virtualIp,
                startedAtEpochMs = if (targetState == VpnConnectionState.CONNECTED && current.startedAtEpochMs == 0L) {
                    System.currentTimeMillis()
                } else if (targetState == VpnConnectionState.DISCONNECTED) {
                    0L
                } else {
                    current.startedAtEpochMs
                },
                txRateKbps = if (targetState == VpnConnectionState.CONNECTED) current.txRateKbps else 0.0,
                rxRateKbps = if (targetState == VpnConnectionState.CONNECTED) current.rxRateKbps else 0.0,
                statusMessage = safeMessage,
                lastError = if (targetState == VpnConnectionState.CONNECTED || targetState == VpnConnectionState.DISCONNECTED) null else error ?: current.lastError,
                activeNetworkType = activeNetworkType,
                reconnectAttempt = reconnectAttempt,
                captivePortalDetected = captivePortalDetected
            )
            _state.value = next
        }

        val severity = when (targetState) {
            VpnConnectionState.ERROR -> LogSeverity.ERROR
            VpnConnectionState.RECONNECTING -> LogSeverity.WARN
            else -> LogSeverity.INFO
        }
        SlingerLogger.log(
            severity = severity,
            hub = "DEFEND",
            module = "VpnStateMachine",
            message = "${current.connectionState} -> $targetState ($profileName): ${next.statusMessage}",
            protocol = protocol.ifBlank { "VPN" },
            errorCode = error?.code
        )
        return true
    }

    /**
     * Backward-compatible state update that keeps [VpnTunnelState.connectionState] consistent with [VpnTunnelState.isConnected].
     */
    fun updateState(newState: VpnTunnelState) {
        synchronized(lock) {
            val resolvedState = if (newState.isConnected && newState.connectionState != VpnConnectionState.CONNECTED) {
                VpnConnectionState.CONNECTED
            } else if (!newState.isConnected && newState.connectionState == VpnConnectionState.CONNECTED) {
                VpnConnectionState.DISCONNECTED
            } else {
                newState.connectionState
            }
            _state.value = newState.copy(
                connectionState = resolvedState,
                isConnected = resolvedState == VpnConnectionState.CONNECTED,
                statusMessage = PiiRedactor.redact(newState.statusMessage)
            )
        }
    }

    fun appendLog(line: String) {
        val safeLine = PiiRedactor.redact(line)
        synchronized(lock) {
            _logLines.value = (_logLines.value + safeLine).takeLast(150)
        }
        val severity = when {
            safeLine.contains("error", ignoreCase = true) || safeLine.contains("failed", ignoreCase = true) -> LogSeverity.ERROR
            safeLine.contains("warning", ignoreCase = true) ||
                safeLine.contains("guard", ignoreCase = true) ||
                safeLine.contains("captive", ignoreCase = true) ||
                safeLine.contains("denied", ignoreCase = true) ||
                safeLine.contains("cancelled", ignoreCase = true) ||
                safeLine.contains("canceled", ignoreCase = true) ||
                safeLine.contains("revoked", ignoreCase = true) -> LogSeverity.WARN
            else -> LogSeverity.INFO
        }
        SlingerLogger.log(
            severity = severity,
            hub = "DEFEND",
            module = "VPN",
            message = safeLine,
            protocol = _state.value.protocol.ifBlank { "VPN" }
        )
    }

    fun clearLogs() {
        synchronized(lock) {
            _logLines.value = emptyList()
        }
    }
}
