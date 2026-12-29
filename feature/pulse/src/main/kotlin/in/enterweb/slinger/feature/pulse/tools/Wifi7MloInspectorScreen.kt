package `in`.enterweb.slinger.feature.pulse.tools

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun Wifi7MloInspectorScreen(
    modifier: Modifier = Modifier,
    viewModel: Wifi7MloViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .clipToBounds()
            .padding(16.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "WI-FI 7 (802.11be) MLO INSPECTOR",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Multi-Link Operation (MLO), 320 MHz Channels & 4096-QAM Telemetry",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = { viewModel.refresh() }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Telemetry",
                    tint = colors.accentCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.isLoading && state.activeTelemetry == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.accentCyan)
            }
            return
        }

        val hw = state.hardwareStatus
        val telemetry = state.activeTelemetry

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hardware & Connection Capability Banner
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (hw?.isHardwareWifi7Supported == true) Icons.Default.CheckCircle else Icons.Default.Info,
                                contentDescription = null,
                                tint = if (hw?.isHardwareWifi7Supported == true) colors.accentCyan else colors.textSecondary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hw?.isHardwareWifi7Supported == true)
                                        "HARDWARE CAPABILITY: WI-FI 7 (802.11be) SUPPORTED"
                                    else
                                        "HARDWARE CAPABILITY: WI-FI 6 / 6E DEVICE (NON-11BE PHY)",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "Connected Protocol: ${telemetry?.wifiStandard ?: "Disconnected"} | Max Streams: ${hw?.maxTxStreams ?: 2}x${hw?.maxRxStreams ?: 2}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            NocStatusBadge(
                                status = if (telemetry?.isWifi7Connected == true) NocStatus.ACTIVE else NocStatus.WARNING,
                                label = if (telemetry?.isWifi7Connected == true) "MLO ACTIVE" else "STANDARD PHY"
                            )
                        }

                        if (telemetry?.apMldMacAddress != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "AP MLD MAC: ${telemetry.apMldMacAddress} | Active MLO Link ID: ${telemetry.apMloLinkId}",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // Active Multi-Link Operation (MLO) Link Cards
            item {
                Text(
                    text = "ACTIVE MLO LINK TELEMETRY (${telemetry?.affiliatedLinks?.size ?: 0} AFFILIATED LINKS)",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            if (telemetry?.affiliatedLinks.isNullOrEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = if (telemetry?.isConnected == true)
                                    "Connected to single-link AP (No multi-link affiliated links advertised)."
                                else
                                    "Wi-Fi network disconnected. Connect to a Wi-Fi 7 AP to inspect MLO links.",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else {
                items(telemetry?.affiliatedLinks ?: emptyList()) { link ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiTethering,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.padding(end = 10.dp)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Link #${link.linkId} — ${link.band}",
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Ch ${link.channel}",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = "MAC: ${link.apMacAddress} | State: ${link.linkState}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                NocStatusBadge(
                                    status = if (link.linkState == "ACTIVE") NocStatus.HEALTHY else NocStatus.WARNING,
                                    label = link.linkState
                                )
                                if (link.rssiDbm != null) {
                                    Text(
                                        text = "${link.rssiDbm} dBm",
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (link.txSpeedMbps != null || link.rxSpeedMbps != null) {
                                    Text(
                                        text = "TX ${link.txSpeedMbps ?: "?"}M / RX ${link.rxSpeedMbps ?: "?"}M",
                                        color = colors.accentCyan,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 320 MHz & 4096-QAM Nearby Scan Results
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NEARBY 802.11be / 320 MHz AP SCAN RESULTS (${state.scannedAps.size})",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    if (state.lastUpdatedTimestamp.isNotBlank()) {
                        Text(
                            text = "Updated ${state.lastUpdatedTimestamp}",
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            if (state.scannedAps.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "No nearby Wi-Fi APs detected or location scan permission is disabled.",
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else {
                items(state.scannedAps) { ap ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ap.ssid,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "BSSID: ${ap.bssid}${if (ap.apMldMacAddress != null) " | MLD: ${ap.apMldMacAddress}" else ""}",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Text(
                                    text = "${ap.rssiDbm} dBm",
                                    color = colors.accentCyan,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NocStatusBadge(
                                    status = if (ap.is320MhzSupported) NocStatus.ACTIVE else NocStatus.HEALTHY,
                                    label = "${ap.channelWidthMhz} MHz"
                                )

                                Spacer(modifier = Modifier.width(6.dp))

                                NocStatusBadge(
                                    status = NocStatus.HEALTHY,
                                    label = "${ap.band} Ch ${ap.channel}"
                                )

                                if (ap.is4096QamCapable) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                            .border(1.dp, colors.accentCyan, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "4096-QAM",
                                            color = colors.accentCyan,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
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
