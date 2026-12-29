package `in`.enterweb.slinger.feature.probe.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.feature.probe.engine.CalculatorsCryptoEngine
import `in`.enterweb.slinger.feature.probe.engine.DecodedJwtResult
import `in`.enterweb.slinger.feature.probe.engine.GeneratedCertResult
import `in`.enterweb.slinger.feature.probe.engine.GeneratedCsrResult
import `in`.enterweb.slinger.feature.probe.engine.MacAnalysisResult
import `in`.enterweb.slinger.feature.probe.engine.OpticalBudgetResult
import `in`.enterweb.slinger.feature.probe.engine.SorTraceResult
import `in`.enterweb.slinger.feature.probe.engine.SubnetCalculation
import `in`.enterweb.slinger.feature.probe.engine.TunnelMssResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CalculatorSuiteTab { SUBNETS_TUNNELS, OPTICAL_OTDR, PKI_CRYPTO }

data class CalculatorsCryptoUiState(
    val selectedTab: CalculatorSuiteTab = CalculatorSuiteTab.SUBNETS_TUNNELS,

    // Subnet & Tunnels
    val ipInput: String = "192.168.1.0",
    val prefixLength: Int = 24,
    val subnetResult: SubnetCalculation? = null,
    val selectedTunnelType: String = "WireGuard",
    val tunnelMssResult: TunnelMssResult? = null,
    val macInput: String = "00:50:56:12:34:56",
    val macResult: MacAnalysisResult? = null,

    // Optical OTDR
    val fiberLengthKm: Double = 12.5,
    val opticalWavelengthNm: Int = 1310,
    val opticalTxPowerDbm: Double = 0.0,
    val opticalBudgetResult: OpticalBudgetResult? = null,
    val sorTraceResult: SorTraceResult? = null,

    // PKI & Crypto
    val certCommonName: String = "noc.slinger.enterweb.in",
    val generatedCert: GeneratedCertResult? = null,
    val generatedCsr: GeneratedCsrResult? = null,
    val totpSecret: String = "JBSWY3DPEHPK3PXP",
    val generatedTotp: String = "000000",
    val jwtInput: String = "",
    val decodedJwt: DecodedJwtResult? = null,
    val regexPattern: String = """(\d{1,3}\.){3}\d{1,3}""",
    val regexInputText: String = "Host 10.0.10.42 connected to 1.1.1.1",
    val regexMatches: List<String> = emptyList(),

    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class CalculatorsCryptoViewModel @Inject constructor(
    private val engine: CalculatorsCryptoEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalculatorsCryptoUiState())
    val uiState: StateFlow<CalculatorsCryptoUiState> = _uiState.asStateFlow()

    init {
        recalculateSubnet()
        recalculateTunnel()
        analyzeMac()
        recalculateOpticalBudget()
        refreshTotp()
        evaluateRegex()
    }

    fun setTab(tab: CalculatorSuiteTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun updateIpInput(ip: String) {
        _uiState.update { it.copy(ipInput = ip) }
        recalculateSubnet()
    }

    fun updatePrefixLength(prefix: Int) {
        _uiState.update { it.copy(prefixLength = prefix) }
        recalculateSubnet()
    }

    fun setTunnelType(type: String) {
        _uiState.update { it.copy(selectedTunnelType = type) }
        recalculateTunnel()
    }

    fun updateMacInput(mac: String) {
        _uiState.update { it.copy(macInput = mac) }
        analyzeMac()
    }

    fun updateFiberLength(km: Double) {
        _uiState.update { it.copy(fiberLengthKm = km) }
        recalculateOpticalBudget()
    }

    fun updateCertCommonName(cn: String) {
        _uiState.update { it.copy(certCommonName = cn) }
    }

    fun updateTotpSecret(secret: String) {
        _uiState.update { it.copy(totpSecret = secret) }
        refreshTotp()
    }

    fun updateJwtInput(jwt: String) {
        _uiState.update { it.copy(jwtInput = jwt) }
        if (jwt.isNotBlank()) {
            val dec = engine.decodeJwt(jwt)
            _uiState.update { it.copy(decodedJwt = dec) }
        }
    }

    fun updateRegex(pattern: String, text: String) {
        _uiState.update { it.copy(regexPattern = pattern, regexInputText = text) }
        evaluateRegex()
    }

    fun generateSelfSignedCert() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val cert = engine.generateSelfSignedCertificate(state.certCommonName)
                _uiState.update { it.copy(generatedCert = cert, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Cert generation error: ${e.message}") }
            }
        }
    }

    fun generateCsr() {
        val state = _uiState.value
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val csr = engine.generateCsr(state.certCommonName)
                _uiState.update { it.copy(generatedCsr = csr, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "CSR generation error: ${e.message}") }
            }
        }
    }

    fun refreshTotp() {
        val otp = engine.generateTotp(_uiState.value.totpSecret)
        _uiState.update { it.copy(generatedTotp = otp) }
    }

    private fun recalculateSubnet() {
        val state = _uiState.value
        val res = engine.calculateSubnet(state.ipInput, state.prefixLength)
        _uiState.update { it.copy(subnetResult = res) }
    }

    private fun recalculateTunnel() {
        val state = _uiState.value
        val res = engine.calculateTunnelMss(state.selectedTunnelType)
        _uiState.update { it.copy(tunnelMssResult = res) }
    }

    private fun analyzeMac() {
        val state = _uiState.value
        val res = engine.analyzeMac(state.macInput)
        _uiState.update { it.copy(macResult = res) }
    }

    private fun recalculateOpticalBudget() {
        val state = _uiState.value
        val res = engine.calculateOpticalLinkBudget(
            lengthKm = state.fiberLengthKm,
            wavelengthNm = state.opticalWavelengthNm,
            txPowerDbm = state.opticalTxPowerDbm
        )
        _uiState.update { it.copy(opticalBudgetResult = res) }
    }

    fun loadSorTrace(inputStream: java.io.InputStream) {
        try {
            val res = engine.parseSorTrace(inputStream)
            _uiState.update { it.copy(sorTraceResult = res, errorMessage = null) }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = "Failed to parse SOR trace: ${e.javaClass.simpleName} - ${e.message}") }
        }
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        recalculateSubnet()
        recalculateTunnel()
        analyzeMac()
        recalculateOpticalBudget()
        refreshTotp()
        evaluateRegex()
        _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
    }

    private fun evaluateRegex() {
        val state = _uiState.value
        try {
            val regex = Regex(state.regexPattern)
            val matches = regex.findAll(state.regexInputText).map { it.value }.toList()
            _uiState.update { it.copy(regexMatches = matches) }
        } catch (_: Exception) {
            _uiState.update { it.copy(regexMatches = emptyList()) }
        }
    }
}
