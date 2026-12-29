package `in`.enterweb.slinger.feature.pulse.tools

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

enum class InterfaceTab(val displayName: String) {
    ALL("All Interfaces"),
    WIFI("Wi-Fi"),
    CELLULAR("Cellular (5G/LTE)"),
    ETHERNET("Ethernet")
}

data class SignalThroughputUiState(
    val selectedTab: InterfaceTab = InterfaceTab.ALL,

    // Wi-Fi Telemetry
    val isWifiActive: Boolean = false,
    val wifiSsid: String? = null,
    val wifiBssid: String? = null,
    val wifiLinkSpeedMbps: Int = 0,
    val wifiRssiDbm: Int = -100,
    val wifiRssiHistory: List<Float> = emptyList(),
    val wifiRxBps: Long = 0,
    val wifiTxBps: Long = 0,
    val wifiRxHistoryKbps: List<Float> = emptyList(),
    val wifiTxHistoryKbps: List<Float> = emptyList(),

    // Cellular Telemetry
    val isCellularActive: Boolean = false,
    val cellularTech: String = "No Signal",
    val cellularCarrier: String? = null,
    val cellularRsrpDbm: Int = -140,
    val cellularRsrqDb: Int = -20,
    val cellularSinrDb: Float = 0f,
    val cellularRsrpHistory: List<Float> = emptyList(),
    val cellularRxBps: Long = 0,
    val cellularTxBps: Long = 0,
    val cellularRxHistoryKbps: List<Float> = emptyList(),
    val cellularTxHistoryKbps: List<Float> = emptyList(),

    // Ethernet Telemetry
    val isEthernetActive: Boolean = false,
    val ethernetInterfaceName: String = "eth0",
    val ethernetRxBps: Long = 0,
    val ethernetTxBps: Long = 0,
    val ethernetRxHistoryKbps: List<Float> = emptyList(),
    val ethernetTxHistoryKbps: List<Float> = emptyList(),

    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
@SuppressLint("MissingPermission")
class SignalThroughputViewModel @Inject constructor(
    application: Application
) : AndroidViewModel(application) {

    private val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val wifiManager = application.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val telephonyManager = application.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

    private val _uiState = MutableStateFlow(SignalThroughputUiState())
    val uiState: StateFlow<SignalThroughputUiState> = _uiState.asStateFlow()

    private val maxSamples = 60

    // Ring buffers (60s at 1 Hz)
    private val wifiRssiBuffer = ArrayDeque<Float>(maxSamples)
    private val wifiRxBuffer = ArrayDeque<Float>(maxSamples)
    private val wifiTxBuffer = ArrayDeque<Float>(maxSamples)

    private val cellularRsrpBuffer = ArrayDeque<Float>(maxSamples)
    private val cellularRxBuffer = ArrayDeque<Float>(maxSamples)
    private val cellularTxBuffer = ArrayDeque<Float>(maxSamples)

    private val ethRxBuffer = ArrayDeque<Float>(maxSamples)
    private val ethTxBuffer = ArrayDeque<Float>(maxSamples)

    private var prevTotalRxBytes = TrafficStats.getTotalRxBytes()
    private var prevTotalTxBytes = TrafficStats.getTotalTxBytes()
    private var prevMobileRxBytes = TrafficStats.getMobileRxBytes()
    private var prevMobileTxBytes = TrafficStats.getMobileTxBytes()
    private var pollingJob: Job? = null

    private val processLifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> startPollingLoop()
            Lifecycle.Event.ON_STOP -> {
                pollingJob?.cancel()
                pollingJob = null
            }
            else -> Unit
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(processLifecycleObserver)
        startPollingLoop()
    }

    fun setSelectedTab(tab: InterfaceTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    private fun startPollingLoop() {
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                sampleMetrics()
                delay(1000L)
            }
        }
    }

    private fun sampleMetrics() {
        val activeNetwork = connectivityManager.activeNetwork
        val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }

        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val isCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val isEthernet = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true

        // 1. Live Byte Counters
        val curTotalRx = TrafficStats.getTotalRxBytes()
        val curTotalTx = TrafficStats.getTotalTxBytes()
        val curMobileRx = TrafficStats.getMobileRxBytes()
        val curMobileTx = TrafficStats.getMobileTxBytes()

        val totalRxDelta = (curTotalRx - prevTotalRxBytes).coerceAtLeast(0)
        val totalTxDelta = (curTotalTx - prevTotalTxBytes).coerceAtLeast(0)
        val mobileRxDelta = (curMobileRx - prevMobileRxBytes).coerceAtLeast(0)
        val mobileTxDelta = (curMobileTx - prevMobileTxBytes).coerceAtLeast(0)

        prevTotalRxBytes = curTotalRx
        prevTotalTxBytes = curTotalTx
        prevMobileRxBytes = curMobileRx
        prevMobileTxBytes = curMobileTx

        // Wi-Fi deltas: if Wi-Fi active, total minus mobile
        val wifiRxDelta = if (isWifi) (totalRxDelta - mobileRxDelta).coerceAtLeast(0) else 0L
        val wifiTxDelta = if (isWifi) (totalTxDelta - mobileTxDelta).coerceAtLeast(0) else 0L

        // Cellular deltas
        val cellRxDelta = if (isCellular) mobileRxDelta else 0L
        val cellTxDelta = if (isCellular) mobileTxDelta else 0L

        // Ethernet deltas: read sysfs or fallback to total - mobile when ethernet is active
        var ethRxDelta = 0L
        var ethTxDelta = 0L
        var ethIface = "eth0"
        if (isEthernet) {
            val sysfsDelta = readEthernetSysfs()
            if (sysfsDelta != null) {
                ethRxDelta = sysfsDelta.first
                ethTxDelta = sysfsDelta.second
                ethIface = sysfsDelta.third
            } else {
                ethRxDelta = (totalRxDelta - mobileRxDelta).coerceAtLeast(0)
                ethTxDelta = (totalTxDelta - mobileTxDelta).coerceAtLeast(0)
            }
        }

        // 2. Wi-Fi RF Telemetry
        var curRssi = -100
        var linkSpeed = 0
        var ssid: String? = null
        var bssid: String? = null
        if (isWifi) {
            try {
                @Suppress("DEPRECATION")
                val wifiInfo = wifiManager.connectionInfo
                if (wifiInfo != null) {
                    curRssi = wifiInfo.rssi
                    linkSpeed = wifiInfo.linkSpeed
                    bssid = wifiInfo.bssid
                    val s = wifiInfo.ssid?.removePrefix("\"")?.removeSuffix("\"")
                    if (s != "<unknown ssid>") ssid = s
                }
            } catch (_: SecurityException) {
                // Location permission needed
            }
        }

        // 3. Cellular RF Telemetry
        var cellTech = if (isCellular) "Cellular" else "Disconnected"
        var carrier = telephonyManager.networkOperatorName.ifBlank { null }
        var rsrp = -140
        var rsrq = -20
        var sinr = 0f

        if (isCellular) {
            try {
                val cellInfoList: List<CellInfo>? = telephonyManager.allCellInfo
                val registeredCell = cellInfoList?.firstOrNull { it.isRegistered } ?: cellInfoList?.firstOrNull()
                when (registeredCell) {
                    is CellInfoNr -> {
                        cellTech = "5G NR"
                        val str = registeredCell.cellSignalStrength as? CellSignalStrengthNr
                        rsrp = str?.ssRsrp ?: -140
                        rsrq = str?.ssRsrq ?: -20
                        sinr = str?.ssSinr?.toFloat() ?: 0f
                    }
                    is CellInfoLte -> {
                        cellTech = "4G LTE"
                        val str = registeredCell.cellSignalStrength as? CellSignalStrengthLte
                        rsrp = str?.rsrp ?: -140
                        rsrq = str?.rsrq ?: -20
                        sinr = str?.rssnr?.toFloat() ?: 0f
                    }
                    is CellInfoWcdma -> {
                        cellTech = "3G WCDMA"
                        rsrp = registeredCell.cellSignalStrength.dbm
                    }
                }
            } catch (_: SecurityException) {
                // Telephony permission needed
            }
        }

        // 4. Update Ring Buffers
        synchronized(wifiRssiBuffer) {
            if (wifiRssiBuffer.size >= maxSamples) wifiRssiBuffer.removeFirst()
            wifiRssiBuffer.addLast(if (isWifi && curRssi in -120..0) curRssi.toFloat() else -100f)

            if (wifiRxBuffer.size >= maxSamples) wifiRxBuffer.removeFirst()
            wifiRxBuffer.addLast((wifiRxDelta * 8) / 1000f)

            if (wifiTxBuffer.size >= maxSamples) wifiTxBuffer.removeFirst()
            wifiTxBuffer.addLast((wifiTxDelta * 8) / 1000f)

            if (cellularRsrpBuffer.size >= maxSamples) cellularRsrpBuffer.removeFirst()
            cellularRsrpBuffer.addLast(if (isCellular && rsrp in -140..0) rsrp.toFloat() else -140f)

            if (cellularRxBuffer.size >= maxSamples) cellularRxBuffer.removeFirst()
            cellularRxBuffer.addLast((cellRxDelta * 8) / 1000f)

            if (cellularTxBuffer.size >= maxSamples) cellularTxBuffer.removeFirst()
            cellularTxBuffer.addLast((cellTxDelta * 8) / 1000f)

            if (ethRxBuffer.size >= maxSamples) ethRxBuffer.removeFirst()
            ethRxBuffer.addLast((ethRxDelta * 8) / 1000f)

            if (ethTxBuffer.size >= maxSamples) ethTxBuffer.removeFirst()
            ethTxBuffer.addLast((ethTxDelta * 8) / 1000f)
        }

        _uiState.update {
            it.copy(
                isWifiActive = isWifi,
                wifiSsid = ssid,
                wifiBssid = bssid,
                wifiLinkSpeedMbps = linkSpeed,
                wifiRssiDbm = curRssi,
                wifiRssiHistory = wifiRssiBuffer.toList(),
                wifiRxBps = wifiRxDelta,
                wifiTxBps = wifiTxDelta,
                wifiRxHistoryKbps = wifiRxBuffer.toList(),
                wifiTxHistoryKbps = wifiTxBuffer.toList(),

                isCellularActive = isCellular,
                cellularTech = cellTech,
                cellularCarrier = carrier,
                cellularRsrpDbm = rsrp,
                cellularRsrqDb = rsrq,
                cellularSinrDb = sinr,
                cellularRsrpHistory = cellularRsrpBuffer.toList(),
                cellularRxBps = cellRxDelta,
                cellularTxBps = cellTxDelta,
                cellularRxHistoryKbps = cellularRxBuffer.toList(),
                cellularTxHistoryKbps = cellularTxBuffer.toList(),

                isEthernetActive = isEthernet,
                ethernetInterfaceName = ethIface,
                ethernetRxBps = ethRxDelta,
                ethernetTxBps = ethTxDelta,
                ethernetRxHistoryKbps = ethRxBuffer.toList(),
                ethernetTxHistoryKbps = ethTxBuffer.toList()
            )
        }
    }

    private var lastEthRxTotal = 0L
    private var lastEthTxTotal = 0L

    private fun readEthernetSysfs(): Triple<Long, Long, String>? {
        return try {
            val netDir = File("/sys/class/net")
            val ethDir = netDir.listFiles()?.firstOrNull { it.name.startsWith("eth") || it.name.startsWith("lan") } ?: return null
            val rxFile = File(ethDir, "statistics/rx_bytes")
            val txFile = File(ethDir, "statistics/tx_bytes")
            if (rxFile.canRead() && txFile.canRead()) {
                val rx = rxFile.readText().trim().toLongOrNull() ?: 0L
                val tx = txFile.readText().trim().toLongOrNull() ?: 0L
                val rxDelta = if (lastEthRxTotal > 0) (rx - lastEthRxTotal).coerceAtLeast(0) else 0L
                val txDelta = if (lastEthTxTotal > 0) (tx - lastEthTxTotal).coerceAtLeast(0) else 0L
                lastEthRxTotal = rx
                lastEthTxTotal = tx
                Triple(rxDelta, txDelta, ethDir.name)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                sampleMetrics()
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
            }
        }
    }

    override fun onCleared() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processLifecycleObserver)
        pollingJob?.cancel()
        super.onCleared()
    }
}
