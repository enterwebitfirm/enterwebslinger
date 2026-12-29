package `in`.enterweb.slinger.feature.pulse.tools

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.network.LocalNetworkGate
import `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus
import `in`.enterweb.slinger.feature.pulse.data.AdminPort
import `in`.enterweb.slinger.feature.pulse.data.GatewayProtocol
import `in`.enterweb.slinger.feature.pulse.data.NetworkDashboardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NetworkDashboardUiState(
    val interfaceName: String = "---",
    val transportType: String = "Unknown",
    val ssid: String? = null,
    val bssid: String? = null,
    val rssiDbm: Int? = null,
    val linkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val ipv4: String? = null,
    val ipv6: String? = null,
    val prefixLength: Int? = null,
    val gatewayIpv4: String? = null,
    val gatewayIpv6: String? = null,
    val selectedProtocol: GatewayProtocol = GatewayProtocol.IPV4,
    val activeGatewayIp: String? = null,
    val detectedAdminPorts: List<AdminPort> = emptyList(),
    val isProbingAdminPorts: Boolean = false,
    val recommendedAdminUrl: String? = null,
    val isProbeBlocked: Boolean = false,
    val dnsServers: List<String> = emptyList(),
    val downBandwidthKbps: Int = 0,
    val upBandwidthKbps: Int = 0,
    val txBytesPerSec: Long = 0,
    val rxBytesPerSec: Long = 0,
    val isConnected: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null,
    val permissionStatus: LocalNetworkPermissionStatus = LocalNetworkPermissionStatus.NOT_REQUIRED
) {
    val gateway: String?
        get() = activeGatewayIp ?: gatewayIpv4 ?: gatewayIpv6
}

@HiltViewModel
@SuppressLint("MissingPermission")
class NetworkDashboardViewModel @Inject constructor(
    application: Application,
    private val localNetworkGate: LocalNetworkGate,
    private val repository: NetworkDashboardRepository
) : AndroidViewModel(application) {

    private val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = application.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val _uiState = MutableStateFlow(NetworkDashboardUiState())
    val uiState: StateFlow<NetworkDashboardUiState> = _uiState.asStateFlow()

    private var previousTxBytes = TrafficStats.getTotalTxBytes()
    private var previousRxBytes = TrafficStats.getTotalRxBytes()
    private var trafficPollingJob: Job? = null

    private val processLifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> startTrafficStatsPolling()
            Lifecycle.Event.ON_STOP -> {
                trafficPollingJob?.cancel()
                trafficPollingJob = null
            }
            else -> Unit
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            updateFromCapabilities(capabilities)
        }

        override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
            updateFromLinkProperties(linkProperties)
        }

        override fun onLost(network: Network) {
            _uiState.update {
                it.copy(
                    isConnected = false,
                    interfaceName = "---",
                    transportType = "Disconnected",
                    ipv4 = null,
                    ipv6 = null,
                    gatewayIpv4 = null,
                    gatewayIpv6 = null,
                    activeGatewayIp = null,
                    detectedAdminPorts = emptyList(),
                    dnsServers = emptyList()
                )
            }
        }

        override fun onAvailable(network: Network) {
            _uiState.update { it.copy(isConnected = true) }
            connectivityManager.getLinkProperties(network)?.let { updateFromLinkProperties(it) }
            connectivityManager.getNetworkCapabilities(network)?.let { updateFromCapabilities(it) }
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(processLifecycleObserver)
        checkPermissions()
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        } catch (_: SecurityException) {
            // Permission not granted
        }

        refresh()
        startTrafficStatsPolling()
    }

    fun getRequiredPermissions(): List<String> = localNetworkGate.getRequiredPermissions()

    fun checkPermissions() {
        val status = localNetworkGate.checkPermissionStatus()
        _uiState.update { it.copy(permissionStatus = status) }
    }

    fun setGatewayProtocol(protocol: GatewayProtocol) {
        val activeIp = when (protocol) {
            GatewayProtocol.IPV4 -> _uiState.value.gatewayIpv4 ?: _uiState.value.gatewayIpv6
            GatewayProtocol.IPV6 -> _uiState.value.gatewayIpv6 ?: _uiState.value.gatewayIpv4
            GatewayProtocol.AUTO -> _uiState.value.gatewayIpv4 ?: _uiState.value.gatewayIpv6
        }
        _uiState.update {
            it.copy(
                selectedProtocol = protocol,
                activeGatewayIp = activeIp,
                detectedAdminPorts = emptyList(),
                recommendedAdminUrl = null
            )
        }
        if (activeIp != null) {
            probeAdminPorts(activeIp, protocol)
        }
    }

    fun probeAdminPorts(targetIp: String? = _uiState.value.activeGatewayIp, protocol: GatewayProtocol = _uiState.value.selectedProtocol) {
        val ip = targetIp ?: return
        _uiState.update { it.copy(isProbingAdminPorts = true, isProbeBlocked = false) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = repository.preScanManagementPorts(ip, protocol)
                _uiState.update {
                    it.copy(
                        isProbingAdminPorts = false,
                        detectedAdminPorts = result.openPorts,
                        recommendedAdminUrl = result.recommendedUrl,
                        isProbeBlocked = result.isProbeBlocked
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProbingAdminPorts = false,
                        isProbeBlocked = true,
                        recommendedAdminUrl = "http://$ip"
                    )
                }
            }
        }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                checkPermissions()
                val activeNetwork = connectivityManager.activeNetwork
                if (activeNetwork != null) {
                    connectivityManager.getLinkProperties(activeNetwork)?.let { updateFromLinkProperties(it) }
                    connectivityManager.getNetworkCapabilities(activeNetwork)?.let { updateFromCapabilities(it) }
                    _uiState.update { it.copy(isConnected = true) }
                }
                updateWifiInfo()
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
            }
        }
    }

    private fun updateFromLinkProperties(lp: LinkProperties) {
        val extracted = repository.extractGateways(lp)
        val selected = _uiState.value.selectedProtocol
        val activeIp = when (selected) {
            GatewayProtocol.IPV4 -> extracted.ipv4Gateway ?: extracted.ipv6Gateway
            GatewayProtocol.IPV6 -> extracted.ipv6Gateway ?: extracted.ipv4Gateway
            GatewayProtocol.AUTO -> extracted.ipv4Gateway ?: extracted.ipv6Gateway
        }

        _uiState.update {
            it.copy(
                interfaceName = extracted.interfaceName,
                ipv4 = extracted.localIpv4,
                ipv6 = extracted.localIpv6,
                prefixLength = extracted.prefixLength,
                gatewayIpv4 = extracted.ipv4Gateway,
                gatewayIpv6 = extracted.ipv6Gateway,
                activeGatewayIp = activeIp,
                dnsServers = extracted.dnsServers
            )
        }

        if (activeIp != null && _uiState.value.detectedAdminPorts.isEmpty()) {
            probeAdminPorts(activeIp, selected)
        }
    }

    private fun updateFromCapabilities(nc: NetworkCapabilities) {
        val transport = when {
            nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Other"
        }

        _uiState.update {
            it.copy(
                transportType = transport,
                downBandwidthKbps = nc.linkDownstreamBandwidthKbps,
                upBandwidthKbps = nc.linkUpstreamBandwidthKbps,
                isConnected = true
            )
        }

        if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            updateWifiInfo()
        }
    }

    private fun updateWifiInfo() {
        try {
            @Suppress("DEPRECATION")
            val wifiInfo = wifiManager.connectionInfo ?: return

            val ssid = wifiInfo.ssid?.removePrefix("\"")?.removeSuffix("\"")
            val bssid = wifiInfo.bssid
            val rssi = wifiInfo.rssi
            val linkSpeed = wifiInfo.linkSpeed
            val frequency = wifiInfo.frequency

            _uiState.update {
                it.copy(
                    ssid = if (ssid == "<unknown ssid>") null else ssid,
                    bssid = bssid,
                    rssiDbm = rssi,
                    linkSpeedMbps = linkSpeed,
                    frequencyMhz = frequency
                )
            }
        } catch (_: SecurityException) {
            // Location permission needed for SSID
        }
    }

    private fun startTrafficStatsPolling() {
        if (trafficPollingJob?.isActive == true) return
        trafficPollingJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(1_000L)
                val currentTx = TrafficStats.getTotalTxBytes()
                val currentRx = TrafficStats.getTotalRxBytes()

                val txDelta = (currentTx - previousTxBytes).coerceAtLeast(0)
                val rxDelta = (currentRx - previousRxBytes).coerceAtLeast(0)

                previousTxBytes = currentTx
                previousRxBytes = currentRx

                _uiState.update {
                    it.copy(txBytesPerSec = txDelta, rxBytesPerSec = rxDelta)
                }

                if (_uiState.value.transportType == "Wi-Fi") {
                    updateWifiInfo()
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processLifecycleObserver)
        trafficPollingJob?.cancel()
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: IllegalArgumentException) {
            // Already unregistered
        }
    }
}
