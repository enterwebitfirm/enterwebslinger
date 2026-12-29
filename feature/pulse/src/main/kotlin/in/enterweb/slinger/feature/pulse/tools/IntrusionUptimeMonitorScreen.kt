package `in`.enterweb.slinger.feature.pulse.tools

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import java.util.Locale

@Composable
fun IntrusionUptimeMonitorScreen(
    modifier: Modifier = Modifier,
    viewModel: IntrusionUptimeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = LocalSlingerGlassColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    var showAddFeedDialog by remember { mutableStateOf(false) }

    var targetName by remember { mutableStateOf("") }
    var targetAddress by remember { mutableStateOf("") }
    var targetProtocol by remember { mutableStateOf("ICMP") }
    var targetPort by remember { mutableIntStateOf(80) }

    var feedName by remember { mutableStateOf("") }
    var feedProvider by remember { mutableStateOf("STATUSGATOR") }
    var feedUrl by remember { mutableStateOf("") }
    var feedApiKey by remember { mutableStateOf("") }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = {
                Text(
                    text = "Add Monitored Endpoint",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = targetName,
                        onValueChange = { targetName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = targetAddress,
                        onValueChange = { targetAddress = it },
                        label = { Text("IP Address or Hostname") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = targetProtocol,
                            onValueChange = { targetProtocol = it.uppercase() },
                            label = { Text("Protocol (ICMP/TCP/HTTP)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = targetPort.toString(),
                            onValueChange = { targetPort = it.toIntOrNull() ?: 80 },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (targetAddress.isNotBlank()) {
                            viewModel.addTarget(targetName, targetAddress, targetProtocol, targetPort)
                            showAddDialog = false
                            targetName = ""
                            targetAddress = ""
                        }
                    }
                ) {
                    Text("ADD TARGET", color = colors.accentCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("CANCEL", color = colors.textSecondary)
                }
            },
            containerColor = colors.surfaceGlassElevated
        )
    }

    if (showAddFeedDialog) {
        AlertDialog(
            onDismissRequest = { showAddFeedDialog = false },
            title = {
                Text(
                    text = "Add External Status Provider",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text("Select Provider Type:", color = colors.textSecondary, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("STATUSGATOR", "INSTATUS", "UPTIMEROBOT", "UPTIME_KUMA").forEach { provider ->
                            val isSel = (feedProvider == provider)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (isSel) colors.accentCyan.copy(alpha = 0.2f) else colors.surfaceGlass,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSel) colors.accentCyan else colors.borderHairline,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable {
                                        feedProvider = provider
                                        if (feedUrl.isBlank()) {
                                            feedUrl = when (provider) {
                                                "STATUSGATOR" -> "https://api.statusgator.com/api/v3/monitors?status=affected"
                                                "INSTATUS" -> "https://status.cloudflare.com/summary.json"
                                                "UPTIMEROBOT" -> "https://api.uptimerobot.com/v2/getMonitors"
                                                "UPTIME_KUMA" -> "https://status.kuma.pet/api/status-page/demo"
                                                else -> ""
                                            }
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (provider) {
                                        "STATUSGATOR" -> "GATOR"
                                        "INSTATUS" -> "INSTATUS"
                                        "UPTIMEROBOT" -> "ROBOT"
                                        else -> "KUMA"
                                    },
                                    color = if (isSel) colors.accentCyan else colors.textSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = feedName,
                        onValueChange = { feedName = it },
                        label = { Text("Feed Name (e.g. AWS / Cloudflare)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = feedUrl,
                        onValueChange = { feedUrl = it },
                        label = { Text("Endpoint URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = feedApiKey,
                        onValueChange = { feedApiKey = it },
                        label = { Text("API Key (Encrypted in Vault, Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (feedUrl.isNotBlank()) {
                            viewModel.addExternalFeed(feedName, feedProvider, feedUrl, feedApiKey.ifBlank { null })
                            showAddFeedDialog = false
                            feedName = ""
                            feedUrl = ""
                            feedApiKey = ""
                        }
                    }
                ) {
                    Text("ADD FEED", color = colors.accentCyan, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFeedDialog = false }) {
                    Text("CANCEL", color = colors.textSecondary)
                }
            },
            containerColor = colors.surfaceGlassElevated
        )
    }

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = colors.accentCyan)
                    Text(
                        text = "INTRUSION & UPTIME MONITOR",
                        color = colors.accentCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Text(
                    text = "24/7 Periodic Worker & External Status Providers",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            NocStatusBadge(
                status = if (state.isPeriodicWorkerScheduled) NocStatus.HEALTHY else NocStatus.WARNING,
                label = if (state.isPeriodicWorkerScheduled) "WORKER 24/7" else "STANDBY"
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Monitor Navigation TabRow
        TabRow(
            selectedTabIndex = if (state.selectedTab == IntrusionUptimeTab.HOST_WATCHER) 0 else 1,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[if (state.selectedTab == IntrusionUptimeTab.HOST_WATCHER) 0 else 1]),
                    color = colors.accentCyan
                )
            }
        ) {
            Tab(
                selected = state.selectedTab == IntrusionUptimeTab.HOST_WATCHER,
                onClick = { viewModel.setSelectedTab(IntrusionUptimeTab.HOST_WATCHER) },
                text = { Text("INTERNAL HOSTS (${state.targets.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.selectedTab == IntrusionUptimeTab.EXTERNAL_STATUS_FEEDS,
                onClick = { viewModel.setSelectedTab(IntrusionUptimeTab.EXTERNAL_STATUS_FEEDS) },
                text = { Text("EXTERNAL FEEDS (${state.feeds.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Worker & Sweep Banner
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.selectedTab == IntrusionUptimeTab.HOST_WATCHER) "LAN Intrusion Baseline: Active" else "External Cloud/SaaS Telemetry: Active",
                        color = colors.accentEmerald,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = state.lastSweepStatus,
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Row {
                    IconButton(onClick = { viewModel.pollAllNow() }) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Poll Now", tint = colors.accentCyan)
                    }
                    Button(
                        onClick = {
                            if (state.selectedTab == IntrusionUptimeTab.HOST_WATCHER) {
                                showAddDialog = true
                            } else {
                                showAddFeedDialog = true
                            }
                        }
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text("ADD", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (state.selectedTab == IntrusionUptimeTab.HOST_WATCHER) {
            Text(
                text = "WATCHED ENDPOINTS (${state.targets.size})",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(state.targets, key = { it.id }) { target ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = target.name,
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                NocStatusBadge(
                                    status = if (target.isUp) NocStatus.HEALTHY else NocStatus.CRITICAL,
                                    label = if (target.isUp) "${String.format(Locale.US, "%.1f", target.uptimePercent)}% UP" else "DOWN"
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Target: ${target.target} (${target.protocol}${if (target.protocol != "ICMP") ":${target.port}" else ""})",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Latency: ${if (target.isUp) "${target.lastLatencyMs} ms" else "Timeout"} | Checks: ${target.successfulChecks}/${target.totalChecks}",
                                    color = if (target.isUp) colors.accentCyan else colors.accentRed,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )

                                IconButton(onClick = { viewModel.deleteTarget(target.id) }) {
                                    Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = colors.textSecondary)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // External Status Feeds Tab
            Text(
                text = "STATUSGATOR / INSTATUS / UPTIMEROBOT / KUMA (${state.feeds.size})",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(6.dp))

            if (state.feeds.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No external status feeds configured.\nTap 'ADD' to connect StatusGator v3, Instatus, UptimeRobot, or Uptime Kuma.",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.feeds, key = { it.id }) { feed ->
                        val statusType = when (feed.lastStatus.uppercase()) {
                            "OPERATIONAL" -> NocStatus.HEALTHY
                            "DEGRADED" -> NocStatus.WARNING
                            "OUTAGE" -> NocStatus.CRITICAL
                            else -> NocStatus.ACTIVE
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                                .padding(12.dp)
                        ) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = feed.name,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(colors.accentCyan.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = feed.providerType,
                                            color = colors.accentCyan,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    NocStatusBadge(
                                        status = statusType,
                                        label = feed.lastStatus
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = feed.endpointUrl,
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Response: ${feed.lastLatencyMs} ms | Active Incidents: ${feed.activeIncidentsCount}",
                                        color = if (feed.lastStatus == "OPERATIONAL") colors.accentEmerald else colors.accentAmber,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    IconButton(onClick = { viewModel.deleteExternalFeed(feed.id) }) {
                                        Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = colors.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
