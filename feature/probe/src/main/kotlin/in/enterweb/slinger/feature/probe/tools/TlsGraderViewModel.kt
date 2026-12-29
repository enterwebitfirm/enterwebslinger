package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.TlsGradeResult
import `in`.enterweb.slinger.feature.probe.engine.TlsGraderEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TlsGraderUiState(
    val domain: String = "cloudflare.com",
    val port: Int = 443,
    val result: TlsGradeResult? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class TlsGraderViewModel @Inject constructor(
    private val engine: TlsGraderEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(TlsGraderUiState())
    val uiState: StateFlow<TlsGraderUiState> = _uiState.asStateFlow()

    fun updateDomain(domain: String) {
        _uiState.update { it.copy(domain = domain, errorMessage = null) }
    }

    fun updatePort(port: Int) {
        _uiState.update { it.copy(port = port.coerceIn(1, 65535)) }
    }

    fun refresh() {
        gradeEndpoint()
    }

    fun gradeEndpoint() {
        val state = _uiState.value
        if (state.domain.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a domain or hostname to grade.") }
            return
        }

        _uiState.update { it.copy(isLoading = true, isRefreshing = true, result = null, errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.gradeEndpoint(state.domain, state.port)
                _uiState.update { it.copy(result = res, isLoading = false, isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false, errorMessage = "Grading failed: ${e.message}") }
            }
        }
    }
}
