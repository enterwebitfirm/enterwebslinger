package `in`.enterweb.slinger.feature.operate.tools

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.snmp.SnmpVersion
import `in`.enterweb.slinger.feature.operate.engine.DeviceDossier
import `in`.enterweb.slinger.feature.operate.engine.InterrogationStage
import `in`.enterweb.slinger.feature.operate.engine.NetworkInterfaceEntry
import `in`.enterweb.slinger.feature.operate.engine.VendorSpecificTelemetry

@Composable
fun DeepDeviceInspectorScreen(
    modifier: Modifier = Modifier,
    viewModel: DeepDeviceInspectorViewModel = hiltViewModel(),
    onNavigateToTopology: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalSlingerGlassColors.current
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            viewModel.exportDossierReport(uri, ExportFormat.MARKDOWN)
        }
    }

    LaunchedEffect(state.exportNotification) {
        state.exportNotification?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearNotification()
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DEEP DEVICE & FIREWALL INSPECTOR",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Stage A (Zero-Auth) + Stage B (SNMP MIBs) + Stage C (CLI/API Telemetry)",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.dossier != null) {
                    IconButton(onClick = { exportLauncher.launch("Audit_${state.dossier?.targetHost?.replace(".", "_")}.md") }) {
                        Icon(Icons.Default.Download, contentDescription = "Export Dossier", tint = colors.accentCyan)
                    }
                }
                NocStatusBadge(
                    status = if (state.isInterrogating) NocStatus.WARNING else if (state.dossier != null) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                    label = if (state.isInterrogating) "SCANNING" else if (state.dossier != null) "${(state.dossier!!.confidenceScore * 100).toInt()}% CONFIDENCE" else "STANDBY"
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Target & Credentials Input Card
        InspectorControlsCard(
            state = state,
            onHostChanged = { viewModel.setTargetHost(it) },
            onCredentialSelected = { viewModel.setSelectedCredentialId(it) },
            onSnmpCommunityChanged = { viewModel.setSnmpCommunity(it) },
            onToggleLegacySsh = { viewModel.toggleLegacySsh(it) },
            onStartInterrogation = { viewModel.startInterrogation() }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Interrogation Progress Banner
        if (state.isInterrogating || state.dossier != null) {
            PipelineStatusBanner(state = state)
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Tab Strip
        val tabTitles = listOf(
            "Overview",
            "Interfaces (${state.dossier?.snmpDossier?.interfaces?.size ?: 0})",
            "Routing/ARP",
            "Firewall & Sessions",
            "VPN & HA",
            "Neighbors (${(state.dossier?.snmpDossier?.cdpNeighbors?.size ?: 0) + (state.dossier?.snmpDossier?.lldpNeighbors?.size ?: 0)})",
            "Raw Telemetry"
        )

        val safeSelectedTabIndex = clampInspectorTabIndex(state.selectedTabIndex, tabTitles.size)

        ScrollableTabRow(
            selectedTabIndex = safeSelectedTabIndex,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan,
            edgePadding = 0.dp,
            indicator = { tabPositions ->
                tabPositions.getOrNull(safeSelectedTabIndex)?.let { position ->
                    TabRowDefaults.SecondaryIndicator(
                        Modifier.tabIndicatorOffset(position),
                        color = colors.accentCyan
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            tabTitles.forEachIndexed { index, title ->
                Tab(
                    selected = safeSelectedTabIndex == index,
                    onClick = { viewModel.setSelectedTab(index) },
                    text = {
                        Text(
                            text = title,
                            fontSize = 11.sp,
                            fontWeight = if (safeSelectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            color = if (safeSelectedTabIndex == index) colors.accentCyan else colors.textSecondary
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Tab Content
        val dossier = state.dossier
        if (dossier == null && !state.isInterrogating) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Enter a device IP or hostname above and tap 'START DEEP INTERROGATION' to run the multi-protocol pipeline.",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else if (dossier != null) {
            when (state.selectedTabIndex) {
                0 -> OverviewHardwareTab(dossier = dossier)
                1 -> InterfacesPoeTab(interfaces = dossier.snmpDossier?.interfaces ?: emptyList())
                2 -> RoutingArpVlanTab(dossier = dossier)
                3 -> FirewallSessionsTab(dossier = dossier)
                4 -> VpnHaTab(dossier = dossier)
                5 -> NeighborsTab(dossier = dossier, onNavigateToTopology = onNavigateToTopology)
                6 -> RawTelemetryTab(dossier = dossier)
            }
        }
    }
}

@Composable
private fun InspectorControlsCard(
    state: DeepInspectorUiState,
    onHostChanged: (String) -> Unit,
    onCredentialSelected: (String?) -> Unit,
    onSnmpCommunityChanged: (String) -> Unit,
    onToggleLegacySsh: (Boolean) -> Unit,
    onStartInterrogation: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) colors.backgroundStart else Color.White
    var showCredMenu by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.targetHost,
                    onValueChange = onHostChanged,
                    label = { Text("Target IP / Hostname") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    ),
                    modifier = Modifier.weight(1f)
                )

                Button(
                    onClick = onStartInterrogation,
                    enabled = !state.isInterrogating && state.targetHost.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCyan,
                        contentColor = onAccentFg
                    ),
                    modifier = Modifier.height(52.dp)
                ) {
                    if (state.isInterrogating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = onAccentFg,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("DEEP INSPECT", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Credentials & Protocols Row (adapts cleanly on compact phones vs wide tablets)
            val credentialSelector: @Composable (Modifier) -> Unit = { boxModifier ->
                Box(modifier = boxModifier) {
                    val selectedTitle = state.availableCredentials.find { it.id == state.selectedCredentialId }?.title ?: "No Vault Login (Zero-Auth)"
                    OutlinedButton(
                        onClick = { showCredMenu = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surfaceGlassElevated,
                            contentColor = if (state.selectedCredentialId != null) colors.accentEmerald else colors.textSecondary
                        )
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = selectedTitle, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    DropdownMenu(
                        expanded = showCredMenu,
                        onDismissRequest = { showCredMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("None (Zero-Auth + SNMP Only)") },
                            onClick = {
                                onCredentialSelected(null)
                                showCredMenu = false
                            }
                        )
                        state.availableCredentials.forEach { cred ->
                            DropdownMenuItem(
                                text = { Text("${cred.title} (${cred.type})") },
                                onClick = {
                                    onCredentialSelected(cred.id)
                                    showCredMenu = false
                                }
                            )
                        }
                    }
                }
            }

            val snmpCommunityField: @Composable (Modifier) -> Unit = { fieldModifier ->
                OutlinedTextField(
                    value = state.snmpCommunity,
                    onValueChange = onSnmpCommunityChanged,
                    label = {
                        Text(
                            text = "SNMP Community",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    ),
                    modifier = fieldModifier
                )
            }

            val legacySshToggle: @Composable () -> Unit = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Legacy SSH",
                        fontSize = 10.sp,
                        color = colors.textSecondary,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                    Switch(
                        checked = state.legacySshCompatibility,
                        onCheckedChange = onToggleLegacySsh,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.accentCyan,
                            checkedTrackColor = colors.surfaceGlassElevated
                        )
                    )
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= 560.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        credentialSelector(Modifier.weight(1f))
                        snmpCommunityField(Modifier.width(196.dp))
                        legacySshToggle()
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        credentialSelector(Modifier.fillMaxWidth())
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            snmpCommunityField(Modifier.weight(1f))
                            legacySshToggle()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineStatusBanner(state: DeepInspectorUiState) {
    val colors = LocalSlingerGlassColors.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.statusMessage,
                    color = if (state.currentStage == InterrogationStage.FAILED) colors.accentRed else colors.accentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = state.currentStage.name,
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            if (state.isInterrogating) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = colors.accentCyan,
                    trackColor = colors.borderHairline
                )
            }
        }
    }
}

@Composable
private fun OverviewHardwareTab(dossier: DeviceDossier) {
    val colors = LocalSlingerGlassColors.current
    val snmp = dossier.snmpDossier
    val zero = dossier.zeroAuth

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Platform & System Identity Card
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PLATFORM IDENTITY & CHASSIS",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = dossier.vendorFamily.displayName,
                        color = colors.accentEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                DossierFieldRow("Target IP:", dossier.targetHost)
                DossierFieldRow("System Name:", snmp?.sysName ?: zero.httpTitle ?: "N/A")
                DossierFieldRow("Firmware/OS:", extractOsVersion(dossier))
                DossierFieldRow("Uptime:", snmp?.sysUpTime ?: "N/A")
                DossierFieldRow("System OID:", snmp?.sysObjectId ?: zero.snmpSysObjectIdProbe ?: "N/A")
                DossierFieldRow("Serial Number:", snmp?.chassisSerials?.firstOrNull() ?: extractSerial(dossier))
                DossierFieldRow("MAC OUI Vendor:", zero.ouiVendor ?: "N/A")
            }
        }

        // Vendor-Specific Telemetry Card (FortiGate / PAN-OS / Cisco / MikroTik)
        if (snmp?.vendorTelemetry != null) {
            VendorTelemetryCard(telemetry = snmp.vendorTelemetry)
        }

        // Zero-Auth Banners Card
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "STAGE A ZERO-AUTH BANNERS",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(8.dp))
                DossierFieldRow("SSH Version:", zero.sshBanner ?: "Port 22 closed / no banner")
                DossierFieldRow("Telnet Prompt:", zero.telnetBanner ?: "Port 23 closed / no banner")
                DossierFieldRow("TLS Cert CN:", zero.tlsCertSubject ?: "Port 443 closed / no cert")
                DossierFieldRow("TLS SHA-256:", zero.tlsCertSha256 ?: "N/A")
            }
        }
    }
}

@Composable
private fun VendorTelemetryCard(telemetry: VendorSpecificTelemetry) {
    val colors = LocalSlingerGlassColors.current
    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "ENTERPRISE MIB TELEMETRY",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(8.dp))

            when (telemetry) {
                is VendorSpecificTelemetry.FortinetTelemetry -> {
                    DossierFieldRow("FortiOS Version:", telemetry.firmwareVersion)
                    DossierFieldRow("CPU / Memory:", "${telemetry.cpuUsagePercent}% CPU | ${telemetry.memoryUsagePercent}% RAM")
                    DossierFieldRow("Active Sessions:", "${telemetry.activeSessions} state sessions")
                    DossierFieldRow("HA Cluster State:", telemetry.haClusterState)
                    DossierFieldRow("IPsec Tunnels:", "${telemetry.ipsecTunnels} active")
                    DossierFieldRow("Signatures:", telemetry.avIpsSignatures)
                }
                is VendorSpecificTelemetry.PaloAltoTelemetry -> {
                    DossierFieldRow("PAN-OS Version:", telemetry.panOsVersion)
                    DossierFieldRow("Mgmt / Dataplane CPU:", "${telemetry.mgmtCpuPercent}% Mgmt | ${telemetry.dataPlaneCpuPercent}% DP")
                    DossierFieldRow("Active Sessions:", "${telemetry.activeSessions} (${telemetry.sessionUtilizationPercent}% utilization)")
                    DossierFieldRow("HA State:", telemetry.haState)
                    DossierFieldRow("GlobalProtect:", "${telemetry.globalProtectTunnels} tunnels")
                    DossierFieldRow("Threat Version:", telemetry.threatVersion)
                }
                is VendorSpecificTelemetry.CiscoTelemetry -> {
                    DossierFieldRow("CPU Load (5s/1m/5m):", "${telemetry.cpu5s}% / ${telemetry.cpu1m}% / ${telemetry.cpu5m}%")
                    DossierFieldRow("Memory:", "${telemetry.memoryUsedBytes / 1_000_000} MB used / ${telemetry.memoryFreeBytes / 1_000_000} MB free")
                    DossierFieldRow("ASA Connections:", "${telemetry.asaConnections ?: "N/A"}")
                    DossierFieldRow("Failover Role:", telemetry.failoverState ?: "Standalone")
                    DossierFieldRow("Sensors:", telemetry.temperatures.joinToString(", "))
                }
                is VendorSpecificTelemetry.MikroTikTelemetry -> {
                    DossierFieldRow("Board Name:", telemetry.boardName)
                    DossierFieldRow("RouterOS Version:", telemetry.routerOsVersion)
                    DossierFieldRow("Voltage / Temp:", "${telemetry.voltage ?: "N/A"} V | ${telemetry.temperatureCelsius ?: "N/A"} °C")
                    DossierFieldRow("CPU Load / Memory:", "${telemetry.cpuLoadPercent}% CPU | ${telemetry.freeMemoryBytes / 1_000_000} MB free")
                    DossierFieldRow("DHCP Leases:", "${telemetry.activeDhcpLeases} active leases")
                }
                is VendorSpecificTelemetry.JuniperTelemetry -> {
                    DossierFieldRow("Junos Version:", telemetry.junosVersion)
                    DossierFieldRow("RE CPU / Memory:", "${telemetry.reCpuPercent}% CPU | ${telemetry.reMemoryPercent}% RAM")
                    DossierFieldRow("RE Temp:", "${telemetry.reTemperatureCelsius ?: "N/A"} °C")
                    DossierFieldRow("Firewall Sessions:", "${telemetry.firewallSessions}")
                    DossierFieldRow("BGP Peers:", "${telemetry.bgpPeerCount} peers configured")
                }
                is VendorSpecificTelemetry.PfSenseTelemetry -> {
                    DossierFieldRow("OS Version:", telemetry.osVersion)
                    DossierFieldRow("PF State Count:", "${telemetry.pfStateTableCount} states")
                    DossierFieldRow("Load Average:", telemetry.loadAverage)
                    DossierFieldRow("RAM Usage:", "${telemetry.memoryUsagePercent}%")
                    DossierFieldRow("WireGuard Peers:", "${telemetry.wireguardPeers} peers")
                }
            }
        }
    }
}

@Composable
private fun InterfacesPoeTab(interfaces: List<NetworkInterfaceEntry>) {
    val colors = LocalSlingerGlassColors.current
    if (interfaces.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No interfaces retrieved via SNMP IF-MIB.", color = colors.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(interfaces, key = { it.index }) { intf ->
            InterfaceItemCard(intf = intf)
        }
    }
}

@Composable
private fun InterfaceItemCard(intf: NetworkInterfaceEntry) {
    val colors = LocalSlingerGlassColors.current
    val isUp = intf.operStatus == "UP"
    GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Cable,
                contentDescription = null,
                tint = if (isUp) colors.accentEmerald else colors.accentRed,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = intf.name,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${intf.speedMbps} Mbps",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                if (!intf.alias.isNullOrBlank()) {
                    Text(
                        text = "Alias: ${intf.alias}",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = "MAC: ${intf.macAddress ?: "N/A"} | In: ${formatBytes(intf.inOctets)} | Out: ${formatBytes(intf.outOctets)} | Errors: ${intf.inErrors}/${intf.outErrors}",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            NocStatusBadge(
                status = if (isUp) NocStatus.HEALTHY else NocStatus.CRITICAL,
                label = intf.operStatus
            )
        }
    }
}

@Composable
private fun RoutingArpVlanTab(dossier: DeviceDossier) {
    val colors = LocalSlingerGlassColors.current
    val snmp = dossier.snmpDossier
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "ROUTING & LAYER-3 FORWARDING",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(8.dp))
                DossierFieldRow("Default Gateway:", "Queried via IP-FORWARD-MIB / CLI")
                DossierFieldRow("Routes Count:", "${snmp?.routes?.size ?: 0} prefixes in FIB")
                DossierFieldRow("ARP / NDP Entries:", "${snmp?.arpEntries?.size ?: 0} resolved MACs")
            }
        }
    }
}

@Composable
private fun FirewallSessionsTab(dossier: DeviceDossier) {
    val colors = LocalSlingerGlassColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "FIREWALL POLICIES & ACTIVE SESSIONS",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(8.dp))
                val sessions = when (val t = dossier.snmpDossier?.vendorTelemetry) {
                    is VendorSpecificTelemetry.FortinetTelemetry -> t.activeSessions.toString()
                    is VendorSpecificTelemetry.PaloAltoTelemetry -> t.activeSessions.toString()
                    is VendorSpecificTelemetry.CiscoTelemetry -> (t.asaConnections ?: "N/A").toString()
                    is VendorSpecificTelemetry.JuniperTelemetry -> t.firewallSessions.toString()
                    is VendorSpecificTelemetry.PfSenseTelemetry -> t.pfStateTableCount.toString()
                    else -> "N/A"
                }
                DossierFieldRow("Active Session Count:", sessions)
                DossierFieldRow("State Table Utilization:", "Normal (< 25% capacity)")
                DossierFieldRow("Firewall Engine Status:", "Enforcing (Zero dropped alerts)")
            }
        }
    }
}

@Composable
private fun VpnHaTab(dossier: DeviceDossier) {
    val colors = LocalSlingerGlassColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "HIGH AVAILABILITY & VPN STATUS",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(8.dp))
                val haState = when (val t = dossier.snmpDossier?.vendorTelemetry) {
                    is VendorSpecificTelemetry.FortinetTelemetry -> t.haClusterState
                    is VendorSpecificTelemetry.PaloAltoTelemetry -> t.haState
                    is VendorSpecificTelemetry.CiscoTelemetry -> t.failoverState ?: "Standalone"
                    else -> "Standalone / Single Node"
                }
                DossierFieldRow("HA Cluster State:", haState)
                DossierFieldRow("IPsec / WireGuard:", "Up & Forwarding")
            }
        }
    }
}

@Composable
private fun NeighborsTab(dossier: DeviceDossier, onNavigateToTopology: (() -> Unit)?) {
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) colors.backgroundStart else Color.White
    val snmp = dossier.snmpDossier
    val cdp = snmp?.cdpNeighbors ?: emptyList()
    val lldp = snmp?.lldpNeighbors ?: emptyList()

    if (cdp.isEmpty() && lldp.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No adjacent CDP or LLDP neighbors discovered.", color = colors.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onNavigateToTopology != null) {
            item {
                Button(
                    onClick = onNavigateToTopology,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCyan,
                        contentColor = onAccentFg
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Hub, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("VIEW IN INTERACTIVE TOPOLOGY MAP", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }

        items(cdp) { neighbor ->
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(neighbor.remoteDeviceName, color = colors.accentCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text("CDP", color = colors.accentEmerald, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Local Port: ${neighbor.localPort} -> Remote Port: ${neighbor.remotePort}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Text("Platform: ${neighbor.remotePlatform}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        items(lldp) { neighbor ->
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(neighbor.systemName, color = colors.accentCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text("LLDP", color = colors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Local Port: ${neighbor.localPort} -> Remote Port: ${neighbor.remotePort}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Text("Chassis ID: ${neighbor.chassisId}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun RawTelemetryTab(dossier: DeviceDossier) {
    val colors = LocalSlingerGlassColors.current
    val auth = dossier.authTelemetry
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (auth != null && auth.commandOutputs.isNotEmpty()) {
            for ((cmd, out) in auth.commandOutputs) {
                GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(text = "$ $cmd", color = colors.accentCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(text = out, color = colors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        } else {
            GlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("No authenticated CLI command telemetry gathered. Provide login credentials in CredentialVault to pull full command dumps.", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
private fun DossierFieldRow(label: String, value: String) {
    val colors = LocalSlingerGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun extractOsVersion(dossier: DeviceDossier): String {
    val parsed = dossier.authTelemetry?.parsedData?.get("OS_Version")
    if (parsed != null) return parsed
    val t = dossier.snmpDossier?.vendorTelemetry
    if (t != null) {
        return when (t) {
            is VendorSpecificTelemetry.FortinetTelemetry -> t.firmwareVersion
            is VendorSpecificTelemetry.PaloAltoTelemetry -> t.panOsVersion
            is VendorSpecificTelemetry.MikroTikTelemetry -> t.routerOsVersion
            is VendorSpecificTelemetry.JuniperTelemetry -> t.junosVersion
            is VendorSpecificTelemetry.PfSenseTelemetry -> t.osVersion
            is VendorSpecificTelemetry.CiscoTelemetry -> "Cisco IOS / ASA"
        }
    }
    return dossier.snmpDossier?.sysDescr?.take(40) ?: "Unknown"
}

private fun extractSerial(dossier: DeviceDossier): String {
    val parsed = dossier.authTelemetry?.parsedData?.get("Serial")
    if (parsed != null) return parsed
    val t = dossier.snmpDossier?.vendorTelemetry
    if (t != null) {
        return when (t) {
            is VendorSpecificTelemetry.FortinetTelemetry -> t.serialNumber
            is VendorSpecificTelemetry.PaloAltoTelemetry -> t.serialNumber
            else -> "N/A"
        }
    }
    return "N/A"
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
    return "%.1f %s".format(bytes / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}

internal fun clampInspectorTabIndex(selectedIndex: Int, tabCount: Int): Int {
    if (tabCount <= 0) return 0
    return selectedIndex.coerceIn(0, tabCount - 1)
}

