package `in`.enterweb.slinger.feature.probe.tools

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

@Composable
fun DnsWorkbenchDnssecScreen(
    modifier: Modifier = Modifier,
    viewModel: DnsPortScanViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = colors.onAccent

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DNS, DoH, DoT & DNSSEC WORKBENCH",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "UDP/TCP 53, RFC 8484 DoH, RFC 7858 DoT 853 & Root-to-Auth DNSSEC delegation tree",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh / Re-run", tint = colors.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = state.selectedTab.ordinal,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan
        ) {
            Tab(selected = state.selectedTab == DnsToolTab.RECORDS, onClick = { viewModel.setTab(DnsToolTab.RECORDS) }, text = { Text("RECORDS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == DnsToolTab.BENCHMARK, onClick = { viewModel.setTab(DnsToolTab.BENCHMARK) }, text = { Text("BENCHMARK", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == DnsToolTab.DNSSEC, onClick = { viewModel.setTab(DnsToolTab.DNSSEC) }, text = { Text("DNSSEC", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == DnsToolTab.PORTS, onClick = { viewModel.setTab(DnsToolTab.PORTS) }, text = { Text("PORTS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = state.hostname,
            onValueChange = { viewModel.updateHostname(it) },
            label = { Text("Hostname / Domain") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntityChip(entity = NetworkEntity.Domain("cloudflare.com"), onClick = { viewModel.updateHostname(it.rawValue) })
            EntityChip(entity = NetworkEntity.Domain("google.com"), onClick = { viewModel.updateHostname(it.rawValue) })
            EntityChip(entity = NetworkEntity.Domain("slinger.enterweb.in"), onClick = { viewModel.updateHostname(it.rawValue) })
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (state.errorMessage != null) {
            Text(text = state.errorMessage ?: "", color = colors.accentRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.height(4.dp))
        }

        when (state.selectedTab) {
            DnsToolTab.RECORDS -> {
                Button(
                    onClick = { viewModel.resolveDns() },
                    enabled = !state.isResolvingDns,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isResolvingDns) {
                        CircularProgressIndicator(
                            color = onAccentFg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.Dns, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(
                        text = if (state.isResolvingDns) "RESOLVING DNS RECORDS..." else "QUERY ALL RECORDS (UDP 53 / DoH / DoT)",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.isResolvingDns) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Querying UDP/53, DoH & DoT records for ${state.hostname}...",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(state.dnsRecords) { record ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NocStatusBadge(status = NocStatus.ACTIVE, label = record.type)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = record.value,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f)
                                )
                                if (record.ttl > 0) {
                                    Text(text = "TTL ${record.ttl}s", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }

            DnsToolTab.BENCHMARK -> {
                Button(
                    onClick = { viewModel.runResolverBenchmark() },
                    enabled = !state.isBenchmarking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isBenchmarking) {
                        CircularProgressIndicator(
                            color = onAccentFg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(
                        text = if (state.isBenchmarking) "BENCHMARKING RESOLVERS..." else "RUN RESOLVER LATENCY BENCHMARK",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.isBenchmarking) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Measuring UDP, DoH & DoT resolver latency...",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(state.benchmarks) { b ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                .padding(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = b.resolverName, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(text = "${b.resolverAddress} (${b.protocol})", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                NocStatusBadge(
                                    status = if (b.isSuccess) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                    label = if (b.isSuccess) "${b.latencyMs} ms (${b.recordCount} records)" else "TIMEOUT"
                                )
                            }
                        }
                    }
                }
            }

            DnsToolTab.DNSSEC -> {
                Button(
                    onClick = { viewModel.walkDnssecChain() },
                    enabled = !state.isWalkingDnssec,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isWalkingDnssec) {
                        CircularProgressIndicator(
                            color = onAccentFg,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text(
                        text = if (state.isWalkingDnssec) "VERIFYING DNSSEC CHAIN..." else "VERIFY ROOT-TO-AUTH DNSSEC CHAIN",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.isWalkingDnssec) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = colors.accentCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Walking Root -> TLD -> Authoritative DNSSEC signatures...",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(state.dnssecNodes) { node ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                .border(1.dp, if (node.isValid) colors.accentEmerald else colors.accentRed, RoundedCornerShape(6.dp))
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "Zone: ${node.zone}", color = colors.accentCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                    Spacer(modifier = Modifier.weight(1f))
                                    NocStatusBadge(
                                        status = if (node.isValid) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                        label = if (node.isValid) "CRYPTOGRAPHICALLY SIGNED" else "INSECURE / UNSIGNED"
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                if (node.dsKeyTag != null) {
                                    Text(text = "DS Key Tag: ${node.dsKeyTag} | Algo: ${node.dnskeyAlgorithm}", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                }
                                Text(text = "Status: ${node.rrsigValidUntil}", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                Text(text = node.details, color = colors.textPrimary, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                        }
                    }
                }
            }

            DnsToolTab.PORTS -> {
                Row {
                    if (!state.isScanningPorts) {
                        Button(
                            onClick = { viewModel.scanPorts() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = Icons.Default.Search, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(text = "SCAN 28 COMMON PORTS", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { viewModel.cancelScan() },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(text = "CANCEL PORT SCAN", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (state.isScanningPorts) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { state.scanProgress }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "Scanned ${state.scannedPortsCount}/${state.totalPortsToScan} ports — ${state.portResults.count { it.isOpen }} open",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(state.portResults.filter { it.isOpen }) { result ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${result.port}",
                                    color = colors.accentEmerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.width(60.dp)
                                )
                                Text(
                                    text = result.serviceName,
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.weight(1f)
                                )
                                NocStatusBadge(
                                    status = NocStatus.HEALTHY,
                                    label = "${String.format("%.0f", result.latencyMs)} ms"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
