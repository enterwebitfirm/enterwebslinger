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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
fun WhoisBgpPeeringHubScreen(
    modifier: Modifier = Modifier,
    viewModel: WhoisBgpViewModel = hiltViewModel()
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "WHOIS, BGP & ISP PEERING HUB",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "TCP 43 WHOIS, RIPEstat BGP prefixes, Patricia Trie LPM & IRR prefix-lists",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = state.selectedTab.ordinal,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan
        ) {
            Tab(selected = state.selectedTab == BgpHubTab.BGP_LOOKUP, onClick = { viewModel.setTab(BgpHubTab.BGP_LOOKUP) }, text = { Text("BGP & RPKI", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == BgpHubTab.WHOIS_TCP43, onClick = { viewModel.setTab(BgpHubTab.WHOIS_TCP43) }, text = { Text("TCP 43 WHOIS", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == BgpHubTab.PATRICIA_TRIE, onClick = { viewModel.setTab(BgpHubTab.PATRICIA_TRIE) }, text = { Text("PATRICIA TRIE", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
            Tab(selected = state.selectedTab == BgpHubTab.IRR_GENERATOR, onClick = { viewModel.setTab(BgpHubTab.IRR_GENERATOR) }, text = { Text("IRR LIST", fontFamily = FontFamily.Monospace, fontSize = 11.sp) })
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.errorMessage != null) {
            Text(text = state.errorMessage ?: "", color = colors.accentRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Spacer(modifier = Modifier.height(4.dp))
        }

        when (state.selectedTab) {
            BgpHubTab.BGP_LOOKUP -> {
                OutlinedTextField(
                    value = state.queryInput,
                    onValueChange = { viewModel.updateQueryInput(it) },
                    label = { Text("Autonomous System Number (e.g. AS13335, AS15169)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntityChip(entity = NetworkEntity.Asn("AS13335"), onClick = { viewModel.updateQueryInput(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Asn("AS15169"), onClick = { viewModel.updateQueryInput(it.rawValue) })
                    EntityChip(entity = NetworkEntity.Asn("AS19281"), onClick = { viewModel.updateQueryInput(it.rawValue) })
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.lookupBgpAsn() },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = onAccentFg, strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text("LOOKUP BGP PREFIXES & RPKI ROA", fontWeight = FontWeight.Bold)
                }

                if (state.bgpInfo != null) {
                    val info = state.bgpInfo!!
                    Spacer(modifier = Modifier.height(12.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = "${info.asn} — ${info.name}", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (info.isRpkiValid) NocStatus.HEALTHY else NocStatus.WARNING,
                                    label = if (info.isRpkiValid) "RPKI VALID" else "RPKI UNKNOWN"
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = "Announced Routing Table: ${info.totalPrefixes} Prefixes", color = colors.accentCyan, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }

                    if (info.prefixes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("SAMPLE ANNOUNCED PREFIXES:", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        LazyColumn(modifier = Modifier.weight(1f)) {
                            items(info.prefixes) { p ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                        .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                                        .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(text = p, color = colors.accentEmerald, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            BgpHubTab.WHOIS_TCP43 -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = state.queryInput,
                        onValueChange = { viewModel.updateQueryInput(it) },
                        label = { Text("Domain, IP or ASN") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedTextField(
                        value = state.whoisServer,
                        onValueChange = { viewModel.updateWhoisServer(it) },
                        label = { Text("Server:43") },
                        singleLine = true,
                        modifier = Modifier.width(140.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.queryWhoisTcp43() },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isLoading) {
                        CircularProgressIndicator(color = onAccentFg, strokeWidth = 2.dp, modifier = Modifier.padding(end = 8.dp))
                    } else {
                        Icon(imageVector = Icons.Default.Language, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    }
                    Text("EXECUTE TCP PORT 43 WHOIS QUERY", fontWeight = FontWeight.Bold)
                }

                if (state.whoisRawOutput.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(text = state.whoisRawOutput, color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            BgpHubTab.PATRICIA_TRIE -> {
                OutlinedTextField(
                    value = state.patriciaIp,
                    onValueChange = { viewModel.updatePatriciaIp(it) },
                    label = { Text("IP Address for Longest-Prefix-Match (LPM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.testPatriciaLpm() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text("VALIDATE LPM ROUTE MATCH IN RADIX TRIE", fontWeight = FontWeight.Bold)
                }

                if (state.patriciaMatchResult != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("PATRICIA RADIX TRIE MATCH RESULT", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = "Best Matching Prefix Route: ${state.patriciaMatchResult}", color = colors.accentEmerald, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            BgpHubTab.IRR_GENERATOR -> {
                Text(
                    text = "Generated Cisco IOS / Juniper prefix-list from announced BGP prefixes for ${state.queryInput}:",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(4.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = state.generatedIrrPrefixList.ifEmpty { "Run BGP lookup on an ASN to generate prefix-list." },
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}
