package `in`.enterweb.slinger.feature.probe.tools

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.components.UniversalReportExporterSheet
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.feature.probe.engine.MtrHopStats
import `in`.enterweb.slinger.feature.probe.engine.PingMode
import java.util.Locale

@Composable
fun MultiProtocolPingMtrScreen(
    modifier: Modifier = Modifier,
    viewModel: PingViewModel = hiltViewModel(),
) {
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) Color(0xFF070B12) else Color.White
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showExportSheet by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "MULTI-PROTOCOL PING & WINMTR",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Continuous Hop-by-Hop Tracing & Welford Rolling Statistics",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh / Restart", tint = colors.accentCyan)
                }
                IconButton(onClick = { showExportSheet = true }) {
                    Icon(imageVector = Icons.Default.Download, contentDescription = "Export Report", tint = colors.accentCyan)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tab selection (Ping vs MTR)
        TabRow(
            selectedTabIndex = if (state.selectedTab == PingToolTab.PING) 0 else 1,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan,
        ) {
            Tab(
                selected = state.selectedTab == PingToolTab.PING,
                onClick = { viewModel.setTab(PingToolTab.PING) },
                text = { Text("LIVE PING", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
            )
            Tab(
                selected = state.selectedTab == PingToolTab.MTR,
                onClick = { viewModel.setTab(PingToolTab.MTR) },
                text = { Text("CONTINUOUS WINMTR", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = state.target,
                onValueChange = { viewModel.updateTarget(it) },
                label = { Text("Target Host / IP") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (state.selectedTab == PingToolTab.PING) {
                OutlinedTextField(
                    value = state.count.toString(),
                    onValueChange = { viewModel.updateCount(it.toIntOrNull() ?: 10) },
                    label = { Text("Count") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(75.dp),
                )
            }
        }

        // Entity chaining quick chips
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntityChip(
                entity = NetworkEntity.Ipv4("1.1.1.1"),
                onClick = { viewModel.updateTarget(it.rawValue) },
            )
            EntityChip(
                entity = NetworkEntity.Ipv4("8.8.8.8"),
                onClick = { viewModel.updateTarget(it.rawValue) },
            )
            EntityChip(
                entity = NetworkEntity.Domain("slinger.enterweb.in"),
                onClick = { viewModel.updateTarget(it.rawValue) },
            )
        }

        if (state.selectedTab == PingToolTab.PING) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Pair("ICMP", PingMode.ICMP),
                    Pair("TCP:443", PingMode.TCP_FALLBACK),
                    Pair("HTTP(S)", PingMode.HTTP_HEAD),
                ).forEach { (label, mode) ->
                    Box(
                        modifier = Modifier
                            .background(
                                if (state.mode == mode) colors.accentCyan.copy(alpha = 0.2f) else colors.surfaceGlassElevated,
                                RoundedCornerShape(6.dp),
                            )
                            .border(
                                1.dp,
                                if (state.mode == mode) colors.accentCyan else colors.borderHairline,
                                RoundedCornerShape(6.dp),
                            )
                            .clickable { viewModel.setMode(mode) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (state.mode == mode) colors.accentCyan else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (state.errorMessage != null) {
            Text(text = state.errorMessage ?: "", color = colors.accentRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Controls bar
        if (state.selectedTab == PingToolTab.PING) {
            if (!state.isRunning) {
                Button(
                    onClick = { viewModel.startPing() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(text = "START PING STREAM", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { viewModel.stop() },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(text = "STOP PING", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    NocStatusBadge(
                        status = NocStatus.ACTIVE,
                        label = state.mode.name,
                    )
                }
            }
        } else {
            // MTR Controls: Start / Pause / Resume / Stop / Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!state.isRunning) {
                    Button(
                        onClick = { viewModel.startMtr() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = onAccentFg)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = if (state.isPaused) "RESUME MTR" else "START MTR", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                } else {
                    Button(
                        onClick = { viewModel.pauseMtr() },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentAmber, contentColor = onAccentFg),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(imageVector = Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "PAUSE", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { viewModel.stop() },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "STOP", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }

                Button(
                    onClick = { viewModel.resetMtr() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceGlassElevated, contentColor = colors.textPrimary)
                ) {
                    Icon(imageVector = Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "RESET", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (state.selectedTab == PingToolTab.PING) {
            val summary = state.summary
            if (summary != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "LIVE STATISTICS", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = "Jitter: ${String.format(Locale.US, "%.2f", summary.jitterMs)} ms",
                                color = colors.accentAmber,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Min: ${String.format(Locale.US, "%.1f", summary.minMs)} ms | Avg: ${String.format(Locale.US, "%.1f", summary.avgMs)} ms | Max: ${String.format(Locale.US, "%.1f", summary.maxMs)} ms",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "StdDev: ${String.format(Locale.US, "%.1f", summary.stdDevMs)} ms | Loss: ${String.format(Locale.US, "%.1f", summary.lossPercent)}% (${summary.received}/${summary.transmitted})",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(state.results) { result ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "SEQ ${result.seq}: ",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                            )
                            if (result.isTimeout) {
                                Text(text = "Request timed out", color = colors.accentRed, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            } else {
                                Text(
                                    text = "from ${result.fromHost}",
                                    color = colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f),
                                )
                                if (result.ttl > 0) {
                                    Text(text = "TTL=${result.ttl} ", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                NocStatusBadge(
                                    status = when {
                                        result.timeMs < 50f -> NocStatus.HEALTHY
                                        result.timeMs < 150f -> NocStatus.WARNING
                                        else -> NocStatus.CRITICAL
                                    },
                                    label = "${String.format(Locale.US, "%.1f", result.timeMs)} ms",
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Continuous WinMTR Hop Table
            if (state.mtrHops.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (state.isRunning) "Tracing hops to ${state.target}..." else "Press 'START MTR' to begin continuous hop path diagnostics.",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.mtrHops, key = { it.hop }) { hop ->
                        MtrHopRow(hop = hop, colors = colors, onTargetSelected = { viewModel.updateTarget(it) })
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        UniversalReportExporterSheet(
            onExportFormatSelected = { _ ->
                showExportSheet = false
            },
            onDismiss = { showExportSheet = false },
        )
    }
}

@Composable
fun MtrHopRow(
    hop: MtrHopStats,
    colors: `in`.enterweb.slinger.core.designsystem.theme.SlingerGlassColors,
    onTargetSelected: (String) -> Unit
) {
    val borderColor = when {
        hop.isDownstreamLoss -> colors.accentRed
        hop.isRateLimited -> colors.accentAmber
        hop.isDestination -> colors.accentEmerald
        else -> colors.borderHairline
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(8.dp),
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "#${hop.hop}${if (hop.isDestination) " [DEST]" else ""}",
                            color = if (hop.isDestination) colors.accentEmerald else colors.accentCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Column {
                        Text(
                            text = if (hop.host != hop.ip) hop.host else hop.ip,
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hop.host != hop.ip && hop.ip != "*") {
                            Text(
                                text = hop.ip,
                                color = colors.accentCyan,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.clickable { onTargetSelected(hop.ip) }
                            )
                        }
                    }
                }

                // Loss badge with rate-limiting diagnosis
                when {
                    hop.isRateLimited -> {
                        NocStatusBadge(
                            status = NocStatus.WARNING,
                            label = "${String.format(Locale.US, "%.0f", hop.lossPercent)}% (RATE-LMT)"
                        )
                    }
                    hop.isDownstreamLoss -> {
                        NocStatusBadge(
                            status = NocStatus.CRITICAL,
                            label = "${String.format(Locale.US, "%.0f", hop.lossPercent)}% LOSS"
                        )
                    }
                    hop.lossPercent > 0f -> {
                        NocStatusBadge(
                            status = NocStatus.WARNING,
                            label = "${String.format(Locale.US, "%.0f", hop.lossPercent)}% LOSS"
                        )
                    }
                    else -> {
                        NocStatusBadge(
                            status = NocStatus.HEALTHY,
                            label = "0% LOSS"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Welford statistics row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Snt/Rcv: ${hop.sent}/${hop.received} | Last: ${String.format(Locale.US, "%.1f", hop.lastMs)}ms | Avg: ${String.format(Locale.US, "%.1f", hop.avgMs)}ms",
                    color = colors.textSecondary,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Best: ${String.format(Locale.US, "%.1f", hop.minMs)} | Wrst: ${String.format(Locale.US, "%.1f", hop.maxMs)} | Jitt: ${String.format(Locale.US, "%.1f", hop.jitterMs)}ms",
                    color = colors.accentCyan,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
