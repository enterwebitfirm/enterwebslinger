package `in`.enterweb.slinger.feature.operate.tools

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.local.OperateDeviceEntity
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel

@Composable
fun OperateInventoryScreen(
    onLaunchSsh: (String, Int) -> Unit = { _, _ -> },
    onLaunchSftp: (String, Int) -> Unit = { _, _ -> },
    onLaunchRdp: (String, Int) -> Unit = { _, _ -> },
    onDeepInspect: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedVendorFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredDevices = remember(uiState.inventoryDevices, searchQuery, selectedVendorFilter) {
        uiState.inventoryDevices.filter { dev ->
            val matchesQuery = searchQuery.isBlank() ||
                dev.name.contains(searchQuery, ignoreCase = true) ||
                dev.hostOrIp.contains(searchQuery, ignoreCase = true) ||
                dev.tagsJson.contains(searchQuery, ignoreCase = true)
            val matchesVendor = selectedVendorFilter == "ALL" || dev.vendor.equals(selectedVendorFilter, ignoreCase = true)
            matchesQuery && matchesVendor
        }
    }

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
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "GAP-01: CENTRAL HOST & DEVICE DIRECTORY",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Workspace-scoped host directory with 1-tap connection launchers",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.loadInventoryDevices() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = NocStatus.HEALTHY,
                    label = "${uiState.inventoryDevices.size} DEVICES"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search & Add Controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search by name, IP, or tag", fontSize = 10.sp) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(16.dp)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.accentCyan,
                    unfocusedBorderColor = colors.borderHairline
                )
            )

            OutlinedButton(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Vendor Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ALL", "Cisco", "Fortinet", "MikroTik", "Linux", "Windows", "VMware", "Generic").forEach { v ->
                FilterChip(
                    selected = selectedVendorFilter == v,
                    onClick = { selectedVendorFilter = v },
                    label = { Text(v, fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.surfaceGlassElevated,
                        selectedLabelColor = colors.accentCyan
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Device Inventory List
        if (filteredDevices.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Dns, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (uiState.inventoryDevices.isEmpty()) "No devices saved in this workspace." else "No devices matching search criteria.",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap '+ Add' to register a switch, firewall, server, or BMC.",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredDevices, key = { it.id }) { device ->
                    DeviceInventoryCard(
                        device = device,
                        onLaunchSsh = { onLaunchSsh(device.hostOrIp, 22) },
                        onLaunchSftp = { onLaunchSftp(device.hostOrIp, 22) },
                        onLaunchRdp = { onLaunchRdp(device.hostOrIp, 3389) },
                        onDeepInspect = { onDeepInspect(device.hostOrIp) },
                        onDelete = { viewModel.deleteInventoryDevice(device.id) },
                        colors = colors
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddDeviceDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, host, vendor, osType, devType, protocols, notes ->
                viewModel.saveInventoryDevice(
                    name = name,
                    hostOrIp = host,
                    vendor = vendor,
                    osType = osType,
                    deviceType = devType,
                    enabledProtocols = protocols,
                    notes = notes
                )
                showAddDialog = false
            },
            colors = colors
        )
    }
}

@Composable
private fun DeviceInventoryCard(
    device: OperateDeviceEntity,
    onLaunchSsh: () -> Unit,
    onLaunchSftp: () -> Unit,
    onLaunchRdp: () -> Unit,
    onDeepInspect: () -> Unit,
    onDelete: () -> Unit,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${device.name} [${device.vendor} / ${device.osType}]",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "${device.hostOrIp} • Type: ${device.deviceType}",
                    color = colors.accentCyan,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                if (device.notes.isNotBlank()) {
                    Text(
                        text = device.notes,
                        color = colors.textSecondary,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }
            }

            IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.accentRed, modifier = Modifier.size(14.dp))
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 1-Tap Protocol Launchers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(
                onClick = onLaunchSsh,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("SSH", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }

            OutlinedButton(
                onClick = onLaunchSftp,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("SFTP", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }

            OutlinedButton(
                onClick = onLaunchRdp,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentAmber),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Computer, contentDescription = null, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("RDP/VNC", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }

            OutlinedButton(
                onClick = onDeepInspect,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(3.dp))
                Text("Inspect", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun AddDeviceDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, host: String, vendor: String, os: String, type: String, protocols: List<String>, notes: String) -> Unit,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var vendor by remember { mutableStateOf("Cisco") }
    var osType by remember { mutableStateOf("IOS-XE") }
    var devType by remember { mutableStateOf("SWITCH") }
    var notes by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceGlassElevated, RoundedCornerShape(12.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Text(
                text = "ADD INVENTORY DEVICE",
                color = colors.accentCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Device Name (e.g. sw-core-01)", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text("Host / IP Address", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = vendor,
                    onValueChange = { vendor = it },
                    label = { Text("Vendor", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = osType,
                    onValueChange = { osType = it },
                    label = { Text("OS Type", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes / Rack Location", fontSize = 10.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = colors.textSecondary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        if (name.isNotBlank() && host.isNotBlank()) {
                            onSave(name.trim(), host.trim(), vendor.trim(), osType.trim(), devType, listOf("SSH", "SFTP", "RDP"), notes.trim())
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                ) {
                    Text("Save Device", fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}
