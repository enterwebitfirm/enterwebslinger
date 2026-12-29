package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.CablePinoutSpec
import `in`.enterweb.slinger.feature.probe.engine.PhysicalRackCalculatorsEngine
import `in`.enterweb.slinger.feature.probe.engine.PoeBudgetSummary
import `in`.enterweb.slinger.feature.probe.engine.PoeDeviceItem
import `in`.enterweb.slinger.feature.probe.engine.RackCalculationResult
import `in`.enterweb.slinger.feature.probe.engine.RackDeviceItem
import `in`.enterweb.slinger.feature.probe.engine.TcpBdpResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class PhysicalRackUiState(
    val selectedTabIndex: Int = 0, // 0: Pinouts, 1: PoE Planner, 2: Rack & UPS, 3: TCP BDP
    val selectedCableType: String = "T568B", // "T568A", "T568B", "Crossover", "CiscoConsole"
    val activePinoutSpec: CablePinoutSpec? = null,

    // PoE Planner State
    val switchCapacityWatts: Double = 370.0,
    val poeDevices: List<PoeDeviceItem> = listOf(
        PoeDeviceItem("1", "AP-655 Wi-Fi 7 APs", "Class 6 / 802.3bt (60W)", 51.0, 4, 35.0, true),
        PoeDeviceItem("2", "4K PTZ Security Cameras", "Class 4 / PoE+ (30W)", 25.5, 6, 45.0, true)
    ),
    val poeSummary: PoeBudgetSummary? = null,

    // Rack & UPS State
    val rackDevices: List<RackDeviceItem> = listOf(
        RackDeviceItem("1", "Core Switch (48-Port PoE)", 1, 450.0, 0.95, 2),
        RackDeviceItem("2", "Storage SAN (24-Drive)", 2, 650.0, 0.90, 1),
        RackDeviceItem("3", "Hypervisor Server 2U", 2, 750.0, 0.92, 3)
    ),
    val upsVaRating: Double = 3000.0,
    val batteryAh: Double = 18.0,
    val batteryVolts: Double = 48.0,
    val rackResult: RackCalculationResult? = null,

    // TCP BDP State
    val bdpBandwidthMbps: Double = 1000.0,
    val bdpRttMs: Double = 45.0,
    val bdpResult: TcpBdpResult? = null
)

@HiltViewModel
class PhysicalRackCalculatorsViewModel @Inject constructor(
    private val engine: PhysicalRackCalculatorsEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(PhysicalRackUiState())
    val uiState: StateFlow<PhysicalRackUiState> = _uiState.asStateFlow()

    init {
        recalculateAll()
    }

    fun selectTab(index: Int) {
        _uiState.update { it.copy(selectedTabIndex = index) }
    }

    fun selectCableType(type: String) {
        _uiState.update {
            val spec = engine.getPinout(type)
            it.copy(selectedCableType = type, activePinoutSpec = spec)
        }
    }

    fun updateSwitchCapacity(watts: Double) {
        _uiState.update { it.copy(switchCapacityWatts = watts) }
        recalculatePoe()
    }

    fun updateBdpInputs(bwMbps: Double, rttMs: Double) {
        _uiState.update { it.copy(bdpBandwidthMbps = bwMbps, bdpRttMs = rttMs) }
        recalculateBdp()
    }

    private fun recalculateAll() {
        val pinout = engine.getPinout(_uiState.value.selectedCableType)
        val poe = engine.calculatePoeBudget(_uiState.value.switchCapacityWatts, _uiState.value.poeDevices)
        val rack = engine.calculateRackParameters(_uiState.value.rackDevices, _uiState.value.upsVaRating, _uiState.value.batteryAh, _uiState.value.batteryVolts)
        val bdp = engine.calculateTcpBdp(_uiState.value.bdpBandwidthMbps, _uiState.value.bdpRttMs)

        _uiState.update {
            it.copy(
                activePinoutSpec = pinout,
                poeSummary = poe,
                rackResult = rack,
                bdpResult = bdp
            )
        }
    }

    private fun recalculatePoe() {
        val poe = engine.calculatePoeBudget(_uiState.value.switchCapacityWatts, _uiState.value.poeDevices)
        _uiState.update { it.copy(poeSummary = poe) }
    }

    private fun recalculateBdp() {
        val bdp = engine.calculateTcpBdp(_uiState.value.bdpBandwidthMbps, _uiState.value.bdpRttMs)
        _uiState.update { it.copy(bdpResult = bdp) }
    }
}
