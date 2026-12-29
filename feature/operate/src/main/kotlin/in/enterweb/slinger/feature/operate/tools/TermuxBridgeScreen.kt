/*
 * Copyright (C) 2026 Enterweb & The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package `in`.enterweb.slinger.feature.operate.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.terminal.compose.SlingerTerminalView

@Composable
fun TermuxBridgeScreen(
    modifier: Modifier = Modifier,
    viewModel: TermuxBridgeViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    var passwordInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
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
                    text = "TERMUX LOCAL LINUX BRIDGE",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Play Store & F-Droid Compliant • Localhost SSH & RUN_COMMAND Runner",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refreshEnvironment() }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }

                val status = when {
                    !uiState.environmentStatus.isInstalled -> NocStatus.CRITICAL
                    uiState.environmentStatus.isSshdReachable || uiState.isSshConnected -> NocStatus.HEALTHY
                    uiState.environmentStatus.isRunCommandPermissionGranted -> NocStatus.HEALTHY
                    else -> NocStatus.WARNING
                }
                val label = when {
                    !uiState.environmentStatus.isInstalled -> "NOT INSTALLED"
                    uiState.isSshConnected -> "SSH CONNECTED"
                    uiState.environmentStatus.isSshdReachable -> "SSHD :8022 ONLINE"
                    uiState.environmentStatus.isRunCommandPermissionGranted -> "RUN_CMD READY"
                    else -> "SETUP REQUIRED"
                }
                NocStatusBadge(status = status, label = label)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Mode Switcher Tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { viewModel.selectMode(TermuxConnectionMode.SSH_LOCAL) },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (uiState.selectedMode == TermuxConnectionMode.SSH_LOCAL) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (uiState.selectedMode == TermuxConnectionMode.SSH_LOCAL) colors.accentCyan else colors.textSecondary
                ),
                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Terminal, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Mode A: Local SSH", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }

            OutlinedButton(
                onClick = { viewModel.selectMode(TermuxConnectionMode.RUN_COMMAND_INTENT) },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (uiState.selectedMode == TermuxConnectionMode.RUN_COMMAND_INTENT) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (uiState.selectedMode == TermuxConnectionMode.RUN_COMMAND_INTENT) colors.accentCyan else colors.textSecondary
                ),
                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Code, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Mode B: RUN_COMMAND", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Body Content by Mode
        if (uiState.selectedMode == TermuxConnectionMode.SSH_LOCAL) {
            ModeASshView(
                uiState = uiState,
                colors = colors,
                passwordInput = passwordInput,
                onPasswordChange = { passwordInput = it },
                onCredentialsChange = { host, port, user -> viewModel.setSshCredentials(host, port, user) },
                onConnect = { viewModel.connectTermuxSsh(passwordInput.ifBlank { null }, isDarkTheme = colors.isDark) },
                onDisconnect = { viewModel.disconnectTermuxSsh() },
                onPresetClick = { cmd -> viewModel.sendPresetCommand(cmd) },
                context = context
            )
        } else {
            ModeBRunCommandView(
                uiState = uiState,
                colors = colors,
                onUpdateForm = { path, args, dir, bg -> viewModel.updateCommandForm(path, args, dir, bg) },
                onExecute = { viewModel.executeRunCommand() },
                context = context
            )
        }
    }
}

@Composable
private fun ModeASshView(
    uiState: TermuxBridgeUiState,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    passwordInput: String,
    onPasswordChange: (String) -> Unit,
    onCredentialsChange: (host: String, port: Int, user: String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onPresetClick: (String) -> Unit,
    context: Context
) {
    if (!uiState.isSshConnected) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            // One-Time Setup Assistant Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = colors.accentCyan)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ONE-TIME TERMUX SSH SETUP ASSISTANT",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "To enable Enterweb Slinger's embedded xterm-256color terminal to connect to your local Termux environment, run these standard commands once inside your Termux app:",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    SetupCommandChip(step = "1", cmd = "pkg update && pkg install openssh", context = context, colors = colors)
                    SetupCommandChip(step = "2", cmd = "passwd", context = context, colors = colors)
                    SetupCommandChip(step = "3", cmd = "sshd", context = context, colors = colors)

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tip: Termux sshd listens on port 8022 by default. Enterweb Slinger authenticates over 127.0.0.1 without touching root or external networks.",
                        color = colors.accentEmerald,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Connection Credentials Form
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = uiState.sshHost,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Host", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1.1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
                OutlinedTextField(
                    value = uiState.sshPort.toString(),
                    onValueChange = { input ->
                        val p = input.filter { it.isDigit() }.toIntOrNull() ?: 8022
                        onCredentialsChange(uiState.sshHost, p, uiState.sshUser)
                    },
                    label = { Text("Port", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
                OutlinedTextField(
                    value = uiState.sshUser,
                    onValueChange = { newUser ->
                        onCredentialsChange(uiState.sshHost, uiState.sshPort, newUser)
                    },
                    label = { Text("User (whoami)", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = passwordInput,
                onValueChange = onPasswordChange,
                label = { Text("Termux Password (set via 'passwd')", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onConnect,
                enabled = !uiState.isSshConnecting,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Terminal, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isSshConnecting) "Connecting to ${uiState.sshHost}:${uiState.sshPort}..." else "Connect to Termux Shell",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }

            if (!uiState.statusMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = uiState.statusMessage,
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    } else {
        // Connected State: Presets + Live SlingerTerminalView
        Column(modifier = Modifier.fillMaxSize()) {
            // Quick Launch Presets Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PRESETS:",
                    color = colors.accentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                listOf(
                    "nmap -sV 127.0.0.1",
                    "dig example.com +short",
                    "mtr -c 5 -r 1.1.1.1",
                    "iperf3 -v",
                    "python3",
                    "ansible --version",
                    "whois 8.8.8.8",
                    "openssl version"
                ).forEach { preset ->
                    Box(
                        modifier = Modifier
                            .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                            .clickable { onPresetClick(preset) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = preset.substringBefore(" "),
                            color = colors.textPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                OutlinedButton(
                    onClick = onDisconnect,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed),
                    border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Disconnect", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Embedded Terminal Viewport
            Box(modifier = Modifier.fillMaxSize()) {
                SlingerTerminalView(
                    session = uiState.activeSession,
                    onCopyText = { copied ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Termux Output", copied))
                    }
                )
            }
        }
    }
}

@Composable
private fun SetupCommandChip(
    step: String,
    cmd: String,
    context: Context,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .background(colors.surfaceGlass, RoundedCornerShape(4.dp))
            .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Text(
                text = "[$step]",
                color = colors.accentCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = cmd,
                color = colors.textPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Termux Command", cmd))
            },
            modifier = Modifier.height(24.dp).width(24.dp)
        ) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Command", tint = colors.accentCyan)
        }
    }
}

@Composable
private fun ModeBRunCommandView(
    uiState: TermuxBridgeUiState,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onUpdateForm: (String, String, String, Boolean) -> Unit,
    onExecute: () -> Unit,
    context: Context
) {
    var path by remember(uiState.commandPath) { mutableStateOf(uiState.commandPath) }
    var args by remember(uiState.commandArgs) { mutableStateOf(uiState.commandArgs) }
    var dir by remember(uiState.workDir) { mutableStateOf(uiState.workDir) }
    var inBackground by remember(uiState.runInBackground) { mutableStateOf(uiState.runInBackground) }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        // Permission Status Alert if Missing
        if (!uiState.environmentStatus.isRunCommandPermissionGranted) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "PERMISSION REQUIRED: com.termux.permission.RUN_COMMAND",
                        color = colors.accentAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Android 14+ requires you to explicitly allow Enterweb Slinger to run commands in Termux. Also ensure 'allow-external-apps = true' is set in ~/.termux/termux.properties.",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(intent)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentAmber),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp)
                    ) {
                        Text("Open App Permissions Settings", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Command Configuration Card
        OutlinedTextField(
            value = path,
            onValueChange = {
                path = it
                onUpdateForm(path, args, dir, inBackground)
            },
            label = { Text("Executable Binary Path", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = args,
            onValueChange = {
                args = it
                onUpdateForm(path, args, dir, inBackground)
            },
            label = { Text("Command Arguments", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = dir,
            onValueChange = {
                dir = it
                onUpdateForm(path, args, dir, inBackground)
            },
            label = { Text("Working Directory (Optional)", fontSize = 10.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Background Result Capture", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (inBackground) "Captures stdout/stderr via PendingIntent" else "Opens interactive terminal in Termux foreground",
                    color = colors.textSecondary,
                    fontSize = 10.sp
                )
            }
            Switch(
                checked = inBackground,
                onCheckedChange = {
                    inBackground = it
                    onUpdateForm(path, args, dir, inBackground)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.accentCyan,
                    checkedTrackColor = colors.surfaceGlassElevated
                )
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onExecute,
            enabled = !uiState.isExecutingCommand,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
            border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                if (uiState.isExecutingCommand) "Executing in Termux..." else "Dispatch RUN_COMMAND Intent",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        if (!uiState.statusMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = uiState.statusMessage,
                color = colors.accentCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Result Output Box
        uiState.lastCommandResult?.let { result ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "EXECUTION RESULT (Exit Code: ${result.exitCode}, Time: ${result.executionTimeMs}ms)",
                color = if (result.exitCode == 0) colors.accentEmerald else colors.accentRed,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (colors.isDark) Color(0xFF070B12) else colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                    .padding(10.dp)
            ) {
                Column {
                    if (result.stdout.isNotBlank()) {
                        Text(
                            text = result.stdout,
                            color = if (colors.isDark) Color(0xFFF8FAFC) else colors.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (result.stderr.isNotBlank()) {
                        Text(
                            text = result.stderr,
                            color = colors.accentRed,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    result.errorMessage?.let { errorMsg ->
                        Text(
                            text = errorMsg,
                            color = colors.accentAmber,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
