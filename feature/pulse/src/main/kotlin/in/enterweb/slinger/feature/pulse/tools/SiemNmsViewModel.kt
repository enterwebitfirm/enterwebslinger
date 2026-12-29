package `in`.enterweb.slinger.feature.pulse.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.pulse.client.NmsClient
import `in`.enterweb.slinger.feature.pulse.client.NmsQueryResult
import `in`.enterweb.slinger.feature.pulse.client.NmsTargetSystem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SiemNmsUiState(
    val selectedTarget: NmsTargetSystem = NmsTargetSystem.PROMETHEUS,
    val serverUrl: String = "http://prometheus.local:9090",
    val query: String = "rate(node_network_receive_bytes_total[5m]) * 8",
    val apiToken: String = "",
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null,
    val result: NmsQueryResult? = null
)

@HiltViewModel
class SiemNmsViewModel @Inject constructor(
    private val nmsClient: NmsClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(SiemNmsUiState())
    val uiState: StateFlow<SiemNmsUiState> = _uiState.asStateFlow()

    fun setTarget(target: NmsTargetSystem) {
        val (defaultUrl, defaultQuery) = when (target) {
            NmsTargetSystem.PROMETHEUS -> Pair("http://prometheus.local:9090", "up")
            NmsTargetSystem.GRAFANA_LOKI -> Pair("http://loki.local:3100", "{job=\"varlog\"}")
            NmsTargetSystem.ELASTICSEARCH -> Pair("http://elasticsearch.local:9200", "*:*")
            NmsTargetSystem.SPLUNK -> Pair("https://splunk.local:8089", "index=* | head 10")
            NmsTargetSystem.ZABBIX -> Pair("http://zabbix.local/zabbix", "host.get")
            NmsTargetSystem.LIBRENMS -> Pair("http://librenms.local", "devices")
        }

        _uiState.update {
            it.copy(
                selectedTarget = target,
                serverUrl = defaultUrl,
                query = defaultQuery,
                result = null
            )
        }
    }

    fun setServerUrl(url: String) {
        _uiState.update { it.copy(serverUrl = url) }
    }

    fun setQuery(q: String) {
        _uiState.update { it.copy(query = q) }
    }

    fun setApiToken(token: String) {
        _uiState.update { it.copy(apiToken = token) }
    }

    fun refresh() {
        executeQuery()
    }

    fun executeQuery() {
        val current = _uiState.value
        if (current.serverUrl.isBlank()) return

        _uiState.update { it.copy(isLoading = true, isRefreshing = true, errorMessage = null, result = null) }

        viewModelScope.launch {
            try {
                val res = nmsClient.executeQuery(
                    target = current.selectedTarget,
                    serverUrl = current.serverUrl,
                    query = current.query,
                    apiToken = current.apiToken.ifBlank { null }
                )
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        lastRefreshedAt = System.currentTimeMillis(),
                        result = res,
                        errorMessage = if (!res.isSuccess) res.errorMessage else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = "${e.javaClass.simpleName}: ${e.message}"
                    )
                }
            }
        }
    }
}
