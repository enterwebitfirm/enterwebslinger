package `in`.enterweb.slinger.feature.pulse.tools

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
fun BleCellularTelemetryScreen(
    modifier: Modifier = Modifier,
    viewModel: BleCellularViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refresh()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refresh()
    }

    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Screen Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "BLE, CELLULAR & IOT TELEMETRY",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "5G NR/4G Radio Metrics, BLE Beacons & On-Device Sensors",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            IconButton(onClick = { viewModel.refresh() }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Telemetry",
                    tint = colors.accentCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Hardware & Permission Status Card
        HardwareStatusCard(
            isBluetoothEnabled = state.isBluetoothEnabled,
            hasNearbyPermission = state.hasNearbyDevicesPermission,
            hasPhonePermission = state.hasPhoneStatePermission,
            isLocationEnabled = state.isLocationEnabled,
            onEnableBluetooth = {
                enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            },
            onRequestPermissions = {
                permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray())
            },
            onEnableLocation = {
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
        )

        if (state.errorMessage != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.accentRed.copy(alpha = 0.15f)),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.accentRed.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = state.errorMessage ?: "",
                    color = colors.accentRed,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Navigation Tabs
        TabRow(
            selectedTabIndex = when (state.selectedTab) {
                BleCellularTab.CELLULAR -> 0
                BleCellularTab.BLE_BEACONS -> 1
                BleCellularTab.ON_DEVICE_SENSORS -> 2
            },
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan,
            indicator = { tabPositions ->
                val tabIdx = when (state.selectedTab) {
                    BleCellularTab.CELLULAR -> 0
                    BleCellularTab.BLE_BEACONS -> 1
                    BleCellularTab.ON_DEVICE_SENSORS -> 2
                }
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[tabIdx]),
                    color = colors.accentCyan
                )
            }
        ) {
            Tab(
                selected = state.selectedTab == BleCellularTab.CELLULAR,
                onClick = { viewModel.setSelectedTab(BleCellularTab.CELLULAR) },
                text = { Text("CELLULAR RF (${state.cells.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.selectedTab == BleCellularTab.BLE_BEACONS,
                onClick = { viewModel.setSelectedTab(BleCellularTab.BLE_BEACONS) },
                text = { Text("BLE & IOT (${state.beacons.size})", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.selectedTab == BleCellularTab.ON_DEVICE_SENSORS,
                onClick = { viewModel.setSelectedTab(BleCellularTab.ON_DEVICE_SENSORS) },
                text = { Text("PHONE SENSORS", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (state.selectedTab) {
            BleCellularTab.CELLULAR -> {
                // Multi-SIM Selector Bar (if device has 2 active SIMs)
                if (state.availableSimSlots.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.availableSimSlots.forEach { slot ->
                            val isSelected = (state.selectedSimSlot == slot)
                            val carrier = state.cells.firstOrNull { it.simSlotIndex == slot }?.simCarrierName ?: "SIM ${slot + 1}"
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (isSelected) colors.accentCyan.copy(alpha = 0.2f) else colors.surfaceGlassElevated,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .border(
                                        1.dp,
                                        if (isSelected) colors.accentCyan else colors.borderHairline,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { viewModel.selectSimSlot(slot) }
                                    .padding(vertical = 8.dp, horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "SIM ${slot + 1}: $carrier",
                                    color = if (isSelected) colors.accentCyan else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                val currentSimCells = state.cells.filter { it.simSlotIndex == state.selectedSimSlot }
                val servingCells = currentSimCells.filter { it.isRegistered }
                val neighborCells = currentSimCells.filter { !it.isRegistered }

                if (currentSimCells.isEmpty()) {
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
                            text = "No active cellular service or SIM card detected.\n(Ensure location & phone state permissions are granted)",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Serving Cells
                        items(servingCells) { cell ->
                            val rsrpColor = when {
                                cell.rsrpDbm == null -> colors.textSecondary
                                cell.rsrpDbm >= -85 -> colors.accentEmerald
                                cell.rsrpDbm >= -100 -> colors.accentCyan
                                cell.rsrpDbm >= -115 -> colors.accentAmber
                                else -> colors.accentRed
                            }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = "${cell.tech} ${cell.band}",
                                                    color = colors.accentCyan,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                if (cell.dlFrequencyMhz != null && cell.dlFrequencyMhz > 0) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = "(${String.format(java.util.Locale.US, "%.1f", cell.dlFrequencyMhz)} MHz)",
                                                        color = colors.textSecondary,
                                                        fontSize = 10.sp,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                            }
                                            Text(
                                                text = cell.operatorAlpha ?: cell.simCarrierName ?: "Cellular Carrier",
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        NocStatusBadge(
                                            status = NocStatus.HEALTHY,
                                            label = "SERVING"
                                        )
                                    }

                                    if (cell.isNsaAnchor || cell.overrideNetworkType != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(colors.accentCyan.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                                .border(1.dp, colors.accentCyan.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (cell.isNsaAnchor) "5G NSA LTE ANCHOR (EN-DC)" else (cell.overrideNetworkType ?: ""),
                                                color = colors.accentCyan,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Node and Cell Hierarchy
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${if (cell.tech.contains("5G")) "gNodeB" else "eNodeB"}: ${cell.nodeBId ?: "N/A"} | Sec: ${cell.sectorId ?: "N/A"}",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = "PCI: ${cell.pci ?: "N/A"} | ARFCN: ${cell.arfcn ?: "N/A"}",
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Text(
                                        text = "Cell ID: ${cell.cellId ?: "N/A"} | TAC: ${cell.tac ?: "N/A"}",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Signal Metrics 4-Column Grid
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
                                            .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("RSRP", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                            Text(
                                                text = cell.rsrpDbm?.let { "$it dBm" } ?: "N/A",
                                                color = rsrpColor,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("RSRQ", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                            Text(
                                                text = cell.rsrqDb?.let { "$it dB" } ?: "N/A",
                                                color = colors.accentCyan,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("SINR", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                            Text(
                                                text = cell.sinrDb?.let { String.format(java.util.Locale.US, "%.1f dB", it) } ?: "N/A",
                                                color = colors.accentEmerald,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text("TA / CQI", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                            Text(
                                                text = "${cell.timingAdvance ?: "-"}/${cell.cqi ?: "-"}",
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Neighbor Cells Header & Items
                        if (neighborCells.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "NEIGHBOR CELLS (${neighborCells.size})",
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            items(neighborCells) { nCell ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "${nCell.tech} ${nCell.band}",
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Text(
                                                text = "PCI: ${nCell.pci ?: "N/A"} | ARFCN: ${nCell.arfcn ?: "N/A"}",
                                                color = colors.textSecondary,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = nCell.rsrpDbm?.let { "$it dBm" } ?: "N/A",
                                                color = colors.accentCyan,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            if (nCell.rsrqDb != null) {
                                                Text(
                                                    text = "RSRQ: ${nCell.rsrqDb} dB",
                                                    color = colors.textSecondary,
                                                    fontSize = 9.sp,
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

            BleCellularTab.BLE_BEACONS -> {
                // BLE Beacons List
                if (state.beacons.isEmpty()) {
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
                            text = if (state.isBleScanning) "Scanning for BLE advertisements & IoT telemetry..." else "Bluetooth scan stopped.\nEnsure Bluetooth is powered ON.",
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
                        items(state.beacons, key = { it.address }) { beacon ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = beacon.name ?: "Unknown BLE Device",
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        NocStatusBadge(status = NocStatus.HEALTHY, label = "${beacon.rssiDbm} dBm")
                                    }

                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "MAC: ${beacon.address}${beacon.txPowerDbm?.let { " | TxPower: $it dBm" } ?: ""}${if (!beacon.isConnectable) " | Non-Connectable" else ""}",
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )

                                    if (beacon.vendor != null) {
                                        Text(
                                            text = "Vendor: ${beacon.vendor}",
                                            color = colors.accentCyan,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    // Decoded IoT Sensor Payload Card
                                    beacon.iotPayload?.let { iot ->
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(colors.accentCyan.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                                                .border(1.dp, colors.accentCyan.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                .padding(6.dp)
                                        ) {
                                            Column {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(imageVector = Icons.Default.Sensors, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.padding(end = 4.dp))
                                                    Text(
                                                        text = "IOT: ${iot.type}",
                                                        color = colors.accentCyan,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.Monospace
                                                    )
                                                }
                                                Text(
                                                    text = iot.summary,
                                                    color = colors.accentEmerald,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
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

            BleCellularTab.ON_DEVICE_SENSORS -> {
                // On-Device Hardware Sensor Telemetry
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.hardwareSensors) { sensor ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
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
                                        text = sensor.name,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = sensor.value,
                                        color = if (sensor.isAvailable) colors.accentEmerald else colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    if (sensor.isAvailable) {
                                        Text(
                                            text = "Hardware: ${sensor.typeName}",
                                            color = colors.textSecondary,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }

                                NocStatusBadge(
                                    status = if (sensor.isAvailable) NocStatus.HEALTHY else NocStatus.WARNING,
                                    label = if (sensor.isAvailable) "PRESENT" else "ABSENT"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HardwareStatusCard(
    isBluetoothEnabled: Boolean,
    hasNearbyPermission: Boolean,
    hasPhonePermission: Boolean,
    isLocationEnabled: Boolean,
    onEnableBluetooth: () -> Unit,
    onRequestPermissions: () -> Unit,
    onEnableLocation: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) Color(0xFF070B12) else Color.White

    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = "HARDWARE & OS PERMISSIONS GATE",
                color = colors.accentCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusItem("Bluetooth Radio", isBluetoothEnabled)
                StatusItem("Nearby Devices", hasNearbyPermission)
                StatusItem("Phone State", hasPhonePermission)
                StatusItem("Location (GPS)", isLocationEnabled)
            }

            if (!isBluetoothEnabled || !hasNearbyPermission || !hasPhonePermission || !isLocationEnabled) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isBluetoothEnabled) {
                        Button(
                            onClick = onEnableBluetooth,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentAmber, contentColor = onAccentFg),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ENABLE BT", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!hasNearbyPermission || !hasPhonePermission) {
                        Button(
                            onClick = onRequestPermissions,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = onAccentFg),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("PERMISSIONS", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!isLocationEnabled) {
                        Button(
                            onClick = onEnableLocation,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("LOCATION", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatusItem(label: String, isOk: Boolean) {
    val colors = LocalSlingerGlassColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (isOk) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (isOk) colors.accentEmerald else colors.accentRed,
            modifier = Modifier.padding(end = 4.dp)
        )
        Text(
            text = label,
            color = if (isOk) colors.textPrimary else colors.accentRed,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
