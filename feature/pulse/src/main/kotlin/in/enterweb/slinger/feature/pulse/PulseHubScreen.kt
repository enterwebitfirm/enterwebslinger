package `in`.enterweb.slinger.feature.pulse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocHealthGauge
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.pulse.tools.NetworkDashboardViewModel

data class PulseToolCard(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val toolId: String,
)

private data class PulseToolSection(
    val title: String,
    val icon: ImageVector,
    val tools: List<PulseToolCard>,
)

@Composable
fun PulseHubScreen(
    onToolSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    dashboardViewModel: NetworkDashboardViewModel = hiltViewModel(),
) {
    val colors = LocalSlingerGlassColors.current
    val netState by dashboardViewModel.uiState.collectAsStateWithLifecycle()

    val sections = listOf(
        PulseToolSection(
            title = "LIVE TELEMETRY & DISCOVERY",
            icon = Icons.Default.Router,
            tools = listOf(
                PulseToolCard("Live Network Dashboard", "Wi-Fi & Ethernet IP, Subnet, Gateway & DNS", Icons.Default.Router, "pulse_dashboard"),
                PulseToolCard("Signal & Throughput Charts", "Real-time 60s RSSI curves & TX/RX byte-rate", Icons.Default.Analytics, "pulse_charts"),
                PulseToolCard("Multi-Protocol LAN Scanner", "Subnet sweep, TCP/ICMP live discovery", Icons.Default.Lan, "pulse_lan_scan"),
                PulseToolCard("Interactive Topology Map", "Pinch-zoom force-directed & hierarchical map", Icons.Default.Map, "pulse_topology"),
            ),
        ),
        PulseToolSection(
            title = "WIRELESS, RF & IPv6",
            icon = Icons.Default.Wifi,
            tools = listOf(
                PulseToolCard("Speed & Bufferbloat Test", "Download/Upload bandwidth & latency grade", Icons.Default.Speed, "pulse_speed"),
                PulseToolCard("Wi-Fi Channel & Roaming", "2.4/5/6 GHz congestion & BSSID roaming timeline", Icons.Default.Wifi, "pulse_wifi_analyzer"),
                PulseToolCard("Wi-Fi 7 / MLO Inspector", "802.11be MLD links, 320 MHz & 4096-QAM", Icons.Default.Wifi, "pulse_wifi7_mlo"),
                PulseToolCard("Floorplan RF Heatmap", "2D RSSI gradient walk-survey interpolation", Icons.Default.Radar, "pulse_heatmap"),
                PulseToolCard("BLE & Cellular Telemetry", "BLE beacons & LTE/5G PCI, EARFCN, RSRP, RSRQ", Icons.Default.Bluetooth, "pulse_rf_telemetry"),
                PulseToolCard("IPv6 SLAAC & Prefix Inspector", "Global/ULA/Link-Local, EUI-64, NAT64 & RDNSS", Icons.Default.Lan, "pulse_ipv6_inspector"),
            ),
        ),
        PulseToolSection(
            title = "COLLECTORS, IOT & INFRA HEALTH",
            icon = Icons.Default.Analytics,
            tools = listOf(
                PulseToolCard("mDNS, Matter & Thread Browser", "DNS-SD discovery, TXT key-value decoding & IP resolution", Icons.Default.Radar, "pulse_mdns_browser"),
                PulseToolCard("Live Syslog, SNMP & NetFlow", "RFC 3164/5424 syslog, SNMP traps & NetFlow v9", Icons.Default.Terminal, "pulse_collectors"),
                PulseToolCard("SIEM & NMS Query Console", "PromQL, SPL, KQL & LogQL query workbench", Icons.Default.CloudQueue, "pulse_siem"),
                PulseToolCard("Printer, NAS & Backup Health", "Toner/jam status, RAID/SMART & backup jobs", Icons.Default.Print, "pulse_nas_health"),
            ),
        ),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "HUB 1: PULSE (OBSERVE & MONITOR)",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Real-Time Telemetry & Subnet Observability Workstation",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            NocStatusBadge(
                status = if (netState.isConnected) NocStatus.ACTIVE else NocStatus.WARNING,
                label = if (netState.isConnected) "LINK ACTIVE" else "DISCONNECTED",
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NocHealthGauge(
                score = if (netState.isConnected) 100 else 0,
                label = "LINK HEALTH",
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "INTERFACE: ${netState.interfaceName} (${netState.transportType})",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "IP: ${netState.ipv4 ?: "None"}${if (netState.prefixLength != null) "/${netState.prefixLength}" else ""} | GW: ${netState.gateway ?: "None"}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (netState.ssid != null) {
                            Text(
                                text = "SSID: ${netState.ssid} | RSSI: ${netState.rssiDbm ?: "?"} dBm",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(
                                text = "Bandwidth: ${netState.downBandwidthKbps / 1000}M / ${netState.upBandwidthKbps / 1000}M",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            sections.forEachIndexed { index, section ->
                item(
                    key = "header_${section.title}",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(modifier = Modifier.padding(top = if (index == 0) 0.dp else 10.dp, bottom = 2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = section.icon,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = section.title,
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(color = colors.borderHairline, thickness = 1.dp)
                    }
                }
                items(section.tools, key = { it.toolId }) { tool ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onToolSelected(tool.toolId) },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                            Text(
                                text = tool.title,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tool.description,
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
