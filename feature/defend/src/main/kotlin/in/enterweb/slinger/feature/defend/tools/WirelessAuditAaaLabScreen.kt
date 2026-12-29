package `in`.enterweb.slinger.feature.defend.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.BiometricWriteGateModal
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun WirelessAuditAaaLabScreen(
    modifier: Modifier = Modifier,
    viewModel: WirelessAaaViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val glassColors = LocalSlingerGlassColors.current

    // Biometric Write-Gate Dialog for CoA Disconnect
    uiState.activeCoaWriteGateAction?.let { action ->
        BiometricWriteGateModal(
            action = action,
            onConfirm = { viewModel.confirmCoaWriteGate() },
            onDismiss = { viewModel.dismissCoaWriteGate() }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(glassColors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "WIRELESS, ONVIF & AAA 802.1X IDENTITY LAB",
                    color = glassColors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Rogue AP / Evil Twin detection, ONVIF discovery, RADIUS CoA, TACACS+ & JWT decoder",
                    color = glassColors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = glassColors.accentCyan)
                }
                NocStatusBadge(status = if (uiState.isRefreshing) NocStatus.ACTIVE else NocStatus.HEALTHY, label = if (uiState.isRefreshing) "SCANNING..." else "AAA READY")
            }
        }

        if (uiState.errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.accentRed.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.accentRed, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = "AUDIT ERROR: ${uiState.errorMessage}",
                    color = glassColors.accentRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tabs
        TabRow(
            selectedTabIndex = uiState.currentTab,
            containerColor = glassColors.surfaceGlass,
            contentColor = glassColors.accentCyan
        ) {
            Tab(
                selected = uiState.currentTab == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text("WIRELESS & ONVIF AUDIT", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = uiState.currentTab == 1,
                onClick = { viewModel.selectTab(1) },
                text = { Text("AAA 802.1X IDENTITY LAB", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.currentTab == 0) {
            WirelessOnvifContent(uiState = uiState, viewModel = viewModel)
        } else {
            AaaIdentityContent(uiState = uiState, viewModel = viewModel)
        }
    }
}

@Composable
private fun WirelessOnvifContent(
    uiState: WirelessAaaUiState,
    viewModel: WirelessAaaViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    var knockTarget by remember { mutableStateOf("") }
    var subnetTarget by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Rogue AP & Evil Twin Detection Card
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Wifi, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.padding(end = 6.dp))
                            Text("ROGUE AP & EVIL TWIN ANOMALIES", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Button(
                            onClick = { viewModel.runRogueAudit() },
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = glassColors.accentCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("RESWEEP", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    if (uiState.rogueAnomalies.isEmpty()) {
                        Text("No rogue AP or evil twin anomalies detected in current environment.", color = glassColors.accentEmerald, fontSize = 11.sp)
                    } else {
                        uiState.rogueAnomalies.forEach { anom ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                    .border(1.dp, glassColors.accentRed.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                    .padding(8.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${anom.ssid} (${anom.bssid})", color = glassColors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                        NocStatusBadge(status = NocStatus.CRITICAL, label = anom.anomalyType)
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(anom.explanation, color = glassColors.accentAmber, fontSize = 10.sp)
                                    Text("Security: ${anom.securityCapabilities} | Ch: ${anom.channel} | RSSI: ${anom.rssi} dBm", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ONVIF IP Camera Discovery Card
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.padding(end = 6.dp))
                            Text("ONVIF CAMERA WS-DISCOVERY (UDP 3702)", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        Button(
                            onClick = { viewModel.scanOnvifCameras() },
                            enabled = !uiState.isScanningOnvif,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                        ) {
                            Text(if (uiState.isScanningOnvif) "DISCOVERING..." else "DISCOVER ONVIF", color = onCyanFg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    if (uiState.onvifCameras.isEmpty()) {
                        Text("No ONVIF cameras discovered yet. Click 'Discover ONVIF' to broadcast WS-Discovery probe.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        uiState.onvifCameras.forEach { cam ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${cam.hardwareManufacturer} (${cam.ipAddress})", color = glassColors.accentEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    Text("Endpoint: ${cam.xaddrs}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                Text("${cam.discoveryLatencyMs}ms", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        // Port-Knocking Sequence Dispatcher
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("TCP/UDP PORT-KNOCKING DISPATCHER", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = knockTarget,
                        onValueChange = { knockTarget = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Knock Target Host") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { viewModel.triggerPortKnocking(knockTarget) },
                        enabled = !uiState.isKnocking,
                        colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                    ) {
                        Text(if (uiState.isKnocking) "DISPATCHING..." else "DISPATCH KNOCK [TCP 7000->8000->9000]", color = onCyanFg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    if (uiState.portKnockLog.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(modifier = Modifier.fillMaxWidth().background(glassColors.surfaceGlassElevated, RoundedCornerShape(4.dp)).padding(6.dp)) {
                            Column {
                                Text(uiState.portKnockLog, color = glassColors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                if (uiState.portKnockLog.contains("complete", ignoreCase = true)) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { viewModel.publishTargetEntity(knockTarget) },
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text("CHAIN TO SSH", color = glassColors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.publishTargetEntity(knockTarget) },
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text("CHAIN TO WEB UI", color = glassColors.accentEmerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local Subnet Exposure Auditor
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
                        Text("LOCAL GATEWAY EXPOSURE AUDIT", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Button(
                            onClick = { viewModel.auditSubnetExposure(subnetTarget) },
                            enabled = !uiState.isAuditingSubnet,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass)
                        ) {
                            Text(if (uiState.isAuditingSubnet) "AUDITING..." else "AUDIT ADMIN PORTS", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = subnetTarget,
                        onValueChange = { subnetTarget = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Gateway Target IP") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )

                    if (uiState.subnetExposurePorts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        uiState.subnetExposurePorts.forEach { port ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Port ${port.port}: ${port.serviceName}", color = glassColors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                NocStatusBadge(
                                    status = if (port.isOpen) (if (port.riskLevel == "HIGH") NocStatus.CRITICAL else NocStatus.WARNING) else NocStatus.HEALTHY,
                                    label = if (port.isOpen) "EXPOSED (${port.riskLevel})" else "SECURED"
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
private fun AaaIdentityContent(
    uiState: WirelessAaaUiState,
    viewModel: WirelessAaaViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    var radiusHost by remember { mutableStateOf(uiState.radiusServer) }
    var radiusUser by remember { mutableStateOf(uiState.radiusUser) }
    var radiusSecret by remember { mutableStateOf(uiState.radiusSecret) }

    var coaUser by remember { mutableStateOf(uiState.stagedCoaUser) }
    var coaIp by remember { mutableStateOf(uiState.stagedCoaFramedIp) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // RADIUS Auth Test Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("RADIUS AUTHENTICATION (RFC 2865 / UDP 1812)", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = radiusHost,
                            onValueChange = { radiusHost = it },
                            modifier = Modifier.weight(1.2f),
                            label = { Text("Server Host") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                        )
                        OutlinedTextField(
                            value = radiusUser,
                            onValueChange = { radiusUser = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("User-Name") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = radiusSecret,
                        onValueChange = { radiusSecret = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Shared Secret (Vault-Backed)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = { viewModel.testRadiusAuth(radiusHost, radiusUser, radiusSecret) },
                            enabled = !uiState.isTestingRadius,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (uiState.isTestingRadius) "..." else "AUTH", color = onCyanFg, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = { viewModel.testRadiusAccounting(radiusHost, radiusUser, radiusSecret) },
                            enabled = !uiState.isTestingRadius,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlassElevated),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ACCT", color = glassColors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = { viewModel.testRadSecAuth(radiusHost, radiusUser, radiusSecret.ifBlank { "radsec" }) },
                            enabled = !uiState.isTestingRadius,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlassElevated),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("RADSEC", color = glassColors.accentEmerald, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = { viewModel.testRadiusEapIdentity(radiusHost, radiusUser, radiusSecret) },
                            enabled = !uiState.isTestingRadius,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlassElevated),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("EAP", color = glassColors.accentAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    uiState.radiusResult?.let { res ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(modifier = Modifier.fillMaxWidth().background(glassColors.surfaceGlassElevated, RoundedCornerShape(4.dp)).padding(8.dp)) {
                            Column {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(res.responseType, color = if (res.codeReceived == 2) glassColors.accentEmerald else glassColors.accentRed, fontWeight = FontWeight.Bold, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                    Text("${res.latencyMs}ms", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                Text("Reply: ${res.replyMessage}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }

        // BIOMETRIC-GATED RADIUS CoA / Disconnect Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = glassColors.accentRed, modifier = Modifier.padding(end = 6.dp))
                        Text("BIOMETRIC-GATED RADIUS COA / DISCONNECT (UDP 3799)", color = glassColors.accentRed, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = coaUser,
                            onValueChange = { coaUser = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("Target User-Name") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentRed, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                        )
                        OutlinedTextField(
                            value = coaIp,
                            onValueChange = { coaIp = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("Framed-IP-Address") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentRed, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.stageCoaDisconnect(coaUser, coaIp) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = glassColors.accentRed,
                            contentColor = glassColors.onCritical
                        )
                    ) {
                        Text("STAGE DISCONNECT-REQUEST", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    uiState.coaGateMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(msg, color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // Protocol Probes Card: TACACS+, Diameter CER, Kerberos KDC
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("TACACS+, DIAMETER CER & KERBEROS KDC PROBES", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.testTacacs(radiusHost, radiusUser, radiusSecret) }
                        ) {
                            Text("TACACS+ (TCP 49)", color = glassColors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = { viewModel.testDiameter(radiusHost) }
                        ) {
                            Text("DIAMETER (TCP 3868)", color = glassColors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = { viewModel.probeKerberos(radiusHost, "CORP.IN") }
                        ) {
                            Text("KERBEROS (UDP 88)", color = glassColors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    uiState.tacacsResult?.let {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("TACACS+ Status: ${it.status} (${it.serverMsg}, ${it.latencyMs}ms)", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                    uiState.diameterResult?.let {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Diameter Result: ${it.status} (${it.originHost}, ${it.latencyMs}ms)", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                    uiState.kerberosResult?.let {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Kerberos KDC: ${it.responseType} (${it.latencyMs}ms)", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // Offline JWT Decoder Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("OFFLINE JWT DECODER & HMAC VERIFIER", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = uiState.jwtInput,
                        onValueChange = { viewModel.updateJwtInput(it, uiState.jwtSecret) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Encoded JWT (Bearer Token)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )

                    uiState.decodedJwt?.let { jwt ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Algorithm: ${jwt.algorithm} | Sub: ${jwt.subject ?: "None"}", color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            NocStatusBadge(
                                status = if (jwt.isExpired) NocStatus.CRITICAL else NocStatus.HEALTHY,
                                label = if (jwt.isExpired) "TOKEN EXPIRED" else "VALID CLAIM"
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Decoded Payload Claims:", color = glassColors.textSecondary, fontSize = 10.sp)
                        Box(modifier = Modifier.fillMaxWidth().background(glassColors.surfaceGlassElevated, RoundedCornerShape(4.dp)).padding(6.dp)) {
                            Text(jwt.payloadJson, color = glassColors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}
