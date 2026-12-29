package `in`.enterweb.slinger.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import `in`.enterweb.slinger.MainActivity
import `in`.enterweb.slinger.R
import `in`.enterweb.slinger.core.network.vpn.VpnConnectionState
import `in`.enterweb.slinger.core.network.vpn.VpnSocketProtector
import `in`.enterweb.slinger.core.network.vpn.VpnStateTracker
import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.tiles.SlingerVpnTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.DatagramSocket
import java.net.Socket
import javax.inject.Inject

@AndroidEntryPoint
class SlingerVpnService : VpnService(), VpnSocketProtector {

    @Inject
    lateinit var activeSessionRegistry: ActiveSessionRegistry

    @Inject
    lateinit var vpnStateTracker: VpnStateTracker

    override fun protect(socket: Socket): Boolean = super.protect(socket)
    override fun protect(socket: DatagramSocket): Boolean = super.protect(socket)
    override fun protect(socketFd: Int): Boolean = super.protect(socketFd)

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private val sessionPrefix = "slinger_vpn_session"
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var lastTransportType: String = "UNKNOWN"

    override fun onCreate() {
        super.onCreate()
        vpnStateTracker.socketProtector = this
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        createNotificationChannel()
        registerNetworkHandoffObserver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_CONNECT
        when (action) {
            ACTION_DISCONNECT -> disconnectVpn(reason = "User requested disconnect.")
            ACTION_CONNECT -> {
                val profileId = intent?.getStringExtra(EXTRA_PROFILE_ID)
                val profileName = intent?.getStringExtra(EXTRA_PROFILE_NAME) ?: "Slinger VPN Tunnel"
                val profileProtocol = intent?.getStringExtra(EXTRA_PROFILE_PROTOCOL) ?: "WIREGUARD"
                val remoteEndpoint = intent?.getStringExtra(EXTRA_REMOTE_ENDPOINT).orEmpty()

                // Immediately satisfy Android 14+ foreground service startup contract before stopping
                val notification = buildStatusNotification(
                    title = "Slinger VPN: $profileName",
                    text = "Checking $profileProtocol tunnel backend..."
                )
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )

                vpnStateTracker.transitionTo(
                    targetState = VpnConnectionState.CONNECTING,
                    profileId = profileId,
                    profileName = profileName,
                    protocol = profileProtocol,
                    remoteEndpoint = remoteEndpoint,
                    statusMessage = "Validating $profileProtocol transport backend...",
                    activeNetworkType = lastTransportType
                )

                // Check for captive portal on underlying network before attempting tunnel establishment
                val activeCaps = connectivityManager?.activeNetwork?.let { connectivityManager?.getNetworkCapabilities(it) }
                if (activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true) {
                    val portalErr = SlingerError.ProtocolMismatch(
                        code = "ERR_VPN_CAPTIVE_PORTAL",
                        userMessage = "Captive portal detected on current network. Complete Wi-Fi sign-in before starting VPN.",
                        recoveryAction = RecoveryAction.RETRY,
                        technicalCause = "NET_CAPABILITY_CAPTIVE_PORTAL active during $profileProtocol connect",
                        protocol = profileProtocol
                    )
                    vpnStateTracker.appendLog("[Captive Portal] Underlying network requires sign-in. Aborting $profileProtocol connect.")
                    vpnStateTracker.transitionTo(
                        targetState = VpnConnectionState.ERROR,
                        profileId = profileId,
                        profileName = profileName,
                        protocol = profileProtocol,
                        statusMessage = portalErr.userMessage,
                        error = portalErr,
                        captivePortalDetected = true
                    )
                    disconnectVpn(reason = "Captive portal detected", keepErrorState = true)
                    return START_NOT_STICKY
                }

                // Refuse to establish a 0.0.0.0/0 TUN interface without an encrypted transport data plane.
                // Previously establishing a local sink TUN blackholed device IPv4 traffic while reporting "Connected".
                val message = "Tunnel data plane for $profileProtocol is not active in this build; refused to route device traffic."
                val unsupportedErr = SlingerError.UnsupportedDevice(
                    code = "ERR_VPN_DATA_PLANE_UNAVAILABLE",
                    userMessage = "Full-device $profileProtocol tunnel routing is disabled in this build to protect your connectivity.",
                    recoveryAction = RecoveryAction.VIEW_LOGS,
                    technicalCause = message,
                    protocol = profileProtocol
                )
                vpnStateTracker.appendLog("[Tunnel Safety Guard] $message")
                vpnStateTracker.transitionTo(
                    targetState = VpnConnectionState.ERROR,
                    profileId = null,
                    profileName = "",
                    protocol = profileProtocol,
                    statusMessage = message,
                    error = unsupportedErr
                )
                disconnectVpn(reason = "Data plane guard teardown", keepErrorState = true)
            }
        }
        return START_NOT_STICKY
    }

    private fun registerNetworkHandoffObserver() {
        val cm = connectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val transport = resolveTransport(caps)
                val hasCaptivePortal = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
                if (hasCaptivePortal && vpnStateTracker.state.value.connectionState == VpnConnectionState.CONNECTED) {
                    vpnStateTracker.appendLog("[Captive Portal] Underlying network $transport switched to captive portal.")
                    vpnStateTracker.transitionTo(
                        targetState = VpnConnectionState.RECONNECTING,
                        statusMessage = "Captive portal detected on $transport; awaiting sign-in.",
                        activeNetworkType = transport,
                        captivePortalDetected = true
                    )
                } else if (lastTransportType != "UNKNOWN" && lastTransportType != transport) {
                    SlingerLogger.i(
                        hub = "DEFEND",
                        module = "SlingerVpnService",
                        message = "Network handoff detected: $lastTransportType -> $transport",
                        protocol = vpnStateTracker.state.value.protocol.ifBlank { "VPN" }
                    )
                    if (vpnStateTracker.state.value.connectionState == VpnConnectionState.CONNECTED) {
                        vpnStateTracker.transitionTo(
                            targetState = VpnConnectionState.RECONNECTING,
                            statusMessage = "Network handoff $lastTransportType -> $transport; re-evaluating tunnel...",
                            activeNetworkType = transport,
                            reconnectAttempt = vpnStateTracker.state.value.reconnectAttempt + 1,
                            captivePortalDetected = hasCaptivePortal
                        )
                    }
                }
                lastTransportType = transport
            }

            override fun onLost(network: Network) {
                if (vpnStateTracker.state.value.connectionState == VpnConnectionState.CONNECTED) {
                    vpnStateTracker.appendLog("[Network Handoff] Underlying transport lost; transitioning to Reconnecting.")
                    vpnStateTracker.transitionTo(
                        targetState = VpnConnectionState.RECONNECTING,
                        statusMessage = "Underlying network lost; awaiting reconnect...",
                        reconnectAttempt = vpnStateTracker.state.value.reconnectAttempt + 1
                    )
                }
            }
        }

        try {
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
            val initialCaps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
            lastTransportType = initialCaps?.let { resolveTransport(it) } ?: "UNKNOWN"
        } catch (e: Exception) {
            SlingerLogger.w(
                hub = "DEFEND",
                module = "SlingerVpnService",
                message = "Could not register network handoff callback: ${e.javaClass.simpleName} - ${e.message}",
                protocol = "VPN"
            )
        }
    }

    private fun unregisterNetworkHandoffObserver() {
        val cb = networkCallback ?: return
        try {
            connectivityManager?.unregisterNetworkCallback(cb)
        } catch (e: Exception) {
            SlingerLogger.w(
                hub = "DEFEND",
                module = "SlingerVpnService",
                message = "NetworkCallback unregister failed: ${e.message}",
                protocol = "VPN"
            )
        } finally {
            networkCallback = null
        }
    }

    private fun resolveTransport(caps: NetworkCapabilities): String = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
        else -> "OTHER"
    }

    private fun disconnectVpn(reason: String = "Disconnected", keepErrorState: Boolean = false) {
        try {
            if (!keepErrorState && vpnStateTracker.state.value.connectionState != VpnConnectionState.DISCONNECTED) {
                vpnStateTracker.transitionTo(
                    targetState = VpnConnectionState.DISCONNECTING,
                    statusMessage = "Tearing down tunnel and restoring default routing/DNS..."
                )
            }

            tunInterface?.let { pfd ->
                try {
                    pfd.close()
                } catch (e: Exception) {
                    SlingerLogger.w("DEFEND", "SlingerVpnService", "Error closing TUN descriptor: ${e.message}", "VPN")
                }
            }
            tunInterface = null
            vpnStateTracker.socketProtector = null

            activeSessionRegistry.unregisterSession(sessionPrefix)

            if (_activeVpnState.value.isConnected) {
                vpnStateTracker.appendLog("[Tunnel Engine] VPN Tunnel Disconnected ($reason).")
            }

            _activeVpnState.value = ActiveVpnState(isConnected = false)
            _totalTxBytes.value = 0L

            if (!keepErrorState) {
                vpnStateTracker.transitionTo(
                    targetState = VpnConnectionState.DISCONNECTED,
                    profileId = null,
                    profileName = "",
                    statusMessage = reason,
                    captivePortalDetected = false
                )
            }
            syncTileState()

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } catch (e: Exception) {
            SlingerLogger.e(
                hub = "DEFEND",
                module = "SlingerVpnService",
                message = "Error during VPN teardown: ${e.javaClass.simpleName} - ${e.message}",
                protocol = "VPN",
                errorCode = "ERR_VPN_TEARDOWN"
            )
        }
    }

    private fun syncTileState() {
        serviceScope.launch {
            try {
                TileService.requestListeningState(
                    this@SlingerVpnService,
                    ComponentName(this@SlingerVpnService, SlingerVpnTileService::class.java)
                )
            } catch (e: Exception) {
                SlingerLogger.w(
                    hub = "DEFEND",
                    module = "SlingerVpnService",
                    message = "Quick Settings tile sync skipped: ${e.message}",
                    protocol = "VPN"
                )
            }
        }
    }

    override fun onRevoke() {
        vpnStateTracker.appendLog("[VPN System] VPN permission revoked by Android system.")
        val revokeErr = SlingerError.PermissionDenied(
            code = "ERR_VPN_REVOKED",
            userMessage = "VPN permission was revoked by Android. Grant VPN permission to reconnect.",
            recoveryAction = RecoveryAction.GRANT_PERMISSION,
            technicalCause = "VpnService.onRevoke() invoked by OS",
            protocol = vpnStateTracker.state.value.protocol.ifBlank { "VPN" }
        )
        vpnStateTracker.transitionTo(
            targetState = VpnConnectionState.ERROR,
            statusMessage = revokeErr.userMessage,
            error = revokeErr
        )
        disconnectVpn(reason = "Permission revoked", keepErrorState = true)
        super.onRevoke()
    }

    override fun onDestroy() {
        unregisterNetworkHandoffObserver()
        disconnectVpn(reason = "Service destroyed", keepErrorState = vpnStateTracker.state.value.connectionState == VpnConnectionState.ERROR)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Slinger VPN Active Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows real-time connection status for VPN tunnel sessions"
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    private fun buildStatusNotification(title: String, text: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val pendingOpenIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(this, SlingerVpnService::class.java).apply {
            action = ACTION_DISCONNECT
        }
        val pendingDisconnectIntent = PendingIntent.getService(
            this,
            1,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_slinger_vpn)
            .setContentIntent(pendingOpenIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "DISCONNECT", pendingDisconnectIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    data class ActiveVpnState(
        val isConnected: Boolean = false,
        val profileName: String = "",
        val protocol: String = "",
        val virtualIp: String = ""
    )

    companion object {
        const val ACTION_CONNECT = "in.enterweb.slinger.action.VPN_CONNECT"
        const val ACTION_DISCONNECT = "in.enterweb.slinger.action.VPN_DISCONNECT"

        const val EXTRA_PROFILE_ID = "extra_profile_id"
        const val EXTRA_PROFILE_NAME = "extra_profile_name"
        const val EXTRA_PROFILE_PROTOCOL = "extra_profile_protocol"
        const val EXTRA_REMOTE_ENDPOINT = "extra_remote_endpoint"
        const val EXTRA_DNS_SERVERS = "extra_dns_servers"
        const val EXTRA_MTU = "extra_mtu"
        const val EXTRA_SPLIT_MODE = "extra_split_mode"
        const val EXTRA_SPLIT_PACKAGES = "extra_split_packages"
        const val EXTRA_VIRTUAL_IPV4 = "extra_virtual_ipv4"
        const val EXTRA_VIRTUAL_IPV6 = "extra_virtual_ipv6"
        const val EXTRA_LAN_BYPASS = "extra_lan_bypass"

        private const val CHANNEL_ID = "slinger_vpn_channel"
        private const val NOTIFICATION_ID = 2001

        private val _activeVpnState = MutableStateFlow(ActiveVpnState())
        val activeVpnState: StateFlow<ActiveVpnState> = _activeVpnState.asStateFlow()

        private val _totalTxBytes = MutableStateFlow(0L)
        val totalTxBytes: StateFlow<Long> = _totalTxBytes.asStateFlow()
    }
}
