package `in`.enterweb.slinger.feature.probe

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Polyline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

data class ProbeToolCard(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val toolId: String,
)

private data class ProbeToolSection(
    val title: String,
    val icon: ImageVector,
    val tools: List<ProbeToolCard>,
)

@Composable
fun ProbeHubScreen(
    onToolSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSlingerGlassColors.current
    val sections = listOf(
        ProbeToolSection(
            title = "PATH & REACHABILITY",
            icon = Icons.Default.Speed,
            tools = listOf(
                ProbeToolCard("Multi-Protocol Ping & WinMTR", "ICMP/TCP/HTTP latency streaming & hop-by-hop Welford MTR", Icons.Default.Speed, "probe_ping_mtr"),
                ProbeToolCard("Path MTU & iPerf3 Client", "576-9000 MTU binary search, iPerf3 & Happy Eyeballs racing", Icons.Default.NetworkCheck, "probe_pmtu_iperf"),
                ProbeToolCard("Captive Portal & Egress Debugger", "Redirect chain tracer, RFC 8910 API, DNS hijack & egress matrix", Icons.Default.NetworkCheck, "probe_captive_portal"),
            ),
        ),
        ProbeToolSection(
            title = "DNS, EMAIL, TLS & BGP",
            icon = Icons.Default.Dns,
            tools = listOf(
                ProbeToolCard("DNS & DNSSEC Workbench", "UDP/TCP/DoH/DoT bench & Root->Authoritative DNSSEC tree", Icons.Default.Dns, "probe_dns_sec"),
                ProbeToolCard("Email Deliverability Suite", "SPF 10-lookup, DKIM/DMARC, 50+ RBLs, STARTTLS & headers", Icons.Default.Email, "probe_email"),
                ProbeToolCard("TLS & HTTP Security Grader", "A+ to F endpoint grader, cipher matrix & cert chain viewer", Icons.Default.Lock, "probe_tls_grader"),
                ProbeToolCard("WHOIS, BGP & ISP Peering Hub", "WHOIS, BGP peer probes, RPKI ROA, PeeringDB & RIPE Atlas", Icons.Default.Language, "probe_bgp_whois"),
            ),
        ),
        ProbeToolSection(
            title = "PROTOCOLS & PACKET INSPECTION",
            icon = Icons.Default.Polyline,
            tools = listOf(
                ProbeToolCard("Core Protocol Probes", "DHCP options, NTP offset, SIP OPTIONS & VoIP MOS", Icons.Default.Polyline, "probe_core_protocols"),
                ProbeToolCard("PCAP Dissector & TCPView", "Wireshark-grade dissector, display filters & per-app TCPView", Icons.Default.Terminal, "probe_pcap_tcpview"),
            ),
        ),
        ProbeToolSection(
            title = "IDENTIFIERS & CALCULATORS",
            icon = Icons.Default.Calculate,
            tools = listOf(
                ProbeToolCard("MAC Vendor & OUI Lookup", "IEEE OUI database lookup & EUI-64 MAC decoder", Icons.Default.Search, "probe_mac_lookup"),
                ProbeToolCard("Calculators & Crypto Suite", "IPv4/v6/tunnel calculators, OTDR .sor viewer & PKI/JWT/JQ", Icons.Default.Calculate, "probe_calculators"),
                ProbeToolCard("Physical Layer & Rack Calculators", "RJ45 Canvas pinouts, 802.3bt PoE planner, Rack BTU & TCP BDP", Icons.Default.Calculate, "probe_physical_rack"),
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
                    text = "HUB 2: PROBE (DIAGNOSE & INSPECT)",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Deep Packet, Path, DNS, TLS & Protocol Inspection Suite",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            NocStatusBadge(status = NocStatus.HEALTHY, label = "PROBES READY")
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
