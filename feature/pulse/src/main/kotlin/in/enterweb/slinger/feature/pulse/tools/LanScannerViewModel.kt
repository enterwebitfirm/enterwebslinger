package `in`.enterweb.slinger.feature.pulse.tools

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.network.LocalNetworkGate
import `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus
import `in`.enterweb.slinger.feature.pulse.data.LanDiscoveryRepository
import `in`.enterweb.slinger.feature.pulse.engine.DeviceCategory
import `in`.enterweb.slinger.feature.pulse.engine.LanScannerEngine
import `in`.enterweb.slinger.feature.pulse.engine.ScannedHost
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.Inet4Address
import javax.inject.Inject

/**
 * Strict sealed state machine for the LAN scanner so UI never stays blank or unresponsive.
 */
sealed interface LanScanState {
    data object Idle : LanScanState
    data class Scanning(val progress: Float, val scannedCount: Int, val total: Int) : LanScanState
    data class Success(val hostCount: Int) : LanScanState
    data class Empty(val message: String) : LanScanState
    data class Error(val error: SlingerError) : LanScanState
}

data class LanScannerUiState(
    val subnetCidr: String = "",
    val gatewayIp: String? = null,
    val hosts: List<ScannedHost> = emptyList(),
    val selectedCategory: DeviceCategory = DeviceCategory.ALL,
    val isScanning: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val progress: Float = 0f,
    val scannedCount: Int = 0,
    val totalToScan: Int = 0,
    val errorMessage: String? = null,
    val error: SlingerError? = null,
    val scanState: LanScanState = LanScanState.Idle,
    val warningMessage: String? = null,
    val permissionStatus: LocalNetworkPermissionStatus = LocalNetworkPermissionStatus.NOT_REQUIRED
) {
    val filteredHosts: List<ScannedHost>
        get() = when (selectedCategory) {
            DeviceCategory.ALL -> hosts
            DeviceCategory.ALERTS -> hosts.filter { it.anomalies.isNotEmpty() }
            else -> hosts.filter { it.category == selectedCategory }
        }
}

@HiltViewModel
@SuppressLint("MissingPermission")
class LanScannerViewModel @Inject constructor(
    application: Application,
    private val scannerEngine: LanScannerEngine,
    private val hostProfileDao: HostProfileDao,
    private val localNetworkGate: LocalNetworkGate,
    private val discoveryRepository: LanDiscoveryRepository
) : AndroidViewModel(application) {

    private val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _uiState = MutableStateFlow(LanScannerUiState())
    val uiState: StateFlow<LanScannerUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var lastActionEpochMs: Long = 0L

    init {
        checkPermissions()
        deriveSubnet()

        // Sync with existing discovery repository hosts if any
        viewModelScope.launch {
            discoveryRepository.discoveredHosts.collect { storedHosts ->
                if (storedHosts.isNotEmpty() && _uiState.value.hosts.isEmpty()) {
                    val distinctHosts = storedHosts.distinctBy { it.ip }
                    _uiState.update {
                        it.copy(
                            hosts = distinctHosts,
                            scanState = LanScanState.Success(distinctHosts.size)
                        )
                    }
                }
            }
        }
    }

    fun getRequiredPermissions(): List<String> = localNetworkGate.getRequiredPermissions()

    fun checkPermissions() {
        val status = localNetworkGate.checkPermissionStatus()
        _uiState.update { it.copy(permissionStatus = status) }
    }

    fun setCategory(category: DeviceCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun refresh() {
        val now = System.currentTimeMillis()
        if (now - lastActionEpochMs < 250L) return
        lastActionEpochMs = now
        scanJob?.cancel()
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null, error = null) }
        checkPermissions()
        deriveSubnet()
        _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
    }

    fun deriveSubnet() {
        try {
            val activeNetwork = connectivityManager.activeNetwork
            if (activeNetwork == null) {
                val err = SlingerError.NetworkTimeout(
                    code = "ERR_NO_NETWORK",
                    userMessage = "No active network connection. Connect to Wi-Fi or Ethernet to scan.",
                    technicalCause = "ConnectivityManager.activeNetwork returned null",
                    protocol = "LAN"
                )
                _uiState.update { it.copy(errorMessage = err.userMessage, error = err, scanState = LanScanState.Error(err)) }
                return
            }

            val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
            if (capabilities == null) {
                val err = SlingerError.UnsupportedDevice(
                    code = "ERR_NO_CAPABILITIES",
                    userMessage = "Cannot inspect active network capabilities.",
                    technicalCause = "getNetworkCapabilities returned null",
                    protocol = "LAN"
                )
                _uiState.update { it.copy(errorMessage = err.userMessage, error = err, scanState = LanScanState.Error(err)) }
                return
            }

            val isLan = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)

            if (!isLan) {
                val err = SlingerError.UnsupportedDevice(
                    code = "ERR_NOT_ON_LAN",
                    userMessage = "No LAN detected — connected via mobile data. Connect to Wi-Fi or Ethernet to scan.",
                    technicalCause = "Active transport is neither WIFI nor ETHERNET",
                    protocol = "LAN"
                )
                _uiState.update { it.copy(errorMessage = err.userMessage, error = err, scanState = LanScanState.Error(err)) }
                return
            }

            val linkProperties = connectivityManager.getLinkProperties(activeNetwork)
            if (linkProperties == null) {
                val err = SlingerError.Unknown(
                    code = "ERR_LINK_PROPS",
                    userMessage = "Cannot read link properties for the active network.",
                    technicalCause = "getLinkProperties returned null",
                    protocol = "LAN"
                )
                _uiState.update { it.copy(errorMessage = err.userMessage, error = err, scanState = LanScanState.Error(err)) }
                return
            }

            val ipv4LinkAddr = linkProperties.linkAddresses.firstOrNull { it.address is Inet4Address }
            if (ipv4LinkAddr == null) {
                val err = SlingerError.UnsupportedDevice(
                    code = "ERR_NO_IPV4",
                    userMessage = "No IPv4 address found on current network.",
                    technicalCause = "No Inet4Address found in LinkProperties.linkAddresses",
                    protocol = "LAN"
                )
                _uiState.update { it.copy(errorMessage = err.userMessage, error = err, scanState = LanScanState.Error(err)) }
                return
            }

            val prefix = ipv4LinkAddr.prefixLength.coerceIn(16, 30)
            val ipBytes = ipv4LinkAddr.address.address
            val maskBits = (-1 shl (32 - prefix))
            val networkBytes = ByteArray(4) { i -> (ipBytes[i].toInt() and (maskBits shr (24 - i * 8) and 0xFF)).toByte() }
            val networkAddr = "${networkBytes[0].toInt() and 0xFF}.${networkBytes[1].toInt() and 0xFF}.${networkBytes[2].toInt() and 0xFF}.${networkBytes[3].toInt() and 0xFF}"

            val gw = linkProperties.routes.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress

            _uiState.update {
                it.copy(
                    subnetCidr = "$networkAddr/$prefix",
                    gatewayIp = gw,
                    errorMessage = null,
                    error = null
                )
            }
            discoveryRepository.setNetworkContext("$networkAddr/$prefix", gw)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = SlingerErrorMapper.fromThrowable(e, protocol = "LAN", operation = "deriveSubnet")
            SlingerLogger.recordError("PULSE", "LanScanner", mapped)
            _uiState.update { it.copy(errorMessage = mapped.userMessage, error = mapped, scanState = LanScanState.Error(mapped)) }
        }
    }

    private val scanExceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        val mapped = SlingerErrorMapper.fromThrowable(throwable, protocol = "LAN", operation = "subnet sweep")
        SlingerLogger.recordError("PULSE", "LanScanner", mapped)
        _uiState.update {
            it.copy(
                errorMessage = mapped.userMessage,
                error = mapped,
                isScanning = false,
                scanState = LanScanState.Error(mapped)
            )
        }
        discoveryRepository.setScanning(false)
    }

    fun startScan() {
        val now = System.currentTimeMillis()
        if (_uiState.value.isScanning || now - lastActionEpochMs < 250L) return
        lastActionEpochMs = now

        checkPermissions()
        if (_uiState.value.permissionStatus == LocalNetworkPermissionStatus.DENIED) {
            val err = SlingerError.PermissionDenied(
                code = "ERR_LAN_PERM_REQUIRED",
                userMessage = "Local network permission is required before scanning the subnet.",
                technicalCause = "LocalNetworkGate reported DENIED",
                protocol = "LAN"
            )
            SlingerLogger.recordError("PULSE", "LanScanner", err)
            _uiState.update { it.copy(errorMessage = err.userMessage, error = err, scanState = LanScanState.Error(err)) }
            return
        }

        val cidr = _uiState.value.subnetCidr
        if (cidr.isBlank()) {
            deriveSubnet()
            if (_uiState.value.subnetCidr.isBlank()) return
        }

        val parts = _uiState.value.subnetCidr.split("/")
        if (parts.size != 2) return
        val networkAddr = parts[0]
        val rawPrefix = parts[1].toIntOrNull() ?: 24
        val prefix = rawPrefix.coerceIn(22, 30)
        val gateway = _uiState.value.gatewayIp

        val warning = if (rawPrefix < 22) {
            "Subnet /$rawPrefix exceeds safety bounds. Capped sweep at /22 (1,024 hosts max) to prevent memory & socket FD exhaustion."
        } else null

        discoveryRepository.clearHosts()
        discoveryRepository.setScanning(true)

        val totalHosts = scannerEngine.calculateTotalHosts(prefix)
        _uiState.update {
            it.copy(
                hosts = emptyList(),
                isScanning = true,
                progress = 0f,
                scannedCount = 0,
                totalToScan = totalHosts,
                errorMessage = null,
                error = null,
                warningMessage = warning,
                scanState = LanScanState.Scanning(0f, 0, totalHosts)
            )
        }

        SlingerLogger.i("PULSE", "LanScanner", "Starting subnet scan on $networkAddr/$prefix ($totalHosts hosts max)", "LAN")
        val startedMs = System.currentTimeMillis()

        scanJob = viewModelScope.launch(Dispatchers.IO + scanExceptionHandler) {
            var scanned = 0
            scannerEngine.scanSubnetFlow(networkAddr, prefix, gateway)
                .catch { e ->
                    if (e is CancellationException) throw e
                    val mapped = SlingerErrorMapper.fromThrowable(e, protocol = "LAN", operation = "scanSubnetFlow")
                    SlingerLogger.recordError("PULSE", "LanScanner", mapped, System.currentTimeMillis() - startedMs)
                    _uiState.update {
                        it.copy(
                            errorMessage = mapped.userMessage,
                            error = mapped,
                            isScanning = false,
                            scanState = LanScanState.Error(mapped)
                        )
                    }
                    discoveryRepository.setScanning(false)
                }
                .collect { host ->
                    scanned++
                    val pct = if (totalHosts > 0) scanned.toFloat() / totalHosts else 0f
                    discoveryRepository.upsertHost(host)
                    discoveryRepository.setProgress(pct)

                    _uiState.update { current ->
                        val updatedHosts = current.hosts.filter { it.ip != host.ip } + host
                        current.copy(
                            hosts = updatedHosts,
                            scannedCount = scanned,
                            progress = pct,
                            scanState = LanScanState.Scanning(pct, scanned, totalHosts)
                        )
                    }
                }

            val finalHosts = _uiState.value.hosts
            val finalState = if (finalHosts.isEmpty()) {
                LanScanState.Empty("No responsive hosts discovered on $networkAddr/$prefix.")
            } else {
                LanScanState.Success(finalHosts.size)
            }
            SlingerLogger.i(
                "PULSE", "LanScanner",
                "Completed subnet scan on $networkAddr/$prefix: ${finalHosts.size} hosts discovered",
                "LAN", latencyMs = System.currentTimeMillis() - startedMs
            )
            _uiState.update { it.copy(isScanning = false, progress = 1f, scanState = finalState) }
            discoveryRepository.markScanCompleted()
        }
    }

    fun saveNickname(ip: String, nickname: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                scannerEngine.saveHostNickname(ip, nickname)
                _uiState.update { state ->
                    state.copy(
                        hosts = state.hosts.map { host ->
                            if (host.ip == ip) host.copy(nickname = nickname.trim().ifEmpty { null }) else host
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = SlingerErrorMapper.fromThrowable(e, protocol = "ROOM", operation = "saveNickname $ip")
                SlingerLogger.recordError("PULSE", "LanScanner", mapped)
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        val currentCount = _uiState.value.hosts.size
        _uiState.update {
            it.copy(
                isScanning = false,
                scanState = if (currentCount > 0) LanScanState.Success(currentCount) else LanScanState.Idle
            )
        }
        discoveryRepository.setScanning(false)
        SlingerLogger.i("PULSE", "LanScanner", "Scan cancelled by operator ($currentCount hosts kept)", "LAN")
    }

    override fun onCleared() {
        scanJob?.cancel()
        scanJob = null
        super.onCleared()
    }
}
