package `in`.enterweb.slinger.feature.operate.tools

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel

@Composable
fun RouterOsRemoteDesktopScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = RouterOS & MNDP, 1 = VNC, 2 = RDP
    var routerOsSubTab by remember { mutableIntStateOf(0) } // 0 = Resources & Ifaces, 1 = IP & Routes, 2 = DHCP & Wi-Fi, 3 = BGP & Firewall

    var hostInput by remember { mutableStateOf("") }
    var portInput by remember { mutableStateOf("8728") }
    var userInput by remember { mutableStateOf("admin") }
    var passInput by remember { mutableStateOf("") }
    var passVisible by remember { mutableStateOf(false) }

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
                    text = "OPR-04 & 05: MIKROTIK ROUTEROS & REMOTE DESKTOP",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "RouterOS Binary/REST API, UDP 5678 MNDP discovery, VNC & RDP 3389",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            NocStatusBadge(
                status = if (uiState.routerOsResources != null || uiState.vncServerInfo != null || uiState.rdpFrameUpdate?.sessionStatus?.contains("CONNECTED", ignoreCase = true) == true) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                label = if (uiState.routerOsResources != null) "ROUTEROS ACTIVE" else "IDLE"
            )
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
                Triple(0, "RouterOS & MNDP", Icons.Default.Router),
                Triple(1, "VNC (5900)", Icons.Default.Computer),
                Triple(2, "RDP (3389)", Icons.Default.Computer)
            )
            tabs.forEach { (idx, title, icon) ->
                OutlinedButton(
                    onClick = {
                        selectedTab = idx
                        portInput = when (idx) {
                            0 -> "8728"
                            1 -> "5900"
                            else -> "3389"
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
                    label = { Text("Target Host / IP", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.3f),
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
                    modifier = Modifier.weight(0.7f),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    )
                )

                OutlinedTextField(
                    value = userInput,
                    onValueChange = { userInput = it },
                    label = { Text("User", fontSize = 10.sp) },
                    modifier = Modifier.weight(0.9f),
                    singleLine = true,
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
                OutlinedTextField(
                    value = passInput,
                    onValueChange = { passInput = it },
                    label = { Text("Password", fontSize = 10.sp) },
                    modifier = Modifier.weight(1.2f),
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

                OutlinedButton(
                    onClick = {
                        val port = portInput.toIntOrNull() ?: if (selectedTab == 0) 8728 else if (selectedTab == 1) 5900 else 3389
                        if (selectedTab == 0) {
                            viewModel.queryRouterOsFull(hostInput.trim(), port, userInput.trim(), passInput)
                        } else if (selectedTab == 1) {
                            viewModel.connectVnc(hostInput.trim(), port, passInput.ifBlank { null })
                        } else {
                            viewModel.connectRdp(
                                `in`.enterweb.slinger.core.network.rdp.RdpSessionConfig(
                                    host = hostInput.trim().ifBlank { "192.168.1.10" },
                                    port = port,
                                    username = userInput.trim().ifBlank { "Administrator" },
                                    password = passInput
                                )
                            )
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterVertically),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (selectedTab == 0) "Connect API" else if (selectedTab == 1) "Connect VNC" else "Connect RDP",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (selectedTab == 0) {
                    OutlinedButton(
                        onClick = { viewModel.listenMndpNeighbors() },
                        modifier = Modifier.align(Alignment.CenterVertically),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
                    ) {
                        Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Listen MNDP", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tab Specific Sub-bars
        if (selectedTab == 0 && uiState.routerOsResources != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val subTabs = listOf("Resources & Ifaces", "IP & Routes", "DHCP & Wi-Fi", "BGP & Firewall")
                subTabs.forEachIndexed { idx, title ->
                    FilterChip(
                        selected = routerOsSubTab == idx,
                        onClick = { routerOsSubTab = idx },
                        label = { Text(title, fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.surfaceGlassElevated,
                            selectedLabelColor = colors.accentCyan
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Viewport Box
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
                        // RouterOS & MNDP Console
                        // MNDP Neighbors Card (if discovered)
                        if (uiState.mndpNeighbors.isNotEmpty()) {
                            Text(
                                text = "--- MNDP DISCOVERED MIKROTIK NEIGHBORS (${uiState.mndpNeighbors.size}) ---",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            uiState.mndpNeighbors.forEach { mndp ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .background(colors.surfaceGlass.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${mndp.identity} [${mndp.platform}]",
                                            color = colors.textPrimary,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "IP: ${mndp.ipAddress ?: "No IP"} | MAC: ${mndp.macAddress} | v${mndp.version} on ${mndp.interfaceName}",
                                            color = colors.textSecondary,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            mndp.ipAddress?.let { ip ->
                                                hostInput = ip
                                                viewModel.queryRouterOsFull(ip, 8728, userInput.trim(), passInput)
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                    ) {
                                        Text("1-Tap Connect", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // RouterOS Live Telemetry
                        val res = uiState.routerOsResources
                        if (res != null) {
                            when (routerOsSubTab) {
                                0 -> {
                                    // Resources & Interfaces
                                    Text(
                                        text = "--- ROUTEROS SYSTEM RESOURCES ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Board: ${res.boardName} (${res.architecture}) | RouterOS: ${res.version} | Uptime: ${res.uptime}",
                                        color = colors.textPrimary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "CPU Load: ${res.cpuLoad}% (${res.cpuCount} cores) | RAM: Free ${res.freeMemoryBytes / 1048576} MB / Total ${res.totalMemoryBytes / 1048576} MB",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "--- INTERFACES (${uiState.routerOsInterfaces.size}) ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    uiState.routerOsInterfaces.forEach { iface ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp)
                                                .background(colors.surfaceGlass.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${iface.name.padEnd(14)} [${iface.type}]",
                                                color = colors.textPrimary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "MAC: ${iface.macAddress} | RX: ${iface.rxBps / 1024} KB/s / TX: ${iface.txBps / 1024} KB/s | " + if (iface.running) "RUNNING" else "DOWN",
                                                color = if (iface.running) colors.accentEmerald else colors.textSecondary,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }

                                1 -> {
                                    // IP Addresses & Routes
                                    Text(
                                        text = "--- IP ADDRESSES (${uiState.routerOsIpAddresses.size}) ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    uiState.routerOsIpAddresses.forEach { ip ->
                                        Text(
                                            text = "${ip.address.padEnd(20)} Net: ${ip.network.padEnd(16)} on ${ip.iface}",
                                            color = colors.textPrimary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "--- IP ROUTING TABLE (${uiState.routerOsRoutes.size}) ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    uiState.routerOsRoutes.forEach { route ->
                                        Text(
                                            text = "${route.dstAddress.padEnd(20)} via ${route.gateway.padEnd(16)} dist ${route.distance} [${if (route.active) "ACTIVE" else "INACTIVE"}]",
                                            color = if (route.active) colors.accentEmerald else colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                2 -> {
                                    // DHCP Leases & Wi-Fi Clients
                                    Text(
                                        text = "--- DHCP SERVER LEASES (${uiState.routerOsDhcpLeases.size}) ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    uiState.routerOsDhcpLeases.forEach { lease ->
                                        Text(
                                            text = "${lease.address.padEnd(16)} ${lease.macAddress} (${lease.hostName ?: "No Hostname"}) [${lease.status}]",
                                            color = colors.textPrimary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "--- WIRELESS / WI-FI CLIENT REGISTRATIONS (${uiState.routerOsWifiClients.size}) ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    uiState.routerOsWifiClients.forEach { client ->
                                        Text(
                                            text = "${client.macAddress} on ${client.iface} | Signal: ${client.signalStrength} | TX/RX: ${client.txRate}/${client.rxRate} | Up: ${client.uptime}",
                                            color = colors.textSecondary,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                3 -> {
                                    // BGP Peers & Firewall Rules
                                    Text(
                                        text = "--- BGP PEERS (${uiState.routerOsBgpPeers.size}) ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    uiState.routerOsBgpPeers.forEach { bgp ->
                                        Text(
                                            text = "${bgp.name.padEnd(16)} Remote: ${bgp.remoteAddress} | State: ${bgp.state} | Prefixes: ${bgp.prefixCount} | Up: ${bgp.uptime}",
                                            color = if (bgp.state.equals("established", ignoreCase = true)) colors.accentEmerald else colors.accentAmber,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "--- FIREWALL FILTER RULES & COUNTERS (${uiState.routerOsFirewallRules.size}) ---",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                    uiState.routerOsFirewallRules.forEach { fw ->
                                        Text(
                                            text = "[${fw.chain}] Action: ${fw.action} | ${fw.srcAddress ?: "*"} -> ${fw.dstAddress ?: "*"} | Packets: ${fw.packets} (${fw.bytes / 1024} KB) | ${fw.comment ?: ""}",
                                            color = colors.textSecondary,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        } else if (uiState.mndpNeighbors.isEmpty()) {
                            Text(
                                text = "[*] RouterOS API ready. Enter router IP and credentials above and tap 'Connect API', or tap 'Listen MNDP' to discover MikroTik routers via UDP 5678.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    1 -> {
                        // VNC Remote Desktop
                        val vncInfo = uiState.vncServerInfo
                        Text(
                            text = "--- PURE-KOTLIN RFB VNC CLIENT ---",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        if (vncInfo != null) {
                            Text(
                                text = "Server Name: ${vncInfo.name} | Resolution: ${vncInfo.framebufferWidth}x${vncInfo.framebufferHeight}",
                                color = colors.accentEmerald,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            Text(
                                text = "[*] VNC client idle. Enter VNC host and port (5900) to start RFB session.",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    2 -> {
                        // RDP 3389 Remote Desktop
                        val rdpUpdate = uiState.rdpFrameUpdate
                        Text(
                            text = "--- REMOTE DESKTOP (RDP 3389) ---",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Status: ${rdpUpdate?.sessionStatus ?: "IDLE"}",
                            color = if (rdpUpdate?.sessionStatus?.contains("CONNECTED", ignoreCase = true) == true) colors.accentEmerald else colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Remote Desktop Special Keys Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Ctrl+Alt+Del", "Win", "Alt+Tab", "Esc", "Tab", "F1", "F5", "F11", "Enter").forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .background(colors.surfaceGlass, RoundedCornerShape(4.dp))
                                        .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                        .clickable { viewModel.sendSpecialKey(key) }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(key, color = colors.accentCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val bitmap = rdpUpdate?.bitmap
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "RDP Framebuffer",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(280.dp)
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}
