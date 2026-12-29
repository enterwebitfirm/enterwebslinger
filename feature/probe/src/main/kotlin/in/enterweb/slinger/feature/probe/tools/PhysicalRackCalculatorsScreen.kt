package `in`.enterweb.slinger.feature.probe.tools

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun PhysicalRackCalculatorsScreen(
    modifier: Modifier = Modifier,
    viewModel: PhysicalRackCalculatorsViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current

    val tabs = listOf("RJ45 Pinouts", "802.3bt PoE Planner", "Rack & UPS BTU", "TCP BDP Sysctl")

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
                    text = "PHYSICAL LAYER & RACK FIELD TOOLKIT",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "RJ45 Canvas Wiring, 802.3bt PoE Budget, Rack BTU/Amps & BDP Sysctl",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tabs
        TabRow(
            selectedTabIndex = state.selectedTabIndex,
            containerColor = colors.surfaceGlass,
            contentColor = colors.accentCyan
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = state.selectedTabIndex == index,
                    onClick = { viewModel.selectTab(index) },
                    text = { Text(text = title, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state.selectedTabIndex) {
            0 -> Rj45PinoutTab(state = state, onSelectCable = { viewModel.selectCableType(it) })
            1 -> PoePlannerTab(state = state, onUpdateCapacity = { viewModel.updateSwitchCapacity(it) })
            2 -> RackBtuTab(state = state)
            3 -> TcpBdpTab(state = state, onUpdateInputs = { bw, rtt -> viewModel.updateBdpInputs(bw, rtt) }, clipboardManager = clipboardManager)
        }
    }
}

@Composable
fun Rj45PinoutTab(
    state: PhysicalRackUiState,
    onSelectCable: (String) -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val cableTypes = listOf(
        Pair("T568B", "T568B Standard"),
        Pair("T568A", "T568A Standard"),
        Pair("Crossover", "Crossover Cable"),
        Pair("CiscoConsole", "Cisco Console")
    )
    val spec = state.activePinoutSpec

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cableTypes.forEach { (type, label) ->
                    FilterChip(
                        selected = state.selectedCableType == type,
                        onClick = { onSelectCable(type) },
                        label = { Text(text = label, fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.surfaceGlassElevated,
                            selectedLabelColor = colors.accentCyan,
                            containerColor = colors.surfaceGlass,
                            labelColor = colors.textSecondary
                        )
                    )
                }
            }
        }

        if (spec != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = spec.cableName,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = spec.description,
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Canvas Visual Pinout Diagram
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            val pinWidth = size.width / 9f
                            val pinHeight = size.height * 0.45f

                            // Draw End A Pins
                            spec.pinsEndA.forEachIndexed { idx, pin ->
                                val x = (idx + 0.5f) * pinWidth
                                val color = Color(pin.hexColor)
                                drawRect(
                                    color = color,
                                    topLeft = Offset(x, 10f),
                                    size = Size(pinWidth * 0.7f, pinHeight)
                                )
                            }

                            // Draw End B Pins
                            spec.pinsEndB.forEachIndexed { idx, pin ->
                                val x = (idx + 0.5f) * pinWidth
                                val color = Color(pin.hexColor)
                                drawRect(
                                    color = color,
                                    topLeft = Offset(x, size.height - pinHeight - 10f),
                                    size = Size(pinWidth * 0.7f, pinHeight)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "PIN-BY-PIN WIRING TABLE",
                    color = colors.accentCyan,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            items(spec.pinsEndA) { pinA ->
                val pinB = spec.pinsEndB.getOrNull(pinA.pinNumber - 1)
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(Color(pinA.hexColor), RoundedCornerShape(4.dp))
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pin ${pinA.pinNumber}: ${pinA.wireColor}",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Text(
                            text = "${pinA.signalName} (Pair ${pinA.pairNumber})${if (pinB != null) " -> End B Pin ${pinB.pinNumber}" else ""}",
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

@Composable
fun PoePlannerTab(
    state: PhysicalRackUiState,
    onUpdateCapacity: (Double) -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val poe = state.poeSummary

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "802.3af / at / bt POE POWER BUDGET PLANNER",
                        color = colors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = state.switchCapacityWatts.toString(),
                        onValueChange = { val w = it.toDoubleOrNull() ?: 0.0; onUpdateCapacity(w) },
                        label = { Text("Switch Total PoE Capacity (Watts)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            }
        }

        if (poe != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "TOTAL PSE LOAD: ${String.format(java.util.Locale.US, "%.1f", poe.totalPseLoadWatts)} W / ${poe.switchCapacityWatts} W",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "PD Power: ${String.format(java.util.Locale.US, "%.1f", poe.totalDeviceWatts)} W | Cable DC Loss: ${String.format(java.util.Locale.US, "%.2f", poe.totalCableLossWatts)} W",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            NocStatusBadge(
                                status = if (!poe.isOverloaded) NocStatus.HEALTHY else NocStatus.WARNING,
                                label = if (!poe.isOverloaded) "HEADROOM ${String.format(java.util.Locale.US, "%.0f", poe.headroomPercent)}%" else "OVERLOAD WARNING"
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "CONFIGURED POE POWERED DEVICES (PD)",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        items(state.poeDevices) { dev ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${dev.count}x ${dev.name}",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${dev.poeClass} | ${dev.cableLengthMeters}m ${if (dev.isCat6) "Cat6" else "Cat5e"}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Text(
                        text = "${dev.watts * dev.count} W",
                        color = colors.accentCyan,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun RackBtuTab(state: PhysicalRackUiState) {
    val colors = LocalSlingerGlassColors.current
    val r = state.rackResult

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (r != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "RACK U-SPACE & THERMAL COOLING ESTIMATOR",
                            color = colors.accentCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Total Rack Units: ${r.totalRackUnits} U",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Total Power: ${String.format(java.util.Locale.US, "%.0f", r.totalWatts)} W (${String.format(java.util.Locale.US, "%.0f", r.totalVa)} VA)",
                                    color = colors.accentCyan,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Heat: ${String.format(java.util.Locale.US, "%.0f", r.heatBtuPerHour)} BTU/hr",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Cooling: ${String.format(java.util.Locale.US, "%.2f", r.coolingTons)} Tons",
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "ESTIMATED AMPS: 120V: ${String.format(java.util.Locale.US, "%.1f", r.amps120V)}A | 208V: ${String.format(java.util.Locale.US, "%.1f", r.amps208V)}A | 230V: ${String.format(java.util.Locale.US, "%.1f", r.amps230V)}A",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "UPS Battery Runtime (${state.upsVaRating.toInt()}VA): ~${String.format(java.util.Locale.US, "%.1f", r.upsRuntimeMinutes)} Minutes",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "RACK HARDWARE INVENTORY (${state.rackDevices.size} ITEMS)",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }

        items(state.rackDevices) { dev ->
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${dev.count}x ${dev.name}",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Height: ${dev.uHeight * dev.count} U | PF: ${dev.powerFactor}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Text(
                        text = "${dev.watts * dev.count} W",
                        color = colors.accentCyan,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun TcpBdpTab(
    state: PhysicalRackUiState,
    onUpdateInputs: (Double, Double) -> Unit,
    clipboardManager: androidx.compose.ui.platform.ClipboardManager
) {
    val colors = LocalSlingerGlassColors.current
    val bdp = state.bdpResult

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "TCP BANDWIDTH-DELAY PRODUCT (BDP) CALCULATOR",
                        color = colors.accentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.bdpBandwidthMbps.toString(),
                            onValueChange = { val bw = it.toDoubleOrNull() ?: 0.0; onUpdateInputs(bw, state.bdpRttMs) },
                            label = { Text("Link Bandwidth (Mbps)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = state.bdpRttMs.toString(),
                            onValueChange = { val rtt = it.toDoubleOrNull() ?: 0.0; onUpdateInputs(state.bdpBandwidthMbps, rtt) },
                            label = { Text("RTT Latency (ms)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
            }
        }

        if (bdp != null) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "BDP: ${String.format(java.util.Locale.US, "%.2f", bdp.bdpMb)} MB (${bdp.bdpBytes} Bytes)",
                                    color = colors.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "Required TCP Window: ${bdp.requiredTcpWindowBytes} Bytes | RFC 7323 Scale: wscale ${bdp.rfc7323WindowScaleFactor}",
                                    color = colors.accentCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Max Single-Stream Throughput with Standard 64KB Window: ${String.format(java.util.Locale.US, "%.2f", bdp.maxThroughputStandard64kMbps)} Mbps",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LINUX SYSCTL KERNEL TUNING COMMANDS",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )

                            IconButton(onClick = {
                                clipboardManager.setText(AnnotatedString(bdp.sysctlCommands))
                            }) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copy sysctl",
                                    tint = colors.accentCyan
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = bdp.sysctlCommands,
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
}
