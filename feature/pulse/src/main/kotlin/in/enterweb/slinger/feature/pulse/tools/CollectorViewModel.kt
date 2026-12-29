package `in`.enterweb.slinger.feature.pulse.tools

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.pulse.engine.ParsedFlowRecord
import `in`.enterweb.slinger.feature.pulse.engine.ParsedSnmpTrap
import `in`.enterweb.slinger.feature.pulse.engine.ParsedSyslogMessage
import `in`.enterweb.slinger.feature.pulse.service.CollectorService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class CollectorUiState(
    val selectedTab: Int = 0, // 0 = Syslog, 1 = SNMP Traps, 2 = NetFlow
    val searchQuery: String = "",
    val severityFilter: String? = null
)

@HiltViewModel
class CollectorViewModel @Inject constructor(
    application: Application
) : AndroidViewModel(application) {

    val syslogMessages: StateFlow<List<ParsedSyslogMessage>> = CollectorService.syslogMessages
    val snmpTraps: StateFlow<List<ParsedSnmpTrap>> = CollectorService.snmpTraps
    val netflowRecords: StateFlow<List<ParsedFlowRecord>> = CollectorService.netflowRecords
    val collectorStatus: StateFlow<CollectorService.CollectorStatus> = CollectorService.collectorStatus

    private val _uiState = MutableStateFlow(CollectorUiState())
    val uiState: StateFlow<CollectorUiState> = _uiState.asStateFlow()

    init {
        val intent = Intent(application, CollectorService::class.java)
        try {
            application.startService(intent)
        } catch (_: Exception) {
            // Background start restriction fallback
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            getApplication<Application>().stopService(Intent(getApplication(), CollectorService::class.java))
        } catch (_: Exception) {
        }
    }

    fun setSelectedTab(tab: Int) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSeverityFilter(severity: String?) {
        _uiState.update { it.copy(severityFilter = severity) }
    }
}
