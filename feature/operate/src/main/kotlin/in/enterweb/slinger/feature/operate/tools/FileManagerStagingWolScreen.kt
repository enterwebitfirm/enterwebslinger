package `in`.enterweb.slinger.feature.operate.tools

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel
import `in`.enterweb.slinger.feature.operate.engine.TransferStatus

@Composable
fun FileManagerStagingWolScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current

    var selectedSection by remember { mutableIntStateOf(0) } // 0 = File Manager, 1 = Staging Servers, 2 = Wake-on-LAN, 3 = Transfer Queue

    // File Manager State
    val protocols = listOf("SFTP", "SMB", "FTP", "FTPS", "WEBDAV", "LOCAL")
    var selectedProtocol by remember { mutableStateOf("SFTP") }
    var protocolMenuExpanded by remember { mutableStateOf(false) }
    var hostInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf("22") }
    var userInput by remember { mutableStateOf("admin") }
    var passInput by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }
    var shareInput by remember { mutableStateOf("") }
    var pathInput by remember { mutableStateOf("/") }

    // WoL State
    var macInput by remember { mutableStateOf("") }
    var broadcastIpInput by remember { mutableStateOf("255.255.255.255") }
    var wolPortInput by remember { mutableStateOf("9") }

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.checkPermissionOnResume()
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
                    text = "OPR-06, 07 & 08: FILE MANAGER & STAGING",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "SFTP, SMB2/3, FTP/S, WebDAV, SAF, Staging Servers & WoL",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = if (uiState.errorMessage != null) NocStatus.CRITICAL else if (uiState.activeTransfers.any { it.status == TransferStatus.IN_PROGRESS }) NocStatus.WARNING else NocStatus.HEALTHY,
                    label = if (uiState.errorMessage != null) "ERROR" else uiState.lastOperationStatus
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

        // Navigation Tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val tabs = listOf(
                Triple(0, "Files", Icons.Default.Folder),
                Triple(1, "Staging", Icons.Default.Storage),
                Triple(2, "WoL", Icons.Default.PowerSettingsNew),
                Triple(3, "Queue (${uiState.activeTransfers.size})", Icons.Default.Sync)
            )
            tabs.forEach { (idx, title, icon) ->
                OutlinedButton(
                    onClick = { selectedSection = idx },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selectedSection == idx) colors.surfaceGlassElevated else colors.surfaceGlass,
                        contentColor = if (selectedSection == idx) colors.accentCyan else colors.textSecondary
                    ),
                    border = ButtonDefaults.outlinedButtonBorder.copy(width = 1.dp)
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(title, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Main Input / Controls Area
        when (selectedSection) {
            0 -> {
                // Section 0: File Manager Controls
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Protocol Dropdown
                        Box(modifier = Modifier.weight(0.9f)) {
                            OutlinedButton(
                                onClick = { protocolMenuExpanded = true },
                                modifier = Modifier.fillMaxWidth().height(56.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.surfaceGlassElevated,
                                    contentColor = colors.accentCyan
                                ),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(selectedProtocol, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            }
                            DropdownMenu(
                                expanded = protocolMenuExpanded,
                                onDismissRequest = { protocolMenuExpanded = false }
                            ) {
                                protocols.forEach { proto ->
                                    DropdownMenuItem(
                                        text = { Text(proto, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                                        onClick = {
                                            selectedProtocol = proto
                                            protocolMenuExpanded = false
                                            portInput = when (proto) {
                                                "SFTP" -> "22"
                                                "SMB" -> "445"
                                                "FTP" -> "21"
                                                "FTPS" -> "990"
                                                "WEBDAV" -> "443"
                                                else -> "0"
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        // Host
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("Host / IP", fontSize = 10.sp) },
                            modifier = Modifier.weight(1.3f),
                            singleLine = true,
                            enabled = selectedProtocol != "LOCAL",
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )

                        // Port
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it },
                            label = { Text("Port", fontSize = 10.sp) },
                            modifier = Modifier.weight(0.6f),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            enabled = selectedProtocol != "LOCAL",
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // User
                        OutlinedTextField(
                            value = userInput,
                            onValueChange = { userInput = it },
                            label = { Text("Username", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            enabled = selectedProtocol != "LOCAL",
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )

                        // Password (with toggle)
                        OutlinedTextField(
                            value = passInput,
                            onValueChange = { passInput = it },
                            label = { Text("Password / Key", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            enabled = selectedProtocol != "LOCAL",
                            visualTransformation = if (passVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { passVisible = !passVisible }) {
                                    Icon(
                                        imageVector = if (passVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Toggle password",
                                        tint = colors.textSecondary
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )

                        if (selectedProtocol == "SMB") {
                            OutlinedTextField(
                                value = shareInput,
                                onValueChange = { shareInput = it },
                                label = { Text("Share", fontSize = 10.sp) },
                                modifier = Modifier.weight(0.8f),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary,
                                    focusedBorderColor = colors.accentCyan,
                                    unfocusedBorderColor = colors.borderHairline
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = pathInput,
                            onValueChange = { pathInput = it },
                            label = { Text("Remote / Local Path", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )

                        OutlinedButton(
                            onClick = {
                                val port = portInput.toIntOrNull() ?: 22
                                viewModel.browseDirectory(
                                    protocol = selectedProtocol,
                                    host = hostInput.trim(),
                                    port = port,
                                    user = userInput.trim(),
                                    pass = passInput,
                                    path = pathInput.trim(),
                                    shareName = shareInput.trim(),
                                    useFtps = selectedProtocol == "FTPS"
                                )
                            },
                            modifier = Modifier.align(Alignment.CenterVertically),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Browse", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            1 -> {
                // Section 1: Pocket Staging Servers & GAP-04: ZTP Quick-Deploy Command Generator
                val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
                var ztpFileName by remember { mutableStateOf("bootstrap.cfg") }
                var ztpHostIp by remember { mutableStateOf("192.168.1.100") }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "POCKET STAGING SERVERS (Unprivileged Ports)",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val isTftpOn = uiState.runningStagingServers.contains("tftp-6969")
                        OutlinedButton(
                            onClick = { viewModel.toggleTftpServer(6969) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isTftpOn) colors.accentEmerald.copy(alpha = 0.2f) else colors.surfaceGlass,
                                contentColor = if (isTftpOn) colors.accentEmerald else colors.textSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isTftpOn) "TFTP: ON" else "TFTP: 6969", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }

                        val isFtpOn = uiState.runningStagingServers.contains("ftp-2121")
                        OutlinedButton(
                            onClick = { viewModel.toggleFtpServer(2121) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isFtpOn) colors.accentEmerald.copy(alpha = 0.2f) else colors.surfaceGlass,
                                contentColor = if (isFtpOn) colors.accentEmerald else colors.textSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isFtpOn) "FTP: ON" else "FTP: 2121", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }

                        val isHttpOn = uiState.runningStagingServers.contains("http-8080")
                        OutlinedButton(
                            onClick = { viewModel.toggleHttpServer(8080) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isHttpOn) colors.accentEmerald.copy(alpha = 0.2f) else colors.surfaceGlass,
                                contentColor = if (isHttpOn) colors.accentEmerald else colors.textSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isHttpOn) "HTTP: ON" else "HTTP: 8080", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }

                        val isDhcpOn = uiState.runningStagingServers.contains("dhcp-1067")
                        OutlinedButton(
                            onClick = { viewModel.toggleDhcpServer(1067) },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (isDhcpOn) colors.accentEmerald.copy(alpha = 0.2f) else colors.surfaceGlass,
                                contentColor = if (isDhcpOn) colors.accentEmerald else colors.textSecondary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isDhcpOn) "DHCP: ON" else "DHCP: 1067", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // GAP-04: ZTP Quick-Deploy Command Generator Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "GAP-04: ZTP QUICK-DEPLOY TRANSFER COMMANDS",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = ztpHostIp,
                                onValueChange = { ztpHostIp = it },
                                label = { Text("Phone Local IP", fontSize = 9.sp) },
                                modifier = Modifier.weight(1.2f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = ztpFileName,
                                onValueChange = { ztpFileName = it },
                                label = { Text("Target File", fontSize = 9.sp) },
                                modifier = Modifier.weight(1.8f),
                                singleLine = true
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val commands = listOf(
                            "Cisco IOS (TFTP)" to "copy tftp://$ztpHostIp:6969/$ztpFileName flash:$ztpFileName",
                            "MikroTik (HTTP)" to "/tool fetch url=\"http://$ztpHostIp:8080/$ztpFileName\" mode=http dst-path=$ztpFileName",
                            "Linux / Junos (cURL)" to "curl -O http://$ztpHostIp:8080/$ztpFileName",
                            "Windows (PowerShell)" to "Invoke-WebRequest -Uri \"http://$ztpHostIp:8080/$ztpFileName\" -OutFile \"$ztpFileName\""
                        )

                        commands.forEach { (label, cmd) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                                    .background(colors.surfaceGlass, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = label, color = colors.accentCyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    Text(text = cmd, color = colors.textPrimary, fontSize = 9.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                                }
                                IconButton(
                                    onClick = { clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(cmd)) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = "Copy command",
                                        tint = colors.accentEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // Section 2: Wake-on-LAN Controls
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = macInput,
                            onValueChange = { macInput = it },
                            label = { Text("Target MAC (AA:BB:CC:DD:EE:FF)", fontSize = 10.sp) },
                            modifier = Modifier.weight(1.5f),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )

                        OutlinedTextField(
                            value = wolPortInput,
                            onValueChange = { wolPortInput = it },
                            label = { Text("Port", fontSize = 10.sp) },
                            modifier = Modifier.weight(0.5f),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = broadcastIpInput,
                            onValueChange = { broadcastIpInput = it },
                            label = { Text("Broadcast / Subnet IP", fontSize = 10.sp) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary,
                                focusedBorderColor = colors.accentCyan,
                                unfocusedBorderColor = colors.borderHairline
                            )
                        )

                        OutlinedButton(
                            onClick = {
                                val port = wolPortInput.toIntOrNull() ?: 9
                                viewModel.dispatchWakeOnLan(macInput.trim(), broadcastIpInput.trim(), port)
                            },
                            modifier = Modifier.align(Alignment.CenterVertically),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Send Magic Packet", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            3 -> {
                // Section 3: Resumable Transfer Queue Title
                Text(
                    text = "RESUMABLE DATA-SYNC FOREGROUND TRANSFER QUEUE",
                    color = colors.accentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Results Viewport Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (uiState.errorMessage != null) {
                    Text(
                        text = "[!] ${uiState.errorMessage}",
                        color = colors.accentRed,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                when (selectedSection) {
                    0 -> {
                        // Directory Listing
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "--- DIRECTORY: $pathInput (${uiState.fileEntries.size} ITEMS) ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            if (pathInput != "/" && pathInput.contains("/")) {
                                TextButton(
                                    onClick = {
                                        val parent = pathInput.substringBeforeLast('/', "").ifBlank { "/" }
                                        pathInput = parent
                                        val port = portInput.toIntOrNull() ?: 22
                                        viewModel.browseDirectory(
                                            protocol = selectedProtocol,
                                            host = hostInput.trim(),
                                            port = port,
                                            user = userInput.trim(),
                                            pass = passInput,
                                            path = parent,
                                            shareName = shareInput.trim(),
                                            useFtps = selectedProtocol == "FTPS"
                                        )
                                    }
                                ) {
                                    Text(".. (Up)", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        if (uiState.fileEntries.isEmpty()) {
                            Text(
                                text = "[*] No directory loaded. Enter connection details and tap Browse to navigate shares.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            uiState.fileEntries.forEach { file ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                if (file.isDirectory) {
                                                    val newPath = if (pathInput.endsWith("/")) "$pathInput${file.name}" else "$pathInput/${file.name}"
                                                    pathInput = newPath
                                                    val port = portInput.toIntOrNull() ?: 22
                                                    viewModel.browseDirectory(
                                                        protocol = selectedProtocol,
                                                        host = hostInput.trim(),
                                                        port = port,
                                                        user = userInput.trim(),
                                                        pass = passInput,
                                                        path = newPath,
                                                        shareName = shareInput.trim(),
                                                        useFtps = selectedProtocol == "FTPS"
                                                    )
                                                }
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (file.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                                            contentDescription = null,
                                            tint = if (file.isDirectory) colors.accentCyan else colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Text(
                                                text = file.name,
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = if (file.isDirectory) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Text(
                                                text = "${file.sizeBytes} B | ${file.protocol}",
                                                color = colors.textSecondary,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    // Action buttons per file
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (!file.isDirectory) {
                                            // Edit Button
                                            IconButton(
                                                onClick = {
                                                    val port = portInput.toIntOrNull() ?: 22
                                                    viewModel.openTextEditor(
                                                        protocol = selectedProtocol,
                                                        host = hostInput.trim(),
                                                        port = port,
                                                        user = userInput.trim(),
                                                        pass = passInput,
                                                        path = file.path,
                                                        shareName = shareInput.trim()
                                                    )
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = colors.accentCyan, modifier = Modifier.size(14.dp))
                                            }
                                        }

                                        // Delete Button (Biometric-gated in VM)
                                        IconButton(
                                            onClick = {
                                                val port = portInput.toIntOrNull() ?: 22
                                                viewModel.deleteFile(
                                                    protocol = selectedProtocol,
                                                    host = hostInput.trim(),
                                                    port = port,
                                                    user = userInput.trim(),
                                                    pass = passInput,
                                                    path = file.path,
                                                    isDir = file.isDirectory,
                                                    shareName = shareInput.trim()
                                                )
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.accentRed, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // Staging Logs
                        Text(
                            text = "--- POCKET STAGING SERVERS LOGS ---",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        if (uiState.stagingLogs.isEmpty()) {
                            Text(
                                text = "[*] Staging servers idle. TFTP (6969), FTP (2121), HTTP (8080), and DHCP (1067) listeners active.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            uiState.stagingLogs.forEach { log ->
                                Text(
                                    text = "[${log.serverType}] ${log.clientIp} : ${log.message}",
                                    color = colors.accentEmerald,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    2 -> {
                        // Wake on LAN
                        Text(
                            text = "--- WAKE-ON-LAN (WOL) MAGIC PACKET GENERATOR ---",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Dispatches standard 102-byte UDP magic packets (6x 0xFF + 16x MAC) to UDP port 7/9 across broadcast domain.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        val packetValidation = remember(macInput) {
                            if (macInput.isNotBlank()) {
                                runCatching { viewModel.generateWol(macInput.trim()) }
                            } else null
                        }

                        if (packetValidation != null) {
                            if (packetValidation.isSuccess) {
                                val packet = packetValidation.getOrThrow()
                                Text(
                                    text = "[+] Valid Magic Packet generated (${packet.size} bytes). Ready to dispatch.",
                                    color = colors.accentEmerald,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            } else {
                                Text(
                                    text = "[!] MAC Validation Failed: ${packetValidation.exceptionOrNull()?.message}",
                                    color = colors.accentRed,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    3 -> {
                        // Resumable Queue
                        if (uiState.activeTransfers.isEmpty()) {
                            Text(
                                text = "[*] No active file transfers in queue. Upload or download files via SFTP/SMB/FTP/WebDAV.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            uiState.activeTransfers.forEach { transfer ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                        .padding(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${transfer.sourcePath} -> ${transfer.destPath}",
                                            color = colors.textPrimary,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        NocStatusBadge(
                                            status = when (transfer.status) {
                                                TransferStatus.COMPLETED -> NocStatus.HEALTHY
                                                TransferStatus.FAILED -> NocStatus.CRITICAL
                                                TransferStatus.CANCELLED -> NocStatus.NEUTRAL
                                                else -> NocStatus.WARNING
                                            },
                                            label = transfer.status.name
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    val progress = if (transfer.totalBytes > 0) {
                                        (transfer.transferredBytes.toFloat() / transfer.totalBytes).coerceIn(0f, 1f)
                                    } else 0f

                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth().height(4.dp),
                                        color = colors.accentCyan,
                                        trackColor = colors.borderHairline
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${transfer.transferredBytes / 1024} KB / ${transfer.totalBytes / 1024} KB (${(progress * 100).toInt()}%) | ${transfer.speedBps / 1024} KB/s",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )

                                        if (transfer.status == TransferStatus.IN_PROGRESS || transfer.status == TransferStatus.QUEUED) {
                                            TextButton(onClick = { viewModel.cancelFileTransfer(transfer.id) }) {
                                                Text("Cancel", color = colors.accentRed, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Built-in Config / Text Editor Dialog
    val editingText = uiState.editingFileContent
    val editingPath = uiState.editingFilePath
    if (editingText != null && editingPath != null) {
        var currentText by remember(editingText) { mutableStateOf(editingText) }

        Dialog(onDismissRequest = { viewModel.closeTextEditor() }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 400.dp, max = 650.dp)
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "BUILT-IN CONFIG / TEXT EDITOR",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$selectedProtocol : $editingPath",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        IconButton(onClick = { viewModel.closeTextEditor() }) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = currentText,
                        onValueChange = { currentText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = colors.textPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.borderHairline,
                            focusedContainerColor = colors.surfaceGlass.copy(alpha = 0.5f),
                            unfocusedContainerColor = colors.surfaceGlass.copy(alpha = 0.5f)
                        )
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.closeTextEditor() },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary)
                        ) {
                            Text("Discard", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        OutlinedButton(
                            onClick = {
                                val port = portInput.toIntOrNull() ?: 22
                                viewModel.saveTextEditor(
                                    protocol = selectedProtocol,
                                    host = hostInput.trim(),
                                    port = port,
                                    user = userInput.trim(),
                                    pass = passInput,
                                    path = editingPath,
                                    content = currentText,
                                    shareName = shareInput.trim()
                                )
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.accentEmerald.copy(alpha = 0.2f),
                                contentColor = colors.accentEmerald
                            )
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save (Biometric Gate)", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}
