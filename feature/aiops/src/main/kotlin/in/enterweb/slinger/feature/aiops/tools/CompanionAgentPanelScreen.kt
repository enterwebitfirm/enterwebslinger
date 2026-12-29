package `in`.enterweb.slinger.feature.aiops.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.CompanionTask
import `in`.enterweb.slinger.feature.aiops.AiOpsViewModel

@Composable
fun CompanionAgentPanelScreen(
    modifier: Modifier = Modifier,
    viewModel: AiOpsViewModel = hiltViewModel()
) {
    val glassColors = LocalSlingerGlassColors.current
    val logs by viewModel.companionLogs.collectAsState()
    val isRunning by viewModel.isCompanionRunning.collectAsState()
    val endpoint by viewModel.companionEndpoint.collectAsState()
    val pinnedFingerprint by viewModel.pinnedFingerprint.collectAsState()

    var hostInput by remember(endpoint) { mutableStateOf(endpoint.first) }
    var portInput by remember(endpoint) { mutableStateOf(endpoint.second.toString()) }
    var fingerprintInput by remember(pinnedFingerprint) { mutableStateOf(pinnedFingerprint ?: "") }

    val listState = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.size - 1)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(glassColors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Header Banner
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TIER-4 HARDENED mTLS 1.3 GO COMPANION AGENT",
                        color = glassColors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Offloads root-only Linux/Layer-2 tasks to companion daemon via mTLS 1.3 channel",
                        color = glassColors.textSecondary,
                        fontSize = 11.sp
                    )
                }

                NocStatusBadge(
                    status = NocStatus.HEALTHY,
                    label = "mTLS 1.3 READY"
                )
            }
        }

        // 2. mTLS Endpoint Configuration Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "COMPANION DAEMON ENDPOINT & CERTIFICATE PINNING",
                        color = glassColors.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = glassColors.accentEmerald, modifier = Modifier.padding(end = 4.dp))
                        Text("TLS 1.3 ENFORCED", color = glassColors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Daemon Host/IP", color = glassColors.textSecondary) },
                        modifier = Modifier.weight(2f),
                        textStyle = androidx.compose.ui.text.TextStyle(color = glassColors.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = glassColors.accentCyan,
                            unfocusedBorderColor = glassColors.borderHairline,
                            focusedContainerColor = glassColors.surfaceGlass,
                            unfocusedContainerColor = glassColors.surfaceGlass
                        )
                    )

                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { portInput = it },
                        label = { Text("Port", color = glassColors.textSecondary) },
                        modifier = Modifier.weight(1f),
                        textStyle = androidx.compose.ui.text.TextStyle(color = glassColors.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = glassColors.accentCyan,
                            unfocusedBorderColor = glassColors.borderHairline,
                            focusedContainerColor = glassColors.surfaceGlass,
                            unfocusedContainerColor = glassColors.surfaceGlass
                        )
                    )
                }

                OutlinedTextField(
                    value = fingerprintInput,
                    onValueChange = { fingerprintInput = it },
                    label = { Text("Pinned Server Cert SHA-256 Fingerprint (Optional)", color = glassColors.textSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("e.g. 3A:4F:91:...", color = glassColors.textSecondary, fontSize = 11.sp) },
                    textStyle = androidx.compose.ui.text.TextStyle(color = glassColors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glassColors.accentCyan,
                        unfocusedBorderColor = glassColors.borderHairline,
                        focusedContainerColor = glassColors.surfaceGlass,
                        unfocusedContainerColor = glassColors.surfaceGlass
                    )
                )

                Button(
                    onClick = {
                        val portNum = portInput.toIntOrNull() ?: 8443
                        viewModel.configureCompanion(hostInput, portNum, fingerprintInput.ifBlank { null })
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.surfaceGlass)
                ) {
                    Text("APPLY ENDPOINT & FINGERPRINT CONFIGURATION", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        // 3. Offloaded Root-Only Linux / Layer-2 Task Dispatcher Grid
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "OFFLOADED ROOT L2 DIAGNOSTIC TASKS",
                    color = glassColors.accentCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompanionTaskButton(
                        text = "DHCP 67 Staging",
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.executeCompanionTask(CompanionTask.Dhcp67Stage("eth0", "10.0.10.0/24"))
                    }

                    CompanionTaskButton(
                        text = "TFTP 69 PXE",
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.executeCompanionTask(CompanionTask.Tftp69Stage("/var/tftp"))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompanionTaskButton(
                        text = "L2 tcpdump",
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.executeCompanionTask(CompanionTask.PromiscuousTcpdump("tcp or udp port 53"))
                    }

                    CompanionTaskButton(
                        text = "Raw Nmap (-sS)",
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.executeCompanionTask(CompanionTask.RawNmapScan("10.0.10.1", "-sS -O"))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompanionTaskButton(
                        text = "Arping Probes",
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.executeCompanionTask(CompanionTask.Arping("10.0.10.1", 4))
                    }

                    CompanionTaskButton(
                        text = "CDP/LLDP Sniff",
                        enabled = !isRunning,
                        modifier = Modifier.weight(1f)
                    ) {
                        viewModel.executeCompanionTask(CompanionTask.PassiveCdpLldp("eth0"))
                    }
                }

                CompanionTaskButton(
                    text = "Run Ansible Playbook (network_audit.yml)",
                    enabled = !isRunning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    viewModel.executeCompanionTask(CompanionTask.AnsiblePlaybook("network_audit.yml", "inventory.ini"))
                }
            }
        }

        // 4. Live Streaming Monospace Terminal Window
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Terminal, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.padding(end = 6.dp))
                            Text(
                                text = "STREAMING RPC LOG TERMINAL",
                                color = glassColors.accentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        if (isRunning) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = glassColors.accentCyan, modifier = Modifier.padding(end = 6.dp))
                                Text("STREAMING...", color = glassColors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.clearCompanionLogs() },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glassColors.textSecondary)
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text("CLEAR", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .background(glassColors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                            .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
                            .padding(10.dp)
                    ) {
                        if (logs.isEmpty()) {
                            Text(
                                text = "Tier-4 mTLS 1.3 Companion stream idle.\nSelect a task above to execute root L2 diagnostics on the companion daemon.",
                                color = glassColors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                items(logs) { entry ->
                                    val textColor = when {
                                        entry.isError -> glassColors.accentRed
                                        entry.isFinished -> glassColors.accentEmerald
                                        entry.line.startsWith("[mTLS") || entry.line.startsWith("[TASK") -> glassColors.accentCyan
                                        entry.line.startsWith("[OFFLINE") -> glassColors.accentAmber
                                        else -> glassColors.textPrimary
                                    }
                                    Text(
                                        text = entry.line,
                                        color = textColor,
                                        fontSize = 11.sp,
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
}

@Composable
fun CompanionTaskButton(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val glassColors = LocalSlingerGlassColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = glassColors.surfaceGlass,
            contentColor = glassColors.textPrimary
        ),
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = glassColors.accentCyan, modifier = Modifier.padding(end = 4.dp))
            Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
    }
}
