package `in`.enterweb.slinger.feature.defend.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.defend.engine.ReconProvider
import `in`.enterweb.slinger.feature.defend.engine.ScanProfile

@Composable
fun PortScannerAttackSurfaceScreen(
    modifier: Modifier = Modifier,
    viewModel: PortScanReconViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White

    // Dialog for adding Vault API keys
    uiState.activeConfigProvider?.let { provider ->
        var inputKey by remember { mutableStateOf("") }
        var inputSecret by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { viewModel.closeConfigDialog() },
            title = { Text("Configure ${provider.displayName} API Key", color = glassColors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("API keys are stored encrypted via CredentialVault (Hardware-backed Keystore).", color = glassColors.textSecondary, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = inputKey,
                        onValueChange = { inputKey = it },
                        label = { Text(if (provider == ReconProvider.CENSYS) "API ID" else "API Key") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                    if (provider == ReconProvider.CENSYS) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = inputSecret,
                            onValueChange = { inputSecret = it },
                            label = { Text("API Secret") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.saveReconApiKey(provider, inputKey.trim(), inputSecret.trim()) },
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                ) {
                    Text("SAVE TO VAULT", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.closeConfigDialog() }) {
                    Text("CANCEL", color = glassColors.textSecondary, fontSize = 11.sp)
                }
            },
            containerColor = glassColors.surfaceGlassElevated
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(glassColors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "PORT SCANNER & ATTACK SURFACE RECON",
                    color = glassColors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "TCP/UDP port sweeps, live banner grabbing, offline CVEs & Shodan/Censys OSINT",
                    color = glassColors.textSecondary,
                    fontSize = 11.sp
                )
            }
            NocStatusBadge(
                status = if (uiState.isScanning || uiState.isQueryingRecon) NocStatus.WARNING else NocStatus.HEALTHY,
                label = if (uiState.isScanning) "SCANNING ACTIVE" else if (uiState.isQueryingRecon) "RECON QUERYING" else "IDLE / READY"
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tabs
        TabRow(
            selectedTabIndex = uiState.currentTab,
            containerColor = glassColors.surfaceGlass,
            contentColor = glassColors.accentCyan
        ) {
            Tab(
                selected = uiState.currentTab == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text("PORT SCANNER", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = uiState.currentTab == 1,
                onClick = { viewModel.selectTab(1) },
                text = { Text("ATTACK SURFACE RECON", fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.currentTab == 0) {
            PortScannerContent(uiState = uiState, viewModel = viewModel)
        } else {
            AttackSurfaceContent(uiState = uiState, viewModel = viewModel)
        }
    }
}

@Composable
private fun PortScannerContent(
    uiState: PortScanReconUiState,
    viewModel: PortScanReconViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        uri?.let { viewModel.exportScanReport(ExportFormat.CSV, it) }
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri?.let { viewModel.exportScanReport(ExportFormat.JSON, it) }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri: Uri? ->
        uri?.let { viewModel.exportScanReport(ExportFormat.PDF, it) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Scan Controls Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("SCANNER CONFIGURATION", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = uiState.targetHost,
                        onValueChange = { viewModel.updateTargetHost(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Target Host or IPv4/IPv6") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = uiState.selectedProfile == ScanProfile.TOP_100,
                            onClick = { viewModel.setScanProfile(ScanProfile.TOP_100) },
                            label = { Text("Top-100", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = glassColors.accentCyan, selectedLabelColor = onCyanFg)
                        )
                        FilterChip(
                            selected = uiState.selectedProfile == ScanProfile.COMMON_ENTERPRISE,
                            onClick = { viewModel.setScanProfile(ScanProfile.COMMON_ENTERPRISE) },
                            label = { Text("Enterprise", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = glassColors.accentCyan, selectedLabelColor = onCyanFg)
                        )
                        FilterChip(
                            selected = uiState.selectedProfile == ScanProfile.WEB_DB_INFRA,
                            onClick = { viewModel.setScanProfile(ScanProfile.WEB_DB_INFRA) },
                            label = { Text("Web/DB", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = glassColors.accentCyan, selectedLabelColor = onCyanFg)
                        )
                        FilterChip(
                            selected = uiState.selectedProfile == ScanProfile.CUSTOM,
                            onClick = { viewModel.setScanProfile(ScanProfile.CUSTOM) },
                            label = { Text("Custom", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = glassColors.accentCyan, selectedLabelColor = onCyanFg)
                        )
                    }

                    if (uiState.selectedProfile == ScanProfile.CUSTOM) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = uiState.customPortsInput,
                            onValueChange = { viewModel.updateCustomPorts(it) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Custom Ports (e.g. 80, 443, 8000-8080)") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Concurrency: ${uiState.concurrency} threads", color = glassColors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Timeout: ${uiState.timeoutMs}ms", color = glassColors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    Slider(
                        value = uiState.concurrency.toFloat(),
                        onValueChange = { viewModel.updateConcurrency(it.toInt()) },
                        valueRange = 5f..100f,
                        colors = SliderDefaults.colors(thumbColor = glassColors.accentCyan, activeTrackColor = glassColors.accentCyan)
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.startScan() },
                            enabled = !uiState.isScanning,
                            colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = onCyanFg)
                            Spacer(Modifier.width(4.dp))
                            Text(if (uiState.isScanning) "SCANNING..." else "START SCAN", color = onCyanFg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        if (uiState.isScanning) {
                            OutlinedButton(
                                onClick = { viewModel.cancelScan() }
                            ) {
                                Icon(Icons.Default.Cancel, contentDescription = null, tint = glassColors.accentRed)
                                Spacer(Modifier.width(4.dp))
                                Text("CANCEL", color = glassColors.accentRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (uiState.discoveredPorts.isNotEmpty()) {
                            OutlinedButton(onClick = { csvLauncher.launch("port_scan_${uiState.targetHost}.csv") }) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = glassColors.accentEmerald)
                                Spacer(Modifier.width(4.dp))
                                Text("CSV", color = glassColors.accentEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = { jsonLauncher.launch("port_scan_${uiState.targetHost}.json") }) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = glassColors.accentCyan)
                                Spacer(Modifier.width(4.dp))
                                Text("JSON", color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = { pdfLauncher.launch("port_scan_${uiState.targetHost}.pdf") }) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = glassColors.accentAmber)
                                Spacer(Modifier.width(4.dp))
                                Text("PDF", color = glassColors.accentAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (uiState.isScanning && uiState.totalPorts > 0) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val progress = uiState.scannedCount.toFloat() / uiState.totalPorts
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = glassColors.accentCyan,
                            trackColor = glassColors.borderHairline
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Scanned ${uiState.scannedCount}/${uiState.totalPorts} ports (${(progress * 100).toInt()}%)",
                            color = glassColors.accentCyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    if (uiState.exportStatusMessage != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(uiState.exportStatusMessage!!, color = glassColors.accentEmerald, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // Live Port Discovery Results
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DISCOVERED OPEN PORTS (${uiState.discoveredPorts.size})",
                    color = glassColors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                if (uiState.isScanning) {
                    Text("Sweeping socket range...", color = glassColors.accentAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        if (uiState.discoveredPorts.isEmpty() && !uiState.isScanning) {
            item {
                Text("No open ports found on target yet.", color = glassColors.textSecondary, fontSize = 11.sp)
            }
        } else {
            items(uiState.discoveredPorts) { port ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassColors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                        .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
                        .padding(10.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("PORT ${port.port}/TCP", color = glassColors.accentEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                Spacer(Modifier.width(6.dp))
                                Text("(${port.serviceName})", color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text("${port.latencyMs}ms", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Banner: ${port.banner}",
                            color = glassColors.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        if (port.matchedCves.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                port.matchedCves.forEach { cve ->
                                    Box(
                                        modifier = Modifier
                                            .background(glassColors.accentRed.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                            .border(1.dp, glassColors.accentRed, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("${cve.cveId} (CVSS ${cve.cvssScore})", color = glassColors.accentRed, fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        } else {
                            Text("No offline signature match", color = glassColors.textSecondary.copy(alpha = 0.7f), fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttackSurfaceContent(
    uiState: PortScanReconUiState,
    viewModel: PortScanReconViewModel
) {
    val glassColors = LocalSlingerGlassColors.current
    val onCyanFg = if (glassColors.isDark) Color(0xFF070B12) else Color.White
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Query Box
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("EXTERNAL OSINT & REPUTATION TARGET", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = uiState.reconTarget,
                        onValueChange = { viewModel.updateReconTarget(it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Public IP or Domain") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = glassColors.accentCyan, focusedTextColor = glassColors.textPrimary, unfocusedTextColor = glassColors.textPrimary)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.runRecon() },
                        enabled = !uiState.isQueryingRecon,
                        colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan)
                    ) {
                        Icon(Icons.Default.Radar, contentDescription = null, tint = onCyanFg)
                        Spacer(Modifier.width(4.dp))
                        Text(if (uiState.isQueryingRecon) "QUERYING APIS..." else "QUERY SHODAN, CENSYS, VT & RDAP", color = onCyanFg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // RDAP & DNS (Zero-Auth Built-in)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("RDAP / WHOIS DIRECT QUERY (Zero-Auth Built-in)", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    val rdap = uiState.rdapSummary
                    if (rdap == null) {
                        Text("No RDAP query executed yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Text("Entity: ${rdap.organization}", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Handle / ASN: ${rdap.asn} | Country: ${rdap.country}", color = glassColors.textPrimary, fontSize = 11.sp)
                        Text(rdap.reputationScore, color = glassColors.accentEmerald, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // Certificate Transparency Subdomains (Zero-Auth Built-in)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Text("CRT.SH CERTIFICATE TRANSPARENCY (Zero-Auth Built-in)", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    val crt = uiState.crtShSummary
                    if (crt == null || crt.subdomains.isEmpty()) {
                        Text("No Certificate Transparency logs queried yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Text("Discovered ${crt.subdomains.size} SANs / Subdomains:", color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        crt.subdomains.take(15).forEach { sub ->
                            Text("• $sub", color = glassColors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }

        // Shodan Intelligence
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("SHODAN.IO CRAWLER INTELLIGENCE", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton(onClick = { viewModel.openConfigDialog(ReconProvider.SHODAN) }) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = glassColors.accentCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("Vault Key", fontSize = 10.sp, color = glassColors.accentCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val sho = uiState.shodanSummary
                    if (sho == null) {
                        Text("No Shodan report yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Text("Organization: ${sho.organization} (${sho.asn})", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Country: ${sho.country}", color = glassColors.textPrimary, fontSize = 11.sp)
                        Text("Open Ports Indexed: ${if (sho.openPorts.isEmpty()) "None recorded" else sho.openPorts.joinToString(", ")}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        Text("Status: ${sho.reputationScore}", color = glassColors.accentAmber, fontSize = 11.sp)
                    }
                }
            }
        }

        // Censys Search
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CENSYS HOST SEARCH", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton(onClick = { viewModel.openConfigDialog(ReconProvider.CENSYS) }) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = glassColors.accentCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("Vault Key", fontSize = 10.sp, color = glassColors.accentCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val censys = uiState.censysSummary
                    if (censys == null) {
                        Text("No Censys report yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Text("Autonomous System: ${censys.asn} (${censys.organization})", color = glassColors.accentCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        Text("Country: ${censys.country}", color = glassColors.textPrimary, fontSize = 11.sp)
                        Text("Ports Discovered: ${if (censys.openPorts.isEmpty()) "None recorded" else censys.openPorts.joinToString(", ")}", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        Text("Reputation: ${censys.reputationScore}", color = glassColors.accentEmerald, fontSize = 11.sp)
                    }
                }
            }
        }

        // VirusTotal v3
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("VIRUSTOTAL v3 REPUTATION", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton(onClick = { viewModel.openConfigDialog(ReconProvider.VIRUSTOTAL) }) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = glassColors.accentCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("Vault Key", fontSize = 10.sp, color = glassColors.accentCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val vt = uiState.virusTotalSummary
                    if (vt == null) {
                        Text("No VirusTotal report yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Text("Owner: ${vt.organization} (${vt.asn})", color = glassColors.textPrimary, fontSize = 11.sp)
                        Text(vt.reputationScore, color = if (vt.vulnerabilityCount > 0) glassColors.accentRed else glassColors.accentEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // AbuseIPDB Reputation
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ABUSEIPDB REPUTATION", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton(onClick = { viewModel.openConfigDialog(ReconProvider.ABUSE_IPDB) }) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = glassColors.accentCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("Vault Key", fontSize = 10.sp, color = glassColors.accentCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val abuse = uiState.abuseIpdbSummary
                    if (abuse == null) {
                        Text("No AbuseIPDB report yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Text("ISP: ${abuse.organization}", color = glassColors.textPrimary, fontSize = 11.sp)
                        Text(abuse.reputationScore, color = if (abuse.reputationScore.contains("0%")) glassColors.accentEmerald else glassColors.accentRed, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // ViewDNS Reverse IP
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("VIEWDNS.INFO REVERSE IP", color = glassColors.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton(onClick = { viewModel.openConfigDialog(ReconProvider.VIEW_DNS) }) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = glassColors.accentCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("Vault Key", fontSize = 10.sp, color = glassColors.accentCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val viewDns = uiState.viewDnsSummary
                    if (viewDns == null) {
                        Text("No ViewDNS reverse IP query executed yet.", color = glassColors.textSecondary, fontSize = 11.sp)
                    } else {
                        Text(viewDns.reputationScore, color = glassColors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        viewDns.subdomains.forEach { d ->
                            Text("• $d", color = glassColors.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}
