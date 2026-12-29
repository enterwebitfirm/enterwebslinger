package `in`.enterweb.slinger.feature.operate.tools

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupEntity
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel
import `in`.enterweb.slinger.feature.operate.engine.DiffLineType

@Composable
fun DeviceConfigBackupScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current

    var deviceNameInput by remember { mutableStateOf("sw-core-01") }
    var hostInput by remember { mutableStateOf("192.168.1.1") }
    var userInput by remember { mutableStateOf("admin") }
    var passInput by remember { mutableStateOf("") }
    var vendorInput by remember { mutableStateOf("Cisco") }
    var pullCommand by remember { mutableStateOf("show running-config") }

    var selectedBackupForDiff by remember { mutableStateOf<DeviceConfigBackupEntity?>(null) }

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
                    text = "GAP-03: CONFIG BACKUP & GOLDEN DIFF RUNNER",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "SSH running-config snapshots, Myers diff & golden version tagging",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.loadDeviceBackups(deviceNameInput) }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = if (uiState.errorMessage != null) NocStatus.CRITICAL else if (uiState.deviceBackups.isNotEmpty()) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                    label = "${uiState.deviceBackups.size} BACKUPS"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Snapshot Pull Controls Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = deviceNameInput,
                    onValueChange = {
                        deviceNameInput = it
                        viewModel.loadDeviceBackups(it)
                    },
                    label = { Text("Device Name", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.2f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text("Host / IP", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.2f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = vendorInput,
                    onValueChange = { vendorInput = it },
                    label = { Text("Vendor", fontSize = 10.sp) },
                    modifier = Modifier.weight(0.9f),
                    singleLine = true
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = userInput,
                    onValueChange = { userInput = it },
                    label = { Text("SSH User", fontSize = 10.sp) },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = passInput,
                    onValueChange = { passInput = it },
                    label = { Text("SSH Password", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.2f),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                OutlinedButton(
                    onClick = {
                        viewModel.captureDeviceConfig(
                            deviceId = deviceNameInput.trim(),
                            deviceName = deviceNameInput.trim(),
                            vendor = vendorInput.trim(),
                            host = hostInput.trim(),
                            user = userInput.trim(),
                            pass = passInput,
                            command = pullCommand.trim()
                        )
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                    modifier = Modifier.align(Alignment.CenterVertically)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pull Config", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Split Layout: Backups History & Myers Diff Viewer
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // Left Pane: Backup Snapshots List
            Column(
                modifier = Modifier
                    .weight(1f)
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = "SNAPSHOT HISTORY",
                    color = colors.accentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (uiState.deviceBackups.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "[*] No snapshots for $deviceNameInput.\nTap 'Pull Config' to snapshot via SSH.",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(uiState.deviceBackups, key = { it.id }) { b ->
                            val isSelected = selectedBackupForDiff?.id == b.id
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) colors.surfaceGlass.copy(alpha = 0.8f) else colors.surfaceGlass, RoundedCornerShape(6.dp))
                                    .border(1.dp, if (b.isGolden) colors.accentAmber else colors.borderHairline.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .padding(8.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (b.isGolden) {
                                                Icon(Icons.Default.Bookmark, contentDescription = "Golden", tint = colors.accentAmber, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(3.dp))
                                                Text("GOLDEN", color = colors.accentAmber, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                                Spacer(modifier = Modifier.width(6.dp))
                                            }
                                            Text(text = "SHA: ${b.checksumSha256.take(8)}", color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                        }
                                        Text(text = "${b.configContent.length} bytes • Epoch: ${b.capturedAtEpochMs}", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(
                                            onClick = { viewModel.setBackupAsGolden(b.deviceId, b.id) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (b.isGolden) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                                contentDescription = "Set Golden",
                                                tint = if (b.isGolden) colors.accentAmber else colors.textSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                selectedBackupForDiff = b
                                                viewModel.compareConfigWithGolden(b.deviceId, b.id)
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.Compare, contentDescription = "Diff", tint = colors.accentCyan, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right Pane: Myers Diff Visualizer
            Column(
                modifier = Modifier
                    .weight(1.3f)
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                val diff = uiState.goldenDiffComparison
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "MYERS GOLDEN DIFF",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    if (diff != null) {
                        Text(
                            text = "+${diff.diffResult.addedCount} / -${diff.diffResult.removedCount}",
                            color = if (diff.diffResult.hasChanges) colors.accentAmber else colors.accentEmerald,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                if (diff == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "[*] Select a snapshot on the left and tap the Compare icon to run a Myers diff against the device's Golden Config.",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        if (!diff.diffResult.hasChanges) {
                            Text(
                                text = "[+] ZERO DRIFT: Current snapshot is 100% identical to Golden Backup.",
                                color = colors.accentEmerald,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            diff.diffResult.lines.forEach { line ->
                                val (prefix, textColor) = when (line.type) {
                                    DiffLineType.ADDED -> "+" to colors.accentEmerald
                                    DiffLineType.REMOVED -> "-" to colors.accentRed
                                    DiffLineType.UNCHANGED -> " " to colors.textSecondary
                                }
                                Text(
                                    text = "$prefix ${line.text}",
                                    color = textColor,
                                    fontSize = 9.sp,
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
