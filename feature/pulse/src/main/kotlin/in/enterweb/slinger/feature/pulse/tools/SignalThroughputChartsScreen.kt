package `in`.enterweb.slinger.feature.pulse.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalCellularOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.NocSparklineChart
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import java.util.Locale

private fun formatBytesSpeed(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1_000_000 -> String.format(Locale.US, "%.2f MB/s (%.1f Mbps)", bytesPerSec / 1_000_000.0, (bytesPerSec * 8) / 1_000_000.0)
        bytesPerSec >= 1_000 -> String.format(Locale.US, "%.1f KB/s (%.0f Kbps)", bytesPerSec / 1_000.0, (bytesPerSec * 8) / 1_000.0)
        else -> "$bytesPerSec B/s"
    }
}

@Composable
fun SignalThroughputChartsScreen(
    modifier: Modifier = Modifier,
    viewModel: SignalThroughputViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "REAL-TIME SIGNAL & THROUGHPUT",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Rolling 60-Second Multi-Interface Telemetry (1 Hz)",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Multi-Interface Tabs / Toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            InterfaceTab.entries.forEach { tab ->
                val isSelected = state.selectedTab == tab
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.setSelectedTab(tab) },
                    label = { Text(tab.displayName, fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.accentCyan.copy(alpha = 0.2f),
                        selectedLabelColor = colors.accentCyan,
                        containerColor = colors.surfaceGlassElevated,
                        labelColor = colors.textSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // TAB 1: ALL INTERFACES OVERVIEW
        if (state.selectedTab == InterfaceTab.ALL) {
            AllInterfacesOverview(state)
        }

        // TAB 2: WI-FI TELEMETRY
        if (state.selectedTab == InterfaceTab.ALL || state.selectedTab == InterfaceTab.WIFI) {
            WifiTelemetryCard(state)
            Spacer(modifier = Modifier.height(12.dp))
        }

        // TAB 3: CELLULAR TELEMETRY
        if (state.selectedTab == InterfaceTab.ALL || state.selectedTab == InterfaceTab.CELLULAR) {
            CellularTelemetryCard(state)
            Spacer(modifier = Modifier.height(12.dp))
        }

        // TAB 4: ETHERNET TELEMETRY
        if (state.selectedTab == InterfaceTab.ALL || state.selectedTab == InterfaceTab.ETHERNET) {
            EthernetTelemetryCard(state)
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AllInterfacesOverview(state: SignalThroughputUiState) {
    val colors = LocalSlingerGlassColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
        modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "ACTIVE INTERFACES STATUS",
                color = colors.textPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Wi-Fi Summary Row
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (state.isWifiActive) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = null,
                    tint = if (state.isWifiActive) colors.accentCyan else colors.textSecondary
                )
                Text(
                    text = " Wi-Fi: ${if (state.isWifiActive) "${state.wifiSsid ?: "Connected"} (${state.wifiRssiDbm} dBm)" else "Disconnected"}",
                    color = if (state.isWifiActive) colors.textPrimary else colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                NocStatusBadge(
                    status = if (state.isWifiActive) NocStatus.ACTIVE else NocStatus.HEALTHY,
                    label = if (state.isWifiActive) "${state.wifiLinkSpeedMbps} Mbps" else "INACTIVE"
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Cellular Summary Row
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (state.isCellularActive) Icons.Default.CellTower else Icons.Default.SignalCellularOff,
                    contentDescription = null,
                    tint = if (state.isCellularActive) colors.accentEmerald else colors.textSecondary
                )
                Text(
                    text = " Cellular: ${if (state.isCellularActive) "${state.cellularCarrier ?: state.cellularTech} (${state.cellularRsrpDbm} dBm)" else "Disconnected"}",
                    color = if (state.isCellularActive) colors.textPrimary else colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                NocStatusBadge(
                    status = if (state.isCellularActive) NocStatus.ACTIVE else NocStatus.HEALTHY,
                    label = if (state.isCellularActive) state.cellularTech else "INACTIVE"
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Ethernet Summary Row
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lan,
                    contentDescription = null,
                    tint = if (state.isEthernetActive) colors.accentAmber else colors.textSecondary
                )
                Text(
                    text = " Ethernet: ${if (state.isEthernetActive) "${state.ethernetInterfaceName} (Link Up)" else "Disconnected"}",
                    color = if (state.isEthernetActive) colors.textPrimary else colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                NocStatusBadge(
                    status = if (state.isEthernetActive) NocStatus.ACTIVE else NocStatus.HEALTHY,
                    label = if (state.isEthernetActive) "LINK UP" else "NO CARRIER"
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
}

@Composable
private fun WifiTelemetryCard(state: SignalThroughputUiState) {
    val colors = LocalSlingerGlassColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
        modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "WI-FI: ${if (state.isWifiActive) "${state.wifiRssiDbm} dBm" else "N/A"}",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.weight(1f))
                NocStatusBadge(
                    status = if (state.isWifiActive) NocStatus.ACTIVE else NocStatus.CRITICAL,
                    label = if (state.isWifiActive) "WI-FI LINK UP" else "INTERFACE DISCONNECTED"
                )
            }

            if (state.isWifiActive) {
                Text(
                    text = "SSID: ${state.wifiSsid ?: "Hidden"} | Link Speed: ${state.wifiLinkSpeedMbps} Mbps | BSSID: ${state.wifiBssid ?: "N/A"}",
                    color = colors.accentCyan,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Throughput: RX ${formatBytesSpeed(state.wifiRxBps)} | TX ${formatBytesSpeed(state.wifiTxBps)}",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("60s Rolling RSSI (dBm):", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                NocSparklineChart(
                    dataPoints = state.wifiRssiHistory,
                    lineColor = colors.accentCyan,
                    modifier = Modifier.fillMaxWidth().height(80.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("60s Rolling Throughput (Kbps):", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                NocSparklineChart(
                    dataPoints = state.wifiRxHistoryKbps,
                    lineColor = colors.accentEmerald,
                    modifier = Modifier.fillMaxWidth().height(80.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Wi-Fi radio is disconnected or out of range. No active telemetry.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun CellularTelemetryCard(state: SignalThroughputUiState) {
    val colors = LocalSlingerGlassColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
        modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "CELLULAR: ${if (state.isCellularActive) "${state.cellularRsrpDbm} dBm RSRP" else "N/A"}",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.weight(1f))
                NocStatusBadge(
                    status = if (state.isCellularActive) NocStatus.ACTIVE else NocStatus.HEALTHY,
                    label = if (state.isCellularActive) state.cellularTech else "INTERFACE DISCONNECTED"
                )
            }

            if (state.isCellularActive) {
                Text(
                    text = "Carrier: ${state.cellularCarrier ?: "Unknown"} | RSRQ: ${state.cellularRsrqDb} dB | SINR: ${String.format(Locale.US, "%.1f", state.cellularSinrDb)} dB",
                    color = colors.accentEmerald,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Mobile RX: ${formatBytesSpeed(state.cellularRxBps)} | TX: ${formatBytesSpeed(state.cellularTxBps)}",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("60s Rolling RSRP (dBm):", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                NocSparklineChart(
                    dataPoints = state.cellularRsrpHistory,
                    lineColor = colors.accentEmerald,
                    modifier = Modifier.fillMaxWidth().height(80.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Mobile cellular data is inactive or Wi-Fi is preferred default route.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun EthernetTelemetryCard(state: SignalThroughputUiState) {
    val colors = LocalSlingerGlassColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
        modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "ETHERNET: ${if (state.isEthernetActive) "${state.ethernetInterfaceName} LINK UP" else "NO LINK"}",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.weight(1f))
                NocStatusBadge(
                    status = if (state.isEthernetActive) NocStatus.ACTIVE else NocStatus.HEALTHY,
                    label = if (state.isEthernetActive) "CARRIER DETECTED" else "INTERFACE DISCONNECTED"
                )
            }

            if (state.isEthernetActive) {
                Text(
                    text = "Interface: ${state.ethernetInterfaceName} | RX: ${formatBytesSpeed(state.ethernetRxBps)} | TX: ${formatBytesSpeed(state.ethernetTxBps)}",
                    color = colors.accentAmber,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("60s Rolling Ethernet Throughput (Kbps):", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                NocSparklineChart(
                    dataPoints = state.ethernetRxHistoryKbps,
                    lineColor = colors.accentAmber,
                    modifier = Modifier.fillMaxWidth().height(80.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "No USB-C or RJ-45 Ethernet adapter attached. Connect an OTG LAN adapter to monitor.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
