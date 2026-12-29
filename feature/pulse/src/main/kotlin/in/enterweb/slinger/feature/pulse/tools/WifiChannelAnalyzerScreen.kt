package `in`.enterweb.slinger.feature.pulse.tools

import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.components.UniversalReportExporterSheet
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.pulse.engine.ScannedAccessPoint
import kotlinx.coroutines.launch

@Composable
fun WifiChannelAnalyzerScreen(
    modifier: Modifier = Modifier,
    viewModel: WifiAnalyzerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedMainTab by remember { mutableIntStateOf(0) } // 0: Channel Graphs, 1: Roaming Log
    var selectedBandIndex by remember { mutableIntStateOf(0) } // 0: 2.4 GHz, 1: 5 GHz, 2: 6 GHz
    var selectedAp by remember { mutableStateOf<ScannedAccessPoint?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.triggerFreshScan()
    }

    val bands = listOf("2.4 GHz", "5 GHz", "6 GHz")
    val currentSummary = state.summaries.getOrNull(selectedBandIndex)
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) Color(0xFF070B12) else Color.White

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
                    text = "WI-FI CONGESTION & ROAMING",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = if (state.currentSsid != null) {
                        "Connected: ${state.currentSsid} (${state.currentBand} Ch ${state.currentChannel}) | ${state.currentRssi} dBm"
                    } else {
                        "Not connected to Wi-Fi infrastructure"
                    },
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Scan", tint = colors.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Permission Banner
        LocalNetworkPermissionBanner(
            status = state.permissionStatus,
            onRequestPermission = {
                permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray())
            }
        )

        // Location Disabled Warning
        if (!state.isLocationEnabled) {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.accentAmber.copy(alpha = 0.15f)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.accentAmber, RoundedCornerShape(8.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Default.LocationOff, contentDescription = null, tint = colors.accentAmber)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "LOCATION SERVICES DISABLED",
                            color = colors.accentAmber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Android requires device Location to be turned ON to return nearby Wi-Fi AP scan results.",
                            color = colors.textPrimary,
                            fontSize = 10.sp
                        )
                    }
                    Button(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentAmber, contentColor = onAccentFg)
                    ) {
                        Icon(imageVector = Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("ENABLE", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Scan Cooldown Indicator
        if (state.cooldownSeconds > 0) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Android Wi-Fi scan throttling active (max 4 scans / 2 min).",
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "Cooldown: ${state.cooldownSeconds}s",
                        color = colors.accentAmber,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Main Navigation Tab (Channel Graphs vs Roaming Log)
        TabRow(
            selectedTabIndex = selectedMainTab,
            containerColor = colors.surfaceGlass,
            contentColor = colors.accentCyan,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedMainTab]),
                    color = colors.accentCyan
                )
            }
        ) {
            Tab(
                selected = selectedMainTab == 0,
                onClick = { selectedMainTab = 0 },
                text = { Text("CHANNEL SPECTRUM", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = selectedMainTab == 1,
                onClick = { selectedMainTab = 1 },
                text = {
                    Text(
                        "ROAMING LOG (${state.roamingEvents.size})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (selectedMainTab == 0) {
            // Band Selector (2.4 GHz, 5 GHz, 6 GHz)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                bands.forEachIndexed { idx, bandName ->
                    val isSelected = selectedBandIndex == idx
                    val count = state.summaries.getOrNull(idx)?.totalAps ?: 0
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (isSelected) colors.accentCyan.copy(alpha = 0.18f) else colors.surfaceGlassElevated,
                                RoundedCornerShape(6.dp)
                            )
                            .border(
                                1.dp,
                                if (isSelected) colors.accentCyan else colors.borderHairline,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                selectedBandIndex = idx
                                selectedAp = null
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$bandName ($count)",
                            color = if (isSelected) colors.accentCyan else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Optimal Recommendation Bar
            currentSummary?.let { summary ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "RECOMMENDED: CH ${summary.recommendedChannel}",
                                    color = colors.accentEmerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "(${summary.totalAps} APs in ${summary.band})",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(
                                text = "Interference minimization algorithm across co-channel & adjacent APs",
                                color = colors.textSecondary,
                                fontSize = 9.sp
                            )
                        }

                        NocStatusBadge(
                            status = if (summary.congestionScorePercent > 50) NocStatus.WARNING else NocStatus.HEALTHY,
                            label = "${summary.congestionScorePercent}% CONGESTED"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Real Channel Bell Curves Canvas (Strictly Clipped to 240.dp container)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .clipToBounds()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            ) {
                val aps = currentSummary?.accessPoints ?: emptyList()
                val band = bands[selectedBandIndex]

                if (aps.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (state.isScanning) "Scanning $band channels..." else "No APs detected on $band.\nTap refresh button above.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    WifiChannelSpectrumCanvas(
                        band = band,
                        accessPoints = aps,
                        selectedBssid = selectedAp?.bssid,
                        onSelectAp = { ap ->
                            selectedAp = ap
                            coroutineScope.launch {
                                val idx = aps.indexOfFirst { it.bssid == ap.bssid }
                                if (idx >= 0) {
                                    listState.animateScrollToItem(idx)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Interactive Tooltip Overlay when an AP is selected
                selectedAp?.let { ap ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(colors.surfaceGlass.copy(alpha = 0.94f), RoundedCornerShape(6.dp))
                            .border(1.dp, colors.accentCyan, RoundedCornerShape(6.dp))
                            .padding(8.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = ap.ssid,
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(
                                    onClick = { selectedAp = null },
                                    modifier = Modifier.size(16.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = colors.textSecondary, modifier = Modifier.size(12.dp))
                                }
                            }
                            Text(
                                text = "BSSID: ${ap.bssid} | ${ap.rssiDbm} dBm",
                                color = colors.textPrimary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Ch ${ap.channel} (${ap.channelWidthMhz} MHz) • ${ap.wifiStandard}",
                                color = colors.accentEmerald,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Access Points List
            val aps = currentSummary?.accessPoints ?: emptyList()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(aps, key = { it.bssid }) { ap ->
                    val isSelected = (selectedAp?.bssid == ap.bssid)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (isSelected) colors.accentCyan else colors.borderHairline,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                selectedAp = if (isSelected) null else ap
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = ap.ssid,
                                        color = if (isSelected) colors.accentCyan else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(colors.accentCyan.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                            .border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "CH ${ap.channel}",
                                            color = colors.accentCyan,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                NocStatusBadge(
                                    status = if (ap.rssiDbm >= -65) NocStatus.HEALTHY else if (ap.rssiDbm >= -78) NocStatus.WARNING else NocStatus.CRITICAL,
                                    label = "${ap.rssiDbm} dBm"
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "BSSID: ${ap.bssid}${ap.vendor?.let { " ($it)" } ?: ""}",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "${ap.channelWidthMhz} MHz | ${ap.wifiStandard}",
                                    color = colors.accentEmerald,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Text(
                                text = "Security: ${ap.security}",
                                color = colors.textSecondary,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        } else {
            // Roaming Timeline View
            Column(modifier = Modifier.weight(1f)) {
                // Roaming Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LOGGED: ${state.roamingEvents.size} EVENTS",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.roamingEvents.isNotEmpty()) {
                            Button(
                                onClick = { viewModel.clearRoamingHistory() },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceGlassElevated, contentColor = colors.textSecondary),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .height(28.dp)
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp)),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Clear", modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("CLEAR", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            }
                        }

                        Button(
                            onClick = { showExportSheet = true },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan.copy(alpha = 0.15f), contentColor = colors.accentCyan),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .height(28.dp)
                                .border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp)),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = "Export", modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("EXPORT AUDIT", fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                if (state.roamingEvents.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(imageVector = Icons.Default.WifiTethering, contentDescription = null, tint = colors.textSecondary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Awaiting AP handoff events...\nWalk around facility to trigger BSSID/channel roaming.\nSticky client and reassociation alerts will appear here.",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(state.roamingEvents) { event ->
                            val eventStatus = when (event.eventType) {
                                "INTER_AP_ROAM" -> NocStatus.HEALTHY
                                "CHANNEL_PHY_SHIFT" -> NocStatus.ACTIVE
                                "DISCONNECT_RECONNECT" -> NocStatus.CRITICAL
                                "STICKY_CLIENT_WARNING" -> NocStatus.WARNING
                                else -> if (event.isUpgrade) NocStatus.HEALTHY else NocStatus.WARNING
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = event.timestamp,
                                            color = colors.accentCyan,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        NocStatusBadge(
                                            status = eventStatus,
                                            label = event.eventType.replace('_', ' ')
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        if (event.handoffDurationMs > 0) {
                                            Text(
                                                text = "${event.handoffDurationMs} ms handoff",
                                                color = colors.textSecondary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        NocStatusBadge(
                                            status = if (event.isUpgrade) NocStatus.HEALTHY else NocStatus.WARNING,
                                            label = event.rssiDelta
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "From: ${event.fromBssid} -> To: ${event.toBssid}",
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "Transition: ${event.fromChannel} -> ${event.toChannel} | Speed: ${event.linkSpeedChange}",
                                        color = colors.accentEmerald,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    if (!event.details.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = event.details,
                                            color = if (event.eventType == "STICKY_CLIENT_WARNING") colors.accentAmber else colors.textSecondary,
                                            fontSize = 10.sp,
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

    if (showExportSheet) {
        UniversalReportExporterSheet(
            defaultFileName = "Wifi_Roaming_Audit_${System.currentTimeMillis()}",
            initialTitle = "Wi-Fi Roaming & Handoff Audit Report",
            onDocumentCreated = { uri, format ->
                coroutineScope.launch {
                    val mapped = when (format.name) {
                        "PDF" -> ExportFormat.PDF
                        "MARKDOWN" -> ExportFormat.MARKDOWN
                        "HTML" -> ExportFormat.HTML
                        "CSV" -> ExportFormat.CSV
                        "JSON" -> ExportFormat.JSON
                        else -> ExportFormat.MARKDOWN
                    }
                    val ok = viewModel.exportRoamingReport(uri, mapped)
                    android.widget.Toast.makeText(
                        context,
                        if (ok) "Roaming report exported" else "Export failed",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    showExportSheet = false
                }
            },
            onDismiss = { showExportSheet = false }
        )
    }
}

@Composable
fun WifiChannelSpectrumCanvas(
    band: String,
    accessPoints: List<ScannedAccessPoint>,
    selectedBssid: String? = null,
    onSelectAp: (ScannedAccessPoint) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val glassColors = LocalSlingerGlassColors.current
    val currentOnSelectAp by rememberUpdatedState(onSelectAp)
    val channelRange = when (band) {
        "2.4 GHz" -> 1..14
        "5 GHz" -> 36..165
        else -> 1..233
    }

    val minChannel = channelRange.first
    val maxChannel = channelRange.last
    val totalChannels = (maxChannel - minChannel + 1).toFloat()

    val seriesPalette = listOf(
        glassColors.accentCyan,
        glassColors.accentEmerald,
        glassColors.accentAmber,
        if (glassColors.isDark) Color(0xFF818CF8) else Color(0xFF4F46E5), // Indigo (AA+ in Light)
        if (glassColors.isDark) Color(0xFFF472B6) else Color(0xFFBE185D), // Pink/Magenta (AA+ in Light)
        if (glassColors.isDark) Color(0xFF38BDF8) else Color(0xFF0369A1), // Sky Blue (AA+ in Light)
        glassColors.accentPurple
    )

    val labelArgb = glassColors.textSecondary.toArgb()
    val labelPaint = remember(labelArgb) {
        Paint().apply {
            color = labelArgb
            textSize = 24f
            isAntiAlias = true
            typeface = Typeface.MONOSPACE
        }
    }

    Canvas(
        modifier = modifier
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .pointerInput(accessPoints, band) {
                detectTapGestures { tapOffset ->
                    val w = size.width
                    // Find closest AP by horizontal channel position
                    val clicked = accessPoints.minByOrNull { ap ->
                        val centerRatio = ((ap.channel - minChannel).toFloat() / totalChannels).coerceIn(0f, 1f)
                        val centerX = centerRatio * w
                        kotlin.math.abs(tapOffset.x - centerX)
                    }
                    if (clicked != null) {
                        currentOnSelectAp(clicked)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height

        val bottomY = h - 28f
        val topY = 20f
        val plotHeight = bottomY - topY

        // Draw dBm grid lines (-90, -70, -50, -30)
        listOf(-90, -70, -50, -30).forEach { dbm ->
            val y = bottomY - ((dbm - (-100f)) / 80f) * plotHeight
            drawLine(
                color = glassColors.borderHairline.copy(alpha = 0.5f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
            drawContext.canvas.nativeCanvas.drawText("${dbm}dBm", 4f, y - 4f, labelPaint)
        }

        // Draw Channel Bell Curves
        accessPoints.forEachIndexed { idx, ap ->
            val centerRatio = ((ap.channel - minChannel).toFloat() / totalChannels).coerceIn(0f, 1f)
            val centerX = centerRatio * w

            val rssiClamped = ap.rssiDbm.toFloat().coerceIn(-100f, -20f)
            val peakY = bottomY - ((rssiClamped - (-100f)) / 80f) * plotHeight

            val halfWidthChannels = (ap.channelWidthMhz / 10f).coerceAtLeast(1.5f)
            val halfWidthPx = (halfWidthChannels / totalChannels) * w

            val isSelected = (selectedBssid == ap.bssid)
            val color = if (isSelected) glassColors.accentCyan else seriesPalette[idx % seriesPalette.size]

            val path = Path().apply {
                moveTo((centerX - halfWidthPx).coerceAtLeast(0f), bottomY)
                cubicTo(
                    centerX - (halfWidthPx * 0.4f), bottomY,
                    centerX - (halfWidthPx * 0.2f), peakY,
                    centerX, peakY
                )
                cubicTo(
                    centerX + (halfWidthPx * 0.2f), peakY,
                    centerX + (halfWidthPx * 0.4f), bottomY,
                    (centerX + halfWidthPx).coerceAtMost(w), bottomY
                )
                close()
            }

            drawPath(
                path = path,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = if (isSelected) 0.55f else 0.35f),
                        color.copy(alpha = if (isSelected) 0.15f else 0.05f)
                    ),
                    startY = peakY,
                    endY = bottomY
                )
            )

            drawPath(
                path = path,
                color = color,
                style = Stroke(width = if (isSelected) 4f else 2f)
            )
        }

        // Channel axis ticks and labels
        val sampleChannels = when (band) {
            "2.4 GHz" -> listOf(1, 3, 6, 9, 11, 13, 14)
            "5 GHz" -> listOf(36, 44, 52, 60, 100, 116, 132, 149, 157, 165)
            else -> listOf(1, 33, 65, 97, 129, 161, 193, 225)
        }

        sampleChannels.forEach { ch ->
            if (ch in minChannel..maxChannel) {
                val ratio = (ch - minChannel).toFloat() / totalChannels
                val x = ratio * w
                drawLine(
                    color = glassColors.textSecondary.copy(alpha = 0.5f),
                    start = Offset(x, bottomY),
                    end = Offset(x, bottomY + 6f),
                    strokeWidth = 1.5f
                )
                drawContext.canvas.nativeCanvas.drawText("$ch", x - 10f, bottomY + 24f, labelPaint)
            }
        }
    }
}
