package `in`.enterweb.slinger.feature.operate.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel

@Composable
fun ServerAdminSnmpAuditScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = SNMP Switch Port Matrix, 1 = Windows Server (WinRM), 2 = Linux Server (SSH & systemd)

    // Shared connection inputs
    var hostInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf("161") }
    var userInput by remember { mutableStateOf("Administrator") }
    var passInput by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }

    // SNMP Specific
    var communityInput by remember { mutableStateOf("public") }
    var showSnmpSetDialog by remember { mutableStateOf(false) }
    var setOidInput by remember { mutableStateOf("1.3.6.1.2.1.2.2.1.7.1") }
    var setValueInput by remember { mutableStateOf("1") }
    var setSyntaxInput by remember { mutableStateOf("INTEGER") }

    // WinRM Specific
    var winRmUseHttps by remember { mutableStateOf(false) }
    var winRmSubSection by remember { mutableIntStateOf(0) } // 0 = Services, 1 = Event Logs
    var selectedEventLog by remember { mutableStateOf("System") }

    // Linux Specific
    var linuxSubSection by remember { mutableIntStateOf(0) } // 0 = Telemetry & Sockets, 1 = systemd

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
                    text = "OPR-10 & 11: SERVER ADMIN & SNMP AUDIT",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "SNMP4J Switch Port Matrix, WinRM WS-Man, systemd & Live Sockets",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = if (uiState.errorMessage != null) NocStatus.CRITICAL else if (uiState.switchPortMatrix.isNotEmpty() || uiState.windowsServices.isNotEmpty() || uiState.systemdUnits.isNotEmpty()) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                    label = if (uiState.errorMessage != null) "ERROR" else uiState.lastOperationStatus
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Main Navigation Tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val tabs = listOf(
                Triple(0, "SNMP Switch Matrix", Icons.Default.Router),
                Triple(1, "Windows (WinRM)", Icons.Default.Computer),
                Triple(2, "Linux (systemd)", Icons.Default.DeveloperBoard)
            )
            tabs.forEach { (idx, title, icon) ->
                OutlinedButton(
                    onClick = {
                        selectedTab = idx
                        portInput = when (idx) {
                            0 -> "161"
                            1 -> if (winRmUseHttps) "5986" else "5985"
                            else -> "22"
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selectedTab == idx) colors.surfaceGlassElevated else colors.surfaceGlass,
                        contentColor = if (selectedTab == idx) colors.accentCyan else colors.textSecondary
                    )
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(title, fontSize = 10.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Connection Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    label = { Text("Target Host / Switch IP", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.4f),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    )
                )

                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it },
                    label = { Text("Port", fontSize = 10.sp) },
                    modifier = Modifier.weight(0.6f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    )
                )

                if (selectedTab == 0) {
                    OutlinedTextField(
                        value = communityInput,
                        onValueChange = { communityInput = it },
                        label = { Text("Community", fontSize = 10.sp) },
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

            if (selectedTab != 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text("Username", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.borderHairline
                        )
                    )

                    OutlinedTextField(
                        value = passInput,
                        onValueChange = { passInput = it },
                        label = { Text("Password / Secret", fontSize = 10.sp) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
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

                    if (selectedTab == 1) {
                        Row(
                            modifier = Modifier.align(Alignment.CenterVertically),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("HTTPS", fontSize = 10.sp, color = colors.textSecondary, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.width(4.dp))
                            Switch(
                                checked = winRmUseHttps,
                                onCheckedChange = {
                                    winRmUseHttps = it
                                    portInput = if (it) "5986" else "5985"
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = colors.accentCyan)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Content Area by Tab
        when (selectedTab) {
            0 -> {
                // SNMP Switch Port Matrix & Actions Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val port = portInput.toIntOrNull() ?: 161
                                viewModel.auditSwitchPortMatrix(hostInput.trim(), port, communityInput.trim())
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Audit Switch Matrix", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }

                        OutlinedButton(
                            onClick = { showSnmpSetDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentAmber)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("SNMP SET", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    if (uiState.switchPortMatrix.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val csv = viewModel.exportSwitchPortMatrixCsv()
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Switch Port Matrix CSV", csv))
                                Toast.makeText(context, "Exported matrix to clipboard (CSV)", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Export CSV", tint = colors.accentEmerald)
                        }
                    }
                }
            }

            1 -> {
                // WinRM Section Sub-bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = winRmSubSection == 0,
                            onClick = { winRmSubSection = 0 },
                            label = { Text("Services", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                        )
                        FilterChip(
                            selected = winRmSubSection == 1,
                            onClick = { winRmSubSection = 1 },
                            label = { Text("Event Logs", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: if (winRmUseHttps) 5986 else 5985
                            if (winRmSubSection == 0) {
                                viewModel.queryWinRmServices(hostInput.trim(), port, userInput.trim(), passInput, winRmUseHttps)
                            } else {
                                viewModel.queryWinRmEventLogs(hostInput.trim(), port, userInput.trim(), passInput, selectedEventLog, 50, null, winRmUseHttps)
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (winRmSubSection == 0) "Query Services" else "Query Logs", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            2 -> {
                // Linux SSH Section Sub-bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = linuxSubSection == 0,
                            onClick = { linuxSubSection = 0 },
                            label = { Text("Telemetry & Sockets", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                        )
                        FilterChip(
                            selected = linuxSubSection == 1,
                            onClick = { linuxSubSection = 1 },
                            label = { Text("systemd Units", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.surfaceGlassElevated, selectedLabelColor = colors.accentCyan)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val port = portInput.toIntOrNull() ?: 22
                            if (linuxSubSection == 0) {
                                viewModel.queryLinuxTelemetry(hostInput.trim(), port, userInput.trim(), passInput.ifBlank { null })
                            } else {
                                viewModel.queryLinuxSystemd(hostInput.trim(), port, userInput.trim(), passInput.ifBlank { null })
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Query Linux", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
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

                when (selectedTab) {
                    0 -> {
                        // SNMP Switch Port Audit Matrix Table
                        Text(
                            text = "--- SNMP4J SWITCH PORT AUDIT MATRIX (${uiState.switchPortMatrix.size} PORTS) ---",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        if (uiState.switchPortMatrix.isEmpty()) {
                            Text(
                                text = "[*] Enter switch IP and community, then tap 'Audit Switch Matrix' to walk IF-MIB, Q-BRIDGE-MIB, and LLDP neighbors.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            uiState.switchPortMatrix.forEach { port ->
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
                                            text = "${port.portName.padEnd(14)} (${port.alias.ifBlank { "No Alias" }})",
                                            color = colors.textPrimary,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )

                                        NocStatusBadge(
                                            status = if (port.operStatus.contains("Up", ignoreCase = true)) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                            label = "OPER: ${port.operStatus} | ADMIN: ${port.adminStatus}"
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "Speed: ${port.speedMbps} Mbps | VLAN: ${port.vlanId} | PoE: ${port.poeWatts} W | Errors In: ${port.inErrors} / Out: ${port.outErrors}",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    if (!port.neighborDevice.isNullOrBlank()) {
                                        Text(
                                            text = "LLDP/CDP Neighbor: ${port.neighborDevice} [${port.neighborPort}]",
                                            color = colors.accentCyan,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // Windows (WinRM)
                        if (winRmSubSection == 0) {
                            Text(
                                text = "--- WINDOWS SERVICES (${uiState.windowsServices.size} SERVICES) ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            if (uiState.windowsServices.isEmpty()) {
                                Text(
                                    text = "[*] Query WinRM on port 5985/5986 to view and control Windows Services.",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            } else {
                                uiState.windowsServices.forEach { svc ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${svc.displayName} (${svc.name})",
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Status: ${svc.status} | Startup: ${svc.startType}",
                                                color = if (svc.status.equals("Running", ignoreCase = true)) colors.accentEmerald else colors.textSecondary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            val port = portInput.toIntOrNull() ?: if (winRmUseHttps) 5986 else 5985
                                            if (!svc.status.equals("Running", ignoreCase = true)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.controlWinRmService(hostInput.trim(), port, userInput.trim(), passInput, svc.name, "start", winRmUseHttps)
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                                                ) {
                                                    Text("Start", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.controlWinRmService(hostInput.trim(), port, userInput.trim(), passInput, svc.name, "stop", winRmUseHttps)
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed)
                                                ) {
                                                    Text("Stop", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.controlWinRmService(hostInput.trim(), port, userInput.trim(), passInput, svc.name, "restart", winRmUseHttps)
                                                },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                            ) {
                                                Text("Restart", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Event Logs
                            Text(
                                text = "--- WINDOWS EVENT LOGS: $selectedEventLog (${uiState.windowsEventLogs.size} ENTRIES) ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            if (uiState.windowsEventLogs.isEmpty()) {
                                Text(
                                    text = "[*] Query WinRM Event Logs to view System, Application, or Security audit entries.",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            } else {
                                uiState.windowsEventLogs.forEach { log ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                            .padding(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "[Event ${log.eventId}] ${log.providerName}",
                                                color = colors.textPrimary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${log.levelDisplayName} | ${log.timeCreated}",
                                                color = if (log.levelDisplayName.contains("Error", ignoreCase = true) || log.levelDisplayName.contains("Critical", ignoreCase = true)) colors.accentRed else colors.accentCyan,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = log.message,
                                            color = colors.textSecondary,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Linux Server
                        if (linuxSubSection == 0) {
                            val telem = uiState.linuxTelemetry
                            if (telem != null) {
                                Text(
                                    text = "--- LINUX SYSTEM TELEMETRY ---",
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Uptime: ${telem.uptime}", color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text("RAM: Used ${telem.memUsedMb} MB / Free ${telem.memFreeMb} MB (Total ${telem.memTotalMb} MB)", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text("Open File Handles (lsof count): ${telem.openFileHandlesCount}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("Disk Filesystems (df -h):", color = colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                telem.diskFilesystems.forEach { fs ->
                                    Text(fs, color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                            }

                            if (uiState.linuxSockets.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "--- LIVE SOCKET TABLE (${uiState.linuxSockets.size} SOCKETS) ---",
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                uiState.linuxSockets.forEach { sock ->
                                    Text(
                                        text = "${sock.protocol.padEnd(5)} ${sock.localAddress}:${sock.localPort} -> ${sock.peerAddress}:${sock.peerPort} [${sock.state}] ${sock.processName ?: "-"} (PID: ${sock.pid ?: "-"})",
                                        color = colors.textSecondary,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            if (telem == null && uiState.linuxSockets.isEmpty()) {
                                Text(
                                    text = "[*] Connect via SSH to query live Linux telemetry (uptime, RAM, disk, lsof) and ss -tulnp socket table.",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        } else {
                            // systemd
                            Text(
                                text = "--- SYSTEMD SERVICE UNITS (${uiState.systemdUnits.size} UNITS) ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            if (uiState.systemdUnits.isEmpty()) {
                                Text(
                                    text = "[*] Query systemd service units to view and trigger Start/Stop/Restart/Reload operations.",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            } else {
                                uiState.systemdUnits.forEach { unit ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = unit.unitName,
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Active: ${unit.activeState} (${unit.subState}) | ${unit.description}",
                                                color = if (unit.activeState.equals("active", ignoreCase = true)) colors.accentEmerald else colors.textSecondary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            val port = portInput.toIntOrNull() ?: 22
                                            if (!unit.activeState.equals("active", ignoreCase = true)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.controlLinuxSystemd(hostInput.trim(), port, userInput.trim(), passInput.ifBlank { null }, unit.unitName, "start")
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                                                ) {
                                                    Text("Start", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = {
                                                        viewModel.controlLinuxSystemd(hostInput.trim(), port, userInput.trim(), passInput.ifBlank { null }, unit.unitName, "stop")
                                                    },
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentRed)
                                                ) {
                                                    Text("Stop", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                                }
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.controlLinuxSystemd(hostInput.trim(), port, userInput.trim(), passInput.ifBlank { null }, unit.unitName, "restart")
                                                },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                            ) {
                                                Text("Restart", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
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

    // SNMP SET Dialog
    if (showSnmpSetDialog) {
        AlertDialog(
            onDismissRequest = { showSnmpSetDialog = false },
            title = {
                Text(
                    text = "SNMP SET (Biometric Gate)",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Mutates an SNMP MIB variable on the target switch/workstation via authenticated SNMPv1/v2c/v3 SET request.",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = setOidInput,
                        onValueChange = { setOidInput = it },
                        label = { Text("Target OID", fontSize = 10.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = setValueInput,
                        onValueChange = { setValueInput = it },
                        label = { Text("Value to SET", fontSize = 10.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = setSyntaxInput,
                        onValueChange = { setSyntaxInput = it },
                        label = { Text("Syntax (INTEGER / OCTET_STRING / IP / OID)", fontSize = 10.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        val port = portInput.toIntOrNull() ?: 161
                        viewModel.setSnmpVariable(
                            host = hostInput.trim(),
                            port = port,
                            oid = setOidInput.trim(),
                            value = setValueInput.trim(),
                            syntax = setSyntaxInput.trim(),
                            community = communityInput.trim()
                        )
                        showSnmpSetDialog = false
                    },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.accentEmerald.copy(alpha = 0.2f),
                        contentColor = colors.accentEmerald
                    )
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("SET Variable", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSnmpSetDialog = false }) {
                    Text("Cancel", fontFamily = FontFamily.Monospace)
                }
            }
        )
    }
}
