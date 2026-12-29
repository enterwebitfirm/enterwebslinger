package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import `in`.enterweb.slinger.feature.probe.engine.CaptivePortalDiagnosticResult
import `in`.enterweb.slinger.feature.probe.engine.CaptivePortalEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CaptivePortalUiState(
    val isLoading: Boolean = false,
    val probeUrl: String = CaptivePortalEngine.DEFAULT_PROBE_URL,
    val result: CaptivePortalDiagnosticResult? = null,
    val error: SlingerError? = null,
    val errorMessage: String? = null,
    val lastUpdatedTimestamp: String = ""
)

@HiltViewModel
class CaptivePortalViewModel @Inject constructor(
    private val captivePortalEngine: CaptivePortalEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(CaptivePortalUiState())
    val uiState: StateFlow<CaptivePortalUiState> = _uiState.asStateFlow()
    private var diagnosticJob: Job? = null

    init {
        runDiagnostic()
    }

    fun updateProbeUrl(url: String) {
        _uiState.update { it.copy(probeUrl = url, error = null, errorMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null, errorMessage = null) }
    }

    fun runDiagnostic() {
        diagnosticJob?.cancel()
        val url = _uiState.value.probeUrl.trim().ifBlank { CaptivePortalEngine.DEFAULT_PROBE_URL }
        diagnosticJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, errorMessage = null) }
            try {
                val res = captivePortalEngine.runFullDiagnostic(url)
                val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        result = res,
                        error = null,
                        errorMessage = null,
                        lastUpdatedTimestamp = timestamp
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val mapped = SlingerErrorMapper.fromThrowable(
                    throwable = e,
                    protocol = "HTTP",
                    operation = "Captive portal diagnostic"
                )
                SlingerLogger.recordError("PROBE", "CaptivePortalViewModel", mapped)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = mapped,
                        errorMessage = mapped.userMessage
                    )
                }
            }
        }
    }
}
