package `in`.enterweb.slinger.feature.pulse.tools

import android.Manifest
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot

@Composable
fun FloorplanHeatmapScreen(
    modifier: Modifier = Modifier,
    viewModel: FloorplanHeatmapViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colors = LocalSlingerGlassColors.current
    val onAccentFg = if (colors.isDark) colors.backgroundStart else Color.White

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.checkPermissions()
    }

    // SAF OpenDocument image picker (Android 14-17 compliant)
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.setFloorplanUri(uri)
        }
    }

    // SAF CSV survey exporter
    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportSurveyCsv(uri)
        }
    }

    val activityRecognitionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.checkPermissions()
        if (isGranted) {
            viewModel.startStepTracking()
        }
    }

    // Load and downsample user floorplan bitmap on Dispatchers.IO to avoid OOM & main-thread jank
    val floorplanBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = state.floorplanUri) {
        value = state.floorplanUri?.let { uri ->
            withContext(Dispatchers.IO) {
                decodeDownsampledFloorplan(context, uri)
            }
        }
    }

    val currentIsCalibrating by rememberUpdatedState(state.isCalibrating)
    val currentSurveyMode by rememberUpdatedState(state.surveyMode)
    val currentSurveyPoints by rememberUpdatedState(state.surveyPoints)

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Radar, contentDescription = null, tint = colors.accentCyan)
                    Text(
                        text = "FLOORPLAN RF HEATMAP",
                        color = colors.accentCyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
                Text(
                    text = "Dual Survey Modes (Tap / Step-Walk) & 2D IDW Engine",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }

            NocStatusBadge(
                status = if (state.isTrackingSteps) NocStatus.ACTIVE else NocStatus.HEALTHY,
                label = if (state.isTrackingSteps) "STEP-WALKING" else "SURVEY READY"
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        LocalNetworkPermissionBanner(
            status = state.permissionStatus,
            onRequestPermission = { permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray()) },
            onCheckPermissionOnResume = { viewModel.checkPermissions() }
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Survey Mode Selection Tabs
        TabRow(
            selectedTabIndex = if (state.surveyMode == HeatmapSurveyMode.TAP_TO_SAMPLE) 0 else 1,
            containerColor = colors.surfaceGlass,
            contentColor = colors.accentCyan,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[if (state.surveyMode == HeatmapSurveyMode.TAP_TO_SAMPLE) 0 else 1]),
                    color = colors.accentCyan
                )
            }
        ) {
            Tab(
                selected = state.surveyMode == HeatmapSurveyMode.TAP_TO_SAMPLE,
                onClick = { viewModel.setSurveyMode(HeatmapSurveyMode.TAP_TO_SAMPLE) },
                text = { Text("TAP-TO-SAMPLE (DEFAULT)", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = state.surveyMode == HeatmapSurveyMode.STEP_WALK,
                onClick = { viewModel.setSurveyMode(HeatmapSurveyMode.STEP_WALK) },
                text = { Text("STEP-WALK DEAD-RECKONING", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Actions & Map Control Toolbar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { openDocumentLauncher.launch(arrayOf("image/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceGlassElevated, contentColor = colors.textPrimary)
                ) {
                    Icon(imageVector = Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = if (state.floorplanUri != null) "CHANGE MAP" else "LOAD MAP", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { viewModel.useBlankCanvas() },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceGlassElevated, contentColor = colors.textPrimary)
                ) {
                    Icon(imageVector = Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "BLANK GRID", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                if (state.surveyMode == HeatmapSurveyMode.STEP_WALK) {
                    if (!state.isTrackingSteps) {
                        Button(
                            onClick = {
                                if (state.hasActivityRecognitionPermission) {
                                    viewModel.startStepTracking()
                                } else {
                                    activityRecognitionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = onAccentFg)
                        ) {
                            Icon(imageVector = Icons.Default.DirectionsWalk, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = "START WALK", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Button(
                            onClick = { viewModel.stopStepTracking() },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical)
                        ) {
                            Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = "STOP WALK", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row {
                IconButton(
                    onClick = {
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                        exportCsvLauncher.launch("rf_survey_$stamp.csv")
                    },
                    enabled = state.surveyPoints.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Export Survey CSV",
                        tint = if (state.surveyPoints.isNotEmpty()) colors.accentEmerald else colors.textSecondary.copy(alpha = 0.4f)
                    )
                }
                IconButton(
                    onClick = { viewModel.undoLastPoint() },
                    enabled = state.surveyPoints.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo Pin",
                        tint = if (state.surveyPoints.isNotEmpty()) colors.accentCyan else colors.textSecondary.copy(alpha = 0.4f)
                    )
                }
                IconButton(
                    onClick = { viewModel.clearSurvey() },
                    enabled = state.surveyPoints.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear Survey",
                        tint = if (state.surveyPoints.isNotEmpty()) colors.accentRed else colors.textSecondary.copy(alpha = 0.4f)
                    )
                }
            }
        }

        if (state.errorMessage != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.accentRed.copy(alpha = 0.15f)),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.accentRed, RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = state.errorMessage ?: "",
                    color = colors.accentRed,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }

        if (state.exportMessage != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = state.exportMessage ?: "",
                color = colors.accentEmerald,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Band Filter Bar & Scale Calibration Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("ALL", "2.4 GHz", "5 GHz", "6 GHz").forEach { band ->
                    val isSelected = (state.selectedBandFilter == band)
                    Box(
                        modifier = Modifier
                            .background(
                                if (isSelected) colors.accentCyan.copy(alpha = 0.2f) else colors.surfaceGlassElevated,
                                RoundedCornerShape(4.dp)
                            )
                            .border(
                                1.dp,
                                if (isSelected) colors.accentCyan else colors.borderHairline,
                                RoundedCornerShape(4.dp)
                            )
                            .clickable { viewModel.setBandFilter(band) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = band,
                            color = if (isSelected) colors.accentCyan else colors.textSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            Button(
                onClick = { viewModel.toggleCalibrationMode() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isCalibrating) colors.accentAmber.copy(alpha = 0.2f) else colors.surfaceGlassElevated
                ),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier
                    .height(28.dp)
                    .border(1.dp, if (state.isCalibrating) colors.accentAmber else colors.borderHairline, RoundedCornerShape(4.dp)),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (state.isCalibrating) "EXIT CALIBRATION" else "CALIBRATE SCALE",
                    color = if (state.isCalibrating) colors.accentAmber else colors.textSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // Calibration Distance Prompt Bar
        if (state.isCalibrating && state.calibrationPointA != null && state.calibrationPointB != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlass),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .border(1.dp, colors.accentAmber, RoundedCornerShape(6.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Real Distance A to B:",
                        color = colors.textPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5.0f, 10.0f, 20.0f).forEach { dist ->
                            Button(
                                onClick = { viewModel.applyCalibrationDistance(dist) },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accentEmerald, contentColor = onAccentFg),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.height(26.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("${dist.toInt()}m", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(
                            onClick = { viewModel.cancelCalibration() },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceGlassElevated, contentColor = colors.textSecondary),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.height(26.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("CANCEL", fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // Opacity & Legend Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "IDW Opacity:",
                color = colors.textSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(end = 4.dp)
            )
            Slider(
                value = state.heatmapOpacity,
                onValueChange = { viewModel.setHeatmapOpacity(it) },
                valueRange = 0.1f..1.0f,
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = colors.accentCyan,
                    activeTrackColor = colors.accentCyan
                )
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Legend Gradient Bar
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("-85", color = colors.accentRed, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(60.dp)
                        .height(8.dp)
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(colors.accentRed, colors.accentAmber, colors.accentEmerald)
                            ),
                            shape = RoundedCornerShape(2.dp)
                        )
                )
                Text("-30 dBm", color = colors.accentEmerald, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Heatmap Interactive Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)

                        if (currentIsCalibrating) {
                            val xRatio = (tapOffset.x / w).coerceIn(0.01f, 0.99f)
                            val yRatio = (tapOffset.y / h).coerceIn(0.01f, 0.99f)
                            viewModel.setCalibrationPoint(xRatio, yRatio)
                        } else {
                            // Check if tapping existing point
                            val tappedExisting = currentSurveyPoints.firstOrNull { pt ->
                                val px = pt.xRatio * w
                                val py = pt.yRatio * h
                                hypot((px - tapOffset.x).toDouble(), (py - tapOffset.y).toDouble()) <= 35.0
                            }

                            if (tappedExisting != null) {
                                viewModel.selectPoint(tappedExisting)
                            } else if (currentSurveyMode == HeatmapSurveyMode.TAP_TO_SAMPLE) {
                                val xRatio = (tapOffset.x / w).coerceIn(0.01f, 0.99f)
                                val yRatio = (tapOffset.y / h).coerceIn(0.01f, 0.99f)
                                viewModel.recordPointAt(xRatio, yRatio)
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val canvasW = size.width
                val canvasH = size.height

                // Draw background floorplan image if loaded
                floorplanBitmap?.let { bmp ->
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(canvasW.toInt(), canvasH.toInt()),
                        filterQuality = FilterQuality.Medium
                    )
                }

                // Draw Blueprint Grid Lines
                val gridSpacing = 36.dp.toPx()
                var gx = gridSpacing
                while (gx < canvasW) {
                    drawLine(
                        color = colors.borderHairline.copy(alpha = 0.35f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, canvasH),
                        strokeWidth = 1f
                    )
                    gx += gridSpacing
                }
                var gy = gridSpacing
                while (gy < canvasH) {
                    drawLine(
                        color = colors.borderHairline.copy(alpha = 0.35f),
                        start = Offset(0f, gy),
                        end = Offset(canvasW, gy),
                        strokeWidth = 1f
                    )
                    gy += gridSpacing
                }

                // Draw 2D IDW Heatmap Bitmap Overlay
                state.heatmapBitmap?.let { bitmap ->
                    drawImage(
                        image = bitmap.asImageBitmap(),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(canvasW.toInt(), canvasH.toInt()),
                        alpha = state.heatmapOpacity,
                        filterQuality = FilterQuality.Medium
                    )
                }

                // Draw Calibration Markers if active
                state.calibrationPointA?.let { pA ->
                    val cA = Offset(pA.first * canvasW, pA.second * canvasH)
                    drawCircle(color = colors.accentAmber, radius = 14f, center = cA)
                    drawCircle(color = Color.Black, radius = 4f, center = cA)
                }
                state.calibrationPointB?.let { pB ->
                    val cB = Offset(pB.first * canvasW, pB.second * canvasH)
                    drawCircle(color = colors.accentEmerald, radius = 14f, center = cB)
                    drawCircle(color = Color.Black, radius = 4f, center = cB)

                    state.calibrationPointA?.let { pA ->
                        val cA = Offset(pA.first * canvasW, pA.second * canvasH)
                        drawLine(
                            color = colors.accentAmber,
                            start = cA,
                            end = cB,
                            strokeWidth = 3f
                        )
                    }
                }

                // Draw Survey Pins
                state.surveyPoints.forEach { pt ->
                    val center = Offset(pt.xRatio * canvasW, pt.yRatio * canvasH)
                    val isSelected = state.selectedPoint == pt

                    val pinColor = when {
                        pt.rssiDbm >= -55f -> colors.accentEmerald
                        pt.rssiDbm >= -68f -> colors.accentCyan
                        pt.rssiDbm >= -78f -> colors.accentAmber
                        else -> colors.accentRed
                    }

                    // Outer halo
                    drawCircle(color = pinColor.copy(alpha = if (isSelected) 0.6f else 0.3f), radius = if (isSelected) 30f else 18f, center = center)
                    // Inner ring
                    drawCircle(color = pinColor, radius = if (isSelected) 12f else 8f, center = center)
                    // Core dot
                    drawCircle(color = Color.White, radius = 4f, center = center)
                }

                // Draw current dead-reckoning cursor in Step-Walk mode
                if (state.isTrackingSteps) {
                    val curCenter = Offset(state.currentXRatio * canvasW, state.currentYRatio * canvasH)
                    drawCircle(color = colors.accentCyan.copy(alpha = 0.4f), radius = 22f, center = curCenter)
                    drawCircle(color = colors.accentCyan, radius = 9f, center = curCenter)
                    drawCircle(color = Color.White, radius = 3f, center = curCenter)
                }
            }

            if (state.isAveragingBurst) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(8.dp)
                        .background(colors.accentCyan.copy(alpha = 0.9f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "AVERAGING 3-SAMPLE RSSI BURST...",
                        color = onAccentFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            if (state.surveyPoints.isEmpty()) {
                Text(
                    text = if (state.surveyMode == HeatmapSurveyMode.TAP_TO_SAMPLE) {
                        "TAP ANY SPOT ON CANVAS TO SAMPLE LIVE WI-FI RSSI"
                    } else {
                        "PRESS 'START WALK' AND WALK SURVEY PATH"
                    },
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Selected Pin Inspector Card (if any pin selected)
        state.selectedPoint?.let { pt ->
            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(pt.timestampMs))
            Card(
                colors = CardDefaults.cardColors(containerColor = colors.surfaceGlass),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.accentCyan, RoundedCornerShape(6.dp))
                    .padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "PIN: ${pt.rssiDbm.toInt()} dBm",
                                color = colors.accentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Ch ${pt.channel} | ${pt.linkSpeedMbps} Mbps | $timeStr",
                                color = colors.textSecondary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(
                            text = "SSID: ${pt.ssid ?: "<hidden>"} | BSSID: ${pt.bssid ?: "N/A"}",
                            color = colors.textPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    IconButton(onClick = { viewModel.selectPoint(null) }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Deselect", tint = colors.textSecondary)
                    }
                }
            }
        }

        // Live Telemetry Bar
        Card(
            colors = CardDefaults.cardColors(containerColor = colors.surfaceGlassElevated),
            modifier = Modifier.fillMaxWidth()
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
                        text = "Current: ${if (state.currentRssiDbm > -100) "${state.currentRssiDbm} dBm (${state.currentSsid ?: "Wi-Fi"})" else "No Signal"}",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "Heading: ${String.format(Locale.US, "%.0f°", state.headingDegrees)} | Steps: ${state.currentStepCount}",
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Text(
                    text = "${state.surveyPoints.size} PINS LOGGED",
                    color = colors.accentEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

private fun decodeDownsampledFloorplan(context: Context, uri: Uri): ImageBitmap? {
    return try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = 2048
        var inSampleSize = 1
        val outW = boundsOpts.outWidth
        val outH = boundsOpts.outHeight
        if (outW > maxDim || outH > maxDim) {
            val halfW = outW / 2
            val halfH = outH / 2
            while (halfW / inSampleSize >= maxDim && halfH / inSampleSize >= maxDim) {
                inSampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)?.asImageBitmap()
        }
    } catch (_: Exception) {
        null
    }
}
