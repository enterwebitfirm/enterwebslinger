package `in`.enterweb.slinger.feature.pulse.data

import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.feature.pulse.engine.ScannedHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LanDiscoveryRepository @Inject constructor(
    private val hostProfileDao: HostProfileDao,
    private val workspaceManager: WorkspaceManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _discoveredHosts = MutableStateFlow<List<ScannedHost>>(emptyList())
    val discoveredHosts: StateFlow<List<ScannedHost>> = _discoveredHosts.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanProgress = MutableStateFlow(0f)
    val scanProgress: StateFlow<Float> = _scanProgress.asStateFlow()

    private val _subnetCidr = MutableStateFlow("")
    val subnetCidr: StateFlow<String> = _subnetCidr.asStateFlow()

    private val _gatewayIp = MutableStateFlow<String?>(null)
    val gatewayIp: StateFlow<String?> = _gatewayIp.asStateFlow()

    private val _lastScanEpochMs = MutableStateFlow(0L)
    val lastScanEpochMs: StateFlow<Long> = _lastScanEpochMs.asStateFlow()

    fun setScanning(scanning: Boolean) {
        _isScanning.value = scanning
    }

    fun setProgress(progress: Float) {
        _scanProgress.value = progress
    }

    fun setNetworkContext(subnet: String, gateway: String?) {
        _subnetCidr.value = subnet
        _gatewayIp.value = gateway
    }

    fun clearHosts() {
        _discoveredHosts.value = emptyList()
    }

    fun upsertHost(host: ScannedHost) {
        _discoveredHosts.update { current ->
            val index = current.indexOfFirst { it.ip == host.ip }
            if (index >= 0) {
                current.toMutableList().apply { set(index, host) }
            } else {
                current + host
            }
        }

        // Persist to Room on Dispatchers.IO scoped to active workspace
        scope.launch {
            try {
                hostProfileDao.insertOrUpdate(
                    HostProfileEntity(
                        ipAddress = host.ip,
                        macAddress = host.macAddress,
                        nickname = host.nickname,
                        vendor = host.vendor,
                        lastSeenEpochMs = System.currentTimeMillis(),
                        workspaceId = workspaceManager.activeWorkspaceId.value
                    )
                )
            } catch (_: Exception) {
                // Room update best-effort
            }
        }
    }

    fun markScanCompleted() {
        _isScanning.value = false
        _scanProgress.value = 1f
        _lastScanEpochMs.value = System.currentTimeMillis()
    }
}
