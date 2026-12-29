package `in`.enterweb.slinger.feature.pulse.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeviceHub
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.feature.pulse.engine.DeviceCategory
import `in`.enterweb.slinger.feature.pulse.engine.ScannedHost

@Composable
fun MultiProtocolLanScannerScreen(
    modifier: Modifier = Modifier,
    onEntityClick: ((NetworkEntity) -> Unit)? = null,
    viewModel: LanScannerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refresh()
    }

    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) Color(0xFF070B12) else Color.White
    var editingHost by remember { mutableStateOf<ScannedHost?>(null) }
    var nicknameInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MULTI-PROTOCOL LAN SCANNER",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (state.subnetCidr.isNotEmpty()) {
                    Text(
                        text = "Subnet: ${state.subnetCidr} | Gateway: ${state.gatewayIp ?: "N/A"}",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = "19 TCP ports + ONVIF WS-Discovery + SSDP + mDNS + NetBIOS",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LocalNetworkPermissionBanner(
            status = state.permissionStatus,
            onRequestPermission = {
                permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray())
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        val currentError = state.error
        if (currentError != null) {
            `in`.enterweb.slinger.core.designsystem.components.SlingerErrorBanner(
                error = currentError,
                onRecoveryAction = { action ->
                    when (action) {
                        `in`.enterweb.slinger.core.security.errors.RecoveryAction.GRANT_PERMISSION -> {
                            permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray())
                        }
                        `in`.enterweb.slinger.core.security.errors.RecoveryAction.RETRY -> {
                            viewModel.refresh()
                            viewModel.startScan()
                        }
                        else -> viewModel.refresh()
                    }
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        } else if (state.errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.accentAmber.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                    .border(1.dp, colors.accentAmber, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Text(text = state.errorMessage ?: "", color = colors.accentAmber, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (state.warningMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.accentAmber.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                    .border(1.dp, colors.accentAmber, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = colors.accentAmber, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = state.warningMessage ?: "", color = colors.accentAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Action Buttons
        Row(modifier = Modifier.fillMaxWidth()) {
            if (!state.isScanning) {
                Button(
                    onClick = { viewModel.startScan() },
                    enabled = state.subnetCidr.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = onAccentFg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Default.Lan, contentDescription = null, tint = onAccentFg, modifier = Modifier.padding(end = 8.dp))
                    Text(text = "START PARALLEL MULTI-PROTOCOL SCAN", color = onAccentFg, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            } else {
                Button(
                    onClick = { viewModel.stopScan() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(text = "STOP SCAN", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        }

        if (state.isScanning) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(progress = { state.progress }, color = colors.accentCyan, modifier = Modifier.fillMaxWidth())
            Text(
                text = "Discovered ${state.hosts.size} hosts — scanned ${state.scannedCount}/${state.totalToScan} IPs (${(state.progress * 100).toInt()}%)",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Device Classification Filter Chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DeviceCategory.entries.forEach { cat ->
                val count = when (cat) {
                    DeviceCategory.ALL -> state.hosts.size
                    DeviceCategory.ALERTS -> state.hosts.count { it.anomalies.isNotEmpty() }
                    else -> state.hosts.count { it.category == cat }
                }
                val isSelected = state.selectedCategory == cat
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.setCategory(cat) },
                    label = {
                        Text(
                            text = "${cat.displayName} ($count)",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (cat == DeviceCategory.ALERTS) colors.accentRed.copy(alpha = 0.25f) else colors.accentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = if (cat == DeviceCategory.ALERTS) colors.accentRed else colors.accentCyan,
                        containerColor = colors.surfaceGlassElevated,
                        labelColor = colors.textSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Discovered Hosts List (guaranteed deduplicated by IP to prevent LazyColumn duplicate key crash)
        val displayHosts = state.filteredHosts.distinctBy { it.ip }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(displayHosts, key = { host -> host.ip }) { host ->
                HostCard(
                    host = host,
                    onEditNickname = {
                        editingHost = host
                        nicknameInput = host.nickname ?: ""
                    },
                    onEntityClick = onEntityClick
                )
            }

            if (displayHosts.isEmpty() && !state.isScanning) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (state.hosts.isEmpty()) "No hosts discovered yet. Tap 'START PARALLEL MULTI-PROTOCOL SCAN' to scan subnet." else "No hosts match selected filter.",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }

    // Custom Nickname Edit Dialog
    if (editingHost != null) {
        AlertDialog(
            onDismissRequest = { editingHost = null },
            containerColor = colors.surfaceGlassElevated,
            title = {
                Text(
                    text = "Edit Device Nickname (${editingHost?.ip})",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Column {
                    Text(
                        text = "Persist a custom nickname in Room for this device profile:",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = nicknameInput,
                        onValueChange = { nicknameInput = it },
                        label = { Text("Custom Nickname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingHost?.let { h ->
                            viewModel.saveNickname(h.ip, nicknameInput)
                        }
                        editingHost = null
                    }
                ) {
                    Text("SAVE TO ROOM", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingHost = null }) {
                    Text("CANCEL", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun HostCard(
    host: ScannedHost,
    onEditNickname: () -> Unit,
    onEntityClick: ((NetworkEntity) -> Unit)?
) {
    val colors = LocalSlingerGlassColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (host.anomalies.any { it.isCritical }) colors.accentRed else if (host.anomalies.isNotEmpty()) colors.accentAmber else colors.borderHairline,
                RoundedCornerShape(8.dp)
            )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header Row: IP, Name, Category Icon, Latency
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when (host.category) {
                        DeviceCategory.GATEWAY_ROUTER -> Icons.Default.Router
                        DeviceCategory.ONVIF_CAMERAS -> Icons.Default.CameraAlt
                        DeviceCategory.PRINTERS -> Icons.Default.Print
                        DeviceCategory.NAS_SERVERS -> Icons.Default.Storage
                        DeviceCategory.IOT_SMART -> Icons.Default.DeviceHub
                        DeviceCategory.WORKSTATION_MOBILE -> Icons.Default.Computer
                        else -> Icons.Default.Lan
                    },
                    contentDescription = null,
                    tint = if (host.isGateway) colors.accentEmerald else colors.accentCyan,
                    modifier = Modifier.size(20.dp)
                )

                Text(
                    text = " ${host.ip}",
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                if (host.nickname != null) {
                    Text(
                        text = " \"${host.nickname}\"",
                        color = colors.accentEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                } else if (host.hostname != null) {
                    Text(
                        text = " (${host.hostname})",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }

                IconButton(onClick = onEditNickname, modifier = Modifier.size(24.dp)) {
                    Icon(imageVector = Icons.Default.Edit, contentDescription = "Edit Nickname", tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                }

                NocStatusBadge(
                    status = if (host.isGateway) NocStatus.HEALTHY else NocStatus.ACTIVE,
                    label = if (host.isGateway) "GATEWAY" else "${host.latencyMs}ms"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Sub-header: Vendor & MAC & Category
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Type: ${host.category.displayName}",
                    color = colors.accentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                if (host.vendor != null) {
                    Text(
                        text = "• ${host.vendor}",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                if (host.isLocallyAdministeredMac) {
                    NocStatusBadge(status = NocStatus.WARNING, label = "PRIVACY MAC")
                }
            }

            if (host.macAddress != null) {
                Text(
                    text = "MAC: ${host.macAddress}",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Anomaly Warning Banner
            if (host.anomalies.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (host.anomalies.any { it.isCritical }) colors.accentRed.copy(alpha = 0.15f) else colors.accentAmber.copy(alpha = 0.15f),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(8.dp)
                ) {
                    host.anomalies.forEach { anomaly ->
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = 2.dp)) {
                            Icon(
                                imageVector = if (anomaly.isCritical) Icons.Default.Security else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (anomaly.isCritical) colors.accentRed else colors.accentAmber,
                                modifier = Modifier.size(14.dp).padding(top = 2.dp)
                            )
                            Column(modifier = Modifier.padding(start = 6.dp)) {
                                Text(
                                    text = anomaly.title,
                                    color = if (anomaly.isCritical) colors.accentRed else colors.accentAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = anomaly.description,
                                    color = colors.textPrimary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            // Open Ports & Protocols
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Open Ports: ${if (host.openPorts.isNotEmpty()) host.openPorts.joinToString(", ") else "None (ICMP only)"}",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "Protocols: ${host.protocols.joinToString(" • ")}",
                color = colors.accentCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )

            // Entity Chaining Chip & Deep Inspect Quick Action
            if (onEntityClick != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EntityChip(entity = NetworkEntity.Ipv4(host.ip), onClick = onEntityClick)
                        if (host.macAddress != null) {
                            EntityChip(entity = NetworkEntity.MacAddress(host.macAddress, host.vendor), onClick = onEntityClick)
                        }
                    }
                    OutlinedButton(
                        onClick = { onEntityClick(NetworkEntity.Ipv4(host.ip)) },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surfaceGlassElevated,
                            contentColor = colors.accentCyan
                        ),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("DEEP INSPECT", fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}
