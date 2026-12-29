package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.DkimAuditResult
import `in`.enterweb.slinger.feature.probe.engine.DmarcAuditResult
import `in`.enterweb.slinger.feature.probe.engine.DnsEngine
import `in`.enterweb.slinger.feature.probe.engine.EmailDeliverabilityEngine
import `in`.enterweb.slinger.feature.probe.engine.RblCheckResult
import `in`.enterweb.slinger.feature.probe.engine.ReceivedHop
import `in`.enterweb.slinger.feature.probe.engine.SmtpStartTlsResult
import `in`.enterweb.slinger.feature.probe.engine.SpfAuditResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class EmailSuiteTab { SPF_DKIM_DMARC, RBL_BLACKLIST, SMTP_STARTTLS, HEADER_DELAYS }

data class EmailDeliverabilityUiState(
    val domain: String = "enterweb.in",
    val dkimSelector: String = "google",
    val ipToCheck: String = "142.250.190.46",
    val smtpHost: String = "smtp.gmail.com",
    val smtpPort: Int = 25,
    val rawEmailHeaders: String = "",
    val selectedTab: EmailSuiteTab = EmailSuiteTab.SPF_DKIM_DMARC,
    val spfResult: SpfAuditResult? = null,
    val dkimResult: DkimAuditResult? = null,
    val dmarcResult: DmarcAuditResult? = null,
    val rblResults: List<RblCheckResult> = emptyList(),
    val startTlsResult: SmtpStartTlsResult? = null,
    val parsedHops: List<ReceivedHop> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class EmailDeliverabilityViewModel @Inject constructor(
    private val engine: EmailDeliverabilityEngine,
    private val dnsEngine: DnsEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(EmailDeliverabilityUiState())
    val uiState: StateFlow<EmailDeliverabilityUiState> = _uiState.asStateFlow()

    fun setTab(tab: EmailSuiteTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun updateDomain(domain: String) {
        _uiState.update { it.copy(domain = domain, errorMessage = null) }
    }

    fun updateDkimSelector(sel: String) {
        _uiState.update { it.copy(dkimSelector = sel) }
    }

    fun updateIp(ip: String) {
        _uiState.update { it.copy(ipToCheck = ip) }
    }

    fun updateSmtpHost(host: String) {
        _uiState.update { it.copy(smtpHost = host) }
    }

    fun updateSmtpPort(port: Int) {
        _uiState.update { it.copy(smtpPort = port) }
    }

    fun updateRawHeaders(headers: String) {
        _uiState.update { it.copy(rawEmailHeaders = headers) }
    }

    fun auditDomainSecurity() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val txtRecords = dnsEngine.queryDoH(state.domain, "TXT")
                val spfRecord = txtRecords.firstOrNull { it.value.contains("v=spf1", ignoreCase = true) }?.value
                    ?.trim('"')
                    ?: ""
                val spfAudit = engine.auditSpf(spfRecord)
                val dkimAudit = engine.auditDomainDkim(state.domain, state.dkimSelector)
                val dmarcAudit = engine.auditDomainDmarc(state.domain)

                _uiState.update {
                    it.copy(
                        spfResult = spfAudit,
                        dkimResult = dkimAudit,
                        dmarcResult = dmarcAudit,
                        isLoading = false
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Audit failed: ${e.message}") }
            }
        }
    }

    fun checkRbls() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, rblResults = emptyList(), errorMessage = null) }

        viewModelScope.launch {
            try {
                val results = engine.checkRbls(state.ipToCheck)
                _uiState.update { it.copy(rblResults = results, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "RBL check failed: ${e.message}") }
            }
        }
    }

    fun probeStartTls() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, startTlsResult = null, errorMessage = null) }

        viewModelScope.launch {
            try {
                val res = engine.probeSmtpStartTls(state.smtpHost, state.smtpPort)
                _uiState.update { it.copy(startTlsResult = res, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "SMTP STARTTLS probe failed: ${e.message}") }
            }
        }
    }

    fun parseHeaders() {
        val state = _uiState.value
        val hops = engine.parseReceivedHeaders(state.rawEmailHeaders)
        _uiState.update { it.copy(parsedHops = hops) }
    }
}
