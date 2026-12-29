package `in`.enterweb.slinger.feature.pulse.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.pulse.engine.DeviceType
import `in`.enterweb.slinger.feature.pulse.engine.MonitoredDevice
import `in`.enterweb.slinger.feature.pulse.engine.StorageBackupProbeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PrinterNasBackupUiState(
    val devices: List<MonitoredDevice> = emptyList(),
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class PrinterNasBackupViewModel @Inject constructor(
    private val probeEngine: StorageBackupProbeEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrinterNasBackupUiState())
    val uiState: StateFlow<PrinterNasBackupUiState> = _uiState.asStateFlow()

    init {
        pollAllDevices()
    }

    fun refresh() {
        pollAllDevices()
    }

    fun pollAllDevices() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            try {
                val updated = withContext(Dispatchers.IO) {
                    _uiState.value.devices.map { dev ->
                        probeEngine.probeDevice(dev)
                    }
                }
                _uiState.update {
                    it.copy(devices = updated, isRefreshing = false, lastRefreshedAt = System.currentTimeMillis())
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isRefreshing = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}")
                }
            }
        }
    }

    fun addDevice(name: String, host: String, type: DeviceType, port: Int) {
        val newDev = MonitoredDevice(
            id = "dev_${System.currentTimeMillis()}",
            name = name.trim().ifEmpty { host },
            host = host.trim(),
            type = type,
            port = port
        )
        viewModelScope.launch {
            try {
                val probed = withContext(Dispatchers.IO) {
                    probeEngine.probeDevice(newDev)
                }
                _uiState.update { it.copy(devices = it.devices + probed) }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun removeDevice(id: String) {
        _uiState.update { it.copy(devices = it.devices.filter { d -> d.id != id }) }
    }
}
