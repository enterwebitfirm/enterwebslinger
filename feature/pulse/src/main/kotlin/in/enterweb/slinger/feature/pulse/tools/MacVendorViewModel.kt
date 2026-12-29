package `in`.enterweb.slinger.feature.pulse.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.repository.MacVendorInfo
import `in`.enterweb.slinger.core.data.repository.OuiDatabaseRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MacVendorUiState(
    val inputMac: String = "00:00:0C:12:34:56",
    val vendorInfo: MacVendorInfo? = null,
    val allowOnlineFallback: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class MacVendorViewModel @Inject constructor(
    private val ouiRepository: OuiDatabaseRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MacVendorUiState())
    val uiState: StateFlow<MacVendorUiState> = _uiState.asStateFlow()

    init {
        lookupMac(_uiState.value.inputMac)
    }

    fun onInputChanged(newInput: String) {
        _uiState.update { it.copy(inputMac = newInput, errorMessage = null) }
        lookupMac(newInput)
    }

    fun setAllowOnlineFallback(allow: Boolean) {
        _uiState.update { it.copy(allowOnlineFallback = allow) }
        lookupMac(_uiState.value.inputMac)
    }

    fun lookupMac(rawMac: String) {
        val trimmed = rawMac.trim()
        if (trimmed.length < 6) {
            _uiState.update { it.copy(vendorInfo = null) }
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoading = true) }
            try {
                val info = ouiRepository.decodeMacAsync(trimmed, _uiState.value.allowOnlineFallback)
                _uiState.update { it.copy(vendorInfo = info, isLoading = false, errorMessage = null) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = e.message) }
            }
        }
    }
}
