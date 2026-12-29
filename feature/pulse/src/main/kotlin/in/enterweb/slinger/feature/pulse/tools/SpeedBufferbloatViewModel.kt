package `in`.enterweb.slinger.feature.pulse.tools

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.core.data.local.SpeedTestDao
import `in`.enterweb.slinger.core.data.local.SpeedTestResultEntity
import `in`.enterweb.slinger.feature.pulse.engine.BufferbloatEngine
import `in`.enterweb.slinger.feature.pulse.engine.SpeedTestPhase
import `in`.enterweb.slinger.feature.pulse.engine.SpeedTestProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SpeedBufferbloatViewModel @Inject constructor(
    private val bufferbloatEngine: BufferbloatEngine,
    private val speedTestDao: SpeedTestDao,
    private val reportExporter: SafReportExporter
) : ViewModel() {

    private val _uiState = MutableStateFlow(SpeedTestProgress())
    val uiState: StateFlow<SpeedTestProgress> = _uiState.asStateFlow()

    private val _customUrl = MutableStateFlow<String?>(null)
    val customUrl: StateFlow<String?> = _customUrl.asStateFlow()

    val testHistory: StateFlow<List<SpeedTestResultEntity>> = speedTestDao.getRecentSpeedTests()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private var testJob: Job? = null

    fun setCustomUrl(url: String?) {
        _customUrl.value = url?.trim()?.ifEmpty { null }
    }

    fun startTest() {
        if (testJob?.isActive == true) return

        testJob = viewModelScope.launch(Dispatchers.IO) {
            bufferbloatEngine.runSpeedAndBufferbloatTest(_customUrl.value)
                .catch { e ->
                    _uiState.update {
                        it.copy(
                            phase = SpeedTestPhase.ERROR,
                            statusText = "Test failed: ${e.message}",
                            grade = "ERROR"
                        )
                    }
                }
                .collect { progress ->
                    _uiState.value = progress

                    if (progress.phase == SpeedTestPhase.COMPLETED) {
                        saveResultToRoom(progress)
                    }
                }
        }
    }

    private suspend fun saveResultToRoom(progress: SpeedTestProgress) {
        try {
            speedTestDao.insertSpeedTest(
                SpeedTestResultEntity(
                    timestampEpochMs = System.currentTimeMillis(),
                    downloadMbps = progress.downloadMbps,
                    uploadMbps = progress.uploadMbps,
                    unloadedLatencyMs = progress.unloadedLatencyMs,
                    downloadLoadedLatencyMs = progress.downloadLoadedLatencyMs,
                    uploadLoadedLatencyMs = progress.uploadLoadedLatencyMs,
                    deltaMs = progress.deltaMs,
                    grade = progress.grade,
                    publicIp = progress.ispInfo?.clientIp,
                    ispName = progress.ispInfo?.ispName,
                    asn = progress.ispInfo?.asn,
                    location = "${progress.ispInfo?.city ?: ""}, ${progress.ispInfo?.country ?: ""}".trim().trim(','),
                    networkInterface = progress.ispInfo?.activeInterface ?: "Wi-Fi",
                    jitterMs = progress.latencyMetrics.jitterMs,
                    packetLossPercent = progress.latencyMetrics.packetLossPercent
                )
            )
        } catch (_: Exception) {
            // Room best-effort
        }
    }

    fun stopTest() {
        testJob?.cancel()
        testJob = null
        _uiState.update { it.copy(phase = SpeedTestPhase.IDLE, statusText = "Test cancelled by operator.") }
    }

    fun refresh() {
        stopTest()
        startTest()
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            speedTestDao.clearAllHistory()
        }
    }

    suspend fun exportReport(uri: Uri, format: ExportFormat): Boolean {
        val state = _uiState.value
        val reportContent = buildString {
            appendLine("ENTERWEB SLINGER — SPEED & BUFFERBLOAT TEST REPORT")
            appendLine("Timestamp: ${java.util.Date()}")
            appendLine("ISP: ${state.ispInfo?.ispName ?: "Unknown"} (${state.ispInfo?.asn ?: "AS---"})")
            appendLine("Public IP: ${state.ispInfo?.clientIp ?: "Unknown"}")
            appendLine("Test PoP / Edge: ${state.ispInfo?.colo ?: "Cloudflare"}")
            appendLine("Active Interface: ${state.ispInfo?.activeInterface ?: "Wi-Fi"}")
            appendLine("--------------------------------------------------")
            appendLine("Download Speed: ${String.format(Locale.US, "%.2f", state.downloadMbps)} Mbps")
            appendLine("Upload Speed: ${String.format(Locale.US, "%.2f", state.uploadMbps)} Mbps")
            appendLine("Unloaded Idle Latency: ${state.unloadedLatencyMs} ms")
            appendLine("Download Loaded Latency: ${state.downloadLoadedLatencyMs} ms (+${(state.downloadLoadedLatencyMs - state.unloadedLatencyMs).coerceAtLeast(0)} ms)")
            appendLine("Upload Loaded Latency: ${state.uploadLoadedLatencyMs} ms (+${(state.uploadLoadedLatencyMs - state.unloadedLatencyMs).coerceAtLeast(0)} ms)")
            appendLine("Bufferbloat Grade: ${state.grade}")
            appendLine("Peak Latency Bloat Delta: +${state.deltaMs} ms")
            appendLine("Jitter: ${String.format(Locale.US, "%.2f", state.latencyMetrics.jitterMs)} ms")
            appendLine("Packet Loss: ${String.format(Locale.US, "%.1f", state.latencyMetrics.packetLossPercent)} %")
            appendLine("--------------------------------------------------")
            appendLine("Link Suitability:")
            appendLine("  VoIP / SIP: ${if (state.suitability.voip) "YES (PASSED)" else "NO"}")
            appendLine("  Video Conferencing: ${if (state.suitability.videoCalls) "YES (PASSED)" else "NO"}")
            appendLine("  4K UHD Streaming: ${if (state.suitability.streaming4k) "YES (PASSED)" else "NO"}")
            appendLine("  Low-Latency SSH/Gaming: ${if (state.suitability.lowLatencyGaming) "YES (PASSED)" else "NO"}")
        }

        return reportExporter.exportReport(uri, format, "Speed_Bufferbloat_Report", reportContent)
    }
}
