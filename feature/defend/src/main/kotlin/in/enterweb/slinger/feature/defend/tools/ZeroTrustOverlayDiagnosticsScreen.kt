package `in`.enterweb.slinger.feature.defend.tools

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.defend.engine.CloudflareTunnelInfo
import `in`.enterweb.slinger.feature.defend.engine.DerpRegionLatency
import `in`.enterweb.slinger.feature.defend.engine.TailnetPeer
import `in`.enterweb.slinger.feature.defend.engine.TailscaleInterfaceInfo
import `in`.enterweb.slinger.feature.defend.engine.ZeroTierNetworkInfo
import `in`.enterweb.slinger.feature.defend.engine.ZeroTrustOverlayEngine

@Composable
fun ZeroTrustOverlayDiagnosticsScreen(
    overlayEngine: ZeroTrustOverlayEngine,
    modifier: Modifier = Modifier
) {
    val colors = LocalSlingerGlassColors.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Tailscale, 1 = ZeroTier, 2 = Cloudflare Tunnel

    var tailscaleInfo by remember { mutableStateOf<TailscaleInterfaceInfo?>(null) }
    var derpRegions by remember { mutableStateOf<List<DerpRegionLatency>>(emptyList()) }
    var tailnetPeers by remember { mutableStateOf<List<TailnetPeer>>(emptyList()) }
    var zeroTierInfo by remember { mutableStateOf<ZeroTierNetworkInfo?>(null) }
    var cloudflareInfo by remember { mutableStateOf<CloudflareTunnelInfo?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val refreshData = suspend {
        isRefreshing = true
        tailscaleInfo = overlayEngine.probeLocalTailscale()
        derpRegions = overlayEngine.probeDerpRelayMatrix()
        tailnetPeers = overlayEngine.queryTailnetPeers()
        zeroTierInfo = overlayEngine.probeZeroTier()
        cloudflareInfo = overlayEngine.probeCloudflareTunnel()
        isRefreshing = false
    }

    LaunchedEffect(Unit) {
        refreshData()
    }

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
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "OVERLAY & ZERO-TRUST MESH DIAGNOSTICS",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tailscale DERP Matrix, ZeroTier Root Reachability & Cloudflare Tunnel Edge PoPs",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    scope.launch { refreshData() }
                }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
                NocStatusBadge(
                    status = if (tailscaleInfo?.activeState == "CONNECTED" || cloudflareInfo?.isEdgeReachable == true) NocStatus.HEALTHY else NocStatus.WARNING,
                    label = if (tailscaleInfo?.activeState == "CONNECTED") "OVERLAY ACTIVE" else "STANDBY"
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { selectedTab = 0 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (selectedTab == 0) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (selectedTab == 0) colors.accentCyan else colors.textSecondary
                )
            ) {
                Icon(Icons.Default.Lock, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tailscale", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }

            OutlinedButton(
                onClick = { selectedTab = 1 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (selectedTab == 1) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (selectedTab == 1) colors.accentCyan else colors.textSecondary
                )
            ) {
                Icon(Icons.Default.Security, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("ZeroTier", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }

            OutlinedButton(
                onClick = { selectedTab = 2 },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (selectedTab == 2) colors.surfaceGlassElevated else colors.surfaceGlass,
                    contentColor = if (selectedTab == 2) colors.accentCyan else colors.textSecondary
                )
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Cloudflare", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            when (selectedTab) {
                0 -> { // Tailscale Tab
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = "Tailscale Interface & CGNAT Status",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "TUN Interface: ${tailscaleInfo?.interfaceName ?: "Inactive / Not Found"}  |  IPv4: ${tailscaleInfo?.ip4Cgnat ?: "None"}\nIPv6: ${tailscaleInfo?.ip6Tailscale ?: "None"}  |  State: ${tailscaleInfo?.activeState ?: "STANDBY"}",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "DERP Relay Matrix (HTTPS / TCP Latency Probes)",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        derpRegions.forEach { derp ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${derp.regionCode} (${derp.regionName}) ${if (derp.isHomeDerp) "[HOME DERP]" else ""}",
                                    color = if (derp.isHomeDerp) colors.accentCyan else colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = if (derp.rttMs >= 0) "${derp.rttMs} ms" else "Filtered",
                                    color = if (derp.rttMs in 0..60) colors.accentCyan else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Tailnet Devices & Peers (${tailnetPeers.size})",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (tailnetPeers.isEmpty()) {
                            Text("No peers queried. Configure TAILSCALE_API_KEY in Credential Vault to load mesh device peers.", color = colors.textSecondary, fontSize = 11.sp)
                        } else {
                            tailnetPeers.forEach { peer ->
                                GlassCard(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(peer.hostname, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            NocStatusBadge(
                                                status = if (peer.isOnline) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                                                label = if (peer.isOnline) "ONLINE" else "OFFLINE"
                                            )
                                        }
                                        Text("IPs: ${peer.addresses.joinToString(", ")}  |  OS: ${peer.os}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> { // ZeroTier Tab
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = "ZeroTier Central Network Overview",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Network Interface: ${zeroTierInfo?.networkId ?: "None"}\nStatus: ${zeroTierInfo?.status ?: "STANDBY"}\nAssigned IPs: ${if (zeroTierInfo?.assignedIps?.isNotEmpty() == true) zeroTierInfo?.assignedIps?.joinToString(", ") else "None"}\nRoot Planet Reachable (UDP 9993): ${if (zeroTierInfo?.isPlanetReachable == true) "YES (ONLINE)" else "PROBING"}",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                2 -> { // Cloudflare Tunnel Tab
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            text = "Cloudflare Tunnel (cloudflared) Edge Health",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tunnel Connector: ${cloudflareInfo?.name ?: "cloudflared"}\nStatus: ${cloudflareInfo?.status ?: "STANDBY"}\nActive Edge PoPs: ${if (cloudflareInfo?.activeEdgePops?.isNotEmpty() == true) cloudflareInfo?.activeEdgePops?.joinToString(", ") else "Edge Probe Standby"}\nEdge Endpoint Reachable (TCP 7844): ${if (cloudflareInfo?.isEdgeReachable == true) "REACHABLE (LIVE)" else "FILTERED / UNREACHABLE"}",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
