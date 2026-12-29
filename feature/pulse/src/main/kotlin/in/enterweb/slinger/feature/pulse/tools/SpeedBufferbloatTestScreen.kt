package `in`.enterweb.slinger.feature.pulse.tools

import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.designsystem.components.NocSparklineChart
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.pulse.engine.SpeedTestPhase
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SpeedBufferbloatTestScreen(
    modifier: Modifier = Modifier,
    viewModel: SpeedBufferbloatViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.testHistory.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val isRunning = state.phase != SpeedTestPhase.IDLE &&
            state.phase != SpeedTestPhase.COMPLETED &&
            state.phase != SpeedTestPhase.ERROR

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val ok = viewModel.exportReport(uri, ExportFormat.MARKDOWN)
                Toast.makeText(context, if (ok) "Exported Speed Report" else "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) Color(0xFF070B12) else Color.White

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "INTERNET SPEED & BUFFERBLOAT",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Loaded vs Unloaded Latency & Multi-Stream Throughput",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.phase == SpeedTestPhase.COMPLETED) {
                    IconButton(onClick = { exportLauncher.launch("Slinger_Speed_Report.txt") }) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = "Export Report", tint = colors.accentCyan)
                    }
                }
                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Restart Test", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = when (state.phase) {
                        SpeedTestPhase.COMPLETED -> NocStatus.HEALTHY
                        SpeedTestPhase.ERROR -> NocStatus.CRITICAL
                        SpeedTestPhase.IDLE -> NocStatus.HEALTHY
                        else -> NocStatus.ACTIVE
                    },
                    label = state.phase.name
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ISP & Network Intelligence Card
        val isp = state.ispInfo
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Public, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = " ISP & NETWORK INTELLIGENCE",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    NocStatusBadge(
                        status = NocStatus.HEALTHY,
                        label = isp?.activeInterface ?: "Wi-Fi"
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "ISP: ${isp?.ispName ?: "Resolving..."} (${isp?.asn ?: "AS---"})",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "IPv4: ${isp?.clientIp ?: "---"}${if (isp?.publicIpv6 != null) " | IPv6: ${isp.publicIpv6}" else ""}",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Location: ${isp?.city ?: "---"}, ${isp?.country ?: "---"} | PoP / Edge: ${isp?.colo ?: "---"}",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Main Bufferbloat Grade Card
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(text = "BUFFERBLOAT GRADE: ", color = colors.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    Text(
                        text = state.grade,
                        color = when {
                            state.grade.startsWith("A") -> colors.accentEmerald
                            state.grade.startsWith("B") -> colors.accentCyan
                            state.grade.startsWith("C") -> colors.accentAmber
                            else -> colors.accentRed
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (state.deltaMs > 0) {
                        Text(
                            text = "+${state.deltaMs}ms bloat",
                            color = if (state.deltaMs < 30) colors.accentEmerald else colors.accentRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(text = state.statusText, color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)

                if (isRunning) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { state.progressPercent }, color = colors.accentCyan, modifier = Modifier.fillMaxWidth())
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Throughput Metrics
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricBox(
                        label = "DOWNLOAD",
                        value = String.format(Locale.US, "%.1f", state.downloadMbps),
                        unit = "Mbps",
                        icon = Icons.Default.Download,
                        tint = colors.accentEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    MetricBox(
                        label = "UPLOAD",
                        value = String.format(Locale.US, "%.1f", state.uploadMbps),
                        unit = "Mbps",
                        icon = Icons.Default.Upload,
                        tint = colors.accentCyan,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Latency Metrics
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricBox(
                        label = "IDLE RTT",
                        value = "${state.unloadedLatencyMs}",
                        unit = "ms",
                        icon = Icons.Default.Speed,
                        tint = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    MetricBox(
                        label = "LOADED DL",
                        value = "${state.downloadLoadedLatencyMs}",
                        unit = "ms",
                        icon = Icons.Default.Speed,
                        tint = if (state.downloadLoadedLatencyMs - state.unloadedLatencyMs < 30) colors.accentEmerald else colors.accentAmber,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    MetricBox(
                        label = "LOADED UL",
                        value = "${state.uploadLoadedLatencyMs}",
                        unit = "ms",
                        icon = Icons.Default.Speed,
                        tint = if (state.uploadLoadedLatencyMs - state.unloadedLatencyMs < 30) colors.accentEmerald else colors.accentAmber,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 15-probe detailed stats
                val lm = state.latencyMetrics
                Text(
                    text = "15-Probe Baseline: Min ${lm.minMs}ms | Median ${lm.medianMs}ms | P95 ${lm.p95Ms}ms | Jitter ${String.format(Locale.US, "%.1f", lm.jitterMs)}ms | Loss ${String.format(Locale.US, "%.0f", lm.packetLossPercent)}%",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Real-Time Sparkline Charts
        if (state.speedHistory.isNotEmpty() || state.latencyHistory.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("LIVE TEST TELEMETRY SPARKLINE", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)

                    if (state.speedHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Throughput Saturation (Mbps):", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        NocSparklineChart(
                            dataPoints = state.speedHistory,
                            lineColor = colors.accentEmerald,
                            modifier = Modifier.fillMaxWidth().height(70.dp)
                        )
                    }

                    if (state.latencyHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Concurrent RTT Bloat (ms):", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        NocSparklineChart(
                            dataPoints = state.latencyHistory,
                            lineColor = colors.accentAmber,
                            modifier = Modifier.fillMaxWidth().height(70.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Link Quality Suitability Badges
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("LINK QUALITY SUITABILITY", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SuitabilityChip("VoIP / SIP", state.suitability.voip, modifier = Modifier.weight(1f))
                    SuitabilityChip("Video Calls", state.suitability.videoCalls, modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SuitabilityChip("4K Streaming", state.suitability.streaming4k, modifier = Modifier.weight(1f))
                    SuitabilityChip("Gaming / SSH", state.suitability.lowLatencyGaming, modifier = Modifier.weight(1f))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Action Buttons
        Row(modifier = Modifier.fillMaxWidth()) {
            if (!isRunning) {
                Button(
                    onClick = { viewModel.startTest() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = onAccentFg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Default.Speed, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(text = "START MULTI-STREAM SPEED & BUFFERBLOAT TEST", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            } else {
                Button(
                    onClick = { viewModel.stopTest() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(text = "ABORT TEST", fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        }

        // Room Test History Section
        if (history.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "HISTORICAL TEST RUNS (${history.size})",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                TextButton(onClick = { viewModel.clearHistory() }) {
                    Icon(imageVector = Icons.Default.Delete, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                    Text(" CLEAR", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val dateFormat = SimpleDateFormat("MMM dd, HH:mm", Locale.US)
            history.forEach { record ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${dateFormat.format(Date(record.timestampEpochMs))} • ${record.networkInterface} • ${record.ispName ?: "Unknown"}",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "↓ ${String.format(Locale.US, "%.1f", record.downloadMbps)} Mbps | ↑ ${String.format(Locale.US, "%.1f", record.uploadMbps)} Mbps | Idle: ${record.unloadedLatencyMs}ms",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        NocStatusBadge(
                            status = when {
                                record.grade.startsWith("A") -> NocStatus.HEALTHY
                                record.grade.startsWith("B") -> NocStatus.ACTIVE
                                else -> NocStatus.WARNING
                            },
                            label = record.grade.take(2)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    unit: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalSlingerGlassColors.current
    Box(
        modifier = modifier
            .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                Text(
                    text = " $label",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    color = tint,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = " $unit",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SuitabilityChip(label: String, passed: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalSlingerGlassColors.current
    val chipColor = if (passed) colors.accentEmerald else colors.accentRed
    Box(
        modifier = modifier
            .background(
                chipColor.copy(alpha = if (passed) 0.15f else 0.1f),
                RoundedCornerShape(6.dp)
            )
            .border(
                1.dp,
                chipColor.copy(alpha = if (passed) 0.5f else 0.4f),
                RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (passed) Icons.Default.Check else Icons.Default.Close,
                contentDescription = null,
                tint = chipColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = " $label",
                color = chipColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
