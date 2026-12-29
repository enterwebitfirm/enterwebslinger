package `in`.enterweb.slinger.feature.pulse.tools

import android.annotation.SuppressLint
import android.app.Application
import android.net.ConnectivityManager
import android.net.Uri
import android.net.wifi.WifiInfo
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.core.data.local.RoamingEventDao
import `in`.enterweb.slinger.core.data.local.RoamingEventEntity
import `in`.enterweb.slinger.core.network.LocalNetworkGate
import `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus
import `in`.enterweb.slinger.feature.pulse.engine.BandCongestionSummary
import `in`.enterweb.slinger.feature.pulse.engine.LiveRoamingEvent
import `in`.enterweb.slinger.feature.pulse.engine.WifiAnalyzerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class WifiAnalyzerUiState(
    val summaries: List<BandCongestionSummary> = emptyList(),
    val roamingEvents: List<LiveRoamingEvent> = emptyList(),
    val isScanning: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val cooldownSeconds: Int = 0,
    val isLocationEnabled: Boolean = true,
    val errorMessage: String? = null,
    val currentSsid: String? = null,
    val currentBssid: String? = null,
    val currentRssi: Int = -100,
    val currentLinkSpeedMbps: Int = 0,
    val currentChannel: Int = 0,
    val currentBand: String = "Unknown",
    val permissionStatus: LocalNetworkPermissionStatus = LocalNetworkPermissionStatus.NOT_REQUIRED
)

@HiltViewModel
@SuppressLint("MissingPermission")
class WifiAnalyzerViewModel @Inject constructor(
    application: Application,
    private val wifiAnalyzerEngine: WifiAnalyzerEngine,
    private val localNetworkGate: LocalNetworkGate,
    private val roamingEventDao: RoamingEventDao,
    private val reportExporter: SafReportExporter
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(WifiAnalyzerUiState())
    val uiState: StateFlow<WifiAnalyzerUiState> = _uiState.asStateFlow()

    private var previousBssid: String? = null
    private var previousSsid: String? = null
    private var previousFreq: Int = 0
    private var previousRssi: Int = -100
    private var previousLinkSpeed: Int = 0
    private var lastHandoffTimestampMs: Long = 0L
    private var disconnectTimestampMs: Long = 0L
    private var lastStickyWarningTimestampMs: Long = 0L

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        checkPermissionsAndLocation()
        loadScanResults()
        startScanListener()
        startCooldownTicker()
        observeStoredRoamingHistory()
        startRoamingObserver()
    }

    private fun observeStoredRoamingHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            roamingEventDao.getRecentRoamingEvents().collect { storedList ->
                val mapped = storedList.map { entity ->
                    LiveRoamingEvent(
                        timestamp = entity.timestampFormatted,
                        fromBssid = entity.fromBssid,
                        toBssid = entity.toBssid,
                        fromSsid = entity.fromSsid,
                        toSsid = entity.toSsid,
                        fromChannel = entity.fromChannel,
                        toChannel = entity.toChannel,
                        rssiDelta = entity.rssiDelta,
                        linkSpeedChange = entity.linkSpeedChange,
                        handoffDurationMs = entity.handoffDurationMs,
                        isUpgrade = entity.isUpgrade,
                        eventType = entity.eventType,
                        details = entity.details
                    )
                }
                _uiState.update { it.copy(roamingEvents = mapped) }
            }
        }
    }

    fun getRequiredPermissions() = localNetworkGate.getRequiredPermissions()

    fun checkPermissionsAndLocation() {
        val status = localNetworkGate.checkPermissionStatus()
        val locEnabled = wifiAnalyzerEngine.isLocationEnabled()
        _uiState.update {
            it.copy(
                permissionStatus = status,
                isLocationEnabled = locEnabled
            )
        }
    }

    fun refresh() {
        triggerFreshScan()
    }

    fun triggerFreshScan() {
        checkPermissionsAndLocation()
        if (!_uiState.value.isLocationEnabled) {
            _uiState.update {
                it.copy(errorMessage = "Location services are disabled in system settings. Wi-Fi scanning cannot return access points.")
            }
            return
        }

        val cooldown = wifiAnalyzerEngine.getScanCooldownRemainingSeconds()
        if (cooldown > 0) {
            _uiState.update {
                it.copy(cooldownSeconds = cooldown)
            }
            loadScanResults()
            return
        }

        _uiState.update { it.copy(isScanning = true, isRefreshing = true, errorMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            val triggered = wifiAnalyzerEngine.triggerScan()
            if (!triggered) {
                loadScanResults()
            }
            _uiState.update {
                it.copy(
                    isScanning = false,
                    isRefreshing = false,
                    cooldownSeconds = wifiAnalyzerEngine.getScanCooldownRemainingSeconds()
                )
            }
        }
    }

    fun loadScanResults() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val results = wifiAnalyzerEngine.getScanResults()
                _uiState.update {
                    it.copy(
                        summaries = results,
                        lastRefreshedAt = System.currentTimeMillis()
                    )
                }
                checkStickyClientCondition(results)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = "${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
    }

    private fun startScanListener() {
        viewModelScope.launch {
            wifiAnalyzerEngine.observeScanResultsAvailable()
                .catch { /* ignore */ }
                .collect {
                    loadScanResults()
                }
        }
    }

    private fun startCooldownTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val remaining = wifiAnalyzerEngine.getScanCooldownRemainingSeconds()
                _uiState.update { it.copy(cooldownSeconds = remaining) }
            }
        }
    }

    private fun startRoamingObserver() {
        // Register event-driven NetworkCallback
        networkCallback = wifiAnalyzerEngine.registerRoamingNetworkCallback(
            onCapabilitiesChanged = { wifiInfo ->
                if (wifiInfo != null) {
                    processWifiInfo(wifiInfo)
                }
            },
            onLinkPropertiesChanged = { _ ->
                // Interface or route changes during roam
            },
            onNetworkAvailable = { _ ->
                val nowMs = System.currentTimeMillis()
                if (disconnectTimestampMs > 0L) {
                    val outageDuration = nowMs - disconnectTimestampMs
                    disconnectTimestampMs = 0L

                    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
                    val event = LiveRoamingEvent(
                        timestamp = timeFormat.format(Date(nowMs)),
                        fromBssid = previousBssid ?: "Disconnected",
                        toBssid = _uiState.value.currentBssid ?: "Reassociated",
                        fromSsid = previousSsid,
                        toSsid = _uiState.value.currentSsid,
                        fromChannel = "N/A (Outage)",
                        toChannel = "Ch ${_uiState.value.currentChannel} (${_uiState.value.currentBand})",
                        rssiDelta = "${_uiState.value.currentRssi} dBm",
                        linkSpeedChange = "${_uiState.value.currentLinkSpeedMbps} Mbps",
                        handoffDurationMs = outageDuration,
                        isUpgrade = true,
                        eventType = "DISCONNECT_RECONNECT",
                        details = "Reconnected after ${outageDuration}ms network drop"
                    )
                    recordRoamingEvent(event, nowMs)
                }
            },
            onNetworkLost = { _ ->
                disconnectTimestampMs = System.currentTimeMillis()
            }
        )

        // 500ms lightweight state machine on Dispatchers.IO
        viewModelScope.launch(Dispatchers.IO) {
            while (isActive) {
                val info = wifiAnalyzerEngine.getCurrentWifiInfo()
                if (info != null) {
                    processWifiInfo(info)
                }
                delay(500L)
            }
        }
    }

    private fun processWifiInfo(info: WifiInfo) {
        val bssid = info.bssid
        val rssi = info.rssi
        val freq = info.frequency
        val linkSpeed = info.linkSpeed
        val rawSsid = info.ssid
        val ssid = rawSsid?.removePrefix("\"")?.removeSuffix("\"")

        val (currentCh, currentBand) = WifiAnalyzerEngine.frequencyToChannel(freq)
        val nowMs = System.currentTimeMillis()
        val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

        // 1. Inter-AP Roam Detection (BSSID changed, same SSID)
        if (previousBssid != null && bssid != null && bssid != previousBssid && bssid != "00:00:00:00:00:00") {
            val (prevCh, prevBand) = WifiAnalyzerEngine.frequencyToChannel(previousFreq)
            val durationMs = if (lastHandoffTimestampMs > 0) (nowMs - lastHandoffTimestampMs).coerceAtLeast(80L) else 240L
            lastHandoffTimestampMs = nowMs

            val deltaRssi = rssi - previousRssi
            val isUpgrade = deltaRssi >= 0 || freq > previousFreq

            val bandSteer = if (prevBand != currentBand) " ($prevBand -> $currentBand)" else ""
            val event = LiveRoamingEvent(
                timestamp = timeFormat.format(Date(nowMs)),
                fromBssid = previousBssid ?: "Unknown",
                toBssid = bssid,
                fromSsid = previousSsid,
                toSsid = ssid,
                fromChannel = "Ch $prevCh ($prevBand)",
                toChannel = "Ch $currentCh ($currentBand)$bandSteer",
                rssiDelta = "${if (deltaRssi >= 0) "+$deltaRssi" else "$deltaRssi"} dBm ($rssi dBm)",
                linkSpeedChange = "${previousLinkSpeed}M -> ${linkSpeed}M",
                handoffDurationMs = durationMs,
                isUpgrade = isUpgrade,
                eventType = "INTER_AP_ROAM",
                details = "Inter-AP handoff$bandSteer with ${durationMs}ms transition"
            )
            recordRoamingEvent(event, nowMs)
        }
        // 2. Channel or PHY Link-Speed Shift on Same BSSID
        else if (previousBssid != null && bssid == previousBssid && previousFreq != 0 && (previousFreq != freq || (previousLinkSpeed > 0 && kotlin.math.abs(linkSpeed - previousLinkSpeed) >= 100))) {
            val (prevCh, prevBand) = WifiAnalyzerEngine.frequencyToChannel(previousFreq)
            val event = LiveRoamingEvent(
                timestamp = timeFormat.format(Date(nowMs)),
                fromBssid = bssid,
                toBssid = bssid,
                fromSsid = ssid,
                toSsid = ssid,
                fromChannel = "Ch $prevCh ($prevBand)",
                toChannel = "Ch $currentCh ($currentBand)",
                rssiDelta = "${rssi - previousRssi} dBm",
                linkSpeedChange = "${previousLinkSpeed}M -> ${linkSpeed}M",
                handoffDurationMs = 0L,
                isUpgrade = linkSpeed >= previousLinkSpeed,
                eventType = "CHANNEL_PHY_SHIFT",
                details = "PHY rate or channel switch on same AP"
            )
            recordRoamingEvent(event, nowMs)
        }

        previousBssid = bssid
        previousSsid = ssid
        previousFreq = freq
        previousRssi = rssi
        previousLinkSpeed = linkSpeed

        _uiState.update {
            it.copy(
                currentSsid = if (ssid == "<unknown ssid>") null else ssid,
                currentBssid = bssid,
                currentRssi = rssi,
                currentLinkSpeedMbps = linkSpeed,
                currentChannel = currentCh,
                currentBand = currentBand
            )
        }
    }

    private fun checkStickyClientCondition(summaries: List<BandCongestionSummary>) {
        val currentSsid = _uiState.value.currentSsid ?: return
        val currentRssi = _uiState.value.currentRssi
        val currentBssid = _uiState.value.currentBssid ?: return

        // Sticky-Client threshold: RSSI <= -75 dBm
        if (currentRssi <= -75) {
            val now = System.currentTimeMillis()
            if (now - lastStickyWarningTimestampMs > 30_000L) {
                val allAps = summaries.flatMap { it.accessPoints }
                val betterAp = allAps.firstOrNull { ap ->
                    ap.ssid.equals(currentSsid, ignoreCase = true) &&
                            ap.bssid != currentBssid &&
                            ap.rssiDbm >= (currentRssi + 10)
                }

                if (betterAp != null) {
                    lastStickyWarningTimestampMs = now
                    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
                    val event = LiveRoamingEvent(
                        timestamp = timeFormat.format(Date(now)),
                        fromBssid = currentBssid,
                        toBssid = betterAp.bssid,
                        fromSsid = currentSsid,
                        toSsid = currentSsid,
                        fromChannel = "Ch ${_uiState.value.currentChannel} (${_uiState.value.currentBand})",
                        toChannel = "Ch ${betterAp.channel} (${betterAp.band})",
                        rssiDelta = "${betterAp.rssiDbm - currentRssi} dB delta",
                        linkSpeedChange = "Candidate: ${betterAp.rssiDbm} dBm",
                        handoffDurationMs = 0L,
                        isUpgrade = true,
                        eventType = "STICKY_CLIENT_WARNING",
                        details = "Sticky Client Warning: Current AP is weak (${currentRssi} dBm), but AP ${betterAp.bssid} (${betterAp.rssiDbm} dBm) is +${betterAp.rssiDbm - currentRssi} dB stronger on ${betterAp.band} without handoff."
                    )
                    recordRoamingEvent(event, now)
                }
            }
        }
    }

    private fun recordRoamingEvent(event: LiveRoamingEvent, nowEpochMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                roamingEventDao.insertEvent(
                    RoamingEventEntity(
                        timestampEpochMs = nowEpochMs,
                        timestampFormatted = event.timestamp,
                        eventType = event.eventType,
                        fromBssid = event.fromBssid,
                        toBssid = event.toBssid,
                        fromSsid = event.fromSsid,
                        toSsid = event.toSsid,
                        fromChannel = event.fromChannel,
                        toChannel = event.toChannel,
                        rssiDelta = event.rssiDelta,
                        linkSpeedChange = event.linkSpeedChange,
                        handoffDurationMs = event.handoffDurationMs,
                        isUpgrade = event.isUpgrade,
                        details = event.details
                    )
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    "PULSE", "WifiAnalyzer", "Failed persisting roaming event: ${e.message}", "WIFI"
                )
            }
        }
    }

    fun clearRoamingHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            roamingEventDao.clearAll()
            _uiState.update { it.copy(roamingEvents = emptyList()) }
        }
    }

    suspend fun exportRoamingReport(uri: Uri, format: ExportFormat): Boolean {
        val events = _uiState.value.roamingEvents
        val content = buildString {
            appendLine("ENTERWEB SLINGER — WI-FI ROAMING & HANDOFF TIMELINE REPORT")
            appendLine("Timestamp: ${java.util.Date()}")
            appendLine("SSID: ${_uiState.value.currentSsid ?: "N/A"}")
            appendLine("Current BSSID: ${_uiState.value.currentBssid ?: "N/A"} (${_uiState.value.currentBand} Ch ${_uiState.value.currentChannel})")
            appendLine("Current RSSI: ${_uiState.value.currentRssi} dBm | Link Speed: ${_uiState.value.currentLinkSpeedMbps} Mbps")
            appendLine("Total Roaming Events Logged: ${events.size}")
            appendLine("--------------------------------------------------------------------------------")
            events.forEachIndexed { i, e ->
                appendLine("[${i + 1}] ${e.timestamp} | ${e.eventType}")
                appendLine("    From: ${e.fromBssid} (${e.fromChannel}) -> To: ${e.toBssid} (${e.toChannel})")
                appendLine("    RSSI Delta: ${e.rssiDelta} | PHY: ${e.linkSpeedChange} | Handoff: ${e.handoffDurationMs} ms")
                if (e.details != null) appendLine("    Note: ${e.details}")
            }
        }
        return reportExporter.exportReport(uri, format, "Wifi_Roaming_Timeline_Report", content)
    }

    override fun onCleared() {
        super.onCleared()
        networkCallback?.let {
            wifiAnalyzerEngine.unregisterNetworkCallback(it)
        }
    }
}
