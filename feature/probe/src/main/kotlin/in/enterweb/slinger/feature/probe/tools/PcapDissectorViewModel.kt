package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.LiveSocketEntry
import `in`.enterweb.slinger.feature.probe.engine.PcapDissectorEngine
import `in`.enterweb.slinger.feature.probe.engine.PcapFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import javax.inject.Inject

enum class PcapScreenTab { PACKET_DISSECTOR, FOLLOW_TCP_STREAM, LIVE_SOCKETS }

data class PcapDissectorUiState(
    val selectedTab: PcapScreenTab = PcapScreenTab.PACKET_DISSECTOR,
    val displayFilter: String = "",
    val allFrames: List<PcapFrame> = emptyList(),
    val filteredFrames: List<PcapFrame> = emptyList(),
    val selectedFrame: PcapFrame? = null,
    val followedStreamText: String = "",
    val liveSockets: List<LiveSocketEntry> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class PcapDissectorViewModel @Inject constructor(
    private val engine: PcapDissectorEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(PcapDissectorUiState())
    val uiState: StateFlow<PcapDissectorUiState> = _uiState.asStateFlow()

    init {
        refreshLiveSockets()
    }

    fun setTab(tab: PcapScreenTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
        if (tab == PcapScreenTab.FOLLOW_TCP_STREAM) {
            val text = engine.followTcpStream(_uiState.value.filteredFrames)
            _uiState.update { it.copy(followedStreamText = text) }
        } else if (tab == PcapScreenTab.LIVE_SOCKETS) {
            refreshLiveSockets()
        }
    }

    fun updateDisplayFilter(filter: String) {
        _uiState.update { state ->
            val filtered = state.allFrames.filter { engine.evaluateFilter(filter, it) }
            state.copy(displayFilter = filter, filteredFrames = filtered)
        }
    }

    fun selectFrame(frame: PcapFrame) {
        _uiState.update { it.copy(selectedFrame = frame) }
    }

    fun parseImportedPcap(inputStream: InputStream) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val frames = withContext(Dispatchers.IO) {
                    engine.parsePcapStream(inputStream)
                }
                _uiState.update { state ->
                    val filtered = frames.filter { engine.evaluateFilter(state.displayFilter, it) }
                    state.copy(
                        allFrames = frames,
                        filteredFrames = filtered,
                        selectedFrame = frames.firstOrNull(),
                        isLoading = false,
                        errorMessage = if (frames.isEmpty()) "No valid Ethernet/IP frames found in PCAP stream" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun refreshLiveSockets() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            try {
                val sockets = withContext(Dispatchers.IO) {
                    engine.readLiveSockets()
                }
                _uiState.update { it.copy(liveSockets = sockets, isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRefreshing = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun refresh() {
        refreshLiveSockets()
    }
}
