package `in`.enterweb.slinger.settings

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.designsystem.components.GlassButton
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.GlassTopAppBar
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.network.readiness.PermissionReadinessRepository
import `in`.enterweb.slinger.core.network.readiness.ReadinessActionType
import `in`.enterweb.slinger.core.network.readiness.ReadinessCheckItem
import `in`.enterweb.slinger.core.network.readiness.ReadinessStatus

private const val PRODUCT_PAGE_URL = "https://enterweb.in/products/enterweb-slinger"
private const val PRIVACY_POLICY_URL = "https://enterweb.in/app-privacy-policy"

private fun openExternalUrl(
    context: Context,
    url: String,
    label: String,
    snackbarHostState: SnackbarHostState,
    scope: CoroutineScope
) {
    val intent = Intent(Intent.ACTION_VIEW, url.toUri())
    runCatching {
        context.startActivity(intent)
    }.onFailure { e ->
        if (e is CancellationException) throw e
        `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
            hub = "SYSTEM",
            module = "SettingsHub",
            message = "Unable to open $label ($url): ${e.javaClass.simpleName} - ${e.message}"
        )
        val message = if (e is ActivityNotFoundException) {
            "No browser available to open $label. Visit $url"
        } else {
            "Could not open $label. Visit $url"
        }
        scope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }
}

@Composable
fun SettingsHubScreen(
    readinessRepository: PermissionReadinessRepository,
    workspaceManager: WorkspaceManager,
    onNavigateBack: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenPassphrase: () -> Unit,
    onNavigateWorkspaces: () -> Unit,
    onNavigateBackupRestore: () -> Unit,
    onNavigateOfflineAssets: () -> Unit,
    onNavigateNetworkRouting: () -> Unit,
    onNavigateDiagnosticLogs: () -> Unit,
    @Suppress("UNUSED_PARAMETER")
    onOpenAboutPrivacy: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalSlingerGlassColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val readinessItems by readinessRepository.items.collectAsState()
    val readinessScore by readinessRepository.score.collectAsState()
    val activeWorkspace by workspaceManager.activeWorkspace.collectAsState()
    val workspaces by workspaceManager.workspaces.collectAsState()

    // Refresh on ON_RESUME so permissions toggled in Android Settings reflect immediately
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                readinessRepository.refreshAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        readinessRepository.refreshAll()
    }

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        readinessRepository.refreshAll()
    }

    val vpnDisclosurePrefs = remember(context) {
        context.getSharedPreferences("slinger_vpn_disclosure", Context.MODE_PRIVATE)
    }
    var showVpnDisclosureDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "SETTINGS & READINESS CENTER",
                subtitle = "Platform permissions, MSP workspaces & security",
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.accentCyan
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { readinessRepository.refreshAll() }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Re-Check All",
                            tint = colors.accentCyan
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = Color.Transparent
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(colors.backgroundStart, colors.backgroundEnd)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Overall Readiness Score Card
            item {
                OverallScoreCard(
                    score = readinessScore,
                    onRecheck = { readinessRepository.refreshAll() },
                    colors = colors
                )
            }

            // 2. Permission Readiness Checklist
            item {
                SectionHeader(title = "HARDWARE & PERMISSION READINESS", colors = colors)
            }

            items(readinessItems) { item ->
                ReadinessItemCard(
                    item = item,
                    colors = colors,
                    onAction = {
                        when (item.actionType) {
                            ReadinessActionType.RUNTIME_PERMISSION -> {
                                permissionLauncher.launch(item.permissions.toTypedArray())
                            }
                            ReadinessActionType.INTENT -> {
                                item.settingsIntentAction?.let { action ->
                                    val intent = Intent(action).apply {
                                        item.settingsIntentData?.let { data = it }
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                                            hub = "SYSTEM",
                                            module = "SettingsHub",
                                            message = "Failed to launch intent $action: ${e.javaClass.simpleName} - ${e.message}"
                                        )
                                        // Fallback to app details
                                        val fallback = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching {
                                            context.startActivity(fallback)
                                        }.onFailure { fallbackErr ->
                                            if (fallbackErr is CancellationException) throw fallbackErr
                                            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                                                hub = "SYSTEM",
                                                module = "SettingsHub",
                                                message = "Failed to open app settings fallback: ${fallbackErr.javaClass.simpleName} - ${fallbackErr.message}"
                                            )
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Unable to open Android Settings for ${item.title}.")
                                            }
                                        }
                                    }
                                }
                            }
                            ReadinessActionType.VPN_PREPARE -> {
                                val prepareIntent = VpnService.prepare(context)
                                if (prepareIntent != null) {
                                    if (vpnDisclosurePrefs.getBoolean("accepted", false)) {
                                        vpnPrepareLauncher.launch(prepareIntent)
                                    } else {
                                        showVpnDisclosureDialog = true
                                    }
                                } else {
                                    readinessRepository.refreshAll()
                                }
                            }
                            ReadinessActionType.NONE -> Unit
                        }
                    }
                )
            }

            // 3. System Stability & Crash Log Diagnostics Card
            item {
                SectionHeader(title = "SYSTEM CRASH DIAGNOSTICS & HARDENING", colors = colors)
            }

            item {
                LastCrashLogCard(
                    colors = colors,
                    onOpenDiagnosticLogs = onNavigateDiagnosticLogs
                )
            }

            item {
                SettingsNavCard(
                    title = "Live Diagnostic Logs (Ring Buffer)",
                    subtitle = "Filter by Hub/Severity, copy or export redacted .log / .txt reports",
                    icon = Icons.Default.BugReport,
                    colors = colors,
                    onClick = onNavigateDiagnosticLogs
                )
            }

            // 4. Platform & Configuration Navigation Cards
            item {
                SectionHeader(title = "MSP PLATFORM & SECURITY SETTINGS", colors = colors)
            }

            item {
                SettingsNavCard(
                    title = "Client Workspaces (MSP)",
                    subtitle = "Active: ${activeWorkspace.name} (${activeWorkspace.clientCode}) • ${workspaces.size} configured",
                    icon = Icons.Default.Domain,
                    colors = colors,
                    onClick = onNavigateWorkspaces
                )
            }

            item {
                SettingsNavCard(
                    title = "Vault & Workspace Backup / Restore",
                    subtitle = "Encrypted .slingerbackup archive (Argon2id + AES-256-GCM)",
                    icon = Icons.Default.Backup,
                    colors = colors,
                    onClick = onNavigateBackupRestore
                )
            }

            item {
                SettingsNavCard(
                    title = "Offline Databases & LLM Assets",
                    subtitle = "IEEE OUI, CVE signatures, GeoIP ASN & Gemini Nano / LiteRT weights",
                    icon = Icons.Default.Storage,
                    colors = colors,
                    onClick = onNavigateOfflineAssets
                )
            }

            item {
                SettingsNavCard(
                    title = "Interface Binding & Bastion Proxy",
                    subtitle = "Pin socket traffic to Wi-Fi/Ethernet/Cellular & SSH SOCKS5 proxy",
                    icon = Icons.Default.Router,
                    colors = colors,
                    onClick = onNavigateNetworkRouting
                )
            }

            item {
                SettingsNavCard(
                    title = "Appearance & Glassmorphism Theme",
                    subtitle = "Toggle NOC Dark, Daylight White, and blur intensity",
                    icon = Icons.Default.Palette,
                    colors = colors,
                    onClick = onOpenAppearance
                )
            }

            item {
                SettingsNavCard(
                    title = "Security & Master Passphrase",
                    subtitle = "Update vault key derivation, PBKDF2 iterations & biometrics",
                    icon = Icons.Default.Lock,
                    colors = colors,
                    onClick = onOpenPassphrase
                )
            }

            item {
                SettingsNavCard(
                    title = "External AI & PII Proxy Guardrail",
                    subtitle = "Zero-leakage local regex PII scrubber for cloud AI queries",
                    icon = Icons.Default.AutoAwesome,
                    colors = colors,
                    onClick = {
                        openExternalUrl(
                            context = context,
                            url = PRIVACY_POLICY_URL,
                            label = "Privacy Policy",
                            snackbarHostState = snackbarHostState,
                            scope = coroutineScope
                        )
                    }
                )
            }

            item {
                SettingsNavCard(
                    title = "Product Page & Documentation",
                    subtitle = "enterweb.in/products/enterweb-slinger • Published by Enterweb",
                    icon = Icons.Default.Public,
                    colors = colors,
                    onClick = {
                        openExternalUrl(
                            context = context,
                            url = PRODUCT_PAGE_URL,
                            label = "Product Page",
                            snackbarHostState = snackbarHostState,
                            scope = coroutineScope
                        )
                    }
                )
            }

            item {
                SettingsNavCard(
                    title = "About Enterweb Slinger & Privacy Policy",
                    subtitle = "Version 1.0.0 • API ${android.os.Build.VERSION.SDK_INT} (min 34, target 37) • Enterweb • enterweb.in/app-privacy-policy",
                    icon = Icons.Default.Info,
                    colors = colors,
                    onClick = {
                        openExternalUrl(
                            context = context,
                            url = PRIVACY_POLICY_URL,
                            label = "Privacy Policy",
                            snackbarHostState = snackbarHostState,
                            scope = coroutineScope
                        )
                    }
                )
            }
        }
    }

    if (showVpnDisclosureDialog) {
        AlertDialog(
            onDismissRequest = { showVpnDisclosureDialog = false },
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false
            ),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = colors.accentCyan)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "VPN SERVICE DATA DISCLOSURE",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Column {
                    Text(
                        "Enterweb Slinger requests Android's VpnService API strictly for user-initiated enterprise VPN tunnel profiles and local network diagnostic routing.",
                        color = colors.textPrimary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "• Data accessed: Only network traffic packets routed through the local TUN interface during an active session you start.\n" +
                            "• Data collection & sharing: Enterweb does not collect, inspect in the background, log, sell, or share traffic, DNS queries, browsing activity, or personal data with Enterweb servers or third parties.\n" +
                            "• Routing & control: Only protocols with an active end-to-end encrypted data plane are permitted to route device traffic; unsupported or legacy backends are blocked. Active sessions display a persistent notification with one-tap disconnect.",
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            openExternalUrl(
                                context = context,
                                url = PRIVACY_POLICY_URL,
                                label = "Privacy Policy",
                                snackbarHostState = snackbarHostState,
                                scope = coroutineScope
                            )
                        }
                    ) {
                        Text(
                            "VIEW PRIVACY POLICY",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vpnDisclosurePrefs.edit { putBoolean("accepted", true) }
                        showVpnDisclosureDialog = false
                        val prepareIntent = VpnService.prepare(context)
                        if (prepareIntent != null) {
                            vpnPrepareLauncher.launch(prepareIntent)
                        } else {
                            readinessRepository.refreshAll()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentCyan,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text("ACCEPT & CONTINUE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showVpnDisclosureDialog = false }) {
                    Text("DECLINE", fontSize = 11.sp)
                }
            },
            containerColor = colors.surfaceGlassElevated
        )
    }
}

@Composable
private fun OverallScoreCard(
    score: `in`.enterweb.slinger.core.network.readiness.OverallReadinessScore,
    onRecheck: () -> Unit,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    val statusColor = when (score.status) {
        ReadinessStatus.READY -> colors.accentEmerald
        ReadinessStatus.DEGRADED_OPTIONAL -> colors.accentAmber
        ReadinessStatus.BLOCKED -> colors.accentRed
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "OVERALL SYSTEM READINESS",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${score.readyCount}/${score.totalCount} Systems Ready",
                            color = statusColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                GlassButton(onClick = onRecheck) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("RE-CHECK", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LinearProgressIndicator(
                progress = { score.scoreRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = statusColor,
                trackColor = colors.surfaceGlass
            )

            Spacer(modifier = Modifier.height(8.dp))

            val subtitleText = when (score.status) {
                ReadinessStatus.READY -> "All critical permissions and hardware interfaces are active."
                ReadinessStatus.DEGRADED_OPTIONAL -> "${score.degradedCount} optional subsystem(s) degraded; core LAN/WAN tools operational."
                ReadinessStatus.BLOCKED -> "${score.blockedCount} critical permission(s) blocked; resolve to enable full scanner capabilities."
            }
            Text(text = subtitleText, color = colors.textSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ReadinessItemCard(
    item: ReadinessCheckItem,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onAction: () -> Unit
) {
    val statusColor = when (item.status) {
        ReadinessStatus.READY -> colors.accentEmerald
        ReadinessStatus.DEGRADED_OPTIONAL -> colors.accentAmber
        ReadinessStatus.BLOCKED -> colors.accentRed
    }

    val icon = when (item.status) {
        ReadinessStatus.READY -> Icons.Default.CheckCircle
        ReadinessStatus.DEGRADED_OPTIONAL -> Icons.Default.Warning
        ReadinessStatus.BLOCKED -> Icons.Default.Error
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier
                        .size(20.dp)
                        .padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = item.title,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.explanation,
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                    val inst = item.instructions
                    if (!inst.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = inst,
                            color = colors.accentCyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            val actLabel = item.actionLabel
            if (actLabel != null && item.status != ReadinessStatus.READY) {
                Spacer(modifier = Modifier.width(8.dp))
                GlassButton(
                    onClick = onAction,
                    accentColor = statusColor
                ) {
                    Text(
                        text = actLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsNavCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceGlass)
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors
) {
    Text(
        text = title,
        color = colors.accentCyan,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun LastCrashLogCard(
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onOpenDiagnosticLogs: () -> Unit
) {
    val context = LocalContext.current
    var crashLogContent by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashLogContent = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val file = java.io.File(context.filesDir, "last_crash.log")
                if (file.exists()) file.readText().take(32_768) else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                    hub = "SYSTEM",
                    module = "SettingsHub",
                    message = "Failed to read crash log: ${e.javaClass.simpleName} - ${e.message}"
                )
                null
            }
        }
    }

    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (crashLogContent != null) Icons.Default.BugReport else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (crashLogContent != null) colors.accentRed else colors.accentEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (crashLogContent != null) "UNCAUGHT CRASH RECORDED" else "NO UNCAUGHT CRASHES RECORDED",
                        color = if (crashLogContent != null) colors.accentRed else colors.accentEmerald,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (crashLogContent != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Slinger Crash Log", crashLogContent))
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Log", tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "Enterweb Slinger Crash Log")
                                    putExtra(Intent.EXTRA_TEXT, crashLogContent)
                                }
                                context.startActivity(Intent.createChooser(intent, "Export Crash Log"))
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Export Log", tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = {
                                try {
                                    java.io.File(context.filesDir, "last_crash.log").delete()
                                    crashLogContent = null
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                                        hub = "SYSTEM",
                                        module = "SettingsHub",
                                        message = "Failed to delete crash log: ${e.message}"
                                    )
                                }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Clear Log", tint = colors.accentRed, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (crashLogContent != null) {
                Text(
                    text = crashLogContent ?: "",
                    color = colors.textPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 10,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                        .padding(8.dp)
                )
            } else {
                Text(
                    text = "System is operating normally. Process exceptions are caught and flushed to the rotating local ring-buffer log.",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(onClick = onOpenDiagnosticLogs) {
                Icon(Icons.Default.BugReport, contentDescription = null, modifier = Modifier.size(15.dp), tint = colors.accentCyan)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open Live Diagnostic Logs", fontSize = 11.sp, color = colors.accentCyan)
            }
        }
    }
}

