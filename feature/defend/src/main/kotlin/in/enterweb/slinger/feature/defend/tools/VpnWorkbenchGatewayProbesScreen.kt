package `in`.enterweb.slinger.feature.defend.tools

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.CancellationException
import `in`.enterweb.slinger.core.data.local.VpnProfileEntity
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.components.UniversalReportExporterSheet
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.defend.engine.UnifiedVpnProfile
import `in`.enterweb.slinger.feature.defend.engine.VpnProtocolType
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VpnWorkbenchGatewayProbesScreen(
    modifier: Modifier = Modifier,
    viewModel: VpnGatewayProbesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val glassColors = LocalSlingerGlassColors.current
    val context = LocalContext.current
    var showExporterSheet by remember { mutableStateOf(false) }

    // Play Store VpnService Disclosure state
    val disclosurePrefs = remember(context) {
        context.getSharedPreferences("slinger_vpn_disclosure", Context.MODE_PRIVATE)
    }
    var disclosureAccepted by remember {
        mutableStateOf(disclosurePrefs.getBoolean("accepted", false))
    }
    var pendingDisclosureProfile by remember { mutableStateOf<VpnProfileEntity?>(null) }

    // VPN Consent Launcher
    var pendingConnectProfile by remember { mutableStateOf<VpnProfileEntity?>(null) }
    val vpnConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            pendingConnectProfile?.let { viewModel.onVpnPermissionResult(granted = true, profile = it) }
        } else {
            viewModel.onVpnPermissionResult(granted = false, profile = pendingConnectProfile)
        }
        pendingConnectProfile = null
    }

    fun launchSystemConsentOrConnect(profile: VpnProfileEntity) {
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            pendingConnectProfile = profile
            vpnConsentLauncher.launch(prepareIntent)
        } else {
            viewModel.connectProfile(profile)
        }
    }

    fun requestConnect(profile: VpnProfileEntity) {
        val accepted = disclosureAccepted || disclosurePrefs.getBoolean("accepted", false)
        if (!accepted) {
            pendingDisclosureProfile = profile
            return
        }
        disclosureAccepted = true
        launchSystemConsentOrConnect(profile)
    }

    // SAF Import Launcher
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            try {
                val content = context.contentResolver.openInputStream(uri)?.use {
                    it.bufferedReader().readText()
                }.orEmpty()
                if (content.isNotBlank()) {
                    viewModel.importConfigText(content)
                }
            } catch (t: Throwable) {
                viewModel.appendLog("[Import Error] ${t.message}")
            }
        }
    }

    // SAF Export Launcher
    var exportPayload by remember { mutableStateOf<String?>(null) }
    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && exportPayload != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(exportPayload!!.toByteArray(Charsets.UTF_8))
                }
                viewModel.appendLog("[Export] Configuration saved to file.")
            } catch (t: Throwable) {
                viewModel.appendLog("[Export Error] ${t.message}")
            }
        }
        exportPayload = null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .background(glassColors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Hub Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "STANDALONE VPN CLIENT WORKBENCH",
                    color = glassColors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Text(
                    text = "WireGuard, OpenVPN, SSL VPN, IKEv2, L2TP & PPTP Engine Suite",
                    color = glassColors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            NocStatusBadge(
                status = if (uiState.tunnelState.isConnected) NocStatus.HEALTHY else NocStatus.WARNING,
                label = if (uiState.tunnelState.isConnected) "TUNNEL ACTIVE" else "READY"
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Main Navigation Tabs
        TabRow(
            selectedTabIndex = uiState.currentTab,
            containerColor = glassColors.surfaceGlass,
            contentColor = glassColors.accentCyan
        ) {
            Tab(
                selected = uiState.currentTab == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text("VPN WORKBENCH", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = uiState.currentTab == 1,
                onClick = { viewModel.selectTab(1) },
                text = { Text("GATEWAY PROBES", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.currentTab == 0) {
            VpnWorkbenchTabContent(
                uiState = uiState,
                viewModel = viewModel,
                onRequestConnect = { requestConnect(it) },
                onOpenFilePicker = { filePickerLauncher.launch("*/*") },
                onExportConfig = { profile ->
                    viewModel.exportProfile(profile) { fileName, content ->
                        exportPayload = content
                        exportFileLauncher.launch(fileName)
                    }
                },
                onExportReport = { showExporterSheet = true }
            )
        } else {
            GatewayProbesTabContent(uiState = uiState, viewModel = viewModel)
        }
    }

    // QR Code Scanner Sheet
    if (uiState.isQrScannerOpen) {
        VpnQrCodeScannerSheet(
            onDismiss = { viewModel.setQrScannerVisible(false) },
            onQrScanned = { payload -> viewModel.importConfigFromQr(payload) }
        )
    }

    // Protocol-Adaptive Add / Edit Dialog
    if (uiState.showEditorDialog && uiState.editingProfile != null) {
        AdaptiveVpnProfileEditorDialog(
            profile = uiState.editingProfile!!,
            initialSecret = uiState.editingSecret.orEmpty(),
            installedApps = uiState.installedApps,
            onDismiss = { viewModel.closeEditorDialog() },
            onSave = { updatedProfile, secret ->
                viewModel.saveEditingProfile(updatedProfile, secret)
            },
            onGenerateWireGuardKeys = {
                viewModel.generateNewWireGuardKeyPair()
            },
            generatedKeyPair = uiState.keyPair
        )
    }

    // Delete Confirmation Dialog
    if (uiState.deleteConfirmProfileId != null) {
        val targetId = uiState.deleteConfirmProfileId!!
        val targetProfile = uiState.savedProfiles.firstOrNull { it.id == targetId }
        AlertDialog(
            onDismissRequest = { viewModel.confirmDeleteProfile(null) },
            title = { Text("Delete VPN Profile", fontWeight = FontWeight.Bold, color = glassColors.textPrimary) },
            text = {
                Text(
                    "Are you sure you want to delete '${targetProfile?.profileName ?: targetId}'? " +
                    "This will also wipe its encrypted keys and credentials from CredentialVault.",
                    color = glassColors.textSecondary,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.executeDeleteProfile(targetId) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glassColors.accentRed,
                        contentColor = glassColors.onCritical
                    )
                ) {
                    Text("DELETE & WIPE VAULT", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.confirmDeleteProfile(null) }) {
                    Text("CANCEL", fontSize = 11.sp)
                }
            },
            containerColor = glassColors.surfaceGlassElevated
        )
    }

    // Universal Report Exporter Sheet
    if (showExporterSheet) {
        UniversalReportExporterSheet(
            defaultFileName = "vpn_workbench_telemetry_audit",
            initialTitle = "VPN Workbench Telemetry & Session Audit",
            onDismiss = { showExporterSheet = false }
        )
    }

    // Pinned Self-Signed Certificate Approval Dialog
    if (uiState.pinnedCertPromptVisible) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissPinnedCertificate() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = glassColors.accentAmber)
                    Spacer(Modifier.width(8.dp))
                    Text("PIN SELF-SIGNED TLS CERTIFICATE", color = glassColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(
                        "The gateway '${uiState.pendingCertHost}' presented an untrusted or self-signed TLS certificate. Internal enterprise VPN gateways frequently use private CA or self-signed certs.",
                        color = glassColors.textSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Subject:", color = glassColors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(uiState.pendingCertSubject, color = glassColors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(4.dp))
                    Text("SHA-256 Fingerprint:", color = glassColors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(uiState.pendingCertFingerprint, color = glassColors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Do you trust and wish to pin this certificate for future connections to this gateway?",
                        color = glassColors.textPrimary,
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.approvePinnedCertificate() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glassColors.accentEmerald,
                        contentColor = glassColors.onAccent
                    )
                ) {
                    Text("TRUST & PIN", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.dismissPinnedCertificate() }) {
                    Text("REJECT & ABORT", fontSize = 11.sp)
                }
            },
            containerColor = glassColors.surfaceGlassElevated
        )
    }

    // OTP / MFA Token Dialog
    if (uiState.otpPromptVisible) {
        val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
        AlertDialog(
            onDismissRequest = { viewModel.dismissOtpPrompt() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = glassColors.accentCyan)
                    Spacer(Modifier.width(8.dp))
                    Text("TWO-FACTOR / MFA TOKEN", color = glassColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(
                        "Gateway requires secondary MFA/OTP verification (FortiToken, Cisco Duo, Google Authenticator). Enter your passcode:",
                        color = glassColors.textSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = uiState.otpInput,
                        onValueChange = { viewModel.updateOtpInput(it) },
                        label = { Text("MFA / OTP Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.submitOtpAndConnect() },
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                ) {
                    Text("VERIFY & CONNECT", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = onCyanFg)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.dismissOtpPrompt() }) {
                    Text("CANCEL", fontSize = 11.sp)
                }
            },
            containerColor = glassColors.surfaceGlassElevated
        )
    }

    // Google Play VpnService Prominent In-App Disclosure Dialog
    pendingDisclosureProfile?.let { profileToConnect ->
        AlertDialog(
            onDismissRequest = { pendingDisclosureProfile = null },
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false
            ),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = glassColors.accentCyan)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "VPN SERVICE DATA DISCLOSURE",
                        color = glassColors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column {
                    Text(
                        "Enterweb Slinger uses Android's VpnService API strictly for user-initiated enterprise VPN tunnel profiles and local network diagnostic routing.",
                        color = glassColors.textPrimary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "• Data accessed: Only network traffic packets routed through the local TUN interface during an active session you start.\n" +
                            "• Data collection & sharing: Enterweb does not collect, inspect in the background, log, sell, or share traffic, DNS queries, browsing activity, or personal data with Enterweb servers or third parties.\n" +
                            "• Routing & control: Only protocols with an active end-to-end encrypted data plane are permitted to route device traffic; unsupported or legacy backends are blocked. Active sessions display a persistent notification with one-tap disconnect.",
                        color = glassColors.textSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            val privacyUrl = "https://enterweb.in/app-privacy-policy"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(privacyUrl)))
                            }.onFailure { e ->
                                if (e is CancellationException) throw e
                                val reason = if (e is ActivityNotFoundException) {
                                    "No browser available to open Privacy Policy"
                                } else {
                                    e.message ?: e.javaClass.simpleName
                                }
                                viewModel.appendLog("[Privacy Policy] $reason — visit $privacyUrl")
                            }
                        }
                    ) {
                        Text(
                            "VIEW PRIVACY POLICY",
                            color = glassColors.accentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        disclosurePrefs.edit().putBoolean("accepted", true).apply()
                        disclosureAccepted = true
                        pendingDisclosureProfile = null
                        launchSystemConsentOrConnect(profileToConnect)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                ) {
                    val onAccent = if (glassColors.isDark) Color(0xFF070B12) else Color.White
                    Text("ACCEPT & CONTINUE", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = onAccent)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingDisclosureProfile = null }) {
                    Text("DECLINE", fontSize = 11.sp)
                }
            },
            containerColor = glassColors.surfaceGlassElevated
        )
    }
}

@Composable
private fun VpnWorkbenchTabContent(
    uiState: VpnGatewayProbesUiState,
    viewModel: VpnGatewayProbesViewModel,
    onRequestConnect: (VpnProfileEntity) -> Unit,
    onOpenFilePicker: () -> Unit,
    onExportConfig: (VpnProfileEntity) -> Unit,
    onExportReport: () -> Unit
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var nowTick by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(uiState.tunnelState.isConnected) {
        while (uiState.tunnelState.isConnected) {
            kotlinx.coroutines.delay(1000)
            nowTick = System.currentTimeMillis()
        }
    }
    val elapsedSec = if (uiState.tunnelState.isConnected && uiState.tunnelState.startedAtEpochMs > 0) {
        ((nowTick - uiState.tunnelState.startedAtEpochMs) / 1000).coerceAtLeast(0)
    } else 0L
    val uptimeFormatted = "%02d:%02d:%02d".format(elapsedSec / 3600, (elapsedSec % 3600) / 60, elapsedSec % 60)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Connection Dashboard Card
        item {
            val connState = uiState.tunnelState.connectionState
            val isError = connState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.ERROR
            val isBusy = connState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.CONNECTING ||
                connState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.RECONNECTING ||
                connState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTING
            val cardBorder = when {
                uiState.tunnelState.isConnected -> glassColors.accentEmerald
                isError -> glassColors.accentRed
                isBusy -> glassColors.accentAmber
                else -> glassColors.borderHairline
            }
            val iconTint = when {
                uiState.tunnelState.isConnected -> glassColors.accentEmerald
                isError -> glassColors.accentRed
                isBusy -> glassColors.accentAmber
                else -> glassColors.accentCyan
            }
            val errorCode = if (isError) uiState.tunnelState.lastError?.code?.takeIf { it.isNotBlank() } else null
            val dashboardTitle = when {
                uiState.tunnelState.isConnected -> uiState.tunnelState.profileName.ifBlank { "ACTIVE TUNNEL" }
                isError -> "CONNECTION FAILED"
                connState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.CONNECTING -> "CONNECTING..."
                connState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.RECONNECTING -> "RECONNECTING..."
                connState == `in`.enterweb.slinger.core.network.vpn.VpnConnectionState.DISCONNECTING -> "DISCONNECTING..."
                else -> "TUNNEL DISCONNECTED"
            }
            val dashboardSubtitle = when {
                uiState.tunnelState.isConnected ->
                    "${uiState.tunnelState.protocol} | TUN: ${uiState.tunnelState.virtualIp} | UPTIME: $uptimeFormatted"
                isError ->
                    uiState.tunnelState.lastError?.userMessage
                        ?: uiState.tunnelState.statusMessage.ifBlank { "Unable to establish VPN tunnel." }
                isBusy ->
                    uiState.tunnelState.statusMessage.ifBlank { "Negotiating tunnel..." }
                uiState.tunnelState.statusMessage.isNotBlank() &&
                    !uiState.tunnelState.statusMessage.equals("Disconnected", ignoreCase = true) ->
                    uiState.tunnelState.statusMessage
                else -> "Standby. Select a saved profile below to initiate tunnel."
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, cardBorder, RoundedCornerShape(8.dp))
                    .padding(14.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isError) Icons.Default.Warning else Icons.Default.Lock,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Column {
                                Text(
                                    text = dashboardTitle,
                                    color = if (isError) glassColors.accentRed else glassColors.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                if (errorCode != null) {
                                    Text(
                                        text = errorCode,
                                        color = glassColors.accentRed,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = dashboardSubtitle,
                                    color = when {
                                        uiState.tunnelState.isConnected -> glassColors.accentEmerald
                                        isError -> glassColors.accentRed
                                        isBusy -> glassColors.accentAmber
                                        else -> glassColors.textSecondary
                                    },
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        if (uiState.tunnelState.isConnected) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.disconnectVpn() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = glassColors.accentAmber,
                                    contentColor = glassColors.onAccent
                                )
                            ) {
                                Text("DISCONNECT", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        } else if (isError) {
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = { viewModel.clearTunnelError() },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("DISMISS", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    if (uiState.tunnelState.isConnected) {
                        Spacer(modifier = Modifier.height(10.dp))
                        // Telemetry Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(glassColors.surfaceGlass, RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            ) {
                                Column {
                                    Text("TX RATE / TOTAL", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    Text(
                                        "%.1f kbps".format(uiState.tunnelState.txRateKbps),
                                        color = glassColors.accentCyan,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        formatBytes(uiState.tunnelState.totalTxBytes),
                                        color = glassColors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(glassColors.surfaceGlass, RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            ) {
                                Column {
                                    Text("RX RATE / TOTAL", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    Text(
                                        "%.1f kbps".format(uiState.tunnelState.rxRateKbps),
                                        color = glassColors.accentEmerald,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        formatBytes(uiState.tunnelState.totalRxBytes),
                                        color = glassColors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(glassColors.surfaceGlass, RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            ) {
                                Column {
                                    Text("PUBLIC EXIT IP", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    Text(
                                        uiState.publicExitIp,
                                        color = glassColors.accentCyan,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1
                                    )
                                    Text(
                                        if (uiState.isCheckingPublicIp) "Checking..." else "Tap to verify",
                                        color = glassColors.textSecondary,
                                        fontSize = 9.sp,
                                        modifier = Modifier.clickable { viewModel.checkPublicExitIp() }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.checkPublicExitIp() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("CHECK PUBLIC IP", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                            OutlinedButton(
                                onClick = { viewModel.runDnsLeakTest() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("DNS LEAK TEST", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                            OutlinedButton(
                                onClick = {
                                    try {
                                        val exclusionIntent = Intent("android.settings.VPN_APP_EXCLUSION_SETTINGS")
                                        if (context.packageManager.resolveActivity(exclusionIntent, 0) != null) {
                                            context.startActivity(exclusionIntent)
                                        } else {
                                            context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                                        }
                                    } catch (_: Exception) {
                                        try {
                                            context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                                        } catch (_: Exception) {}
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (Build.VERSION.SDK_INT >= 34) "LOCKDOWN / EXCLUSIONS" else "SYSTEM VPN", fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        // 2. Profile Management Header & Action Bar
        item {
            val actionButtons: @Composable (Boolean) -> Unit = { expandButtons ->
                Row(
                    modifier = if (expandButtons) Modifier.fillMaxWidth() else Modifier,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenFilePicker,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = if (expandButtons) Modifier.weight(1f) else Modifier
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = glassColors.accentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "IMPORT",
                            color = glassColors.accentCyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.setQrScannerVisible(true) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = if (expandButtons) Modifier.weight(1f) else Modifier
                    ) {
                        Icon(
                            Icons.Default.QrCodeScanner,
                            contentDescription = null,
                            tint = glassColors.accentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "SCAN QR",
                            color = glassColors.accentCyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { viewModel.openAddProfileDialog() },
                        colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = if (expandButtons) Modifier.weight(1f) else Modifier
                    ) {
                        Text(
                            "+ ADD",
                            color = onCyanFg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= 560.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SAVED VPN PROFILES (${uiState.savedProfiles.size})",
                            color = glassColors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        actionButtons(false)
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "SAVED VPN PROFILES (${uiState.savedProfiles.size})",
                            color = glassColors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        actionButtons(true)
                    }
                }
            }
        }

        // 3. Saved Profiles List Cards
        if (uiState.savedProfiles.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(16.dp)
                ) {
                    Text(
                        "No VPN profiles saved in active workspace. Tap '+ ADD' or 'IMPORT' to configure your WireGuard, OpenVPN, SSL, IKEv2, or L2TP tunnel.",
                        color = glassColors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(uiState.savedProfiles) { profile ->
                val isConnected = uiState.tunnelState.isConnected && uiState.tunnelState.profileId == profile.id
                ProfileListItemCard(
                    profile = profile,
                    isConnected = isConnected,
                    onConnectToggle = {
                        if (isConnected) {
                            viewModel.disconnectVpn()
                        } else {
                            onRequestConnect(profile)
                        }
                    },
                    onEdit = { viewModel.openEditProfileDialog(profile) },
                    onDuplicate = { viewModel.duplicateProfile(profile.id) },
                    onExport = { onExportConfig(profile) },
                    onDelete = { viewModel.confirmDeleteProfile(profile.id) }
                )
            }
        }

        // 4. WireGuard Curve25519 Standalone Keypair Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Default.Key,
                                contentDescription = null,
                                tint = glassColors.accentCyan,
                                modifier = Modifier.padding(end = 6.dp).size(18.dp)
                            )
                            Text(
                                "WIREGUARD CURVE25519 KEYPAIR",
                                color = glassColors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { viewModel.generateNewWireGuardKeyPair() },
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = null,
                                tint = glassColors.accentCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "REGENERATE",
                                color = glassColors.accentCyan,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Public Key (Share with Gateway):", color = glassColors.textSecondary, fontSize = 10.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = uiState.keyPair?.publicKeyBase64 ?: "Generating...",
                            color = glassColors.accentEmerald,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                uiState.keyPair?.publicKeyBase64?.let {
                                    clipboard.setText(AnnotatedString(it))
                                    viewModel.appendLog("[Keypair] Copied public key to clipboard.")
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Public Key", tint = glassColors.accentCyan)
                        }
                    }

                    Text("Private Key (Encrypted in Vault):", color = glassColors.textSecondary, fontSize = 10.sp)
                    Text(
                        text = if (uiState.keyPair != null) "[VAULT_ENCRYPTED — Hardware Keystore Protected]" else "Generating...",
                        color = glassColors.accentAmber,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 5. DNS Leak Test Results
        if (uiState.dnsLeakResults.isNotEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column {
                        Text("DNS LEAK AUDIT RESULTS", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        uiState.dnsLeakResults.forEach { leak ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${leak.resolverTested} -> ${leak.responseIp} (${leak.latencyMs}ms)",
                                    color = if (leak.isLeaking) glassColors.accentAmber else glassColors.accentEmerald,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                NocStatusBadge(
                                    status = if (leak.isLeaking) NocStatus.WARNING else NocStatus.HEALTHY,
                                    label = if (leak.isLeaking) "LEAK DETECTED" else "PROTECTED"
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Live Handshake & Connection Log
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "LIVE HANDSHAKE & TELEMETRY LOG",
                            color = glassColors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.clearLogs() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("CLEAR", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
                            }
                            OutlinedButton(
                                onClick = onExportReport,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("EXPORT", color = glassColors.accentCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(glassColors.surfaceGlass, RoundedCornerShape(4.dp))
                            .border(1.dp, glassColors.borderHairline, RoundedCornerShape(4.dp))
                            .padding(6.dp)
                    ) {
                        LazyColumn {
                            items(uiState.handshakeLogLines.size) { index ->
                                Text(
                                    text = uiState.handshakeLogLines[index],
                                    color = glassColors.accentEmerald,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileListItemCard(
    profile: VpnProfileEntity,
    isConnected: Boolean,
    onConnectToggle: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val glassColors = LocalSlingerGlassColors.current
    val protocolBadgeColor = when (profile.protocol.uppercase()) {
        "WIREGUARD" -> glassColors.accentCyan
        "OPENVPN" -> glassColors.accentEmerald
        "SSL_VPN" -> glassColors.accentAmber
        "IKEV2" -> glassColors.accentPurple
        "L2TP_IPSEC" -> glassColors.accentCyan
        else -> glassColors.accentRed
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
            .border(1.dp, if (isConnected) glassColors.accentEmerald else glassColors.borderHairline, RoundedCornerShape(8.dp))
            .padding(12.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.profileName,
                        color = glassColors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(protocolBadgeColor.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .border(1.dp, protocolBadgeColor.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = profile.protocol,
                            color = protocolBadgeColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Button(
                    onClick = onConnectToggle,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) glassColors.accentAmber else glassColors.accentEmerald,
                        contentColor = glassColors.onAccent
                    )
                ) {
                    Text(
                        text = if (isConnected) "DISCONNECT" else "CONNECT",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${profile.remoteHost}:${profile.remotePort} | DNS: ${profile.customDns} | MTU: ${profile.customMtu}",
                color = glassColors.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )

            val lastUsed = profile.lastUsedEpochMs
            if (lastUsed != null && lastUsed > 0) {
                val formatted = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(lastUsed))
                Text("Last used: $formatted", color = glassColors.textSecondary.copy(alpha = 0.7f), fontSize = 9.sp)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = glassColors.accentCyan)
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate Profile", tint = glassColors.accentCyan)
                }
                IconButton(onClick = onExport) {
                    Icon(Icons.Default.Share, contentDescription = "Export Config", tint = glassColors.accentCyan)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Profile", tint = glassColors.accentRed)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdaptiveVpnProfileEditorDialog(
    profile: UnifiedVpnProfile,
    initialSecret: String,
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onSave: (UnifiedVpnProfile, String) -> Unit,
    onGenerateWireGuardKeys: () -> Unit,
    generatedKeyPair: `in`.enterweb.slinger.feature.defend.engine.WireGuardKeyPair?
) {
    var name by remember { mutableStateOf(profile.profileName) }
    var protocol by remember { mutableStateOf(profile.protocol) }
    var host by remember { mutableStateOf(profile.remoteHost) }
    var port by remember { mutableStateOf(profile.remotePort.toString()) }
    var dns by remember { mutableStateOf(profile.customDns) }
    var mtu by remember { mutableStateOf(profile.customMtu.toString()) }
    var lanBypass by remember { mutableStateOf(profile.lanBypass) }
    var autoReconnect by remember { mutableStateOf(profile.autoReconnect) }
    var splitMode by remember { mutableStateOf(profile.splitTunnelMode) }
    var selectedPackages by remember { mutableStateOf(profile.splitTunnelPackages.toSet()) }
    var secret by remember { mutableStateOf(initialSecret) }
    var showWgPrivateKey by remember { mutableStateOf(false) }
    var showWgPsk by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf(profile.notes) }

    // WireGuard Fields
    var wgPublicKey by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("peerPublicKey", "") } catch (_: Exception) { "" }
        )
    }
    var wgPresharedKey by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("presharedKey", "") } catch (_: Exception) { "" }
        )
    }
    var wgListenPort by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("listenPort", "") } catch (_: Exception) { "" }
        )
    }
    var wgInterfaceAddress by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("interfaceAddress", "10.66.0.2/32") } catch (_: Exception) { "10.66.0.2/32" }
        )
    }
    var wgAllowedIps by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("allowedIps", "0.0.0.0/0, ::/0") } catch (_: Exception) { "0.0.0.0/0, ::/0" }
        )
    }
    var wgKeepalive by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optInt("persistentKeepalive", 25).toString() } catch (_: Exception) { "25" }
        )
    }

    // OpenVPN Fields
    var ovpnTransport by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("transport", "UDP") } catch (_: Exception) { "UDP" }
        )
    }
    var ovpnAuthMode by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("authMode", "USER_PASS") } catch (_: Exception) { "USER_PASS" }
        )
    }
    var ovpnCipher by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("cipher", "AES-256-GCM") } catch (_: Exception) { "AES-256-GCM" }
        )
    }
    var ovpnAuthDigest by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("authDigest", "SHA256") } catch (_: Exception) { "SHA256" }
        )
    }
    var ovpnUsername by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("username", "") } catch (_: Exception) { "" }
        )
    }
    var ovpnCaCert by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("caCert", "") } catch (_: Exception) { "" }
        )
    }
    var ovpnTlsAuth by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("tlsAuthKey", "") } catch (_: Exception) { "" }
        )
    }

    // SSL VPN Fields
    var sslDialect by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("vendorDialect", "ANYCONNECT") } catch (_: Exception) { "ANYCONNECT" }
        )
    }
    var sslGroupRealm by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("groupRealm", "") } catch (_: Exception) { "" }
        )
    }
    var sslUsername by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("username", "") } catch (_: Exception) { "" }
        )
    }
    var sslClientCert by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("clientCertAlias", "") } catch (_: Exception) { "" }
        )
    }

    // IKEv2 Fields
    var ikev2RemoteId by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("remoteIdentity", host) } catch (_: Exception) { host }
        )
    }
    var ikev2LocalId by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("localIdentity", "") } catch (_: Exception) { "" }
        )
    }
    var ikev2AuthMethod by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("authMethod", "PSK") } catch (_: Exception) { "PSK" }
        )
    }

    // L2TP Fields
    var l2tpId by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("ipsecIdentifier", "") } catch (_: Exception) { "" }
        )
    }
    var l2tpUser by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("l2tpUsername", "user") } catch (_: Exception) { "user" }
        )
    }
    var l2tpSecret by remember {
        mutableStateOf(
            try { JSONObject(profile.configJson).optString("l2tpSecret", "") } catch (_: Exception) { "" }
        )
    }

    var pptpMppe128 by remember { mutableStateOf(true) }

    var showAppPickerSheet by remember { mutableStateOf(false) }

    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (profile.id.startsWith("vpn_")) "EDIT VPN PROFILE" else "NEW VPN PROFILE",
                color = glassColors.textPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val configObj = JSONObject().apply {
                        put("notes", notes)
                        when (protocol) {
                            VpnProtocolType.WIREGUARD -> {
                                put("interfaceAddress", wgInterfaceAddress)
                                put("peerPublicKey", wgPublicKey)
                                put("presharedKey", wgPresharedKey)
                                put("listenPort", wgListenPort)
                                put("allowedIps", wgAllowedIps)
                                put("persistentKeepalive", wgKeepalive.toIntOrNull() ?: 25)
                            }
                            VpnProtocolType.OPENVPN -> {
                                put("transport", ovpnTransport)
                                put("authMode", ovpnAuthMode)
                                put("cipher", ovpnCipher)
                                put("authDigest", ovpnAuthDigest)
                                put("username", ovpnUsername)
                                put("caCert", ovpnCaCert)
                                put("tlsAuthKey", ovpnTlsAuth)
                            }
                            VpnProtocolType.SSL_VPN -> {
                                put("portalUrl", "https://$host:${port.toIntOrNull() ?: 443}")
                                put("vendorDialect", sslDialect)
                                put("groupRealm", sslGroupRealm)
                                put("username", sslUsername)
                                put("clientCertAlias", sslClientCert)
                            }
                            VpnProtocolType.IKEV2 -> {
                                put("remoteIdentity", ikev2RemoteId)
                                put("localIdentity", ikev2LocalId)
                                put("authMethod", ikev2AuthMethod)
                            }
                            VpnProtocolType.L2TP_IPSEC -> {
                                put("ipsecIdentifier", l2tpId)
                                put("l2tpUsername", l2tpUser)
                                put("l2tpSecret", l2tpSecret)
                            }
                            VpnProtocolType.PPTP -> {
                                put("mppe128", pptpMppe128)
                            }
                        }
                    }

                    val updated = profile.copy(
                        profileName = name.ifBlank { "VPN Tunnel ${protocol.name}" },
                        protocol = protocol,
                        remoteHost = host,
                        remotePort = port.toIntOrNull() ?: when (protocol) {
                            VpnProtocolType.WIREGUARD -> 51820
                            VpnProtocolType.OPENVPN -> 1194
                            VpnProtocolType.SSL_VPN -> 443
                            VpnProtocolType.IKEV2 -> 500
                            VpnProtocolType.L2TP_IPSEC -> 1701
                            VpnProtocolType.PPTP -> 1723
                        },
                        configJson = configObj.toString(),
                        splitTunnelMode = splitMode,
                        splitTunnelPackages = selectedPackages.toList(),
                        customDns = dns,
                        customMtu = mtu.toIntOrNull()?.coerceAtLeast(if (protocol == VpnProtocolType.IKEV2) 1280 else 576) ?: 1420,
                        lanBypass = lanBypass,
                        autoReconnect = autoReconnect,
                        notes = notes
                    )

                    onSave(updated, secret)
                },
                colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
            ) {
                Text("SAVE PROFILE", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("CANCEL", fontSize = 11.sp)
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Protocol Selection Row
                item {
                    Text("PROTOCOL", color = glassColors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        VpnProtocolType.values().forEach { proto ->
                            Button(
                                onClick = {
                                    protocol = proto
                                    port = when (proto) {
                                        VpnProtocolType.WIREGUARD -> "51820"
                                        VpnProtocolType.OPENVPN -> "1194"
                                        VpnProtocolType.SSL_VPN -> "443"
                                        VpnProtocolType.IKEV2 -> "500"
                                        VpnProtocolType.L2TP_IPSEC -> "1701"
                                        VpnProtocolType.PPTP -> "1723"
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (protocol == proto) glassColors.accentCyan else glassColors.surfaceGlass
                                )
                            ) {
                                Text(
                                    proto.name,
                                    fontSize = 9.sp,
                                    color = if (protocol == proto) onCyanFg else glassColors.textPrimary
                                )
                            }
                        }
                    }
                }

                // Common Fields
                item {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Profile Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Server Host / IP") },
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = it },
                            label = { Text("Port") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = dns,
                            onValueChange = { dns = it },
                            label = { Text("Custom DNS (IPv4/IPv6)") },
                            modifier = Modifier.weight(2f)
                        )
                        OutlinedTextField(
                            value = mtu,
                            onValueChange = { mtu = it },
                            label = { Text(if (protocol == VpnProtocolType.IKEV2) "MTU (>=1280)" else "MTU") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Protocol-Specific Fields
                when (protocol) {
                    VpnProtocolType.WIREGUARD -> {
                        item {
                            Text("WIREGUARD PARAMETERS", color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Private Key (Vault Encrypted)", color = glassColors.textSecondary, fontSize = 10.sp)
                                OutlinedButton(onClick = {
                                    onGenerateWireGuardKeys()
                                    generatedKeyPair?.let {
                                        secret = it.privateKeyBase64
                                        wgPublicKey = it.publicKeyBase64
                                    }
                                }) {
                                    Text("1-TAP KEYGEN", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                            OutlinedTextField(
                                value = secret,
                                onValueChange = { secret = it },
                                label = { Text("Private Key (Base64)") },
                                visualTransformation = if (showWgPrivateKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showWgPrivateKey = !showWgPrivateKey }) {
                                        Icon(
                                            imageVector = if (showWgPrivateKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showWgPrivateKey) "Hide Private Key" else "Show Private Key"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = wgPublicKey,
                                onValueChange = { wgPublicKey = it },
                                label = { Text("Peer Public Key (Base64)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = wgPresharedKey,
                                onValueChange = { wgPresharedKey = it },
                                label = { Text("Preshared Key (optional Base64)") },
                                visualTransformation = if (showWgPsk) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showWgPsk = !showWgPsk }) {
                                        Icon(
                                            imageVector = if (showWgPsk) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showWgPsk) "Hide Preshared Key" else "Show Preshared Key"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = wgInterfaceAddress,
                                    onValueChange = { wgInterfaceAddress = it },
                                    label = { Text("Interface Address (e.g. 10.66.0.2/32)") },
                                    modifier = Modifier.weight(2f)
                                )
                                OutlinedTextField(
                                    value = wgListenPort,
                                    onValueChange = { wgListenPort = it },
                                    label = { Text("Listen Port") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = wgAllowedIps,
                                onValueChange = { wgAllowedIps = it },
                                label = { Text("AllowedIPs") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    VpnProtocolType.OPENVPN -> {
                        item {
                            Text("OPENVPN PARAMETERS", color = glassColors.accentEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(
                                    onClick = { ovpnTransport = if (ovpnTransport == "UDP") "TCP" else "UDP" },
                                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("PROTO: $ovpnTransport", fontSize = 9.sp, color = glassColors.accentCyan, fontFamily = FontFamily.Monospace)
                                }
                                Button(
                                    onClick = {
                                        ovpnAuthMode = when (ovpnAuthMode) {
                                            "USER_PASS" -> "CERT"
                                            "CERT" -> "BOTH"
                                            else -> "USER_PASS"
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("AUTH: $ovpnAuthMode", fontSize = 9.sp, color = glassColors.accentCyan, fontFamily = FontFamily.Monospace)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = ovpnCipher,
                                    onValueChange = { ovpnCipher = it },
                                    label = { Text("Cipher (e.g. AES-256-GCM)") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = ovpnAuthDigest,
                                    onValueChange = { ovpnAuthDigest = it },
                                    label = { Text("Digest (SHA256)") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = ovpnUsername,
                                    onValueChange = { ovpnUsername = it },
                                    label = { Text("Username") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = secret,
                                    onValueChange = { secret = it },
                                    label = { Text("Password / Client Key") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = ovpnCaCert,
                                onValueChange = { ovpnCaCert = it },
                                label = { Text("CA Certificate Block (<ca>...</ca>)") },
                                modifier = Modifier.fillMaxWidth().height(80.dp)
                            )
                            OutlinedTextField(
                                value = ovpnTlsAuth,
                                onValueChange = { ovpnTlsAuth = it },
                                label = { Text("TLS-Auth / Crypt Block (optional)") },
                                modifier = Modifier.fillMaxWidth().height(80.dp)
                            )
                        }
                    }
                    VpnProtocolType.SSL_VPN -> {
                        item {
                            Text("SSL VPN PARAMETERS", color = glassColors.accentAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = sslDialect,
                                onValueChange = { sslDialect = it },
                                label = { Text("Vendor Dialect (ANYCONNECT, FORTISSL, GLOBALPROTECT)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = sslGroupRealm,
                                onValueChange = { sslGroupRealm = it },
                                label = { Text("Group / Realm (optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = sslUsername,
                                    onValueChange = { sslUsername = it },
                                    label = { Text("Username") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = secret,
                                    onValueChange = { secret = it },
                                    label = { Text("Password (Vault)") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = sslClientCert,
                                onValueChange = { sslClientCert = it },
                                label = { Text("Client PKCS#12 Cert Alias (optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    VpnProtocolType.IKEV2 -> {
                        item {
                            Text("IKEv2 / IPSEC PARAMETERS", color = glassColors.accentPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = ikev2RemoteId,
                                    onValueChange = { ikev2RemoteId = it },
                                    label = { Text("Remote Identity") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = ikev2LocalId,
                                    onValueChange = { ikev2LocalId = it },
                                    label = { Text("Local Identity") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Button(
                                onClick = {
                                    ikev2AuthMethod = if (ikev2AuthMethod == "PSK") "EAP_MSCHAPV2" else "PSK"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("AUTH METHOD: $ikev2AuthMethod", fontSize = 10.sp, color = glassColors.accentCyan, fontFamily = FontFamily.Monospace)
                            }
                            OutlinedTextField(
                                value = secret,
                                onValueChange = { secret = it },
                                label = { Text(if (ikev2AuthMethod == "PSK") "Pre-Shared Key (PSK)" else "User Password") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    VpnProtocolType.L2TP_IPSEC -> {
                        item {
                            Text("L2TP / IPSEC PARAMETERS", color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = l2tpId,
                                onValueChange = { l2tpId = it },
                                label = { Text("IPSec Identifier (optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = l2tpUser,
                                    onValueChange = { l2tpUser = it },
                                    label = { Text("PPP Username") },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = secret,
                                    onValueChange = { secret = it },
                                    label = { Text("IPSec PSK / Password") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedTextField(
                                value = l2tpSecret,
                                onValueChange = { l2tpSecret = it },
                                label = { Text("L2TP Tunnel Secret (optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    VpnProtocolType.PPTP -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(glassColors.accentRed.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                    .border(1.dp, glassColors.accentRed, RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = glassColors.accentRed)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "LEGACY WARNING: PPTP has weak encryption. Unrooted Android kernel restricts raw GRE (Proto 47). Connect Companion Agent if needed.",
                                        color = glassColors.accentRed,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            OutlinedTextField(
                                value = secret,
                                onValueChange = { secret = it },
                                label = { Text("PPTP Password (Vault)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("MPPE 128-bit Encryption", color = glassColors.textPrimary, fontSize = 11.sp)
                                Switch(
                                    checked = pptpMppe128,
                                    onCheckedChange = { pptpMppe128 = it },
                                    colors = SwitchDefaults.colors(checkedThumbColor = glassColors.accentCyan)
                                )
                            }
                        }
                    }
                }

                // Routing & Split Tunneling Controls
                item {
                    Text("SPLIT TUNNELING & POLICIES", color = glassColors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("LAN / RFC1918 Bypass", color = glassColors.textPrimary, fontSize = 11.sp)
                        Switch(
                            checked = lanBypass,
                            onCheckedChange = { lanBypass = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = glassColors.accentCyan)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Reconnect", color = glassColors.textPrimary, fontSize = 11.sp)
                        Switch(
                            checked = autoReconnect,
                            onCheckedChange = { autoReconnect = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = glassColors.accentCyan)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Split Tunnel Mode: $splitMode", color = glassColors.textPrimary, fontSize = 11.sp)
                            Text("${selectedPackages.size} packages selected", color = glassColors.textSecondary, fontSize = 9.sp)
                        }
                        OutlinedButton(onClick = { showAppPickerSheet = true }) {
                            Text("CONFIGURE APPS", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                // Notes
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes / Description") },
                        modifier = Modifier.fillMaxWidth().height(70.dp)
                    )
                }
            }
        },
        containerColor = glassColors.surfaceGlassElevated
    )

    // Installed App Picker Dialog
    if (showAppPickerSheet) {
        var appFilter by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAppPickerSheet = false },
            title = { Text("SELECT SPLIT-TUNNEL APPS", color = glassColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
            confirmButton = {
                Button(
                    onClick = { showAppPickerSheet = false },
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                ) {
                    Text("DONE", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            text = {
                Column(modifier = Modifier.height(350.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("ALL_APPS", "BYPASS_SELECTED", "ONLY_SELECTED").forEach { mode ->
                            Button(
                                onClick = { splitMode = mode },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (splitMode == mode) glassColors.accentCyan else glassColors.surfaceGlass
                                )
                            ) {
                                Text(mode, fontSize = 8.sp, color = if (splitMode == mode) onCyanFg else glassColors.textPrimary)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = appFilter,
                        onValueChange = { appFilter = it },
                        label = { Text("Filter installed apps...") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(6.dp))
                    val filtered = installedApps.filter {
                        it.appName.contains(appFilter, ignoreCase = true) ||
                        it.packageName.contains(appFilter, ignoreCase = true)
                    }

                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered) { app ->
                            val isChecked = selectedPackages.contains(app.packageName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPackages = if (isChecked) {
                                            selectedPackages - app.packageName
                                        } else {
                                            selectedPackages + app.packageName
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.appName, color = glassColors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text(app.packageName, color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { check ->
                                        selectedPackages = if (check) selectedPackages + app.packageName else selectedPackages - app.packageName
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = glassColors.accentCyan)
                                )
                            }
                        }
                    }
                }
            },
            containerColor = glassColors.surfaceGlassElevated
        )
    }
}

@Composable
private fun GatewayProbesTabContent(
    uiState: VpnGatewayProbesUiState,
    viewModel: VpnGatewayProbesViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("VPN GATEWAY TARGET PROBE", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = uiState.probeTargetHost,
                        onValueChange = { viewModel.updateTargetHost(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Gateway Host or IP") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = glassColors.accentCyan,
                            unfocusedBorderColor = glassColors.borderHairline,
                            focusedTextColor = glassColors.textPrimary,
                            unfocusedTextColor = glassColors.textPrimary
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { viewModel.probeIkeGateway(useIke2 = true, port = 500) },
                            enabled = !uiState.isProbingIke,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (uiState.isProbingIke) "..." else "IKEv2 (500)",
                                color = onCyanFg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = { viewModel.probeIkeGateway(useIke2 = false, port = 500) },
                            enabled = !uiState.isProbingIke,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlassElevated),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "IKEv1 (500)",
                                color = glassColors.accentCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = { viewModel.probeIkeGateway(useIke2 = true, port = 4500) },
                            enabled = !uiState.isProbingIke,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlassElevated),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                "NAT-T (4500)",
                                color = glassColors.accentCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = { viewModel.probeSslVpnPortal() },
                            enabled = !uiState.isProbingSslVpn,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentEmerald),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (uiState.isProbingSslVpn) "..." else "SSL (443)",
                                color = onCyanFg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("IKEv1 / IKEv2 SA INIT PROBE RESULT", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    val res = uiState.ikeProbeResult
                    if (res == null) {
                        Text("No IKE probe results yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Target: ${res.gatewayHost}:${res.port} (${res.ikeVersion})", color = glassColors.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            NocStatusBadge(
                                status = if (res.responded) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                label = if (res.responded) "RESPONDED (${res.latencyMs}ms)" else "FILTERED / TIMEOUT"
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(res.statusMessage, color = glassColors.textSecondary, fontSize = 11.sp)
                        if (res.responderSpiHex.isNotBlank()) {
                            Text("Responder SPI: ${res.responderSpiHex}", color = glassColors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        if (res.detectedVendors.isNotEmpty()) {
                            Text("Vendor Fingerprint: ${res.detectedVendors.joinToString(", ")}", color = glassColors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("SSL VPN PORTAL PROBE RESULT", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    val res = uiState.sslVpnResult
                    if (res == null) {
                        Text("No SSL VPN portal probe results yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Detected: ${res.vendorDetected}", color = glassColors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            NocStatusBadge(
                                status = if (res.isReachable) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                label = "HTTP ${res.httpStatusCode}"
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Portal Path: ${res.portalPath} | TLS: ${res.tlsVersion} | Cipher: ${res.cipherSuite}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        Text("Subject: ${res.certSubject}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        if (res.certIssuer.isNotBlank()) {
                            Text("Issuer: ${res.certIssuer}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        if (res.certExpiry.isNotBlank()) {
                            Text("Expires: ${res.certExpiry}", color = glassColors.accentAmber, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        if (res.certSans.isNotEmpty()) {
                            Text("SANs: ${res.certSans.joinToString(", ")}", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
        bytes >= 1024 -> "%.1f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
