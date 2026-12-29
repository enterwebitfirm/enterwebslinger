package `in`.enterweb.slinger.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.GlassTopAppBar
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.security.logging.LogSeverity
import `in`.enterweb.slinger.core.security.logging.SlingerLogEntry
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hubFilters = listOf("ALL", "PULSE", "PROBE", "OPERATE", "DEFEND", "AIOPS", "SYSTEM")

@Composable
fun DiagnosticLogScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalSlingerGlassColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val allEntries by SlingerLogger.entriesFlow.collectAsState()
    var selectedHub by remember { mutableStateOf("ALL") }
    var selectedSeverity by remember { mutableStateOf(LogSeverity.DEBUG) }
    var searchQuery by remember { mutableStateOf("") }
    var showClearConfirm by remember { mutableStateOf(false) }
    var lastCrashSummary by remember { mutableStateOf<String?>(null) }
    var pendingExportExt by remember { mutableStateOf("log") }

    LaunchedEffect(Unit) {
        lastCrashSummary = withContext(Dispatchers.IO) {
            runCatching {
                val f = File(context.filesDir, "last_crash.log")
                if (f.exists()) f.readText().take(4_096) else null
            }.getOrNull()
        }
    }

    val filteredEntries = remember(allEntries, selectedHub, selectedSeverity, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        allEntries.asReversed().filter { entry ->
            entry.severity.level >= selectedSeverity.level &&
                (selectedHub == "ALL" || entry.hub.equals(selectedHub, ignoreCase = true)) &&
                (q.isEmpty() ||
                    entry.message.lowercase(Locale.US).contains(q) ||
                    entry.module.lowercase(Locale.US).contains(q) ||
                    (entry.protocol?.lowercase(Locale.US)?.contains(q) == true) ||
                    (entry.errorCode?.lowercase(Locale.US)?.contains(q) == true))
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val payload = buildExportPayload(selectedHub, selectedSeverity, searchQuery, lastCrashSummary)
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } != null
                }.getOrDefault(false)
                snackbarHostState.showSnackbar(
                    if (ok) "Exported diagnostic .$pendingExportExt report." else "Failed to write export file."
                )
            }
        }
    }

    val diskKb = remember(allEntries.size) { SlingerLogger.getDiskUsageBytes() / 1024L }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = "LIVE DIAGNOSTIC LOGS",
                subtitle = "${filteredEntries.size}/${allEntries.size} entries • ${diskKb} KB / 5120 KB • PII Redacted",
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
                    IconButton(onClick = {
                        val payload = buildExportPayload(selectedHub, selectedSeverity, searchQuery, lastCrashSummary)
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("Enterweb Slinger Logs", payload))
                        scope.launch { snackbarHostState.showSnackbar("Copied ${filteredEntries.size} redacted log lines.") }
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Logs", tint = colors.accentCyan)
                    }
                    IconButton(onClick = {
                        pendingExportExt = "log"
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                        exportLauncher.launch("slinger_diag_$stamp.log")
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "Export .log", tint = colors.accentCyan)
                    }
                    IconButton(onClick = {
                        val payload = buildExportPayload(selectedHub, selectedSeverity, searchQuery, lastCrashSummary)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Enterweb Slinger Diagnostic Logs")
                            putExtra(Intent.EXTRA_TEXT, payload.take(64_000))
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Share Diagnostic Logs (.txt)"))
                        }.onFailure {
                            scope.launch { snackbarHostState.showSnackbar("No share target available.") }
                        }
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share .txt", tint = colors.accentCyan)
                    }
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear Logs", tint = colors.accentRed)
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
                .background(
                    Brush.verticalGradient(colors = listOf(colors.backgroundStart, colors.backgroundEnd))
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (!lastCrashSummary.isNullOrBlank()) {
                GlassCard(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.BugReport, contentDescription = null, tint = colors.accentRed, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Previous uncaught crash captured. Included in exports & copy.",
                            color = colors.accentRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter message, protocol, error code...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Hub filter row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                hubFilters.forEach { hub ->
                    FilterChip(
                        selected = selectedHub == hub,
                        onClick = { selectedHub = hub },
                        label = { Text(hub, fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accentCyan.copy(alpha = 0.2f),
                            selectedLabelColor = colors.accentCyan
                        )
                    )
                }
            }

            // Severity filter row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LogSeverity.entries.forEach { sev ->
                    val chipColor = when (sev) {
                        LogSeverity.ERROR -> colors.accentRed
                        LogSeverity.WARN -> colors.accentAmber
                        LogSeverity.INFO -> colors.accentEmerald
                        LogSeverity.DEBUG -> colors.accentCyan
                    }
                    FilterChip(
                        selected = selectedSeverity == sev,
                        onClick = { selectedSeverity = sev },
                        label = { Text(">= ${sev.tag}", fontSize = 10.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipColor.copy(alpha = 0.2f),
                            selectedLabelColor = chipColor
                        )
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        pendingExportExt = "txt"
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                        exportLauncher.launch("slinger_diag_$stamp.txt")
                    },
                    label = { Text("Export .txt", fontSize = 10.sp, fontFamily = FontFamily.Monospace) }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredEntries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No log entries match the current filters.",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredEntries) { entry ->
                        DiagnosticLogRow(entry = entry)
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Diagnostic Logs?", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
            text = { Text("This deletes the in-memory ring buffer and rotating disk log file.", color = colors.textSecondary, fontSize = 12.sp) },
            confirmButton = {
                TextButton(onClick = {
                    SlingerLogger.clear()
                    showClearConfirm = false
                    scope.launch { snackbarHostState.showSnackbar("Diagnostic logs cleared.") }
                }) {
                    Text("Clear", color = colors.accentRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun DiagnosticLogRow(entry: SlingerLogEntry) {
    val colors = LocalSlingerGlassColors.current
    val sevColor = when (entry.severity) {
        LogSeverity.ERROR -> colors.accentRed
        LogSeverity.WARN -> colors.accentAmber
        LogSeverity.INFO -> colors.accentEmerald
        LogSeverity.DEBUG -> colors.textSecondary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
            .border(1.dp, sevColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "[${entry.severity.tag}] ${entry.hub}/${entry.module}",
                color = sevColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = entry.timestampIso.substringAfter('T').removeSuffix("Z"),
                color = colors.textSecondary,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        if (!entry.protocol.isNullOrBlank() || entry.latencyMs != null || !entry.errorCode.isNullOrBlank()) {
            val meta = buildList {
                entry.protocol?.let { add("proto=$it") }
                entry.latencyMs?.let { add("${it}ms") }
                entry.errorCode?.let { add(it) }
            }.joinToString(" • ")
            Text(
                text = meta,
                color = colors.accentCyan,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = entry.message,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

private fun buildExportPayload(
    hubFilter: String,
    minSeverity: LogSeverity,
    query: String,
    lastCrash: String?
): String = buildString {
    append(SlingerLogger.exportFormattedText(hubFilter = hubFilter, minSeverity = minSeverity, query = query))
    if (!lastCrash.isNullOrBlank()) {
        appendLine()
        appendLine("=== LAST RECORDED CRASH ===")
        appendLine(lastCrash)
    }
}
