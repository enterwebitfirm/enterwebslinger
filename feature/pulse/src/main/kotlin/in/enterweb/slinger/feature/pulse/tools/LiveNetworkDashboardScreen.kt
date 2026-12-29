package `in`.enterweb.slinger.feature.pulse.tools

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.pulse.data.GatewayProtocol
import java.util.Locale

private fun formatBytes(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1_000_000 -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / 1_000_000.0)
        bytesPerSec >= 1_000 -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1_000.0)
        else -> "$bytesPerSec B/s"
    }
}

@Composable
fun LiveNetworkDashboardScreen(
    onOpenGatewayAdmin: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NetworkDashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) Color(0xFF070B12) else Color.White

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refresh()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (state.isConnected) Icons.Default.Router else Icons.Default.SignalWifiOff,
                contentDescription = null,
                tint = if (state.isConnected) colors.accentCyan else colors.accentRed
            )
            Text(
                text = "LIVE NETWORK & INTERFACE DASHBOARD",
                color = colors.accentCyan,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp).weight(1f)
            )
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
            }
        }

        if (state.errorMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.accentRed.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "NETWORK ERROR: ${state.errorMessage}",
                    color = colors.accentRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LocalNetworkPermissionBanner(
            status = state.permissionStatus,
            onRequestPermission = {
                permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray())
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "INTERFACE: ${state.interfaceName} (${state.transportType})",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    NocStatusBadge(
                        status = if (state.isConnected) NocStatus.HEALTHY else NocStatus.CRITICAL,
                        label = if (state.isConnected) "LINK UP" else "LINK DOWN"
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                if (state.ssid != null) {
                    Text(
                        text = "SSID: ${state.ssid} | BSSID: ${state.bssid ?: "N/A"}",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                if (state.linkSpeedMbps != null) {
                    Text(
                        text = "Link Speed: ${state.linkSpeedMbps} Mbps | RSSI: ${state.rssiDbm ?: "?"} dBm | Freq: ${state.frequencyMhz ?: "?"} MHz",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Text(
                    text = "IPv4: ${state.ipv4 ?: "N/A"}${if (state.prefixLength != null) "/${state.prefixLength}" else ""}",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                if (state.ipv6 != null) {
                    Text(
                        text = "IPv6: ${state.ipv6}",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "Gateway IPv4: ${state.gatewayIpv4 ?: "N/A"} | IPv6: ${state.gatewayIpv6 ?: "N/A"}",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "DNS: ${state.dnsServers.joinToString(", ").ifEmpty { "N/A" }}",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "BANDWIDTH & THROUGHPUT", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Downstream: ${state.downBandwidthKbps / 1000} Mbps (est) | Upstream: ${state.upBandwidthKbps / 1000} Mbps (est)",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "TX: ${formatBytes(state.txBytesPerSec)} | RX: ${formatBytes(state.rxBytesPerSec)}",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // GATEWAY ADMIN & PORT PRE-SCANNER CARD
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth().border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "GATEWAY ADMIN & MANAGEMENT PORTS",
                        color = colors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(start = 8.dp).weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.probeAdminPorts() },
                        enabled = !state.isProbingAdminPorts && state.activeGatewayIp != null
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Re-scan ports", tint = colors.accentCyan)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Protocol Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Protocol:", color = colors.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    GatewayProtocol.entries.forEach { proto ->
                        val isSelected = state.selectedProtocol == proto
                        val isAvailable = when (proto) {
                            GatewayProtocol.IPV4 -> state.gatewayIpv4 != null
                            GatewayProtocol.IPV6 -> state.gatewayIpv6 != null
                            GatewayProtocol.AUTO -> state.gatewayIpv4 != null || state.gatewayIpv6 != null
                        }
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.setGatewayProtocol(proto) },
                            label = { Text(proto.displayName, fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                            enabled = isAvailable,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.accentCyan.copy(alpha = 0.2f),
                                selectedLabelColor = colors.accentCyan,
                                containerColor = colors.surfaceGlass,
                                labelColor = colors.textSecondary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Target Gateway: ${state.activeGatewayIp ?: "No default route detected"}",
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )

                if (state.isProbingAdminPorts) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.accentCyan)
                    Text(
                        text = "Concurrently probing TCP ports 443, 8443, 80, 8080 (800ms)...",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (!state.isProbingAdminPorts && state.detectedAdminPorts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "DETECTED ADMIN PORTS (Tap to Launch):",
                        color = colors.accentEmerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.detectedAdminPorts.forEach { port ->
                            Box(
                                modifier = Modifier
                                    .border(
                                        1.dp,
                                        if (port.isRecommended) colors.accentEmerald else colors.borderHairline,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .background(
                                        if (port.isRecommended) colors.accentEmerald.copy(alpha = 0.15f) else colors.surfaceGlass,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onOpenGatewayAdmin(port.url) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (port.scheme == "https") Icons.Default.Lock else Icons.Default.Launch,
                                        contentDescription = null,
                                        tint = if (port.isRecommended) colors.accentEmerald else colors.accentCyan,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = " ${port.port} ${port.scheme.uppercase()}${if (port.isRecommended) " ★" else ""}",
                                        color = if (port.isRecommended) colors.accentEmerald else colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                } else if (!state.isProbingAdminPorts && state.isProbeBlocked) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Gateway blocked TCP probes (stealth mode). Standard HTTP fallback enabled.",
                        color = colors.accentAmber,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                val urlToLaunch = state.recommendedAdminUrl ?: state.activeGatewayIp?.let { "http://$it" }
                if (urlToLaunch != null) {
                    Button(
                        onClick = { onOpenGatewayAdmin(urlToLaunch) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = onAccentFg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Default.Launch, contentDescription = null, tint = onAccentFg, modifier = Modifier.padding(end = 8.dp))
                        Text(
                            text = "OPEN GATEWAY ADMIN ($urlToLaunch)",
                            color = onAccentFg,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
