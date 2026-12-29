package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.BgpAsnInfo
import `in`.enterweb.slinger.feature.probe.engine.BgpWhoisEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BgpHubTab { BGP_LOOKUP, WHOIS_TCP43, PATRICIA_TRIE, IRR_GENERATOR }

data class WhoisBgpUiState(
    val queryInput: String = "AS13335",
    val whoisServer: String = "whois.iana.org",
    val patriciaIp: String = "1.1.1.1",
    val selectedTab: BgpHubTab = BgpHubTab.BGP_LOOKUP,
    val bgpInfo: BgpAsnInfo? = null,
    val whoisRawOutput: String = "",
    val patriciaMatchResult: String? = null,
    val generatedIrrPrefixList: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class WhoisBgpViewModel @Inject constructor(
    private val engine: BgpWhoisEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(WhoisBgpUiState())
    val uiState: StateFlow<WhoisBgpUiState> = _uiState.asStateFlow()

    fun setTab(tab: BgpHubTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun updateQueryInput(input: String) {
        _uiState.update { it.copy(queryInput = input, errorMessage = null) }
    }

    fun updateWhoisServer(server: String) {
        _uiState.update { it.copy(whoisServer = server) }
    }

    fun updatePatriciaIp(ip: String) {
        _uiState.update { it.copy(patriciaIp = ip) }
    }

    fun lookupBgpAsn() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, bgpInfo = null, errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.getAsnDetails(state.queryInput)
                val irr = engine.generatePrefixList(res.asn, res.prefixes, "cisco")
                _uiState.update {
                    it.copy(
                        bgpInfo = res,
                        generatedIrrPrefixList = irr,
                        isLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "BGP lookup failed: ${e.message}") }
            }
        }
    }

    fun queryWhoisTcp43() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, whoisRawOutput = "", errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.queryWhois(state.queryInput, state.whoisServer)
                _uiState.update { it.copy(whoisRawOutput = res, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "WHOIS query failed: ${e.message}") }
            }
        }
    }

    fun testPatriciaLpm() {
        val state = _uiState.value
        val res = engine.matchRoute(state.patriciaIp)
        _uiState.update { it.copy(patriciaMatchResult = res) }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        when (_uiState.value.selectedTab) {
            BgpHubTab.BGP_LOOKUP, BgpHubTab.IRR_GENERATOR -> lookupBgpAsn()
            BgpHubTab.WHOIS_TCP43 -> queryWhoisTcp43()
            BgpHubTab.PATRICIA_TRIE -> testPatriciaLpm()
        }
        _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
    }
}
