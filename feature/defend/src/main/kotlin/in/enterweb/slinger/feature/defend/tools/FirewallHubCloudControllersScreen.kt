package `in`.enterweb.slinger.feature.defend.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.local.FirewallDeviceEntity
import `in`.enterweb.slinger.core.designsystem.components.BiometricWriteGateModal
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.firewall.model.FirewallDeviceStatus
import `in`.enterweb.slinger.core.network.firewall.model.FirewallInterfaceStats
import `in`.enterweb.slinger.core.network.firewall.model.FirewallRule
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVpnTunnel
import `in`.enterweb.slinger.core.network.firewall.model.HaClusterRole
import `in`.enterweb.slinger.feature.defend.engine.DeviceLiveState

@Composable
fun FirewallHubCloudControllersScreen(
    modifier: Modifier = Modifier,
    viewModel: FirewallControllersViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White

    // Add/Edit Firewall Dialog
    if (uiState.isAddEditDialogOpen && uiState.editingDevice != null) {
        AddEditFirewallDialog(
            device = uiState.editingDevice!!,
            onSave = { viewModel.saveEditingDevice(it) },
            onDismiss = { viewModel.dismissAddEditDialog() }
        )
    }

    // Pinned TLS Certificate Approval Dialog
    uiState.pendingUntrustedCert?.let { prompt ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUntrustedCert() },
            containerColor = glassColors.surfaceGlassElevated,
            title = {
                Text(
                    text = "PIN SELF-SIGNED TLS CERTIFICATE",
                    color = glassColors.accentAmber,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Column {
                    Text(
                        "An untrusted TLS certificate was presented by ${prompt.host}:${prompt.port}. Verify fingerprint before pinning into Credential Trust Store:",
                        color = glassColors.textSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Common Name: ${prompt.commonName}", color = glassColors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Text("Issuer: ${prompt.issuer}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(6.dp))
                    Text("SHA-256 Fingerprint:", color = glassColors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(prompt.sha256Fingerprint, color = glassColors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.approveUntrustedCert(prompt) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = glassColors.accentEmerald,
                        contentColor = glassColors.onAccent
                    )
                ) {
                    Text("APPROVE & PIN", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.dismissUntrustedCert() }) {
                    Text("REJECT", color = glassColors.accentRed, fontSize = 11.sp)
                }
            }
        )
    }

    // Write-Gate confirmation modal is mounted globally in SlingerAdaptiveShell with real BiometricPrompt

    // Cloud Controller Credentials Configuration Dialog
    uiState.activeConfiguringPlatform?.let { platform ->
        var tokenInput by remember(platform) { mutableStateOf("") }
        var urlInput by remember(platform) { mutableStateOf(platform.apiEndpointExample) }
        AlertDialog(
            onDismissRequest = { viewModel.closeControllerConfig() },
            containerColor = glassColors.surfaceGlassElevated,
            title = {
                Text(
                    text = "CONFIGURE ${platform.displayName.uppercase()}",
                    color = glassColors.accentCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Store API key or bearer token into CredentialVault (AES-256-GCM / StrongBox) for live cloud fleet discovery.",
                        color = glassColors.textSecondary,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Base URL / Controller Endpoint") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = glassColors.accentCyan,
                            focusedTextColor = glassColors.textPrimary,
                            unfocusedTextColor = glassColors.textPrimary
                        )
                    )
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("API Key / Bearer Token") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = glassColors.accentCyan,
                            focusedTextColor = glassColors.textPrimary,
                            unfocusedTextColor = glassColors.textPrimary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveControllerCredentials(platform, tokenInput, urlInput.ifBlank { null })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                ) {
                    Text("SAVE TO VAULT", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.closeControllerConfig() }) {
                    Text("CANCEL", color = glassColors.textSecondary, fontSize = 11.sp)
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(glassColors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Main Screen Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "FIREWALL FLEET MONITOR & CONTROLLERS",
                    color = glassColors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Text(
                    text = "Sophos SFOS, Fortinet FortiOS, PAN-OS, Cisco, OPNsense, pfSense, MikroTik & SNMP",
                    color = glassColors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            val onlineCount = uiState.devices.count { dev ->
                uiState.liveStates[dev.id]?.status == FirewallDeviceStatus.ONLINE
            }
            NocStatusBadge(
                status = if (onlineCount > 0) NocStatus.HEALTHY else NocStatus.WARNING,
                label = "$onlineCount/${uiState.devices.size} ONLINE"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Main Tabs: 0: Fleet Inventory & Management, 1: Cloud Controllers
        TabRow(
            selectedTabIndex = uiState.currentTab,
            containerColor = glassColors.surfaceGlass,
            contentColor = glassColors.accentCyan
        ) {
            Tab(
                selected = uiState.currentTab == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text("FLEET CONSOLE", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = uiState.currentTab == 1,
                onClick = { viewModel.selectTab(1) },
                text = { Text("CLOUD CONTROLLERS", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Status / Banner
        uiState.lastGateMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                    .border(1.dp, glassColors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Text(msg, color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (uiState.currentTab == 0) {
            if (uiState.selectedDevice == null) {
                FleetInventoryView(uiState = uiState, viewModel = viewModel)
            } else {
                FirewallDetailView(
                    device = uiState.selectedDevice!!,
                    liveState = uiState.liveStates[uiState.selectedDevice!!.id] ?: DeviceLiveState(uiState.selectedDevice!!.id),
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        } else {
            CloudControllersContent(uiState = uiState, viewModel = viewModel)
        }
    }
}

@Composable
private fun FleetInventoryView(
    uiState: FirewallControllersUiState,
    viewModel: FirewallControllersViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White

    Column(modifier = Modifier.fillMaxSize()) {
        // Controls Toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { viewModel.openAddDeviceDialog() },
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = onCyanFg, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ADD FIREWALL", color = onCyanFg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { viewModel.refreshAll() },
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlassElevated)
                ) {
                    if (uiState.isPollingFleet) {
                        CircularProgressIndicator(color = glassColors.accentCyan, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("POLL ALL", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // Auto-refresh selector
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AUTO:", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.width(4.dp))
                listOf(10, 30, 60, 0).forEach { sec ->
                    val isSelected = uiState.autoRefreshIntervalSeconds == sec
                    val label = if (sec == 0) "OFF" else "${sec}s"
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isSelected) glassColors.accentCyan else glassColors.surfaceGlass)
                            .clickable { viewModel.setAutoRefreshInterval(sec) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) onCyanFg else glassColors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Device Cards List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (uiState.devices.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(glassColors.surfaceGlassElevated)
                            .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Security,
                                contentDescription = null,
                                tint = glassColors.accentCyan,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "NO FIREWALL APPLIANCES CONFIGURED",
                                color = glassColors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Add a perimeter firewall (FortiGate, Sophos XGS, Palo Alto PAN-OS, Cisco ASA/FTD, OPNsense, pfSense, MikroTik RouterOS, or Juniper SRX) to monitor telemetry, sync policies, and audit interfaces.",
                                color = glassColors.textSecondary,
                                fontSize = 11.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { viewModel.openAddDeviceDialog() },
                                colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = onCyanFg, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ADD FIRST APPLIANCE", color = onCyanFg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                items(uiState.devices) { device ->
                    val live = uiState.liveStates[device.id]
                    FirewallFleetCard(
                        device = device,
                        liveState = live,
                        onClick = { viewModel.selectDevice(device) },
                        onEdit = { viewModel.openEditDeviceDialog(device) },
                        onDelete = { viewModel.deleteDevice(device.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FirewallFleetCard(
    device: FirewallDeviceEntity,
    liveState: DeviceLiveState?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val glassColors = LocalSlingerGlassColors.current
    val telemetry = liveState?.telemetry
    val isOnline = liveState?.status == FirewallDeviceStatus.ONLINE

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(glassColors.surfaceGlassElevated)
            .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(12.dp)
    ) {
        Column {
            // Header Row: Status dot, Name, Vendor badge, Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isOnline) glassColors.accentEmerald else glassColors.accentRed)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = device.name,
                        color = glassColors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(glassColors.accentCyan.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .border(1.dp, glassColors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = device.vendor.replace("_", " "),
                            color = glassColors.accentCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(24.dp).padding(start = 6.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = glassColors.textSecondary, modifier = Modifier.size(14.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(24.dp).padding(start = 4.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = glassColors.accentRed, modifier = Modifier.size(14.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${device.host}:${device.managementPort} • Protocol: ${device.primaryProtocol} (Fallback: ${device.fallbackProtocol})",
                color = glassColors.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )

            telemetry?.let { tel ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${tel.model.ifBlank { device.modelFirmware }} • ${tel.firmwareVersion}",
                    color = glassColors.textPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Health Gauges Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricMiniGauge("CPU", "${tel.cpuPercent}%", tel.cpuPercent / 100f, if (tel.cpuPercent > 80) glassColors.accentRed else glassColors.accentEmerald)
                    MetricMiniGauge("MEM", "${tel.memoryPercent}%", tel.memoryPercent / 100f, if (tel.memoryPercent > 85) glassColors.accentRed else glassColors.accentEmerald)
                    MetricMiniGauge("DISK", "${tel.diskPercent}%", tel.diskPercent / 100f, glassColors.accentCyan)
                    MetricMiniGauge("SESSIONS", "${tel.activeConnections}", 0.5f, glassColors.accentCyan, showProgress = false)
                    tel.temperatureCelsius?.let { temp ->
                        MetricMiniGauge("TEMP", "${temp}°C", 0.4f, if (temp > 65.0) glassColors.accentRed else glassColors.accentEmerald, showProgress = false)
                    }
                    MetricMiniGauge("HA ROLE", tel.haRole.label.take(10), 1f, if (tel.haRole == HaClusterRole.PRIMARY_ACTIVE) glassColors.accentEmerald else glassColors.accentAmber, showProgress = false)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Footer row: Tap to open detail
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val ifCount = liveState?.interfaces?.size ?: 0
                val ruleCount = liveState?.rules?.size ?: 0
                Text(
                    text = "$ifCount Interfaces • $ruleCount Rules Active",
                    color = glassColors.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("OPEN MANAGEMENT CONSOLE", color = glassColors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Icon(Icons.Default.ArrowForward, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.size(12.dp).padding(start = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun MetricMiniGauge(
    label: String,
    value: String,
    progress: Float,
    color: Color,
    showProgress: Boolean = true
) {
    val glassColors = LocalSlingerGlassColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Text(value, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        if (showProgress) {
            Spacer(Modifier.height(2.dp))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.width(42.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
                color = color,
                trackColor = glassColors.surfaceGlass
            )
        }
    }
}

@Composable
private fun FirewallDetailView(
    device: FirewallDeviceEntity,
    liveState: DeviceLiveState,
    uiState: FirewallControllersUiState,
    viewModel: FirewallControllersViewModel
) {
    val glassColors = LocalSlingerGlassColors.current

    Column(modifier = Modifier.fillMaxSize()) {
        // Back Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { viewModel.selectDevice(null) },
                colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = glassColors.accentCyan, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("ALL FIREWALLS", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }

            Text(
                text = "${device.name} [${device.host}]",
                color = glassColors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 5 Deep Tabs
        val tabs = listOf("HEALTH & STATS", "INTERFACES", "VPN & GATEWAYS", "RULES & MGMT", "LOGS & EXPORT")
        ScrollableTabRow(
            selectedTabIndex = uiState.selectedDetailTab,
            containerColor = glassColors.surfaceGlass,
            contentColor = glassColors.accentCyan,
            edgePadding = 0.dp
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = uiState.selectedDetailTab == index,
                    onClick = { viewModel.selectDetailTab(index) },
                    text = { Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (uiState.selectedDetailTab) {
            0 -> TabHealthAndStats(device, liveState, viewModel)
            1 -> TabInterfaces(liveState.interfaces)
            2 -> TabVpnAndGateways(liveState.vpnTunnels)
            3 -> TabRulesAndManagement(device, liveState.rules, viewModel)
            4 -> TabLogsAndExport(device, liveState, uiState, viewModel)
        }
    }
}

@Composable
private fun TabHealthAndStats(
    device: FirewallDeviceEntity,
    liveState: DeviceLiveState,
    viewModel: FirewallControllersViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val tel = liveState.telemetry
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Appliance Hardware & Firmware Card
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
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("APPLIANCE TELEMETRY", color = glassColors.accentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Text(tel.haRole.label, color = glassColors.accentEmerald, fontWeight = FontWeight.Bold, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Model: ${tel.model}", color = glassColors.textPrimary, fontSize = 11.sp)
                    Text("Firmware: ${tel.firmwareVersion}", color = glassColors.textSecondary, fontSize = 11.sp)
                    Text("Serial: ${tel.serialNumber.ifBlank { "N/A" }} • Uptime: ${tel.uptimeSeconds / 3600} hours", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    tel.gatewayLatencyMs?.let { lat ->
                        Text("Default Gateway Latency: ${lat}ms", color = glassColors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // Live Sparklines & Metrics Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("LIVE RESOURCE CONSUMPTION", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    SparklineRow("CPU Load", "${tel.cpuPercent}%", tel.cpuHistory, glassColors.accentEmerald)
                    Spacer(Modifier.height(6.dp))
                    SparklineRow("Memory", "${tel.memoryPercent}%", tel.memoryHistory, glassColors.accentCyan)
                    Spacer(Modifier.height(6.dp))
                    SparklineRow("Sessions", "${tel.activeConnections}", tel.sessionHistory.map { (it / 100).toInt() }, glassColors.accentAmber)
                }
            }
        }

        // Running Security Services with Restart Button
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("SECURITY DAEMONS & SERVICES", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    liveState.services.forEach { srv ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (srv.isRunning) glassColors.accentEmerald else glassColors.accentRed))
                                    Spacer(Modifier.width(6.dp))
                                    Text(srv.name, color = glassColors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(srv.description, color = glassColors.textSecondary, fontSize = 10.sp)
                            }
                            if (srv.canRestart) {
                                OutlinedButton(
                                    onClick = { viewModel.restartService(srv) },
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("RESTART", color = glassColors.accentCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SparklineRow(
    title: String,
    currentValue: String,
    history: List<Int>,
    color: Color
) {
    val glassColors = LocalSlingerGlassColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(title, color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            Text(currentValue, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
        // Minimal Sparkline Visualizer
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.height(24.dp)
        ) {
            history.takeLast(10).forEach { value ->
                val barHeight = (value.coerceIn(5, 100) / 100f * 24).dp
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(1.dp))
                        .background(color.copy(alpha = 0.8f))
                )
            }
        }
    }
}

@Composable
private fun TabInterfaces(interfaces: List<FirewallInterfaceStats>) {
    val glassColors = LocalSlingerGlassColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(interfaces) { iface ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (iface.isUp) glassColors.accentEmerald else glassColors.accentRed)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(iface.name, color = glassColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                        Text("${iface.speedMbps} Mbps", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        "IP: ${iface.ipv4Cidr ?: "Unassigned"} • MAC: ${iface.macAddress ?: "N/A"}",
                        color = glassColors.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val rxMbps = iface.rxRateBps / 1_000_000.0
                        val txMbps = iface.txRateBps / 1_000_000.0
                        Text("RX Rate: %.2f Mbps".format(rxMbps), color = glassColors.accentEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text("TX Rate: %.2f Mbps".format(txMbps), color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }

                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total RX: ${iface.rxBytes / 1_000_000} MB", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        Text("Total TX: ${iface.txBytes / 1_000_000} MB", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        Text("Errors: ${iface.rxErrors + iface.txErrors}", color = if (iface.rxErrors > 0) glassColors.accentRed else glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
private fun TabVpnAndGateways(vpnTunnels: List<FirewallVpnTunnel>) {
    val glassColors = LocalSlingerGlassColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(vpnTunnels) { vpn ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.VpnKey, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(vpn.name, color = glassColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        NocStatusBadge(
                            status = if (vpn.status == "UP") NocStatus.HEALTHY else NocStatus.CRITICAL,
                            label = vpn.status
                        )
                    }

                    Spacer(Modifier.height(4.dp))
                    Text("Type: ${vpn.type} • Peer: ${vpn.remotePeer} • Cipher: ${vpn.encryption}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text("Subnets: ${vpn.localSubnet} <-> ${vpn.remoteSubnet}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    if (vpn.connectedClients > 0) {
                        Text("Active Remote Users: ${vpn.connectedClients}", color = glassColors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
private fun TabRulesAndManagement(
    device: FirewallDeviceEntity,
    rules: List<FirewallRule>,
    viewModel: FirewallControllersViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onAmberFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    var searchQuery by remember { mutableStateOf("") }
    val filtered = rules.filter {
        it.name.contains(searchQuery, true) ||
        it.sourceZone.contains(searchQuery, true) ||
        it.destZone.contains(searchQuery, true) ||
        it.action.contains(searchQuery, true)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                label = { Text("Filter Rules") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = glassColors.accentCyan,
                    focusedTextColor = glassColors.textPrimary,
                    unfocusedTextColor = glassColors.textPrimary
                )
            )

            Button(
                onClick = { viewModel.exportConfigBackup() },
                colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentAmber)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = onAmberFg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("CONFIG BACKUP", color = onAmberFg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered) { rule ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("[${rule.ruleId}] ${rule.name}", color = glassColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .background(if (rule.action == "PERMIT") glassColors.accentEmerald.copy(alpha = 0.2f) else glassColors.accentRed.copy(alpha = 0.2f), RoundedCornerShape(3.dp))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(rule.action, color = if (rule.action == "PERMIT") glassColors.accentEmerald else glassColors.accentRed, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text("${rule.sourceZone} (${rule.sourceCidr}) -> ${rule.destZone} (${rule.destCidr})", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Text("Proto: ${rule.protocol} | Ports: ${rule.destPortRange} | Hits: ${rule.hitCount}", color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        }

                        // Biometric-gated toggle
                        Switch(
                            checked = rule.isEnabled,
                            onCheckedChange = { checked ->
                                viewModel.toggleRule(rule, checked)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = glassColors.accentEmerald,
                                checkedTrackColor = glassColors.accentEmerald.copy(alpha = 0.4f)
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabLogsAndExport(
    device: FirewallDeviceEntity,
    liveState: DeviceLiveState,
    uiState: FirewallControllersUiState,
    viewModel: FirewallControllersViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        uri?.let { viewModel.exportFirewallReport(ExportFormat.PDF, it) }
    }
    val mdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri: Uri? ->
        uri?.let { viewModel.exportFirewallReport(ExportFormat.MARKDOWN, it) }
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri?.let { viewModel.exportFirewallReport(ExportFormat.JSON, it) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Universal Report Exporter Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("UNIVERSAL FIREWALL HEALTH REPORT EXPORTER", color = glassColors.accentCyan, fontWeight = FontWeight.Bold, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Spacer(Modifier.height(4.dp))
                    Text("Generate signed health and configuration audit report for compliance & NOC records.", color = glassColors.textSecondary, fontSize = 10.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { pdfLauncher.launch("Firewall_Report_${device.name}.pdf") },
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                        ) {
                            Text("PDF", color = onCyanFg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { mdLauncher.launch("Firewall_Report_${device.name}.md") },
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass)
                        ) {
                            Text("MARKDOWN", color = glassColors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { jsonLauncher.launch("Firewall_Report_${device.name}.json") },
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass)
                        ) {
                            Text("JSON", color = glassColors.accentEmerald, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    uiState.lastExportedReportSummary?.let { sum ->
                        Spacer(Modifier.height(6.dp))
                        Text(sum, color = glassColors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // 1-Tap Session Chaining Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("1-TAP SESSION CHAINING", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Broadcast appliance host ${device.host} to SSH Terminal & Deep Inspect hubs", color = glassColors.textSecondary, fontSize = 10.sp)
                    }
                    Button(
                        onClick = { viewModel.publishTargetEntity(device.host) },
                        colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                    ) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = onCyanFg, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("CHAIN SESSION", color = onCyanFg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Recent Dropped Packets Log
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
                        Text("LIVE DROP & SECURITY EVENTS", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        IconButton(onClick = { viewModel.fetchDropLogs() }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    uiState.dropLogs.forEach { log ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${log.timestamp} ${log.protocol} ${log.sourceIp}:${log.sourcePort} -> ${log.destIp}:${log.destPort}", color = glassColors.accentRed, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            Text(log.reason, color = glassColors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEditFirewallDialog(
    device: FirewallDeviceEntity,
    onSave: (FirewallDeviceEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    var name by remember { mutableStateOf(device.name) }
    var selectedVendor by remember { mutableStateOf(device.vendor) }
    var host by remember { mutableStateOf(device.host) }
    var portStr by remember { mutableStateOf(device.managementPort.toString()) }
    var primaryProtocol by remember { mutableStateOf(device.primaryProtocol) }
    var fallbackProtocol by remember { mutableStateOf(device.fallbackProtocol) }
    var pollingSec by remember { mutableStateOf(device.pollingIntervalSeconds.toString()) }
    var expanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = glassColors.surfaceGlassElevated,
        title = {
            Text(
                if (device.name.isBlank()) "ADD FIREWALL APPLIANCE" else "EDIT FIREWALL APPLIANCE",
                color = glassColors.accentCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Appliance Name") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                )

                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedVendor,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Vendor Platform") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.background(glassColors.surfaceGlassElevated)
                    ) {
                        FirewallVendor.entries.forEach { v ->
                            DropdownMenuItem(
                                text = { Text(v.displayName, color = glassColors.textPrimary, fontSize = 11.sp) },
                                onClick = {
                                    selectedVendor = v.name
                                    portStr = v.defaultPort.toString()
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Host / IP") },
                        modifier = Modifier.weight(2f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                    OutlinedTextField(
                        value = portStr,
                        onValueChange = { portStr = it },
                        label = { Text("Port") },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = primaryProtocol,
                        onValueChange = { primaryProtocol = it },
                        label = { Text("Primary (API/SNMP)") },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                    OutlinedTextField(
                        value = fallbackProtocol,
                        onValueChange = { fallbackProtocol = it },
                        label = { Text("Fallback (SNMP/SSH)") },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        device.copy(
                            name = name.ifBlank { "Firewall_${host}" },
                            vendor = selectedVendor,
                            host = host,
                            managementPort = portStr.toIntOrNull() ?: 443,
                            primaryProtocol = primaryProtocol,
                            fallbackProtocol = fallbackProtocol,
                            pollingIntervalSeconds = pollingSec.toIntOrNull() ?: 30
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
            ) {
                Text("SAVE APPLIANCE", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("CANCEL", color = glassColors.textSecondary, fontSize = 11.sp)
            }
        }
    )
}

@Composable
private fun CloudControllersContent(
    uiState: FirewallControllersUiState,
    viewModel: FirewallControllersViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ENTERPRISE CLOUD CONTROLLER FABRIC",
                    color = glassColors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.isQueryingControllers) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = glassColors.accentCyan, strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    IconButton(onClick = { viewModel.loadControllers() }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Controllers", tint = glassColors.accentCyan, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        items(uiState.controllerStatuses) { ctrl ->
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
                        Text(ctrl.platform.displayName, color = glassColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        NocStatusBadge(
                            status = if (ctrl.isConnected) NocStatus.HEALTHY else if (ctrl.syncStatus == "NOT_CONFIGURED") NocStatus.WARNING else NocStatus.CRITICAL,
                            label = ctrl.syncStatus
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(ctrl.endpointUrl, color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)

                    ctrl.errorMessage?.let { err ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(glassColors.accentRed.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                .border(1.dp, glassColors.accentRed.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                .padding(6.dp)
                        ) {
                            Text(err, color = glassColors.accentRed, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Devices: ${ctrl.managedDevicesCount}", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Policies: ${ctrl.firewallPoliciesCount}", color = glassColors.accentEmerald, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Alerts: ${ctrl.activeAlertsCount}", color = if (ctrl.activeAlertsCount > 0) glassColors.accentRed else glassColors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("${ctrl.httpLatencyMs}ms", color = glassColors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.publishTargetEntity(ctrl.endpointUrl) },
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.Terminal, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CHAIN URL", color = glassColors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(6.dp))
                        Button(
                            onClick = { viewModel.openControllerConfig(ctrl.platform) },
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.VpnKey, contentDescription = null, tint = onCyanFg, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CONFIGURE KEY", color = onCyanFg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
