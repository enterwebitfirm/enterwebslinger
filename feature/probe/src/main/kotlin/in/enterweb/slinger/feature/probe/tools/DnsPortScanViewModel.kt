package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.DnsEngine
import `in`.enterweb.slinger.feature.probe.engine.DnsRecord
import `in`.enterweb.slinger.feature.probe.engine.DnssecChainNode
import `in`.enterweb.slinger.feature.probe.engine.PortScanResult
import `in`.enterweb.slinger.feature.probe.engine.ResolverBenchmark
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DnsToolTab { RECORDS, BENCHMARK, DNSSEC, PORTS }

data class DnsPortScanUiState(
    val hostname: String = "cloudflare.com",
    val selectedTab: DnsToolTab = DnsToolTab.RECORDS,
    val dnsRecords: List<DnsRecord> = emptyList(),
    val portResults: List<PortScanResult> = emptyList(),
    val benchmarks: List<ResolverBenchmark> = emptyList(),
    val dnssecNodes: List<DnssecChainNode> = emptyList(),
    val isResolvingDns: Boolean = false,
    val isScanningPorts: Boolean = false,
    val isBenchmarking: Boolean = false,
    val isWalkingDnssec: Boolean = false,
    val scanProgress: Float = 0f,
    val totalPortsToScan: Int = 0,
    val scannedPortsCount: Int = 0,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class DnsPortScanViewModel @Inject constructor(
    private val dnsEngine: DnsEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(DnsPortScanUiState())
    val uiState: StateFlow<DnsPortScanUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    fun setTab(tab: DnsToolTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun updateHostname(hostname: String) {
        _uiState.update { it.copy(hostname = hostname, errorMessage = null) }
    }

    fun resolveDns() {
        val hostname = _uiState.value.hostname.trim()
        if (hostname.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a hostname to resolve.") }
            return
        }

        _uiState.update { it.copy(isResolvingDns = true, dnsRecords = emptyList(), errorMessage = null) }

        viewModelScope.launch {
            try {
                val records = dnsEngine.resolveDns(hostname)
                _uiState.update {
                    it.copy(
                        isResolvingDns = false,
                        dnsRecords = records,
                        errorMessage = if (records.isEmpty()) "No DNS records found for $hostname" else null
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isResolvingDns = false, errorMessage = "DNS resolution failed: ${e.message}")
                }
            }
        }
    }

    fun runResolverBenchmark() {
        val hostname = _uiState.value.hostname.trim()
        if (hostname.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a hostname to benchmark.") }
            return
        }

        _uiState.update { it.copy(isBenchmarking = true, benchmarks = emptyList(), errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = dnsEngine.benchmarkResolvers(hostname)
                _uiState.update { it.copy(benchmarks = res, isBenchmarking = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBenchmarking = false, errorMessage = "Benchmark failed: ${e.message}") }
            }
        }
    }

    fun walkDnssecChain() {
        val hostname = _uiState.value.hostname.trim()
        if (hostname.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a hostname for DNSSEC walk.") }
            return
        }

        _uiState.update { it.copy(isWalkingDnssec = true, dnssecNodes = emptyList(), errorMessage = null) }

        viewModelScope.launch {
            try {
                val nodes = dnsEngine.walkDnssecChain(hostname)
                _uiState.update { it.copy(dnssecNodes = nodes, isWalkingDnssec = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isWalkingDnssec = false, errorMessage = "DNSSEC walk failed: ${e.message}") }
            }
        }
    }

    fun scanPorts() {
        val hostname = _uiState.value.hostname.trim()
        if (hostname.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Enter a hostname to scan.") }
            return
        }

        val ports = dnsEngine.getCommonPorts()

        _uiState.update {
            it.copy(
                isScanningPorts = true,
                portResults = emptyList(),
                scanProgress = 0f,
                totalPortsToScan = ports.size,
                scannedPortsCount = 0,
                errorMessage = null
            )
        }

        scanJob = viewModelScope.launch {
            var scannedCount = 0
            dnsEngine.scanPorts(hostname, ports)
                .catch { e ->
                    _uiState.update {
                        it.copy(isScanningPorts = false, errorMessage = "Port scan failed: ${e.message}")
                    }
                }
                .collect { result ->
                    scannedCount++
                    _uiState.update { current ->
                        current.copy(
                            portResults = (current.portResults + result).sortedBy { it.port },
                            scannedPortsCount = scannedCount,
                            scanProgress = scannedCount.toFloat() / ports.size
                        )
                    }
                }

            _uiState.update { it.copy(isScanningPorts = false, scanProgress = 1f) }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { it.copy(isScanningPorts = false) }
    }

    fun refresh() {
        cancelScan()
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        when (_uiState.value.selectedTab) {
            DnsToolTab.RECORDS -> resolveDns()
            DnsToolTab.BENCHMARK -> runResolverBenchmark()
            DnsToolTab.DNSSEC -> walkDnssecChain()
            DnsToolTab.PORTS -> scanPorts()
        }
        _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
    }
}
