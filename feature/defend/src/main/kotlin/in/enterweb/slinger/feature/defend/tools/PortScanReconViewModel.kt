package `in`.enterweb.slinger.feature.defend.tools

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.feature.defend.data.DefendRepository
import `in`.enterweb.slinger.feature.defend.engine.DiscoveredPort
import `in`.enterweb.slinger.feature.defend.engine.ReconHostSummary
import `in`.enterweb.slinger.feature.defend.engine.ReconProvider
import `in`.enterweb.slinger.feature.defend.engine.ScanProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PortScanReconUiState(
    val currentTab: Int = 0, // 0: Port Scanner, 1: Attack Surface Recon
    // Scanner
    val targetHost: String = "192.168.1.1",
    val selectedProfile: ScanProfile = ScanProfile.TOP_100,
    val customPortsInput: String = "80, 443, 8080, 8443, 22, 21, 25, 3389, 5432, 6379, 3306",
    val concurrency: Int = 48,
    val timeoutMs: Int = 1200,
    val isScanning: Boolean = false,
    val isPaused: Boolean = false,
    val scannedCount: Int = 0,
    val totalPorts: Int = 0,
    val discoveredPorts: List<DiscoveredPort> = emptyList(),
    val exportStatusMessage: String? = null,
    // Recon
    val reconTarget: String = "8.8.8.8",
    val isQueryingRecon: Boolean = false,
    val shodanSummary: ReconHostSummary? = null,
    val abuseIpdbSummary: ReconHostSummary? = null,
    val censysSummary: ReconHostSummary? = null,
    val virusTotalSummary: ReconHostSummary? = null,
    val viewDnsSummary: ReconHostSummary? = null,
    val crtShSummary: ReconHostSummary? = null,
    val rdapSummary: ReconHostSummary? = null,
    val activeConfigProvider: ReconProvider? = null
)

@HiltViewModel
class PortScanReconViewModel @Inject constructor(
    private val defendRepository: DefendRepository,
    private val safReportExporter: SafReportExporter
) : ViewModel() {

    private val _uiState = MutableStateFlow(PortScanReconUiState())
    val uiState: StateFlow<PortScanReconUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null
    private var isPauseRequested = false

    fun selectTab(tab: Int) {
        _uiState.value = _uiState.value.copy(currentTab = tab)
    }

    fun updateTargetHost(host: String) {
        _uiState.value = _uiState.value.copy(targetHost = host)
    }

    fun updateConcurrency(concurrency: Int) {
        _uiState.value = _uiState.value.copy(concurrency = concurrency.coerceIn(5, 100))
    }

    fun updateTimeoutMs(timeoutMs: Int) {
        _uiState.value = _uiState.value.copy(timeoutMs = timeoutMs.coerceIn(200, 5000))
    }

    fun setScanProfile(profile: ScanProfile) {
        _uiState.value = _uiState.value.copy(selectedProfile = profile)
    }

    fun updateCustomPorts(input: String) {
        _uiState.value = _uiState.value.copy(customPortsInput = input)
    }

    fun startScan() {
        val host = _uiState.value.targetHost
        if (host.isBlank()) return

        val ports = when (_uiState.value.selectedProfile) {
            ScanProfile.TOP_100 -> ScanProfile.TOP_100.ports
            ScanProfile.COMMON_ENTERPRISE -> ScanProfile.COMMON_ENTERPRISE.ports
            ScanProfile.WEB_DB_INFRA -> ScanProfile.WEB_DB_INFRA.ports
            ScanProfile.INTENSE -> ScanProfile.INTENSE.ports
            ScanProfile.CUSTOM -> parseCustomPorts(_uiState.value.customPortsInput)
        }

        scanJob?.cancel()
        isPauseRequested = false
        scanJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isScanning = true,
                isPaused = false,
                scannedCount = 0,
                totalPorts = ports.size,
                discoveredPorts = emptyList(),
                exportStatusMessage = null
            )
            val foundList = mutableListOf<DiscoveredPort>()

            defendRepository.scanTargetPorts(
                host = host,
                ports = ports,
                concurrency = _uiState.value.concurrency,
                timeoutMs = _uiState.value.timeoutMs,
                onProgress = { scanned, total ->
                    _uiState.value = _uiState.value.copy(scannedCount = scanned, totalPorts = total)
                },
                onPortFound = { port ->
                    foundList.add(port)
                    _uiState.value = _uiState.value.copy(discoveredPorts = foundList.sortedBy { it.port })
                }
            )
            _uiState.value = _uiState.value.copy(isScanning = false, isPaused = false)
            defendRepository.publishEntity(if (host.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))) "IP" else "DOMAIN", host)
        }
    }

    fun togglePauseScan() {
        if (_uiState.value.isScanning) {
            isPauseRequested = !isPauseRequested
            _uiState.value = _uiState.value.copy(isPaused = isPauseRequested)
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        isPauseRequested = false
        _uiState.value = _uiState.value.copy(isScanning = false, isPaused = false)
    }

    fun exportScanReport(format: ExportFormat, destinationUri: Uri) {
        viewModelScope.launch {
            val content = buildString {
                appendLine("# Enterweb Slinger - Port Scan & Service Audit Report")
                appendLine("Target: ${_uiState.value.targetHost}")
                appendLine("Profile: ${_uiState.value.selectedProfile.displayName}")
                appendLine("Scanned: ${_uiState.value.scannedCount}/${_uiState.value.totalPorts} ports (Concurrency: ${_uiState.value.concurrency})")
                appendLine("Date: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
                appendLine("\n## Discovered Open Ports (${_uiState.value.discoveredPorts.size})")
                _uiState.value.discoveredPorts.forEach { p ->
                    appendLine("- Port ${p.port}/TCP: ${p.serviceName} (${p.latencyMs}ms) - Banner: ${p.banner}")
                    if (p.matchedCves.isNotEmpty()) {
                        appendLine("  CVEs: ${p.matchedCves.joinToString { "${it.cveId} (CVSS ${it.cvssScore})" }}")
                    }
                }
            }
            val ok = safReportExporter.exportReport(destinationUri, format, "Port_Scan_${_uiState.value.targetHost}", content)
            _uiState.value = _uiState.value.copy(
                exportStatusMessage = if (ok) "Exported scan report (${format.name})" else "Export failed"
            )
        }
    }

    fun updateReconTarget(target: String) {
        _uiState.value = _uiState.value.copy(reconTarget = target)
    }

    fun runRecon() {
        val target = _uiState.value.reconTarget.trim()
        if (target.isBlank()) return

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isQueryingRecon = true)
            val isIp = target.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))

            val shodan = if (isIp) defendRepository.queryReconShodan(target) else null
            val abuse = if (isIp) defendRepository.queryReconAbuseIpdb(target) else null
            val censys = if (isIp) defendRepository.queryReconCensys(target) else null
            val vt = defendRepository.queryReconVirusTotal(target)
            val viewDns = defendRepository.queryReconViewDns(target)
            val crt = if (target.contains(".")) defendRepository.queryCertificateTransparency(target) else null
            val rdap = defendRepository.queryRdapOrDns(target)

            _uiState.value = _uiState.value.copy(
                isQueryingRecon = false,
                shodanSummary = shodan,
                abuseIpdbSummary = abuse,
                censysSummary = censys,
                virusTotalSummary = vt,
                viewDnsSummary = viewDns,
                crtShSummary = crt,
                rdapSummary = rdap
            )
            defendRepository.publishEntity(if (isIp) "IP" else "DOMAIN", target)
        }
    }

    fun openConfigDialog(provider: ReconProvider) {
        _uiState.value = _uiState.value.copy(activeConfigProvider = provider)
    }

    fun closeConfigDialog() {
        _uiState.value = _uiState.value.copy(activeConfigProvider = null)
    }

    fun saveReconApiKey(provider: ReconProvider, apiKey: String, optionalSecret: String? = null) {
        viewModelScope.launch {
            when (provider) {
                ReconProvider.SHODAN -> defendRepository.storeVaultSecret("SHODAN_API_KEY", apiKey)
                ReconProvider.ABUSE_IPDB -> defendRepository.storeVaultSecret("ABUSEIPDB_API_KEY", apiKey)
                ReconProvider.CENSYS -> {
                    defendRepository.storeVaultSecret("CENSYS_API_ID", apiKey)
                    if (!optionalSecret.isNullOrBlank()) {
                        defendRepository.storeVaultSecret("CENSYS_API_SECRET", optionalSecret)
                    }
                }
                ReconProvider.VIRUSTOTAL -> defendRepository.storeVaultSecret("VIRUSTOTAL_API_KEY", apiKey)
                ReconProvider.VIEW_DNS -> defendRepository.storeVaultSecret("VIEWDNS_API_KEY", apiKey)
                else -> {}
            }
            closeConfigDialog()
            runRecon()
        }
    }

    private fun parseCustomPorts(input: String): List<Int> {
        val ports = mutableListOf<Int>()
        input.split(",").forEach { token ->
            val t = token.trim()
            if (t.contains("-")) {
                val range = t.split("-")
                val start = range.getOrNull(0)?.toIntOrNull() ?: 1
                val end = range.getOrNull(1)?.toIntOrNull() ?: start
                ports.addAll(start..minOf(end, 65535))
            } else {
                t.toIntOrNull()?.let { if (it in 1..65535) ports.add(it) }
            }
        }
        return if (ports.isEmpty()) listOf(80, 443) else ports.distinct()
    }
}
