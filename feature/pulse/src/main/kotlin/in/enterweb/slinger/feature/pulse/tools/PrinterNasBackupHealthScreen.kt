package `in`.enterweb.slinger.feature.pulse.tools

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.pulse.engine.DeviceType

@Composable
fun PrinterNasBackupHealthScreen(
    modifier: Modifier = Modifier,
    viewModel: PrinterNasBackupViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current
    var showAddDialog by remember { mutableStateOf(false) }

    var deviceName by remember { mutableStateOf("") }
    var deviceHost by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(DeviceType.PRINTER) }
    var devicePort by remember { mutableIntStateOf(631) }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    text = "Add Monitored Appliance",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        label = { Text("Appliance Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = deviceHost,
                        onValueChange = { deviceHost = it },
                        label = { Text("IP Address or Hostname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                selectedType = DeviceType.PRINTER
                                devicePort = 631
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("PRINTER", fontSize = 10.sp)
                        }
                        Button(
                            onClick = {
                                selectedType = DeviceType.NAS_SYNOLOGY
                                devicePort = 5000
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("NAS", fontSize = 10.sp)
                        }
                        Button(
                            onClick = {
                                selectedType = DeviceType.BACKUP_PROXMOX
                                devicePort = 8006
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("BACKUP", fontSize = 10.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = devicePort.toString(),
                        onValueChange = { devicePort = it.toIntOrNull() ?: 80 },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (deviceHost.isNotBlank()) {
                            viewModel.addDevice(deviceName, deviceHost, selectedType, devicePort)
                            showAddDialog = false
                            deviceName = ""
                            deviceHost = ""
                        }
                    }
                ) {
                    Text("ADD APPLIANCE", color = colors.accentCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("CANCEL", color = colors.textSecondary)
                }
            },
            containerColor = colors.surfaceGlassElevated
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "PRINTER, NAS & BACKUP HEALTH",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "SNMP/IPP printer status, Synology/TrueNAS RAID & backup jobs",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            Row {
                IconButton(onClick = { viewModel.pollAllDevices() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                Button(onClick = { showAddDialog = true }) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text("ADD", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (state.isRefreshing) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (state.errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.accentRed, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = state.errorMessage ?: "",
                    color = colors.accentRed,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.devices.isEmpty()) {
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
                    Icon(imageVector = Icons.Default.Print, contentDescription = null, tint = colors.textSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No monitored storage, printer, or backup targets.",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Tap + ADD above to monitor an IPP printer, Synology/TrueNAS, or Proxmox node.",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
            items(state.devices, key = { it.id }) { dev ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val icon = when (dev.type) {
                                DeviceType.PRINTER -> Icons.Default.Print
                                DeviceType.NAS_SYNOLOGY, DeviceType.NAS_TRUENAS -> Icons.Default.Storage
                                else -> Icons.Default.CloudDone
                            }
                            Icon(imageVector = icon, contentDescription = null, tint = colors.accentCyan)
                            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                            Text(
                                text = dev.name,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            NocStatusBadge(
                                status = if (dev.isReachable) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                label = if (dev.isReachable) "ONLINE" else "OFFLINE"
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "Target: ${dev.host}:${dev.port} | Latency: ${if (dev.isReachable) "${dev.latencyMs} ms" else "Timeout"}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = dev.statusSummary,
                            color = if (dev.isReachable) colors.accentEmerald else colors.accentRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        if (dev.details.isNotEmpty()) {
                            Text(
                                text = dev.details,
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { viewModel.removeDevice(dev.id) }) {
                                Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
