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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

@Composable
fun PmtuIperf3RacingScreen(
    modifier: Modifier = Modifier,
    viewModel: PmtuIperfViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) Color(0xFF070B12) else Color.White

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        Text(
            text = "PATH MTU, iPERF3 & HAPPY EYEBALLS",
            color = colors.accentCyan,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = "576-9000B DF PMTUD search, pure-Kotlin iPerf3 bandwidth client & RFC 8305 dual-stack racing",
            color = colors.textSecondary,
            fontSize = 11.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = when (state.selectedTab) {
                PmtuToolTab.PMTU_SEARCH -> 0
                PmtuToolTab.IPERF3_CLIENT -> 1
                PmtuToolTab.HAPPY_EYEBALLS -> 2
            },
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan
        ) {
            Tab(
                selected = state.selectedTab == PmtuToolTab.PMTU_SEARCH,
                onClick = { viewModel.setTab(PmtuToolTab.PMTU_SEARCH) },
                text = { Text("PMTU DISCOVERY", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.selectedTab == PmtuToolTab.IPERF3_CLIENT,
                onClick = { viewModel.setTab(PmtuToolTab.IPERF3_CLIENT) },
                text = { Text("iPERF3 CLIENT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.selectedTab == PmtuToolTab.HAPPY_EYEBALLS,
                onClick = { viewModel.setTab(PmtuToolTab.HAPPY_EYEBALLS) },
                text = { Text("HAPPY EYEBALLS", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state.selectedTab) {
            PmtuToolTab.PMTU_SEARCH -> {
                OutlinedTextField(
                    value = state.targetHost,
                    onValueChange = { viewModel.updateTargetHost(it) },
                    label = { Text("Destination Host / IP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntityChip(entity = NetworkEntity.Ipv4("1.1.1.1"), onClick = { viewModel.updateTargetHost(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Ipv4("8.8.8.8"), onClick = { viewModel.updateTargetHost(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Domain("cloudflare.com"), onClick = { viewModel.updateTargetHost(it.rawValue) })
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (!state.isRunning) {
                    Button(onClick = { viewModel.startPmtuSearch() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("START PMTU BINARY SEARCH (576 - 9000 B)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(onClick = { viewModel.stop() }, colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical), modifier = Modifier.fillMaxWidth()) {
                        Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("STOP PMTU SEARCH", fontWeight = FontWeight.Bold)
                    }
                }

                if (state.pmtuResult != null) {
                    val res = state.pmtuResult!!
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "DISCOVERED PMTU: ${res.discoveredPmtu} BYTES", color = colors.accentEmerald, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(status = NocStatus.HEALTHY, label = "${res.probeCount} PROBES")
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "Recommended IPv4 TCP MSS Clamp: ${res.tcpMssClampIpv4} bytes", color = colors.accentCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "Recommended IPv6 TCP MSS Clamp: ${res.tcpMssClampIpv6} bytes", color = colors.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(res.logs) { log ->
                            Text(text = log, color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                }
            }

            PmtuToolTab.IPERF3_CLIENT -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.iperfServer,
                        onValueChange = { viewModel.updateIperfServer(it) },
                        label = { Text("iPerf3 Server Host") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = state.iperfPort.toString(),
                        onValueChange = { viewModel.updateIperfPort(it.toIntOrNull() ?: 5201) },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(80.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(if (!state.isUdp) colors.accentCyan.copy(alpha = 0.2f) else colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                            .border(1.dp, if (!state.isUdp) colors.accentCyan else colors.borderHairline, RoundedCornerShape(4.dp))
                            .clickable { viewModel.toggleUdp(false) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("TCP (Stream)", color = if (!state.isUdp) colors.accentCyan else colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(if (state.isUdp) colors.accentCyan.copy(alpha = 0.2f) else colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                            .border(1.dp, if (state.isUdp) colors.accentCyan else colors.borderHairline, RoundedCornerShape(4.dp))
                            .clickable { viewModel.toggleUdp(true) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("UDP (Datagram)", color = if (state.isUdp) colors.accentCyan else colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (!state.isRunning) {
                    Button(onClick = { viewModel.startIperfTest() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("RUN iPERF3 BANDWIDTH TEST (${state.iperfDuration}s)", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(onClick = { viewModel.stop() }, colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical), modifier = Modifier.fillMaxWidth()) {
                        Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text("STOP TEST", fontWeight = FontWeight.Bold)
                    }
                }

                if (state.iperfProgress != null) {
                    val p = state.iperfProgress!!
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${String.format("%.2f", p.currentMbps)} Mbps",
                                    color = colors.accentEmerald,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (p.isComplete) NocStatus.HEALTHY else NocStatus.ACTIVE,
                                    label = if (p.isComplete) "COMPLETE" else "ELAPSED ${p.elapsedSeconds}s"
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Average: ${String.format("%.2f", p.averageMbps)} Mbps | Transferred: ${p.bytesTransferred / (1024 * 1024)} MB",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            if (state.isUdp) {
                                Text(
                                    text = "Jitter: ${String.format("%.2f", p.jitterMs)} ms | Loss: ${String.format("%.1f", p.packetLossPercent)}%",
                                    color = colors.accentAmber,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            PmtuToolTab.HAPPY_EYEBALLS -> {
                OutlinedTextField(
                    value = state.domain,
                    onValueChange = { viewModel.updateDomain(it) },
                    label = { Text("Dual-Stack Domain") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntityChip(entity = NetworkEntity.Domain("google.com"), onClick = { viewModel.updateDomain(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Domain("cloudflare.com"), onClick = { viewModel.updateDomain(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Domain("wikipedia.org"), onClick = { viewModel.updateDomain(it.rawValue) })
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.startHappyEyeballsRace() },
                    enabled = !state.isRunning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isRunning) {
                        CircularProgressIndicator(color = onAccentFg, strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text("RACE IPv4 VS IPv6 & INSPECT ALPN", fontWeight = FontWeight.Bold)
                }

                if (state.happyEyeballsResult != null) {
                    val r = state.happyEyeballsResult!!
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "WINNER: ${r.winnerProtocol}",
                                    color = colors.accentEmerald,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(status = NocStatus.HEALTHY, label = "${r.winnerLatencyMs} ms")
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = "Winner Address: ${r.winnerAddress}", color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "IPv6 RTT: ${if (r.ipv6LatencyMs != null) "${r.ipv6LatencyMs} ms (${r.ipv6Address})" else "Not reachable"}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Text(text = "IPv4 RTT: ${if (r.ipv4LatencyMs != null) "${r.ipv4LatencyMs} ms (${r.ipv4Address})" else "Not reachable"}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "Negotiated ALPN: ${r.negotiatedAlpn} | TLS: ${r.tlsVersion}", color = colors.accentCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
