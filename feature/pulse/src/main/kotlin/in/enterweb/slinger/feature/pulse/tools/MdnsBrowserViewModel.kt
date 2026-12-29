package `in`.enterweb.slinger.feature.pulse.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.pulse.engine.MdnsBrowserEngine
import `in`.enterweb.slinger.feature.pulse.engine.MdnsServiceDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MdnsBrowserUiState(
    val isLoading: Boolean = true,
    val services: List<MdnsServiceDetail> = emptyList(),
    val filteredServices: List<MdnsServiceDetail> = emptyList(),
    val selectedCategory: String = "All", // "All", "Matter & Thread", "Printers (IPP)", "File/SSH", "Web/Media", "Custom"
    val searchQuery: String = "",
    val lastUpdatedTimestamp: String = ""
)

@HiltViewModel
class MdnsBrowserViewModel @Inject constructor(
    private val mdnsBrowserEngine: MdnsBrowserEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(MdnsBrowserUiState())
    val uiState: StateFlow<MdnsBrowserUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            val list = mdnsBrowserEngine.browseServices(timeoutMs = 3000L)
            val timestamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())

            _uiState.update { current ->
                val filtered = applyFilter(list, current.selectedCategory, current.searchQuery)
                current.copy(
                    isLoading = false,
                    services = list,
                    filteredServices = filtered,
                    lastUpdatedTimestamp = timestamp
                )
            }
        }
    }

    fun selectCategory(category: String) {
        _uiState.update { current ->
            val filtered = applyFilter(current.services, category, current.searchQuery)
            current.copy(selectedCategory = category, filteredServices = filtered)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { current ->
            val filtered = applyFilter(current.services, current.selectedCategory, query)
            current.copy(searchQuery = query, filteredServices = filtered)
        }
    }

    private fun applyFilter(list: List<MdnsServiceDetail>, category: String, query: String): List<MdnsServiceDetail> {
        return list.filter { service ->
            val matchesCat = category == "All" || service.category.equals(category, ignoreCase = true)
            val matchesQuery = query.isBlank() ||
                    service.instanceName.contains(query, ignoreCase = true) ||
                    service.serviceType.contains(query, ignoreCase = true) ||
                    (service.ipv4?.contains(query) == true) ||
                    (service.ipv6?.contains(query) == true) ||
                    (service.hostname?.contains(query, ignoreCase = true) == true)

            matchesCat && matchesQuery
        }
    }
}
