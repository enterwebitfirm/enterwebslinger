package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.HappyEyeballsResult
import `in`.enterweb.slinger.feature.probe.engine.IperfProgress
import `in`.enterweb.slinger.feature.probe.engine.PmtuIperf3Engine
import `in`.enterweb.slinger.feature.probe.engine.PmtuResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PmtuToolTab { PMTU_SEARCH, IPERF3_CLIENT, HAPPY_EYEBALLS }

data class PmtuIperfUiState(
    val targetHost: String = "8.8.8.8",
    val domain: String = "google.com",
    val iperfServer: String = "iperf.he.net",
    val iperfPort: Int = 5201,
    val iperfDuration: Int = 5,
    val isUdp: Boolean = false,
    val selectedTab: PmtuToolTab = PmtuToolTab.PMTU_SEARCH,
    val pmtuResult: PmtuResult? = null,
    val iperfProgress: IperfProgress? = null,
    val happyEyeballsResult: HappyEyeballsResult? = null,
    val isRunning: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class PmtuIperfViewModel @Inject constructor(
    private val engine: PmtuIperf3Engine
) : ViewModel() {

    private val _uiState = MutableStateFlow(PmtuIperfUiState())
    val uiState: StateFlow<PmtuIperfUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun setTab(tab: PmtuToolTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun updateTargetHost(host: String) {
        _uiState.update { it.copy(targetHost = host, errorMessage = null) }
    }

    fun updateDomain(domain: String) {
        _uiState.update { it.copy(domain = domain, errorMessage = null) }
    }

    fun updateIperfServer(server: String) {
        _uiState.update { it.copy(iperfServer = server, errorMessage = null) }
    }

    fun updateIperfPort(port: Int) {
        _uiState.update { it.copy(iperfPort = port.coerceIn(1, 65535)) }
    }

    fun updateIperfDuration(dur: Int) {
        _uiState.update { it.copy(iperfDuration = dur.coerceIn(1, 60)) }
    }

    fun toggleUdp(udp: Boolean) {
        _uiState.update { it.copy(isUdp = udp) }
    }

    fun startPmtuSearch() {
        val state = _uiState.value
        if (state.isRunning) return
        _uiState.update { it.copy(isRunning = true, errorMessage = null, pmtuResult = null) }

        activeJob = viewModelScope.launch {
            try {
                val res = engine.discoverPmtu(state.targetHost)
                _uiState.update { it.copy(pmtuResult = res, isRunning = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunning = false, errorMessage = "PMTUD failed: ${e.message}") }
            }
        }
    }

    fun startIperfTest() {
        val state = _uiState.value
        if (state.isRunning) return
        _uiState.update { it.copy(isRunning = true, errorMessage = null, iperfProgress = null) }

        activeJob = viewModelScope.launch {
            engine.runIperfTest(
                serverHost = state.iperfServer,
                port = state.iperfPort,
                durationSec = state.iperfDuration,
                isUdp = state.isUdp
            ).catch { e ->
                _uiState.update { it.copy(isRunning = false, errorMessage = "iPerf3 failed: ${e.message}") }
            }.collect { progress ->
                _uiState.update {
                    it.copy(
                        iperfProgress = progress,
                        isRunning = !progress.isComplete,
                        errorMessage = progress.error
                    )
                }
            }
        }
    }

    fun startHappyEyeballsRace() {
        val state = _uiState.value
        if (state.isRunning) return
        _uiState.update { it.copy(isRunning = true, errorMessage = null, happyEyeballsResult = null) }

        activeJob = viewModelScope.launch {
            try {
                val res = engine.raceHappyEyeballs(state.domain)
                _uiState.update { it.copy(happyEyeballsResult = res, isRunning = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRunning = false, errorMessage = "Happy Eyeballs racing failed: ${e.message}") }
            }
        }
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isRunning = false) }
    }
}
