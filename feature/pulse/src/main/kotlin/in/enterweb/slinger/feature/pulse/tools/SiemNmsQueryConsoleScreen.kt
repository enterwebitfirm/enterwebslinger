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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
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
import `in`.enterweb.slinger.feature.pulse.client.NmsTargetSystem

@Composable
fun SiemNmsQueryConsoleScreen(
    modifier: Modifier = Modifier,
    viewModel: SiemNmsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val targets = NmsTargetSystem.entries
    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "SIEM & NMS API QUERY CONSOLE",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "PromQL, LogQL, Elasticsearch, Splunk & Zabbix REST Client",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            NocStatusBadge(
                status = if (state.result?.isSuccess == true) NocStatus.HEALTHY else NocStatus.ACTIVE,
                label = state.selectedTarget.name
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Target Selector Tabs
        ScrollableTabRow(
            selectedTabIndex = targets.indexOf(state.selectedTarget),
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan,
            edgePadding = 0.dp,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[targets.indexOf(state.selectedTarget)]),
                    color = colors.accentCyan
                )
            }
        ) {
            targets.forEach { target ->
                Tab(
                    selected = state.selectedTarget == target,
                    onClick = { viewModel.setTarget(target) },
                    text = { Text(target.name.replace("_", " "), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                OutlinedTextField(
                    value = state.serverUrl,
                    onValueChange = { viewModel.setServerUrl(it) },
                    label = { Text("Target Endpoint URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = state.apiToken,
                    onValueChange = { viewModel.setApiToken(it) },
                    label = { Text("API Token / Bearer Key (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = state.query,
                    onValueChange = { viewModel.setQuery(it) },
                    label = { Text("Query Statement (${state.selectedTarget.name})") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.executeQuery() },
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(text = "EXECUTE REST API QUERY", fontWeight = FontWeight.Bold)
                }

                if (state.isLoading) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Response Viewport
        Text(
            text = "API RESPONSE VIEWPORT",
            color = colors.accentCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            if (state.result == null && !state.isLoading) {
                Text(
                    text = "No query executed yet. Configure server URL and press 'Execute'.",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else if (state.result != null) {
                val res = state.result!!
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NocStatusBadge(
                            status = if (res.isSuccess) NocStatus.HEALTHY else NocStatus.CRITICAL,
                            label = if (res.isSuccess) "HTTP ${res.statusCode} OK" else "FAILED (${res.statusCode})"
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "Latency: ${res.latencyMs} ms",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (res.errorMessage != null) {
                        Text(
                            text = "Error: ${res.errorMessage}",
                            color = colors.accentRed,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    } else {
                        Text(
                            text = res.responseBody.take(1500),
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        if (res.responseBody.length > 1500) {
                            Text(
                                text = "... [TRUNCATED ${res.responseBody.length - 1500} bytes]",
                                color = colors.accentAmber,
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
