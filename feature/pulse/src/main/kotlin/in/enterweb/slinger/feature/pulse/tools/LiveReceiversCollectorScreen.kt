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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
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
fun LiveReceiversCollectorScreen(
    modifier: Modifier = Modifier,
    viewModel: CollectorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val collectorStatus by viewModel.collectorStatus.collectAsStateWithLifecycle()
    val syslogs by viewModel.syslogMessages.collectAsStateWithLifecycle()
    val snmpTraps by viewModel.snmpTraps.collectAsStateWithLifecycle()
    val netflowRecords by viewModel.netflowRecords.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        val hasBindError = collectorStatus.syslogError != null ||
            collectorStatus.snmpError != null ||
            collectorStatus.netflowError != null
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "LIVE SYSLOG, SNMP & NETFLOW RECEIVERS",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Foreground UDP Listeners: 1514 (Syslog), 1162 (SNMP), 2055 (Flow)",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            NocStatusBadge(
                status = if (hasBindError) NocStatus.WARNING else NocStatus.ACTIVE,
                label = if (hasBindError) "PORT ERROR" else "LISTENERS UP"
            )
        }

        if (hasBindError) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.accentRed.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                    .border(1.dp, colors.accentRed.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                val errors = listOfNotNull(
                    collectorStatus.syslogError?.let { "Syslog 1514: $it" },
                    collectorStatus.snmpError?.let { "SNMP 1162: $it" },
                    collectorStatus.netflowError?.let { "NetFlow 2055: $it" }
                ).joinToString(" | ")
                Text(
                    text = errors,
                    color = colors.accentRed,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tabs
        TabRow(
            selectedTabIndex = state.selectedTab,
            containerColor = colors.surfaceGlass,
            contentColor = colors.accentCyan,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[state.selectedTab]),
                    color = colors.accentCyan
                )
            }
        ) {
            Tab(
                selected = state.selectedTab == 0,
                onClick = { viewModel.setSelectedTab(0) },
                text = { Text("SYSLOG (${syslogs.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.selectedTab == 1,
                onClick = { viewModel.setSelectedTab(1) },
                text = { Text("SNMP TRAPS (${snmpTraps.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.selectedTab == 2,
                onClick = { viewModel.setSelectedTab(2) },
                text = { Text("NETFLOW (${netflowRecords.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { viewModel.setSearchQuery(it) },
            label = { Text("Filter logs by text / IP / port") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accentCyan,
                unfocusedBorderColor = colors.borderHairline,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedLabelColor = colors.accentCyan,
                unfocusedLabelColor = colors.textSecondary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        when (state.selectedTab) {
            0 -> {
                // Syslog List
                val filtered = syslogs.filter {
                    state.searchQuery.isBlank() ||
                            it.message.contains(state.searchQuery, ignoreCase = true) ||
                            it.hostname.contains(state.searchQuery, ignoreCase = true)
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Awaiting RFC 3164/5424 syslog streams on UDP 1514...\nConfigure network devices to forward syslogs to this phone's IP:1514.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(filtered) { msg ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                                    .padding(10.dp)
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "[${msg.timestamp}] ${msg.hostname}",
                                            color = colors.accentCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        NocStatusBadge(
                                            status = when (msg.severityCode) {
                                                0, 1, 2, 3 -> NocStatus.CRITICAL
                                                4 -> NocStatus.WARNING
                                                else -> NocStatus.HEALTHY
                                            },
                                            label = "${msg.facility}.${msg.severity}"
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = msg.message,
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

            1 -> {
                // SNMP Traps
                val filtered = snmpTraps.filter {
                    state.searchQuery.isBlank() ||
                            it.sourceAddress.contains(state.searchQuery, ignoreCase = true) ||
                            it.enterpriseOid.contains(state.searchQuery, ignoreCase = true)
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Awaiting asynchronous SNMP traps/informs on UDP 1162...\nConfigure switch/router trap hosts to this device.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(filtered) { trap ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                                    .padding(10.dp)
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "[${trap.timestamp}] ${trap.sourceAddress}",
                                            color = colors.accentCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        NocStatusBadge(status = NocStatus.WARNING, label = trap.trapType)
                                    }
                                    Text(
                                        text = "OID: ${trap.enterpriseOid}",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    trap.variableBindings.forEach { (k, v) ->
                                        Text(
                                            text = "$k -> $v",
                                            color = colors.textPrimary,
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

            2 -> {
                // NetFlow List
                val filtered = netflowRecords.filter {
                    state.searchQuery.isBlank() ||
                            it.sourceIp.contains(state.searchQuery, ignoreCase = true) ||
                            it.destIp.contains(state.searchQuery, ignoreCase = true)
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Awaiting NetFlow v5/v9 UDP export streams on UDP 2055...\nPoint router flow exports to this device.",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(filtered) { flow ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                                    .padding(10.dp)
                            ) {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${flow.sourceIp}:${flow.sourcePort} -> ${flow.destIp}:${flow.destPort}",
                                            color = colors.accentCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        NocStatusBadge(status = NocStatus.HEALTHY, label = flow.protocol)
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Bytes: ${flow.bytes} | Packets: ${flow.packets} | Time: ${flow.timestamp}",
                                        color = colors.textSecondary,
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
}
