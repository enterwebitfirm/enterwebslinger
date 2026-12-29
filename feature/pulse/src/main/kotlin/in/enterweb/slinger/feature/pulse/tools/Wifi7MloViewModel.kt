package `in`.enterweb.slinger.feature.pulse.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.pulse.engine.ActiveMloTelemetry
import `in`.enterweb.slinger.feature.pulse.engine.Wifi7HardwareStatus
import `in`.enterweb.slinger.feature.pulse.engine.Wifi7MloEngine
import `in`.enterweb.slinger.feature.pulse.engine.Wifi7ScannedAp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class Wifi7MloUiState(
    val isLoading: Boolean = true,
    val hardwareStatus: Wifi7HardwareStatus? = null,
    val activeTelemetry: ActiveMloTelemetry? = null,
    val scannedAps: List<Wifi7ScannedAp> = emptyList(),
    val lastUpdatedTimestamp: String = ""
)

@HiltViewModel
class Wifi7MloViewModel @Inject constructor(
    private val wifi7MloEngine: Wifi7MloEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(Wifi7MloUiState())
    val uiState: StateFlow<Wifi7MloUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val hwStatus = wifi7MloEngine.getHardwareStatus()
            val telemetry = wifi7MloEngine.getActiveMloTelemetry()
            val aps = wifi7MloEngine.getWifi7ScannedAps()

            val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())

            _uiState.update {
                it.copy(
                    isLoading = false,
                    hardwareStatus = hwStatus,
                    activeTelemetry = telemetry,
                    scannedAps = aps,
                    lastUpdatedTimestamp = timestamp
                )
            }
        }
    }
}
