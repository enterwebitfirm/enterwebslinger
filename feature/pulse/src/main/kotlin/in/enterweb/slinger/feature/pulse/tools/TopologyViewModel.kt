package `in`.enterweb.slinger.feature.pulse.tools

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.feature.pulse.data.LanDiscoveryRepository
import `in`.enterweb.slinger.feature.pulse.engine.NetworkTopologyGraph
import `in`.enterweb.slinger.feature.pulse.engine.ScannedHost
import `in`.enterweb.slinger.feature.pulse.engine.TopologyEngine
import `in`.enterweb.slinger.feature.pulse.engine.TopologyLayoutMode
import `in`.enterweb.slinger.feature.pulse.engine.TopologyNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.Inet4Address
import javax.inject.Inject

data class TopologyUiState(
    val graph: NetworkTopologyGraph = NetworkTopologyGraph(emptyList(), emptyList()),
    val layoutMode: TopologyLayoutMode = TopologyLayoutMode.HIERARCHICAL,
    val selectedNode: TopologyNode? = null,
    val gatewayIp: String? = null,
    val localIp: String? = null,
    val totalDiscoveredHosts: Int = 0,
    val isScanning: Boolean = false,
    val scanProgress: Float = 0f,
    val zoomScale: Float = 1.0f,
    val panOffsetX: Float = 0f,
    val panOffsetY: Float = 0f,
    val isPanLocked: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
@android.annotation.SuppressLint("MissingPermission")
class TopologyViewModel @Inject constructor(
    application: Application,
    private val topologyEngine: TopologyEngine,
    private val hostProfileDao: HostProfileDao,
    private val discoveryRepository: LanDiscoveryRepository
) : AndroidViewModel(application) {

    private val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = application.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private val _uiState = MutableStateFlow(TopologyUiState())
    val uiState: StateFlow<TopologyUiState> = _uiState.asStateFlow()

    init {
        observeDiscoveryAndProfiles()
    }

    private fun observeDiscoveryAndProfiles() {
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                discoveryRepository.discoveredHosts,
                discoveryRepository.isScanning,
                discoveryRepository.scanProgress,
                hostProfileDao.getAllHostProfiles()
            ) { liveHosts, isScanning, scanProgress, savedProfiles ->
                rebuildGraph(liveHosts, savedProfiles, isScanning, scanProgress)
            }.collect {}
        }
    }

    private fun rebuildGraph(
        liveHosts: List<ScannedHost>,
        savedProfiles: List<`in`.enterweb.slinger.core.data.local.HostProfileEntity>,
        isScanning: Boolean,
        scanProgress: Float
    ) {
        val activeNetwork = connectivityManager.activeNetwork
        val linkProps = activeNetwork?.let { connectivityManager.getLinkProperties(it) }

        val localIp = linkProps?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
        val gatewayIp = linkProps?.routes?.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress

        var ssid: String? = null
        var bssid: String? = null
        var rssi: Int? = null

        try {
            @Suppress("DEPRECATION")
            val wifiInfo = wifiManager.connectionInfo
            if (wifiInfo != null) {
                val s = wifiInfo.ssid?.removePrefix("\"")?.removeSuffix("\"")
                if (s != "<unknown ssid>") ssid = s
                bssid = wifiInfo.bssid
                rssi = wifiInfo.rssi
            }
        } catch (_: Exception) {}

        // Combine live scan hosts with saved Room profiles
        val allHosts = mutableListOf<ScannedHost>()
        allHosts.addAll(liveHosts)

        savedProfiles.forEach { profile ->
            if (allHosts.none { it.ip == profile.ipAddress }) {
                allHosts.add(
                    ScannedHost(
                        ip = profile.ipAddress,
                        openPorts = listOf(80, 443),
                        protocols = listOf("ICMP", "TCP"),
                        latencyMs = 5,
                        macAddress = profile.macAddress,
                        vendor = profile.vendor,
                        nickname = profile.nickname,
                        isGateway = (profile.ipAddress == gatewayIp)
                    )
                )
            }
        }

        if (localIp != null && allHosts.none { it.ip == localIp }) {
            allHosts.add(
                ScannedHost(
                    ip = localIp,
                    openPorts = emptyList(),
                    protocols = listOf("TCP/IP"),
                    latencyMs = 0,
                    nickname = "This Device"
                )
            )
        }

        val generatedGraph = topologyEngine.generateGraph(
            hosts = allHosts,
            gatewayIp = gatewayIp,
            localIp = localIp,
            layoutMode = _uiState.value.layoutMode,
            ssid = ssid,
            bssid = bssid,
            rssiDbm = rssi
        )

        _uiState.update {
            it.copy(
                graph = generatedGraph,
                gatewayIp = gatewayIp,
                localIp = localIp,
                totalDiscoveredHosts = allHosts.size,
                isScanning = isScanning,
                scanProgress = scanProgress,
                isRefreshing = false,
                lastRefreshedAt = System.currentTimeMillis()
            )
        }
    }

    fun setLayoutMode(mode: TopologyLayoutMode) {
        _uiState.update { it.copy(layoutMode = mode) }
        refreshGraph()
    }

    fun selectNode(node: TopologyNode?) {
        _uiState.update { it.copy(selectedNode = node) }
    }

    fun updateTransform(zoomDelta: Float, panX: Float, panY: Float, viewportWidth: Float = 0f, viewportHeight: Float = 0f) {
        _uiState.update { current ->
            val newScale = (current.zoomScale * zoomDelta).coerceIn(0.5f, 3.0f)
            if (current.isPanLocked) {
                current.copy(zoomScale = newScale)
            } else {
                val maxPanX = if (viewportWidth > 0f) viewportWidth * (newScale + 0.5f) else 2000f
                val maxPanY = if (viewportHeight > 0f) viewportHeight * (newScale + 0.5f) else 2000f
                current.copy(
                    zoomScale = newScale,
                    panOffsetX = (current.panOffsetX + panX).coerceIn(-maxPanX, maxPanX),
                    panOffsetY = (current.panOffsetY + panY).coerceIn(-maxPanY, maxPanY)
                )
            }
        }
    }

    fun togglePanLock() {
        _uiState.update { it.copy(isPanLocked = !it.isPanLocked) }
    }

    fun zoomIn() {
        _uiState.update {
            it.copy(zoomScale = (it.zoomScale * 1.25f).coerceIn(0.5f, 3.0f))
        }
    }

    fun zoomOut() {
        _uiState.update {
            it.copy(zoomScale = (it.zoomScale / 1.25f).coerceIn(0.5f, 3.0f))
        }
    }

    fun fitToScreen() {
        _uiState.update { it.copy(zoomScale = 1.0f, panOffsetX = 0f, panOffsetY = 0f) }
    }

    fun resetTransform() {
        fitToScreen()
    }

    private var refreshJob: kotlinx.coroutines.Job? = null

    fun refreshGraph() {
        refreshJob?.cancel()
        _uiState.update { it.copy(isRefreshing = true) }
        refreshJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val live = discoveryRepository.discoveredHosts.value
                val pList = hostProfileDao.getAllHostProfiles().first()
                rebuildGraph(live, pList, discoveryRepository.isScanning.value, discoveryRepository.scanProgress.value)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isRefreshing = false, errorMessage = e.message) }
            }
        }
    }
}
