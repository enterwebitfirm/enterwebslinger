package `in`.enterweb.slinger.feature.operate.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Usb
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.LocalNetworkPermissionStatus
import `in`.enterweb.slinger.feature.operate.OperateViewModel

@Composable
fun TerminalSerialConsoleScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel(),
) {
    val colors = LocalSlingerGlassColors.current
    val uiState by viewModel.uiState.collectAsState()
    val activeSessions by viewModel.activeSessions.collectAsState()
    val context = LocalContext.current

    var hostInput by remember { mutableStateOf("router.local") }
    var userInput by remember { mutableStateOf("admin") }
    var passwordInput by remember { mutableStateOf("") }
    var commandInput by remember { mutableStateOf("show ip interface brief") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = SSH/Telnet, 1 = USB-OTG Serial

    var jumpHostInput by remember { mutableStateOf("") }
    var jumpUserInput by remember { mutableStateOf("admin") }
    var jumpPassInput by remember { mutableStateOf("") }

    var fwdLocalPort by remember { mutableStateOf("8080") }
    var fwdTargetHost by remember { mutableStateOf("192.168.1.1") }
    var fwdTargetPort by remember { mutableStateOf("80") }
    var fwdSocksPort by remember { mutableStateOf("1080") }

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.checkPermissionOnResume()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(16.dp),
    ) {
        // Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "OPR-01 & OPR-02: TERMINAL & USB SERIAL CONSOLE",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "SSHv2 PTY, RFC 854 Telnet & Hardware USB-OTG FTDI/CH340/CP210x",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                IconButton(onClick = { viewModel.clearTerminal() }) {
                    Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear Terminal", tint = colors.textSecondary)
                }
                NocStatusBadge(
                    status = if (uiState.isTerminalConnected || activeSessions.isNotEmpty()) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                    label = if (uiState.isTerminalConnected) "LIVE SESSION" else if (activeSessions.isNotEmpty()) "${activeSessions.size} SESSION ACTIVE" else "READY",
                )
            }
        }

        LocalNetworkPermissionBanner(
            status = uiState.permissionStatus,
            onRequestPermission = {
                permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray())
            },
            onCheckPermissionOnResume = { viewModel.checkPermissionOnResume() }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Tab Selector (SSH vs USB-OTG Serial)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { selectedTab = 0 },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (selectedTab == 0) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (selectedTab == 0) colors.accentCyan else colors.textSecondary,
                ),
                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "SSHv2 & Telnet",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    selectedTab = 1
                    viewModel.enumerateUsbSerial(context)
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (selectedTab == 1) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (selectedTab == 1) colors.accentCyan else colors.textSecondary,
                ),
                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "USB-OTG Serial",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            OutlinedButton(
                onClick = { selectedTab = 2 },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (selectedTab == 2) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (selectedTab == 2) colors.accentCyan else colors.textSecondary,
                ),
                border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Local Shell",
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
            // SSHv2 Connection Controls
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text("Host / IP", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline,
                    ),
                )
                OutlinedTextField(
                    value = userInput,
                    onValueChange = { userInput = it },
                    label = { Text("User", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // ProxyJump / Jump Host Bastion Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = jumpHostInput,
                    onValueChange = { jumpHostInput = it },
                    label = { Text("Jump Host (ProxyJump)", fontSize = 10.sp) },
                    placeholder = { Text("bastion.corp.net", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline,
                    ),
                )
                OutlinedTextField(
                    value = jumpUserInput,
                    onValueChange = { jumpUserInput = it },
                    label = { Text("Bastion User", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!uiState.isTerminalConnected) {
                    OutlinedButton(
                        onClick = {
                            viewModel.connectSshInteractive(
                                hostInput, 22, userInput, passwordInput.ifBlank { null },
                                isDarkTheme = colors.isDark
                            )
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Terminal, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Connect SSH", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }

                    OutlinedButton(
                        onClick = { viewModel.connectTelnetInteractive(hostInput, 23, isDarkTheme = colors.isDark) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Connect Telnet", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.disconnectTerminal() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Disconnect", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.startLocalPortForwarding(
                                fwdLocalPort.toIntOrNull() ?: 8080,
                                fwdTargetHost,
                                fwdTargetPort.toIntOrNull() ?: 80
                            )
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("-L Forward", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }

                    OutlinedButton(
                        onClick = {
                            viewModel.startSocks5Proxy(fwdSocksPort.toIntOrNull() ?: 1080)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("-D SOCKS5", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Command / Interactive Input Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    label = { Text(if (uiState.isTerminalConnected) "Type interactive input & press Send" else "Command / Macro", fontSize = 10.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank()) {
                                if (uiState.isTerminalConnected) {
                                    viewModel.sendTerminalInput(commandInput)
                                } else {
                                    viewModel.executeOneShotCiscoCommand(hostInput, userInput, passwordInput.ifBlank { null }, commandInput)
                                }
                                commandInput = ""
                            }
                        }
                    ),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline,
                    ),
                )

                OutlinedButton(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            if (uiState.isTerminalConnected) {
                                viewModel.sendTerminalInput(commandInput)
                            } else {
                                viewModel.executeOneShotCiscoCommand(hostInput, userInput, passwordInput.ifBlank { null }, commandInput)
                            }
                            commandInput = ""
                        }
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                    border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                ) {
                    Icon(if (uiState.isTerminalConnected) Icons.Default.Send else Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (uiState.isTerminalConnected) "Send" else "Exec", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        } else if (selectedTab == 1) {
            // USB-OTG Controls & ROMMON BREAK
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { viewModel.enumerateUsbSerial(context) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan),
                    border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Scan USB", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }

                if (uiState.usbDevices.isNotEmpty() && !uiState.isTerminalConnected) {
                    OutlinedButton(
                        onClick = { viewModel.connectUsbSerialInteractive(context, uiState.usbDevices.first().deviceId, 9600, isDarkTheme = colors.isDark) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                    ) {
                        Icon(Icons.Default.Usb, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open Port", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                } else if (uiState.isTerminalConnected) {
                    OutlinedButton(
                        onClick = { viewModel.disconnectTerminal() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Close Port", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.sendSpecialKey("BREAK") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed),
                    border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("ROMMON BREAK", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }

            if (uiState.usbDevices.isNotEmpty()) {
                Text(
                    text = "Detected ${uiState.usbDevices.size} USB-Serial Driver(s): " +
                        uiState.usbDevices.joinToString { "${it.driverName} (Ports: ${it.portCount})" },
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        } else {
            // Local Android Shell (/system/bin/sh)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (uiState.localTerminalSession == null) {
                    OutlinedButton(
                        onClick = { viewModel.connectLocalShell(isDarkTheme = colors.isDark) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Terminal, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start Local Android Shell (/system/bin/sh)", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.disconnectTerminal() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed),
                        border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Exit Local Shell", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Extra-Key Bar (Ctrl, Esc, Tab, Arrows, Break) - Clickable & Dispatches to IO
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("ESC", "TAB", "CTRL-C", "CTRL-Z", "↑", "↓", "←", "→", "BREAK").forEach { key ->
                val arrowSpec = when (key) {
                    "↑" -> Icons.Default.KeyboardArrowUp to "Arrow Up"
                    "↓" -> Icons.Default.KeyboardArrowDown to "Arrow Down"
                    "←" -> Icons.AutoMirrored.Filled.KeyboardArrowLeft to "Arrow Left"
                    "→" -> Icons.AutoMirrored.Filled.KeyboardArrowRight to "Arrow Right"
                    else -> null
                }
                Box(
                    modifier = Modifier
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                        .clickable { viewModel.sendSpecialKey(key) }
                        .padding(horizontal = if (arrowSpec != null) 8.dp else 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (arrowSpec != null) {
                        Icon(
                            imageVector = arrowSpec.first,
                            contentDescription = arrowSpec.second,
                            tint = colors.accentCyan,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Text(
                            text = key,
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Terminal Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(if (colors.isDark) Color(0xFF070B12) else Color(0xFF0F172A), RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(if (uiState.localTerminalSession != null) 2.dp else 12.dp),
        ) {
            if (uiState.localTerminalSession != null) {
                `in`.enterweb.slinger.feature.operate.terminal.compose.SlingerTerminalView(
                    session = uiState.localTerminalSession
                )
            } else {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = uiState.terminalOutput.ifEmpty { "[*] Terminal idle. Connect via SSHv2/Telnet, attach USB-OTG Serial adapter, or launch Local Shell to begin." },
                        color = Color(0xFFF8FAFC),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp,
                    )

                    if (uiState.ciscoInterfaces.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "--- CISCO PARSED INTERFACES (${uiState.ciscoInterfaces.size}) ---",
                            color = Color(0xFF00E5FF),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                        uiState.ciscoInterfaces.forEach { iface ->
                            Text(
                                text = "${iface.interfaceName.padEnd(20)} ${iface.ipAddress.padEnd(16)} Status: ${iface.status}/${iface.protocol}",
                                color = Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        }
    }
}
