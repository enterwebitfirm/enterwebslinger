package `in`.enterweb.slinger.feature.pulse.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.pulse.engine.Ipv6InspectorEngine
import `in`.enterweb.slinger.feature.pulse.engine.Ipv6InspectorResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class Ipv6InspectorUiState(
    val isLoading: Boolean = true,
    val result: Ipv6InspectorResult? = null,
    val lastUpdatedTimestamp: String = ""
)

@HiltViewModel
class Ipv6InspectorViewModel @Inject constructor(
    private val ipv6InspectorEngine: Ipv6InspectorEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(Ipv6InspectorUiState())
    val uiState: StateFlow<Ipv6InspectorUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val res = ipv6InspectorEngine.inspectIpv6Stack()
            val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())

            _uiState.update {
                it.copy(
                    isLoading = false,
                    result = res,
                    lastUpdatedTimestamp = timestamp
                )
            }
        }
    }
}
