package `in`.enterweb.slinger.feature.defend.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateResult
import `in`.enterweb.slinger.feature.defend.data.DefendRepository
import `in`.enterweb.slinger.feature.defend.engine.DecodedJwt
import `in`.enterweb.slinger.feature.defend.engine.DiameterCerResult
import `in`.enterweb.slinger.feature.defend.engine.KerberosProbeResult
import `in`.enterweb.slinger.feature.defend.engine.KnockStep
import `in`.enterweb.slinger.feature.defend.engine.OnvifCameraDevice
import `in`.enterweb.slinger.feature.defend.engine.RadiusExchangeResult
import `in`.enterweb.slinger.feature.defend.engine.RogueApAnomaly
import `in`.enterweb.slinger.feature.defend.engine.SubnetExposurePort
import `in`.enterweb.slinger.feature.defend.engine.TacacsAuthResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class WirelessAaaUiState(
    val currentTab: Int = 0, // 0: Wireless & ONVIF & LAN, 1: AAA Identity Lab
    // Wireless & ONVIF
    val rogueAnomalies: List<RogueApAnomaly> = emptyList(),
    val isScanningOnvif: Boolean = false,
    val onvifCameras: List<OnvifCameraDevice> = emptyList(),
    val portKnockLog: String = "",
    val isKnocking: Boolean = false,
    val subnetExposurePorts: List<SubnetExposurePort> = emptyList(),
    val isAuditingSubnet: Boolean = false,
    // AAA & 802.1X Lab
    val radiusServer: String = "",
    val radiusUser: String = "",
    val radiusSecret: String = "",
    val isTestingRadius: Boolean = false,
    val radiusResult: RadiusExchangeResult? = null,
    // CoA Disconnect Gated Action
    val stagedCoaUser: String = "",
    val stagedCoaFramedIp: String = "",
    val activeCoaWriteGateAction: WriteGateAction? = null,
    val coaGateMessage: String? = null,
    val coaResult: RadiusExchangeResult? = null,
    // TACACS+ & Diameter & Kerberos
    val tacacsResult: TacacsAuthResult? = null,
    val diameterResult: DiameterCerResult? = null,
    val kerberosResult: KerberosProbeResult? = null,
    // JWT Decoder
    val jwtInput: String = "",
    val jwtSecret: String = "",
    val decodedJwt: DecodedJwt? = null,
    // Refresh & Error state
    val isRefreshing: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val errorMessage: String? = null
)

@HiltViewModel
class WirelessAaaViewModel @Inject constructor(
    private val defendRepository: DefendRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(WirelessAaaUiState())
    val uiState: StateFlow<WirelessAaaUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    init {
        runRogueAudit()
    }

    fun selectTab(tab: Int) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun refresh() {
        activeJob?.cancel()
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        activeJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val anomalies = defendRepository.scanAndDetectRogueAps()
                    _uiState.update { it.copy(rogueAnomalies = anomalies) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isRefreshing = false, lastRefreshedAt = System.currentTimeMillis()) }
            }
        }
    }

    fun runRogueAudit() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val anomalies = defendRepository.scanAndDetectRogueAps()
                    _uiState.update { it.copy(rogueAnomalies = anomalies) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun scanOnvifCameras() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningOnvif = true, errorMessage = null) }
            try {
                val cameras = defendRepository.discoverOnvifCameras()
                _uiState.update { it.copy(isScanningOnvif = false, onvifCameras = cameras) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isScanningOnvif = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun triggerPortKnocking(targetHost: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isKnocking = true, errorMessage = null) }
            try {
                val knocks = listOf(
                    KnockStep(7000, "TCP"),
                    KnockStep(8000, "TCP"),
                    KnockStep(9000, "TCP")
                )
                val log = defendRepository.dispatchPortKnockSequence(targetHost, knocks)
                _uiState.update { it.copy(isKnocking = false, portKnockLog = log) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isKnocking = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun auditSubnetExposure(targetGateway: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuditingSubnet = true, errorMessage = null) }
            try {
                val exposure = defendRepository.auditSubnetExposure(targetGateway)
                _uiState.update { it.copy(isAuditingSubnet = false, subnetExposurePorts = exposure) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isAuditingSubnet = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun testRadiusAuth(server: String, user: String, secret: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingRadius = true, radiusServer = server, radiusUser = user, radiusSecret = secret, errorMessage = null) }
            try {
                val res = defendRepository.testRadiusAuth(server, user, secret)
                _uiState.update { it.copy(isTestingRadius = false, radiusResult = res) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isTestingRadius = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun testRadiusAccounting(server: String, user: String, secret: String, statusType: Int = 1) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingRadius = true, radiusServer = server, radiusUser = user, radiusSecret = secret, errorMessage = null) }
            try {
                val res = defendRepository.testRadiusAccounting(server, user, secret, statusType)
                _uiState.update { it.copy(isTestingRadius = false, radiusResult = res) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isTestingRadius = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun testRadSecAuth(server: String, user: String, secret: String = "radsec") {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingRadius = true, radiusServer = server, radiusUser = user, radiusSecret = secret, errorMessage = null) }
            try {
                val res = defendRepository.testRadSecAuth(server, user, secret)
                _uiState.update { it.copy(isTestingRadius = false, radiusResult = res) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isTestingRadius = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun testRadiusEapIdentity(server: String, user: String, secret: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingRadius = true, radiusServer = server, radiusUser = user, radiusSecret = secret, errorMessage = null) }
            try {
                val res = defendRepository.testRadiusEapIdentity(server, user, secret)
                _uiState.update { it.copy(isTestingRadius = false, radiusResult = res) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isTestingRadius = false, errorMessage = "${e.javaClass.simpleName}: ${e.message}") }
            }
        }
    }

    fun stageCoaDisconnect(user: String, framedIp: String) {
        val diff = "DISCONNECT-REQUEST (RFC 3576 / UDP 3799)\nTarget User: $user\nFramed-IP: $framedIp\nAction: Terminate session on NAS gateway"
        val action = WriteGateAction(
            actionId = "AAA_COA_DISCONNECT_${user.hashCode()}",
            title = "RADIUS Session Disconnect (CoA)",
            targetDescription = "$framedIp for account $user",
            proposedDiff = diff,
            isHighRisk = true
        )
        _uiState.value = _uiState.value.copy(
            stagedCoaUser = user,
            stagedCoaFramedIp = framedIp,
            activeCoaWriteGateAction = action
        )
    }

    fun confirmCoaWriteGate() {
        val user = _uiState.value.stagedCoaUser
        val framedIp = _uiState.value.stagedCoaFramedIp
        val server = _uiState.value.radiusServer
        val secret = _uiState.value.radiusSecret

        viewModelScope.launch {
            val (gateResult, radiusResult) = defendRepository.sendRadiusCoaDisconnectGated(server, user, framedIp, secret)
            val msg = when (gateResult) {
                is WriteGateResult.Approved -> "CoA Disconnect sent for user '$user' ($framedIp)."
                is WriteGateResult.Rejected -> "Biometric Write-Gate rejected: ${gateResult.reason}"
                is WriteGateResult.Cancelled -> "Biometric Write-Gate cancelled."
            }
            _uiState.value = _uiState.value.copy(
                activeCoaWriteGateAction = null,
                coaGateMessage = msg,
                coaResult = radiusResult
            )
        }
    }

    fun dismissCoaWriteGate() {
        _uiState.value = _uiState.value.copy(
            activeCoaWriteGateAction = null,
            coaGateMessage = "CoA Disconnect dismissed by operator."
        )
    }

    fun testTacacs(server: String, user: String, secret: String) {
        viewModelScope.launch {
            val res = defendRepository.testTacacsAuth(server, user, secret)
            _uiState.value = _uiState.value.copy(tacacsResult = res)
        }
    }

    fun testDiameter(server: String) {
        viewModelScope.launch {
            val res = defendRepository.testDiameterCer(server)
            _uiState.value = _uiState.value.copy(diameterResult = res)
        }
    }

    fun probeKerberos(kdcHost: String, realm: String) {
        viewModelScope.launch {
            val res = defendRepository.probeKerberosKdc(kdcHost, realm)
            _uiState.value = _uiState.value.copy(kerberosResult = res)
        }
    }

    fun updateJwtInput(jwt: String, secret: String) {
        _uiState.value = _uiState.value.copy(jwtInput = jwt, jwtSecret = secret)
        decodeCurrentJwt()
    }

    fun decodeCurrentJwt() {
        val decoded = defendRepository.decodeJwt(_uiState.value.jwtInput, _uiState.value.jwtSecret)
        _uiState.value = _uiState.value.copy(decodedJwt = decoded)
    }

    fun publishTargetEntity(target: String) {
        val type = if (target.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+"))) "IP" else "DOMAIN"
        defendRepository.publishEntity(type, target)
    }
}
