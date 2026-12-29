package `in`.enterweb.slinger.feature.aiops.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.aiops.AiOpsViewModel
import `in`.enterweb.slinger.feature.aiops.engine.BlastRadiusReport
import `in`.enterweb.slinger.feature.aiops.engine.DiffType
import `in`.enterweb.slinger.feature.aiops.engine.HealthAuditComponent
import `in`.enterweb.slinger.feature.aiops.engine.LinterIssue
import `in`.enterweb.slinger.feature.aiops.engine.NetworkVendor

@Composable
fun ConfigTranslatorHealthPostMortemScreen(
    modifier: Modifier = Modifier,
    viewModel: AiOpsViewModel = hiltViewModel(),
    onNavigateToCopilotChat: ((query: String) -> Unit)? = null
) {
    val glassColors = LocalSlingerGlassColors.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .background(glassColors.surfaceGlass.copy(alpha = 0.3f))
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = glassColors.surfaceGlass,
            contentColor = glassColors.accentCyan,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = glassColors.accentCyan
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("CONFIG TRANSLATOR & LINTER", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("HEALTH AUDIT & POST-MORTEM", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
            )
        }

        if (selectedTab == 0) {
            ConfigTranslatorTab(
                viewModel = viewModel,
                onNavigateToCopilotChat = onNavigateToCopilotChat
            )
        } else {
            HealthAuditPostMortemTab(
                viewModel = viewModel,
                onNavigateToCopilotChat = onNavigateToCopilotChat
            )
        }
    }
}

@Composable
fun ConfigTranslatorTab(
    viewModel: AiOpsViewModel,
    onNavigateToCopilotChat: ((query: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val glassColors = LocalSlingerGlassColors.current
    val onAccentFg = if (glassColors.isDark) glassColors.backgroundStart else Color.White
    val clipboardManager = LocalClipboardManager.current
    val translationResult by viewModel.translationResult.collectAsState()
    val blastReport by viewModel.blastRadiusReport.collectAsState()

    var sourceVendor by remember { mutableStateOf(NetworkVendor.CISCO_IOS) }
    var targetVendor by remember { mutableStateOf(NetworkVendor.JUNIPER_JUNOS) }
    var showDiffView by remember { mutableStateOf(false) }

    var configInput by remember {
        mutableStateOf(
            """
            interface GigabitEthernet0/1
             description Core Trunk Uplink
             ip address 10.0.10.1 255.255.255.0
             no shutdown
            !
            ip route 0.0.0.0 0.0.0.0 192.168.1.254
            !
            ip access-list extended ACL_PERMIT_ALL
             permit ip any any
            """.trimIndent()
        )
    }

    val fileImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val text = stream.bufferedReader().readText()
                    if (text.isNotBlank()) {
                        configInput = text
                    }
                }
            } catch (_: Exception) {}
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "CROSS-VENDOR TRANSLATOR & BLAST-RADIUS LINTER",
                        color = glassColors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Deterministic AST translation across 7 platforms + offline blast-radius safety linter",
                        color = glassColors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NocStatusBadge(status = NocStatus.HEALTHY, label = "7 VENDORS ACTIVE")
            }
        }

        // Vendor Selectors & Import / Preset Buttons
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                        Text("SOURCE PLATFORM:", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        VendorSelectorPill(current = sourceVendor) { sourceVendor = it }
                    }
                    Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                        Text("TARGET PLATFORM:", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        VendorSelectorPill(current = targetVendor) { targetVendor = it }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SAMPLE CONFIG PRESETS:", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)

                    OutlinedButton(
                        onClick = { fileImportLauncher.launch(arrayOf("*/*")) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = glassColors.accentCyan)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text("Import File via SAF", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickPill("Interface & Route") {
                        configInput = "interface GigabitEthernet0/1\n ip address 10.0.10.1 255.255.255.0\n no shutdown\nip route 0.0.0.0 0.0.0.0 10.0.10.254"
                    }
                    QuickPill("Risky Any Any") {
                        configInput = "ip access-list extended BAD_ACL\n permit ip any any\n permit tcp any any eq 80"
                    }
                    QuickPill("Shadowed ACL") {
                        configInput = "access-list 101 permit ip any any\naccess-list 101 permit tcp 10.0.10.0 0.0.0.255 host 10.0.10.5 eq 443"
                    }
                    QuickPill("Telnet & SNMP") {
                        configInput = "line vty 0 4\n transport input telnet\nsnmp-server community public RO"
                    }
                }

                OutlinedTextField(
                    value = configInput,
                    onValueChange = { configInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    textStyle = TextStyle(
                        color = glassColors.textPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glassColors.accentCyan,
                        unfocusedBorderColor = glassColors.borderHairline,
                        focusedContainerColor = glassColors.surfaceGlass,
                        unfocusedContainerColor = glassColors.surfaceGlass
                    )
                )

                Button(
                    onClick = { viewModel.translateConfig(configInput, sourceVendor, targetVendor) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan, contentColor = onAccentFg)
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("TRANSLATE & RUN BLAST-RADIUS LINTER", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Blast-Radius Risk Gauge & Linter Issues
        blastReport?.let { report ->
            item {
                BlastRadiusReportCard(
                    report = report,
                    onAskChatToFix = { issue ->
                        val prompt = "A blast-radius linter issue was flagged for $sourceVendor:\nIssue: ${issue.description}\nOffending Line: ${issue.line}\nRecommendation: ${issue.recommendation}\nPlease provide the exact remediation CLI commands."
                        if (onNavigateToCopilotChat != null) {
                            onNavigateToCopilotChat(prompt)
                        } else {
                            viewModel.runDiagnostic(prompt)
                        }
                    }
                )
            }
        }

        // Translated Configuration Output & Myers Diff
        translationResult?.let { res ->
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, glassColors.accentCyan, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TRANSLATED CONFIGURATION (${res.targetVendor.displayName.uppercase()}):",
                                color = glassColors.accentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )

                            Row {
                                OutlinedButton(
                                    onClick = { showDiffView = !showDiffView },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (showDiffView) glassColors.accentAmber else glassColors.accentCyan
                                    )
                                ) {
                                    Text(if (showDiffView) "Raw Config" else "Myers Diff", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }

                                IconButton(onClick = {
                                    clipboardManager.setText(AnnotatedString(res.translatedConfig))
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = glassColors.accentCyan)
                                }
                            }
                        }

                        if (!showDiffView) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = res.translatedConfig,
                                    color = glassColors.textPrimary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
                                    .padding(10.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    res.diffLines.forEach { line ->
                                        val color = when (line.type) {
                                            DiffType.INSERTION -> glassColors.accentEmerald
                                            DiffType.DELETION -> glassColors.accentRed
                                            DiffType.SAME -> glassColors.textSecondary
                                        }
                                        Text(
                                            text = line.text,
                                            color = color,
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
}

@Composable
fun BlastRadiusReportCard(
    report: BlastRadiusReport,
    onAskChatToFix: ((LinterIssue) -> Unit)? = null
) {
    val glassColors = LocalSlingerGlassColors.current
    val riskColor = if (report.riskScorePercent >= 70) glassColors.accentRed else if (report.riskScorePercent >= 35) glassColors.accentAmber else glassColors.accentEmerald

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
            .border(1.dp, riskColor, RoundedCornerShape(8.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (report.riskScorePercent >= 70) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = riskColor,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text(
                        text = "BLAST-RADIUS RISK SCORE: ${report.riskScorePercent}%",
                        color = riskColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Text(
                    text = report.statusLabel,
                    color = riskColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (report.issues.isNotEmpty()) {
                Text(
                    text = "LINTER VIOLATIONS (${report.issues.size} ISSUES):",
                    color = glassColors.accentAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                report.issues.forEach { issue ->
                    LinterIssueRow(
                        issue = issue,
                        onAskChatToFix = { onAskChatToFix?.invoke(issue) }
                    )
                }
            } else {
                Text("Clean configuration! No shadowed ACLs, IP collisions, or cleartext protocols detected.", color = glassColors.accentEmerald, fontSize = 12.sp)
            }

            HorizontalDivider(color = glassColors.borderHairline)

            Text(
                text = "VENDOR-SPECIFIC TIMED ROLLBACK COMMAND (SAFETY NET):",
                color = glassColors.accentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = report.timedRollbackScript,
                    color = glassColors.accentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun LinterIssueRow(
    issue: LinterIssue,
    onAskChatToFix: (() -> Unit)? = null
) {
    val glassColors = LocalSlingerGlassColors.current
    val color = when (issue.severity) {
        "CRITICAL", "HIGH" -> glassColors.accentRed
        "MEDIUM" -> glassColors.accentAmber
        else -> glassColors.accentCyan
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassColors.surfaceGlass, RoundedCornerShape(6.dp))
            .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
            .padding(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = issue.severity, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text(text = issue.line, color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
            }
            Text(text = issue.description, color = glassColors.textPrimary, fontSize = 11.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Fix: ${issue.recommendation}", color = glassColors.accentEmerald, fontSize = 10.sp, modifier = Modifier.weight(1f))
                if (onAskChatToFix != null) {
                    OutlinedButton(
                        onClick = onAskChatToFix,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = glassColors.accentCyan)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text("Ask AIOps Fix", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
fun HealthAuditPostMortemTab(
    viewModel: AiOpsViewModel,
    onNavigateToCopilotChat: ((query: String) -> Unit)? = null
) {
    val glassColors = LocalSlingerGlassColors.current
    val onAccentFg = if (glassColors.isDark) glassColors.backgroundStart else Color.White
    val auditReport by viewModel.healthAuditReport.collectAsState()
    val isAuditing by viewModel.isAuditing.collectAsState()
    val postMortem by viewModel.postMortemReport.collectAsState()

    var gatewayIp by remember { mutableStateOf("10.0.10.1") }
    var incidentTitle by remember { mutableStateOf("Core Switch SFP Uplink Degradation") }
    var affectedTarget by remember { mutableStateOf("SW-CORE-01 (10.0.10.1)") }
    var rootCause by remember { mutableStateOf("Optical DOM power level dropped below -14.4 dBm causing 18% packet loss.") }

    var selectedExportFormat by remember { mutableStateOf(ExportFormat.PDF) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(selectedExportFormat.mimeType)
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportPostMortem(uri, selectedExportFormat) { _ -> }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "REAL NETWORK HEALTH AUDIT (0–100 SCORE)",
                        color = glassColors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Computed from 5 live telemetry pillars: WAN, LAN, Wi-Fi, DNS/TLS, and Firewall",
                        color = glassColors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NocStatusBadge(status = NocStatus.HEALTHY, label = "LIVE TELEMETRY")
            }
        }

        // Run Health Audit Controls
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = gatewayIp,
                    onValueChange = { gatewayIp = it },
                    label = { Text("Target Gateway IP", color = glassColors.textSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = glassColors.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glassColors.accentCyan,
                        unfocusedBorderColor = glassColors.borderHairline,
                        focusedContainerColor = glassColors.surfaceGlass,
                        unfocusedContainerColor = glassColors.surfaceGlass
                    )
                )

                Button(
                    onClick = { viewModel.runHealthAudit(gatewayIp) },
                    enabled = !isAuditing,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan, contentColor = onAccentFg)
                ) {
                    if (isAuditing) {
                        CircularProgressIndicator(color = onAccentFg, modifier = Modifier.size(16.dp).padding(end = 8.dp))
                        Text("EXECUTING REAL TELEMETRY AUDIT...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text("RUN FULL LIVE HEALTH AUDIT (5 PILLARS)", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Live Health Score Card & 5 Subsystems
        auditReport?.let { rep ->
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(
                            1.dp,
                            if (rep.overallScore >= 75) glassColors.accentEmerald else glassColors.accentAmber,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "OVERALL HEALTH SCORE: ${rep.overallScore}/100",
                                color = if (rep.overallScore >= 75) glassColors.accentEmerald else glassColors.accentAmber,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            NocStatusBadge(
                                status = if (rep.overallScore >= 75) NocStatus.HEALTHY else NocStatus.WARNING,
                                label = rep.healthGrade
                            )
                        }

                        Text(text = rep.statusSummary, color = glassColors.textPrimary, fontSize = 12.sp)

                        HorizontalDivider(color = glassColors.borderHairline)

                        Text(
                            text = "WEIGHTED TELEMETRY PILLARS:",
                            color = glassColors.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )

                        rep.components.forEach { comp ->
                            ComponentRow(
                                comp = comp,
                                onAskChatToFix = { query ->
                                    if (onNavigateToCopilotChat != null) {
                                        onNavigateToCopilotChat(query)
                                    } else {
                                        viewModel.runDiagnostic(query)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Incident Post-Mortem Generator Box
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, glassColors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "INCIDENT POST-MORTEM GENERATOR",
                    color = glassColors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                OutlinedTextField(
                    value = incidentTitle,
                    onValueChange = { incidentTitle = it },
                    label = { Text("Incident Title", color = glassColors.textSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = glassColors.textPrimary, fontSize = 12.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glassColors.accentCyan,
                        unfocusedBorderColor = glassColors.borderHairline,
                        focusedContainerColor = glassColors.surfaceGlass,
                        unfocusedContainerColor = glassColors.surfaceGlass
                    )
                )

                OutlinedTextField(
                    value = affectedTarget,
                    onValueChange = { affectedTarget = it },
                    label = { Text("Impacted Target / Subsystem", color = glassColors.textSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(color = glassColors.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glassColors.accentCyan,
                        unfocusedBorderColor = glassColors.borderHairline,
                        focusedContainerColor = glassColors.surfaceGlass,
                        unfocusedContainerColor = glassColors.surfaceGlass
                    )
                )

                OutlinedTextField(
                    value = rootCause,
                    onValueChange = { rootCause = it },
                    label = { Text("Root Cause Synthesis", color = glassColors.textSecondary) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    textStyle = TextStyle(color = glassColors.textPrimary, fontSize = 12.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = glassColors.accentCyan,
                        unfocusedBorderColor = glassColors.borderHairline,
                        focusedContainerColor = glassColors.surfaceGlass,
                        unfocusedContainerColor = glassColors.surfaceGlass
                    )
                )

                Button(
                    onClick = { viewModel.generatePostMortem(incidentTitle, affectedTarget, rootCause, 24) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = glassColors.accentCyan, contentColor = onAccentFg)
                ) {
                    Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("SYNTHESIZE POST-MORTEM REPORT", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Post-Mortem Preview & Universal SAF Exporter
        postMortem?.let { pm ->
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassColors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, glassColors.accentEmerald, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "INCIDENT REPORT: ${pm.incidentId}",
                                color = glassColors.accentEmerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            NocStatusBadge(status = NocStatus.HEALTHY, label = "READY FOR EXPORT")
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(glassColors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = pm.markdownContent,
                                color = glassColors.textPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("EXPORT:", color = glassColors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)

                            OutlinedButton(
                                onClick = {
                                    selectedExportFormat = ExportFormat.PDF
                                    exportLauncher.launch("${pm.incidentId}.pdf")
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glassColors.accentCyan)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text("PDF", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }

                            OutlinedButton(
                                onClick = {
                                    selectedExportFormat = ExportFormat.MARKDOWN
                                    exportLauncher.launch("${pm.incidentId}.md")
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glassColors.accentCyan)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text("Markdown", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }

                            OutlinedButton(
                                onClick = {
                                    selectedExportFormat = ExportFormat.HTML
                                    exportLauncher.launch("${pm.incidentId}.html")
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = glassColors.accentCyan)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text("HTML", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComponentRow(
    comp: HealthAuditComponent,
    onAskChatToFix: ((String) -> Unit)? = null
) {
    val glassColors = LocalSlingerGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassColors.surfaceGlass, RoundedCornerShape(4.dp))
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = comp.category, color = glassColors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(text = comp.telemetrySummary, color = if (comp.isMeasured) glassColors.textSecondary else glassColors.accentAmber, fontSize = 10.sp)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!comp.isHealthy && comp.remediationQuery != null && onAskChatToFix != null) {
                OutlinedButton(
                    onClick = { onAskChatToFix(comp.remediationQuery) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = glassColors.accentCyan)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text("Ask Fix", fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Text(
                text = if (comp.isMeasured) "${comp.scoreEarned}/${comp.weightPercent} pts" else "UNMEASURED",
                color = when {
                    !comp.isMeasured -> glassColors.accentAmber
                    comp.isHealthy -> glassColors.accentEmerald
                    else -> glassColors.accentRed
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun VendorSelectorPill(current: NetworkVendor, onSelect: (NetworkVendor) -> Unit) {
    val glassColors = LocalSlingerGlassColors.current
    val vendors = NetworkVendor.entries

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassColors.surfaceGlass, RoundedCornerShape(6.dp))
            .border(1.dp, glassColors.borderHairline, RoundedCornerShape(6.dp))
            .clickable {
                val currentIndex = vendors.indexOf(current)
                val nextIndex = (currentIndex + 1) % vendors.size
                onSelect(vendors[nextIndex])
            }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = current.displayName,
            color = glassColors.accentCyan,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
