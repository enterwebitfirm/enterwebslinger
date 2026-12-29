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
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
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
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

@Composable
fun Ipv6PrefixInspectorScreen(
    onEntityClick: ((NetworkEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: Ipv6InspectorViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val res = state.result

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
                    text = "IPV6 DUAL-STACK & SLAAC / PREFIX INSPECTOR",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "SLAAC EUI-64 Origin, NAT64/CLAT & RTT Latency Matrix",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = { viewModel.refresh() }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh IPv6 Telemetry",
                    tint = colors.accentCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.isLoading && res == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = colors.accentCyan)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Inspecting IPv6 LinkProperties & dual-stack sockets...",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            return
        }

        if (res != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Stack Status Banner
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.padding(end = 10.dp)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "STACK STATUS: ${res.overallStackStatus.replace("_", " ")}",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "NAT64/CLAT Active: ${res.isNat64ClatActive}${if (res.nat64Prefix != null) " (${res.nat64Prefix})" else ""}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            NocStatusBadge(
                                status = if (res.overallStackStatus == "DUAL_STACK") NocStatus.HEALTHY else NocStatus.WARNING,
                                label = res.overallStackStatus
                            )
                        }
                    }
                }

                // Classified Local IPv6 Addresses
                item {
                    Text(
                        text = "LOCAL IPV6 ADDRESSES (${res.addresses.size} ASSIGNED)",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (res.addresses.isEmpty()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "No IPv6 addresses assigned to local network interfaces.",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                } else {
                    items(res.addresses) { addr ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    EntityChip(
                                        entity = NetworkEntity.Ipv6(addr.address),
                                        onClick = { onEntityClick?.invoke(NetworkEntity.Ipv6(addr.address)) }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "/${addr.prefixLength}",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NocStatusBadge(
                                        status = NocStatus.ACTIVE,
                                        label = addr.scope
                                    )

                                    Spacer(modifier = Modifier.width(6.dp))

                                    Box(
                                        modifier = Modifier
                                            .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                            .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = addr.slaacOrigin,
                                            color = colors.accentCyan,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Text(
                                        text = "iface: ${addr.interfaceName}",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }

                // Routing & DNS Info
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "ROUTING & RDNSS DNS TELEMETRY",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Default IPv6 Gateways: ${res.defaultGateways.joinToString().ifBlank { "None" }}",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "IPv6 DNS Servers (RDNSS): ${res.dnsServers.joinToString().ifBlank { "None" }}",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                // Active Dual-Stack Reachability Matrix
                item {
                    Text(
                        text = "ACTIVE DUAL-STACK REACHABILITY & LATENCY MATRIX",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                items(res.dualStackMatrix) { target ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Router,
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.padding(end = 10.dp)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.targetName,
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "v4: ${target.ipv4Address ?: "N/A"} | v6: ${target.ipv6Address ?: "N/A"}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                NocStatusBadge(
                                    status = if (target.status == "DUAL_STACK") NocStatus.HEALTHY else NocStatus.WARNING,
                                    label = target.status
                                )
                                Text(
                                    text = "v4: ${target.ipv4LatencyMs?.let { "$it ms" } ?: "TIMEOUT"} / v6: ${target.ipv6LatencyMs?.let { "$it ms" } ?: "TIMEOUT"}",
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
    }
}
