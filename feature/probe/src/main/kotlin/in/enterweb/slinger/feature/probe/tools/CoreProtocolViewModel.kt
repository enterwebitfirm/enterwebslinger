package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.CoreProtocolEngine
import `in`.enterweb.slinger.feature.probe.engine.DhcpOfferResult
import `in`.enterweb.slinger.feature.probe.engine.SipProbeResult
import `in`.enterweb.slinger.feature.probe.engine.SntpResult
import `in`.enterweb.slinger.feature.probe.engine.Tr069ProbeResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CoreProtocolTab { DHCP_OPTIONS, SNTP_CLOCK, SIP_OPTIONS, VOIP_MOS, TR069_ACS }

data class CoreProtocolUiState(
    val selectedTab: CoreProtocolTab = CoreProtocolTab.DHCP_OPTIONS,
    val dhcpTarget: String = "255.255.255.255",
    val ntpHost: String = "pool.ntp.org",
    val sipHost: String = "sip.enterweb.in",
    val sipPort: Int = 5060,
    val tr069Url: String = "http://acs.enterweb.in:7547",
    val mosRtt: Float = 25f,
    val mosJitter: Float = 2.5f,
    val mosLoss: Float = 0.5f,
    val computedMos: Float = 4.35f,
    val dhcpResult: DhcpOfferResult? = null,
    val sntpResult: SntpResult? = null,
    val sipResult: SipProbeResult? = null,
    val tr069Result: Tr069ProbeResult? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class CoreProtocolViewModel @Inject constructor(
    private val engine: CoreProtocolEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoreProtocolUiState())
    val uiState: StateFlow<CoreProtocolUiState> = _uiState.asStateFlow()

    fun setTab(tab: CoreProtocolTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun updateDhcpTarget(target: String) {
        _uiState.update { it.copy(dhcpTarget = target) }
    }

    fun updateNtpHost(host: String) {
        _uiState.update { it.copy(ntpHost = host) }
    }

    fun updateSipHost(host: String) {
        _uiState.update { it.copy(sipHost = host) }
    }

    fun updateSipPort(port: Int) {
        _uiState.update { it.copy(sipPort = port.coerceIn(1, 65535)) }
    }

    fun updateTr069Url(url: String) {
        _uiState.update { it.copy(tr069Url = url) }
    }

    fun updateMosParameters(rtt: Float, jitter: Float, loss: Float) {
        val mos = engine.calculateVoipMos(rtt, jitter, loss)
        _uiState.update {
            it.copy(
                mosRtt = rtt,
                mosJitter = jitter,
                mosLoss = loss,
                computedMos = mos
            )
        }
    }

    fun discoverDhcp() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, dhcpResult = null, errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.discoverDhcpOptions(state.dhcpTarget)
                _uiState.update { it.copy(dhcpResult = res, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "DHCP Discover failed: ${e.message}") }
            }
        }
    }

    fun checkSntp() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, sntpResult = null, errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.checkSntpOffset(state.ntpHost)
                _uiState.update { it.copy(sntpResult = res, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "SNTP probe failed: ${e.message}") }
            }
        }
    }

    fun probeSip() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, sipResult = null, errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.probeSipOptions(state.sipHost, state.sipPort)
                _uiState.update { it.copy(sipResult = res, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "SIP OPTIONS probe failed: ${e.message}") }
            }
        }
    }

    fun probeTr069() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, tr069Result = null, errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.probeTr069Acs(state.tr069Url)
                _uiState.update { it.copy(tr069Result = res, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "TR-069 probe failed: ${e.message}") }
            }
        }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        when (_uiState.value.selectedTab) {
            CoreProtocolTab.DHCP_OPTIONS -> discoverDhcp()
            CoreProtocolTab.SNTP_CLOCK -> checkSntp()
            CoreProtocolTab.SIP_OPTIONS -> probeSip()
            CoreProtocolTab.TR069_ACS -> probeTr069()
            CoreProtocolTab.VOIP_MOS -> {
                val s = _uiState.value
                updateMosParameters(s.mosRtt, s.mosJitter, s.mosLoss)
            }
        }
        _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
    }
}
