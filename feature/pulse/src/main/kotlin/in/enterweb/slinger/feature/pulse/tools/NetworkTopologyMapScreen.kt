package `in`.enterweb.slinger.feature.pulse.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.feature.pulse.engine.DeviceCategory
import `in`.enterweb.slinger.feature.pulse.engine.TopologyLayoutMode

@Composable
fun NetworkTopologyMapScreen(
    onEntityClick: ((NetworkEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: TopologyViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latestState by rememberUpdatedState(state)
    val colors = LocalSlingerGlassColors.current
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Title Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NETWORK TOPOLOGY MAP",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "L2 Data-Link & L3 IP Routing Infrastructure Layout",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            Row {
                IconButton(onClick = { viewModel.resetTransform() }) {
                    Icon(imageVector = Icons.Default.RestartAlt, contentDescription = "Reset Zoom", tint = colors.textSecondary)
                }

                IconButton(onClick = { viewModel.refreshGraph() }) {
                    Icon(imageVector = Icons.Default.Refresh, contentDescription = "Refresh Graph", tint = colors.accentCyan)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // L2 / L3 View Mode Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("View Mode:", color = colors.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)

            FilterChip(
                selected = state.layoutMode == TopologyLayoutMode.HIERARCHICAL,
                onClick = { viewModel.setLayoutMode(TopologyLayoutMode.HIERARCHICAL) },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(14.dp))
                },
                label = { Text("L3 IP Hierarchy", fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.accentCyan.copy(alpha = 0.2f),
                    selectedLabelColor = colors.accentCyan,
                    containerColor = colors.surfaceGlassElevated,
                    labelColor = colors.textSecondary
                )
            )

            FilterChip(
                selected = state.layoutMode == TopologyLayoutMode.FORCE_DIRECTED,
                onClick = { viewModel.setLayoutMode(TopologyLayoutMode.FORCE_DIRECTED) },
                leadingIcon = {
                    Icon(imageVector = Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(14.dp))
                },
                label = { Text("L2 Broadcast Domain", fontSize = 11.sp, fontFamily = FontFamily.Monospace) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colors.accentEmerald.copy(alpha = 0.2f),
                    selectedLabelColor = colors.accentEmerald,
                    containerColor = colors.surfaceGlassElevated,
                    labelColor = colors.textSecondary
                )
            )
        }

        if (state.isScanning) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(progress = { state.scanProgress }, color = colors.accentCyan, modifier = Modifier.fillMaxWidth())
            Text(
                text = "Live discovery active: updating topology map in real-time (${(state.scanProgress * 100).toInt()}%)...",
                color = colors.accentCyan,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Prominent "Run Live Discovery" card if only local/gateway nodes exist
        if (state.totalDiscoveredHosts <= 2 && !state.isScanning) {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                modifier = Modifier.fillMaxWidth().border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = Icons.Default.Lan, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(24.dp))
                    Column(modifier = Modifier.padding(start = 10.dp).weight(1f)) {
                        Text(
                            text = "NO RECENT LAN SCAN DATA",
                            color = colors.accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Only default gateway detected. Run LAN Scanner to populate the topology map with live subnet devices.",
                            color = colors.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Interactive Canvas Box with strict bounds containment & zero bleed
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .clip(RoundedCornerShape(16.dp))
                .zIndex(0f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(16.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(16.dp))
                .onSizeChanged { size ->
                    viewportSize = size
                }
                .pointerInput(state.isPanLocked) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        viewModel.updateTransform(
                            zoomDelta = zoom,
                            panX = pan.x,
                            panY = pan.y,
                            viewportWidth = viewportSize.width.toFloat(),
                            viewportHeight = viewportSize.height.toFloat()
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        val cur = latestState
                        val node = cur.graph.nodes.firstOrNull { n ->
                            val nx = (n.xRatio * size.width * cur.zoomScale) + cur.panOffsetX
                            val ny = (n.yRatio * size.height * cur.zoomScale) + cur.panOffsetY
                            val dist = kotlin.math.sqrt((tapOffset.x - nx) * (tapOffset.x - nx) + (tapOffset.y - ny) * (tapOffset.y - ny))
                            dist <= 45f
                        }
                        viewModel.selectNode(node)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasWidth = size.width
                val canvasHeight = size.height

                translate(left = state.panOffsetX, top = state.panOffsetY) {
                    scale(scale = state.zoomScale, pivot = Offset.Zero) {
                        // 1. Draw Links
                        state.graph.links.forEach { link ->
                            val srcNode = state.graph.nodes.firstOrNull { it.id == link.sourceId }
                            val dstNode = state.graph.nodes.firstOrNull { it.id == link.targetId }

                            if (srcNode != null && dstNode != null) {
                                val p1 = Offset(srcNode.xRatio * canvasWidth, srcNode.yRatio * canvasHeight)
                                val p2 = Offset(dstNode.xRatio * canvasWidth, dstNode.yRatio * canvasHeight)

                                drawLine(
                                    color = Color(link.linkQualityColorHex),
                                    start = p1,
                                    end = p2,
                                    strokeWidth = 3f
                                )
                            }
                        }

                        // 2. Draw Nodes
                        state.graph.nodes.forEach { node ->
                            val center = Offset(node.xRatio * canvasWidth, node.yRatio * canvasHeight)
                            val isSelected = (state.selectedNode?.id == node.id)

                            val nodeColor = when {
                                node.isWanNode -> colors.accentCyan
                                node.isGateway -> colors.accentEmerald
                                node.isApNode -> colors.accentAmber
                                node.category == DeviceCategory.ONVIF_CAMERAS -> if (colors.isDark) Color(0xFFF97316) else Color(0xFFC2410C)
                                node.category == DeviceCategory.PRINTERS -> if (colors.isDark) Color(0xFFA855F7) else Color(0xFF7E22CE)
                                node.category == DeviceCategory.NAS_SERVERS -> if (colors.isDark) Color(0xFF0891B2) else Color(0xFF0E7490)
                                node.category == DeviceCategory.IOT_SMART -> if (colors.isDark) Color(0xFFEC4899) else Color(0xFFBE185D)
                                node.isThisDevice -> colors.accentCyan
                                else -> if (colors.isDark) Color(0xFF3B82F6) else Color(0xFF1D4ED8)
                            }

                            // Anomaly warning halo
                            if (node.hasAnomaly) {
                                drawCircle(
                                    color = colors.accentRed.copy(alpha = 0.35f),
                                    radius = if (isSelected) 46f else 36f,
                                    center = center
                                )
                            }

                            // Selection halo
                            if (isSelected) {
                                drawCircle(
                                    color = colors.accentCyan.copy(alpha = 0.4f),
                                    radius = 38f,
                                    center = center
                                )
                            }

                            // Main Node
                            drawCircle(
                                color = nodeColor,
                                radius = if (node.isWanNode || node.isGateway) 26f else 18f,
                                center = center
                            )

                            // Inner core dot
                            drawCircle(
                                color = Color.White.copy(alpha = 0.9f),
                                radius = if (node.isWanNode || node.isGateway) 9f else 6f,
                                center = center
                            )
                        }
                    }
                }
            }

            // Floating Map Viewport Controls Overlay (Fit, +, -, Lock/Unlock Pan)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(colors.surfaceGlassElevated.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.fitToScreen() }, modifier = Modifier.size(32.dp)) {
                    Icon(imageVector = Icons.Default.FitScreen, contentDescription = "Fit to Screen", tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { viewModel.zoomIn() }, modifier = Modifier.size(32.dp)) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = "Zoom In", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { viewModel.zoomOut() }, modifier = Modifier.size(32.dp)) {
                    Icon(imageVector = Icons.Default.Remove, contentDescription = "Zoom Out", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = { viewModel.togglePanLock() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = if (state.isPanLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = if (state.isPanLocked) "Unlock Pan" else "Lock Pan",
                        tint = if (state.isPanLocked) colors.accentAmber else colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Scale & Zoom indicator badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .background(colors.surfaceGlassElevated.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "Zoom: ${(state.zoomScale * 100).toInt()}%${if (state.isPanLocked) " [PAN LOCKED]" else ""}",
                    color = if (state.isPanLocked) colors.accentAmber else colors.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Node Detail Inspector Panel
        state.selectedNode?.let { node ->
            Spacer(modifier = Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                modifier = Modifier.fillMaxWidth().border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = when {
                                    node.isWanNode -> Icons.Default.CloudQueue
                                    node.isGateway -> Icons.Default.Router
                                    node.isApNode -> Icons.Default.Wifi
                                    else -> Icons.Default.Lan
                                },
                                contentDescription = null,
                                tint = colors.accentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = " ${node.label}",
                                color = colors.accentCyan,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        NocStatusBadge(
                            status = if (node.hasAnomaly) NocStatus.CRITICAL else if (node.isGateway) NocStatus.HEALTHY else NocStatus.ACTIVE,
                            label = node.role
                        )
                        IconButton(onClick = { viewModel.selectNode(null) }, modifier = Modifier.size(24.dp)) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "IP: ${node.ip}${if (node.mac != null) " | MAC: ${node.mac}" else ""}",
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )

                    if (node.vendor != null) {
                        Text(
                            text = "Vendor: ${node.vendor}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    if (node.openPorts.isNotEmpty()) {
                        Text(
                            text = "Open Ports: ${node.openPorts.joinToString(", ")}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    // Anomaly Warning Alert
                    if (node.anomalies.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        node.anomalies.forEach { anomaly ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = colors.accentRed, modifier = Modifier.size(12.dp))
                                Text(
                                    text = " ALERT: ${anomaly.title} — ${anomaly.description}",
                                    color = colors.accentRed,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Entity Action Chaining & Deep Inspect Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (onEntityClick != null) {
                                EntityChip(
                                    entity = NetworkEntity.Ipv4(node.ip),
                                    onClick = onEntityClick
                                )
                            }

                            if (node.mac != null && onEntityClick != null) {
                                EntityChip(
                                    entity = NetworkEntity.MacAddress(node.mac, node.vendor),
                                    onClick = onEntityClick
                                )
                            }
                        }

                        if (onEntityClick != null && !node.isWanNode) {
                            OutlinedButton(
                                onClick = { onEntityClick(NetworkEntity.Ipv4(node.ip)) },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = colors.surfaceGlassElevated,
                                    contentColor = colors.accentCyan
                                ),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("DEEP INSPECT", fontSize = 9.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}
