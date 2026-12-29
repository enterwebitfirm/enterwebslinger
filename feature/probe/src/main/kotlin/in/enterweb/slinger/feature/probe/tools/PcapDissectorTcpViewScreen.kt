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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun PcapDissectorTcpViewScreen(
    modifier: Modifier = Modifier,
    viewModel: PcapDissectorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "WIRESHARK-GRADE PCAP DISSECTOR & TCPVIEW",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "L2-L7 protocol decoding, display filters, Follow Stream & live TCP socket attribution",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            if (state.selectedTab == PcapScreenTab.LIVE_SOCKETS) {
                IconButton(onClick = { viewModel.refreshLiveSockets() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh Sockets", tint = colors.accentCyan)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = state.selectedTab.ordinal,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan
        ) {
            Tab(selected = state.selectedTab == PcapScreenTab.PACKET_DISSECTOR, onClick = { viewModel.setTab(PcapScreenTab.PACKET_DISSECTOR) }, text = { Text("PACKETS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == PcapScreenTab.FOLLOW_TCP_STREAM, onClick = { viewModel.setTab(PcapScreenTab.FOLLOW_TCP_STREAM) }, text = { Text("FOLLOW STREAM", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == PcapScreenTab.LIVE_SOCKETS, onClick = { viewModel.setTab(PcapScreenTab.LIVE_SOCKETS) }, text = { Text("TCPVIEW", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state.selectedTab) {
            PcapScreenTab.PACKET_DISSECTOR -> {
                OutlinedTextField(
                    value = state.displayFilter,
                    onValueChange = { viewModel.updateDisplayFilter(it) },
                    label = { Text("Wireshark Display Filter (e.g. dns, tcp.port == 443, icmp)") },
                    leadingIcon = { Icon(imageVector = Icons.Default.FilterAlt, contentDescription = null, tint = colors.accentCyan) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Packets: ${state.filteredFrames.size} / ${state.allFrames.size}",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    NocStatusBadge(status = NocStatus.HEALTHY, label = "PCAP READY")
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyColumn(modifier = Modifier.weight(0.6f)) {
                    items(state.filteredFrames) { pkt ->
                        val isSelected = state.selectedFrame?.frameNumber == pkt.frameNumber
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .background(
                                    if (isSelected) colors.accentCyan.copy(alpha = 0.15f) else colors.surfaceGlassElevated,
                                    RoundedCornerShape(4.dp)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) colors.accentCyan else colors.borderHairline,
                                    RoundedCornerShape(4.dp)
                                )
                                .clickable { viewModel.selectFrame(pkt) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "#${pkt.frameNumber} ", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    NocStatusBadge(
                                        status = when (pkt.protocol) {
                                            "DNS" -> NocStatus.ACTIVE
                                            "TLS" -> NocStatus.HEALTHY
                                            "HTTP" -> NocStatus.WARNING
                                            else -> NocStatus.ACTIVE
                                        },
                                        label = pkt.protocol
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(text = "${pkt.srcIp} -> ${pkt.dstIp}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(text = pkt.summary, color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }

                if (state.selectedFrame != null) {
                    val sel = state.selectedFrame!!
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth().weight(0.4f)) {
                        Column(modifier = Modifier.padding(10.dp).verticalScroll(rememberScrollState())) {
                            Text(text = "FRAME #${sel.frameNumber} DETAILS (${sel.payloadLength} BYTES)", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(4.dp))
                            if (sel.sni != null) Text(text = "TLS SNI: ${sel.sni}", color = colors.accentEmerald, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            if (sel.ja4Fingerprint != null) Text(text = "JA4: ${sel.ja4Fingerprint}", color = colors.accentAmber, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Hex / ASCII Dump:\n" + sel.rawBytes.take(128).chunked(16).joinToString("\n") { chunk ->
                                    val hex = chunk.joinToString(" ") { String.format("%02x", it) }.padEnd(48)
                                    val ascii = chunk.map { if (it in 32..126) it.toInt().toChar() else '.' }.joinToString("")
                                    "$hex  $ascii"
                                },
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            PcapScreenTab.FOLLOW_TCP_STREAM -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = state.followedStreamText.ifEmpty { "Select a TCP conversation to reconstruct payload stream." },
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            PcapScreenTab.LIVE_SOCKETS -> {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(state.liveSockets) { s ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = "${s.protocol} ", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                        Text(text = s.appName, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(text = "${s.localAddress}:${s.localPort} -> ${s.remoteAddress}:${s.remotePort}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                NocStatusBadge(
                                    status = when (s.state) {
                                        "ESTABLISHED" -> NocStatus.HEALTHY
                                        "LISTEN" -> NocStatus.ACTIVE
                                        "TIME_WAIT", "CLOSE_WAIT" -> NocStatus.WARNING
                                        else -> NocStatus.ACTIVE
                                    },
                                    label = s.state
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
