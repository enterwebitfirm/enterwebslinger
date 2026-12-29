package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.MtrHopStats
import `in`.enterweb.slinger.feature.probe.engine.PingMode
import `in`.enterweb.slinger.feature.probe.engine.PingMtrEngine
import `in`.enterweb.slinger.feature.probe.engine.PingResult
import `in`.enterweb.slinger.feature.probe.engine.PingSummary
import `in`.enterweb.slinger.feature.probe.engine.WelfordAccumulator
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

enum class PingToolTab { PING, MTR }

data class PingUiState(
    val target: String = "8.8.8.8",
    val count: Int = 10,
    val tcpPort: Int = 443,
    val selectedTab: PingToolTab = PingToolTab.PING,
    val results: List<PingResult> = emptyList(),
    val summary: PingSummary? = null,
    val mtrHops: List<MtrHopStats> = emptyList(),
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val errorMessage: String? = null,
    val mode: PingMode = PingMode.ICMP
)

@HiltViewModel
class PingViewModel @Inject constructor(
    private val pingEngine: PingMtrEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(PingUiState())
    val uiState: StateFlow<PingUiState> = _uiState.asStateFlow()

    private var probeJob: Job? = null

    fun updateTarget(target: String) {
        _uiState.update { it.copy(target = target, errorMessage = null) }
    }

    fun updateCount(count: Int) {
        _uiState.update { it.copy(count = count.coerceIn(1, 100)) }
    }

    fun updateTcpPort(port: Int) {
        _uiState.update { it.copy(tcpPort = port.coerceIn(1, 65535)) }
    }

    fun setTab(tab: PingToolTab) {
        stop()
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null, isPaused = false) }
    }

    fun setMode(mode: PingMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun startPing() {
        val state = _uiState.value
        if (state.isRunning) return

        if (!pingEngine.isValidTarget(state.target)) {
            _uiState.update { it.copy(errorMessage = "Invalid target. Enter a valid IP address or hostname.") }
            return
        }

        _uiState.update {
            it.copy(
                results = emptyList(),
                summary = null,
                isRunning = true,
                isPaused = false,
                errorMessage = null
            )
        }

        val accumulator = WelfordAccumulator()

        probeJob = viewModelScope.launch {
            var transmitted = 0

            when (state.mode) {
                PingMode.ICMP -> {
                    var icmpFailed = true
                    pingEngine.pingStream(state.target, state.count)
                        .catch { e ->
                            _uiState.update { it.copy(errorMessage = "ICMP Ping failed: ${e.message}") }
                        }
                        .collect { result ->
                            transmitted++
                            if (!result.isTimeout && result.timeMs >= 0) {
                                icmpFailed = false
                                accumulator.update(result.timeMs.toDouble())
                            }

                            _uiState.update { current ->
                                current.copy(
                                    results = current.results + result,
                                    summary = accumulator.toSummary(transmitted, PingMode.ICMP)
                                )
                            }
                        }

                    if (icmpFailed && transmitted > 0) {
                        _uiState.update {
                            it.copy(
                                mode = PingMode.TCP_FALLBACK,
                                errorMessage = "ICMP unprivileged/denied. Auto-switched to TCP connect fallback."
                            )
                        }
                    }
                }
                PingMode.TCP_FALLBACK -> {
                    pingEngine.tcpPingStream(state.target, state.tcpPort, state.count)
                        .catch { e ->
                            _uiState.update { it.copy(errorMessage = "TCP Ping failed: ${e.message}") }
                        }
                        .collect { result ->
                            transmitted++
                            if (!result.isTimeout && result.timeMs >= 0) {
                                accumulator.update(result.timeMs.toDouble())
                            }

                            _uiState.update { current ->
                                current.copy(
                                    results = current.results + result,
                                    summary = accumulator.toSummary(transmitted, PingMode.TCP_FALLBACK)
                                )
                            }
                        }
                }
                PingMode.HTTP_HEAD -> {
                    pingEngine.httpPingStream(state.target, state.count)
                        .catch { e ->
                            _uiState.update { it.copy(errorMessage = "HTTP Ping failed: ${e.message}") }
                        }
                        .collect { result ->
                            transmitted++
                            if (!result.isTimeout && result.timeMs >= 0) {
                                accumulator.update(result.timeMs.toDouble())
                            }

                            _uiState.update { current ->
                                current.copy(
                                    results = current.results + result,
                                    summary = accumulator.toSummary(transmitted, PingMode.HTTP_HEAD)
                                )
                            }
                        }
                }
            }

            _uiState.update { it.copy(isRunning = false) }
        }
    }

    fun startMtr() {
        val state = _uiState.value
        if (state.isRunning && !state.isPaused) return

        if (!pingEngine.isValidTarget(state.target)) {
            _uiState.update { it.copy(errorMessage = "Invalid target for MTR trace.") }
            return
        }

        _uiState.update {
            it.copy(
                isRunning = true,
                isPaused = false,
                errorMessage = null
            )
        }

        probeJob?.cancel()
        probeJob = viewModelScope.launch {
            pingEngine.continuousMtrFlow(state.target, maxHops = 30)
                .catch { e ->
                    _uiState.update { it.copy(errorMessage = "MTR trace error: ${e.message}", isRunning = false) }
                }
                .collect { hops ->
                    _uiState.update { current ->
                        current.copy(mtrHops = hops)
                    }
                }
            _uiState.update { it.copy(isRunning = false) }
        }
    }

    fun pauseMtr() {
        probeJob?.cancel()
        probeJob = null
        _uiState.update { it.copy(isRunning = false, isPaused = true) }
    }

    fun resetMtr() {
        stop()
        _uiState.update { it.copy(mtrHops = emptyList(), isPaused = false, errorMessage = null) }
    }

    fun stop() {
        probeJob?.cancel()
        probeJob = null
        _uiState.update { it.copy(isRunning = false, isPaused = false) }
    }

    fun stopPing() = stop()

    fun refresh() {
        stop()
        if (_uiState.value.selectedTab == PingToolTab.PING) {
            startPing()
        } else {
            resetMtr()
            startMtr()
        }
    }

    fun generateReport(): String {
        val state = _uiState.value
        val sb = StringBuilder()
        sb.append("# Multi-Protocol Ping & Continuous WinMTR Report\n")
        sb.append("**Target:** ${state.target}\n\n")

        if (state.selectedTab == PingToolTab.PING && state.summary != null) {
            val s = state.summary
            sb.append("## Ping Statistics (${s.mode})\n")
            sb.append("- Transmitted: ${s.transmitted}, Received: ${s.received}, Loss: ${String.format(Locale.US, "%.1f", s.lossPercent)}%\n")
            sb.append("- Latency: Min ${String.format(Locale.US, "%.1f", s.minMs)}ms / Avg ${String.format(Locale.US, "%.1f", s.avgMs)}ms / Max ${String.format(Locale.US, "%.1f", s.maxMs)}ms\n")
            sb.append("- Jitter: ${String.format(Locale.US, "%.2f", s.jitterMs)}ms, StdDev: ${String.format(Locale.US, "%.2f", s.stdDevMs)}ms\n")
        } else if (state.mtrHops.isNotEmpty()) {
            sb.append("## Continuous WinMTR Hop Table & Rolling Statistics\n")
            sb.append("| Hop | Host / rDNS | IP Address | Sent | Recv | Loss % | Last ms | Avg ms | Best ms | Worst ms | Jitter ms | Diagnosis |\n")
            sb.append("|---|---|---|---|---|---|---|---|---|---|---|---|\n")
            for (h in state.mtrHops) {
                val diag = when {
                    h.isRateLimited -> "ICMP Rate-Limited (Benign)"
                    h.isDownstreamLoss -> "Downstream Packet Loss"
                    h.lossPercent > 0f -> "Packet Loss"
                    else -> "Clean Path"
                }
                sb.append("| ${h.hop} | ${h.host} | ${h.ip} | ${h.sent} | ${h.received} | ${String.format(Locale.US, "%.1f", h.lossPercent)}% | ${String.format(Locale.US, "%.1f", h.lastMs)} | ${String.format(Locale.US, "%.1f", h.avgMs)} | ${String.format(Locale.US, "%.1f", h.minMs)} | ${String.format(Locale.US, "%.1f", h.maxMs)} | ${String.format(Locale.US, "%.2f", h.jitterMs)} | $diag |\n")
            }
        }
        return sb.toString()
    }
}
