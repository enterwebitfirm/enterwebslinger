package `in`.enterweb.slinger.feature.defend

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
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

data class DefendToolCard(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val toolId: String,
)

@Composable
fun DefendHubScreen(
    onToolSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSlingerGlassColors.current
    val tools = listOf(
        DefendToolCard("Multi-Protocol VPN Workbench", "WireGuard, OpenVPN, IKEv2 tunnels & gateway probes", Icons.Default.Lock, "defend_vpn"),
        DefendToolCard("Multi-Vendor Firewall Hub", "ASA, PAN-OS, FortiOS policy match, drop logs & cloud connectors", Icons.Default.Security, "defend_firewall"),
        DefendToolCard("Port Scanner & Attack Surface", "TCP/UDP sweeps, banner grabber & Shodan/Censys recon", Icons.Default.Radar, "defend_port_recon"),
        DefendToolCard("Intrusion & Host Watcher", "24/7 new MAC arrival alerts & endpoint uptime", Icons.Default.Security, "pulse_intrusion"),
        DefendToolCard("Wireless, ONVIF & AAA Identity Lab", "Rogue AP alerts, ONVIF camera grid & RADIUS/802.1X lab", Icons.Default.CloudSync, "defend_aaa_wireless"),
        DefendToolCard("Overlay & Zero-Trust Mesh", "Tailscale DERP matrix, ZeroTier root & Cloudflare Tunnel PoPs", Icons.Default.Lock, "defend_zerotrust"),
        DefendToolCard("Immutable Change & Audit Log", "Cryptographic SHA-256 hash-chain, asciinema .cast & Keystore signatures", Icons.Default.Security, "defend_audit_log"),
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
                    text = "HUB 4: DEFEND (VPN, FIREWALLS, RECON & AAA)",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Perimeter Defense, VPN Tunnels & Security Audit Workstation",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            NocStatusBadge(status = NocStatus.HEALTHY, label = "FIREWALLS SYNCED")
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(tools, key = { it.toolId }) { tool ->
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
