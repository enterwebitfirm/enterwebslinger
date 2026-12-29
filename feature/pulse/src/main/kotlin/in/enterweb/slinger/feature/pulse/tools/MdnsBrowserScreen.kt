package `in`.enterweb.slinger.feature.pulse.tools

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import `in`.enterweb.slinger.core.data.runbook.RunbookReport
import `in`.enterweb.slinger.core.data.runbook.RunbookStepResult
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.components.UniversalReportExporterSheet
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.feature.pulse.engine.MdnsServiceDetail

@Composable
fun MdnsBrowserScreen(
    onEntityClick: ((NetworkEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: MdnsBrowserViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showExporterSheet by remember { mutableStateOf(false) }
    var exportReport by remember { mutableStateOf<RunbookReport?>(null) }

    val categories = listOf("All", "Matter & Thread", "Printers (IPP)", "File/SSH", "Web/Media", "Custom")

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
                    text = "mDNS / MATTER / THREAD SERVICE BROWSER",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Multicast DNS-SD Discovery & Key-Value TXT Record Inspector",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row {
                IconButton(onClick = {
                    val markdown = buildString {
                        appendLine("# mDNS / Matter / Thread Service Discovery Report")
                        appendLine("Generated: ${state.lastUpdatedTimestamp}")
                        appendLine("Total Services: ${state.services.size}")
                        appendLine()
                        state.services.forEach { s ->
                            appendLine("## ${s.instanceName}")
                            appendLine("- **Type:** `${s.serviceType}`")
                            appendLine("- **Category:** `${s.category}`")
                            appendLine("- **IP:** `${s.ipv4 ?: s.ipv6 ?: "Unknown"}`")
                            appendLine("- **Port:** `${s.port}`")
                            appendLine("- **Hostname:** `${s.hostname ?: "N/A"}`")
                            if (s.txtRecord.isNotEmpty()) {
                                appendLine("- **TXT Records:**")
                                s.txtRecord.forEach { (k, v) -> appendLine("  - `$k`: `$v`") }
                            }
                            appendLine()
                        }
                    }

                    exportReport = RunbookReport(
                        runbookTitle = "mDNS / Matter / Thread Service Discovery Report",
                        durationMs = 3000L,
                        stepResults = listOf(
                            RunbookStepResult(
                                stepIndex = 0,
                                toolName = "mDNS Browser",
                                status = "SUCCESS",
                                outputSummary = "Discovered ${state.services.size} services across ${state.services.groupBy { it.category }.size} categories."
                            )
                        ),
                        overallStatus = "SUCCESS"
                    )
                    showExporterSheet = true
                }) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = "Export Report",
                        tint = colors.accentCyan
                    )
                }

                IconButton(onClick = { viewModel.refresh() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Services",
                        tint = colors.accentCyan
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search Bar
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            placeholder = { Text("Filter instance, service type, IP or TXT record...") },
            leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = colors.accentCyan) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Category Filter Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(categories) { category ->
                val isSelected = state.selectedCategory == category
                FilterChip(
                    selected = isSelected,
                    onClick = { viewModel.selectCategory(category) },
                    label = { Text(text = category, fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.surfaceGlassElevated,
                        selectedLabelColor = colors.accentCyan,
                        containerColor = colors.surfaceGlass,
                        labelColor = colors.textSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.isLoading && state.services.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = colors.accentCyan)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Broadcasting DNS-SD & NsdManager discovery...",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            return
        }

        if (state.filteredServices.isEmpty()) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "No mDNS / Matter / Thread services found matching filter.",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.filteredServices) { service ->
                    MdnsServiceCard(service = service, onEntityClick = onEntityClick)
                }
            }
        }
    }

    if (showExporterSheet) {
        UniversalReportExporterSheet(
            onDocumentCreated = { _, _ -> showExporterSheet = false },
            onDismiss = { showExporterSheet = false }
        )
    }
}

@Composable
fun MdnsServiceCard(
    service: MdnsServiceDetail,
    onEntityClick: ((NetworkEntity) -> Unit)? = null
) {
    val colors = LocalSlingerGlassColors.current
    var isExpanded by remember { mutableStateOf(false) }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { isExpanded = !isExpanded }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Radar,
                    contentDescription = null,
                    tint = colors.accentCyan,
                    modifier = Modifier.padding(end = 10.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = service.instanceName,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${service.serviceType} | Port: ${service.port}",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NocStatusBadge(status = NocStatus.ACTIVE, label = service.category)

                IconButton(onClick = { isExpanded = !isExpanded }) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Expand Details",
                        tint = colors.accentCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Resolved IPs
            Row(verticalAlignment = Alignment.CenterVertically) {
                val resolvedIp = service.ipv4 ?: service.ipv6 ?: "Unresolved"
                val entity = if (service.ipv4 != null) NetworkEntity.Ipv4(service.ipv4) else if (service.ipv6 != null) NetworkEntity.Ipv6(service.ipv6) else null

                if (entity != null) {
                    EntityChip(
                        entity = entity,
                        onClick = { onEntityClick?.invoke(entity) }
                    )
                } else {
                    Text(
                        text = "IP: $resolvedIp",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (service.hostname != null) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Host: ${service.hostname}",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Expandable TXT Record Key-Value Table
            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                        .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "DECODED TXT RECORDS (${service.txtRecord.size} KEYS):",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    if (service.txtRecord.isEmpty()) {
                        Text(
                            text = "No TXT record attributes published by service.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    } else {
                        service.txtRecord.forEach { (key, value) ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = key,
                                    color = colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = value,
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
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
