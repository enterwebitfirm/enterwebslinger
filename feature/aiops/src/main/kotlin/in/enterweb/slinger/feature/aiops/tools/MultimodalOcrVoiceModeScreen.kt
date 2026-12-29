package `in`.enterweb.slinger.feature.aiops.tools

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeMute
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import `in`.enterweb.slinger.core.designsystem.components.EntityActionChip
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.core.sessions.model.ToolTarget
import `in`.enterweb.slinger.feature.aiops.AiOpsViewModel
import `in`.enterweb.slinger.feature.aiops.engine.OcrCategory
import `in`.enterweb.slinger.feature.aiops.engine.StructuredOcrReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

@Composable
fun MultimodalOcrVoiceModeScreen(
    modifier: Modifier = Modifier,
    viewModel: AiOpsViewModel = hiltViewModel(),
    onNavigateToCopilotChat: ((query: String) -> Unit)? = null,
    onNavigateToTool: ((route: String) -> Unit)? = null
) {
    val colors = LocalSlingerGlassColors.current
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = colors.surfaceGlassElevated,
            contentColor = colors.accentCyan,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = colors.accentCyan
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("VISION OCR (CAMERAX + ML KIT)", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("VOICE RACK MODE (BLUETOOTH HUD)", fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
            )
        }

        if (selectedTab == 0) {
            VisionOcrTabContent(
                viewModel = viewModel,
                onNavigateToCopilotChat = onNavigateToCopilotChat,
                onNavigateToTool = onNavigateToTool
            )
        } else {
            VoiceRackModeTabContent(viewModel = viewModel)
        }
    }
}

@Composable
fun VisionOcrTabContent(
    viewModel: AiOpsViewModel,
    onNavigateToCopilotChat: ((query: String) -> Unit)? = null,
    onNavigateToTool: ((route: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalSlingerGlassColors.current
    val ocrReport by viewModel.ocrReport.collectAsState()

    var rawOcrInput by remember {
        mutableStateOf(
            "STOP CODE: SYSTEM_SERVICE_EXCEPTION (0x0000003B)\nWhat failed: nvlddmkm.sys\nBugcheck parameters: 0x00000000C0000005, 0xFFFFF8012A34B120\nCollecting data for crash dump..."
        )
    }

    var isCameraActive by remember { mutableStateOf(false) }
    var isFlashOn by remember { mutableStateOf(false) }
    var isProcessingMlKit by remember { mutableStateOf(false) }
    var cameraPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        cameraPermissionGranted = isGranted
        if (isGranted) {
            isCameraActive = true
        }
    }

    // SAF Gallery Picker
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            isProcessingMlKit = true
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                val inputImage = InputImage.fromFilePath(context, uri)
                recognizer.process(inputImage)
                    .addOnSuccessListener { visionText ->
                        isProcessingMlKit = false
                        val recognized = visionText.text
                        if (recognized.isNotBlank()) {
                            rawOcrInput = recognized
                            viewModel.parseOcr(recognized)
                        }
                    }
                    .addOnFailureListener {
                        isProcessingMlKit = false
                    }
            } catch (_: Exception) {
                isProcessingMlKit = false
            }
        }
    }

    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }
    var cameraControl: androidx.camera.core.CameraControl? by remember { mutableStateOf(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = "MULTIMODAL ON-DEVICE VISION OCR",
                        color = colors.accentCyan,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "CameraX live viewfinder + ML Kit deterministic parsing + SAF gallery",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                NocStatusBadge(status = NocStatus.HEALTHY, label = "ML KIT LOCAL")
            }
        }

        // CameraX Viewfinder / Gallery Controls
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCameraActive) "LIVE CAMERAX VIEWFINDER" else "OPTICAL SCANNER CONTROLS",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isCameraActive) {
                            IconButton(
                                onClick = {
                                    isFlashOn = !isFlashOn
                                    cameraControl?.enableTorch(isFlashOn)
                                }
                            ) {
                                Icon(
                                    imageVector = if (isFlashOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = "Torch",
                                    tint = if (isFlashOn) colors.accentAmber else colors.textSecondary
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (!cameraPermissionGranted) {
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                } else {
                                    isCameraActive = !isCameraActive
                                }
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                            Text(if (isCameraActive) "Close Camera" else "Open CameraX", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }

                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                            Text("SAF Gallery", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }

                // Camera Preview View
                if (isCameraActive && cameraPermissionGranted) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, colors.accentCyan, RoundedCornerShape(6.dp))
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                val previewView = PreviewView(ctx)
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                                cameraProviderFuture.addListener({
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }

                                    val capture = ImageCapture.Builder()
                                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                        .build()
                                    imageCapture = capture

                                    val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                                    try {
                                        cameraProvider.unbindAll()
                                        val camera = cameraProvider.bindToLifecycle(
                                            lifecycleOwner,
                                            cameraSelector,
                                            preview,
                                            capture
                                        )
                                        cameraControl = camera.cameraControl
                                    } catch (_: Exception) {}
                                }, ContextCompat.getMainExecutor(ctx))

                                previewView
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Capture / OCR Trigger Button
                        Button(
                            onClick = {
                                val photoFile = File(context.cacheDir, "slinger_ocr_capture.jpg")
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                                val executor = ContextCompat.getMainExecutor(context)

                                isProcessingMlKit = true
                                imageCapture?.takePicture(
                                    outputOptions,
                                    executor,
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            val bitmap = BitmapFactory.decodeFile(photoFile.absolutePath)
                                            if (bitmap != null) {
                                                val inputImage = InputImage.fromBitmap(bitmap, 0)
                                                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                                recognizer.process(inputImage)
                                                    .addOnSuccessListener { visionText ->
                                                        isProcessingMlKit = false
                                                        if (visionText.text.isNotBlank()) {
                                                            rawOcrInput = visionText.text
                                                            viewModel.parseOcr(visionText.text)
                                                        }
                                                    }
                                                    .addOnFailureListener {
                                                        isProcessingMlKit = false
                                                    }
                                            } else {
                                                isProcessingMlKit = false
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            isProcessingMlKit = false
                                        }
                                    }
                                )
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan)
                        ) {
                            val onCyanFg = if (colors.isDark) colors.backgroundStart else Color.White
                            if (isProcessingMlKit) {
                                CircularProgressIndicator(color = onCyanFg, modifier = Modifier.size(16.dp).padding(end = 6.dp))
                                Text("ANALYZING FRAME...", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            } else {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, tint = onCyanFg, modifier = Modifier.padding(end = 6.dp))
                                Text("CAPTURE & RUN ML KIT OCR", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }

                // Quick Preset Pills
                Text(
                    text = "SAMPLE HARDWARE TEST FIXTURES:",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickPill("BSOD Stop Code") {
                        rawOcrInput = "A problem has been detected. Stop Code: CRITICAL_PROCESS_DIED\nDump failed in ntoskrnl.exe at 0xFFFFF800"
                        viewModel.parseOcr(rawOcrInput)
                    }
                    QuickPill("Linux Panic") {
                        rawOcrInput = "Kernel panic - not syncing: Fatal exception in interrupt\nLinux version 5.15.0-89-generic\nRIP: 0010:e1000e_poll+0x140/0x290\nTainted: P O E"
                        viewModel.parseOcr(rawOcrInput)
                    }
                    QuickPill("Switch LEDs") {
                        rawOcrInput = "Cisco Catalyst 3850 Port 14 LED: Solid Amber (Speed 10/100 degraded link)"
                        viewModel.parseOcr(rawOcrInput)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickPill("SFP DOM Sticker") {
                        rawOcrInput = "CISCO SFP-10G-SR 10GBASE-SR 850nm 300m DOM Optical Transceiver SN: FNS1824009A"
                        viewModel.parseOcr(rawOcrInput)
                    }
                    QuickPill("Rack Asset & MAC") {
                        rawOcrInput = "Switch Asset: SW-DIST-01\nMAC: 00:1A:2B:3C:4D:5E\nManagement IP: 10.0.10.254\nSerial: SN-US928301"
                        viewModel.parseOcr(rawOcrInput)
                    }
                    QuickPill("Floorplan Walls") {
                        rawOcrInput = "Architectural Blueprint Level 2. Scale 1:100. Perimeter walls: 20cm Reinforced Concrete. Partitions: Glass."
                        viewModel.parseOcr(rawOcrInput)
                    }
                }

                OutlinedTextField(
                    value = rawOcrInput,
                    onValueChange = { rawOcrInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    placeholder = { Text("Paste camera OCR or equipment label text...", color = colors.textSecondary) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline,
                        focusedContainerColor = colors.surfaceGlass,
                        unfocusedContainerColor = colors.surfaceGlass
                    )
                )

                val onCyanFg = if (colors.isDark) colors.backgroundStart else Color.White
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.parseOcr(rawOcrInput) },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = onCyanFg, modifier = Modifier.padding(end = 6.dp))
                        Text("DETERMINISTIC PARSER", color = onCyanFg, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    Button(
                        onClick = {
                            val prompt = "Analyze the following OCR diagnostic output from hardware inspection:\n\n$rawOcrInput"
                            if (onNavigateToCopilotChat != null) {
                                onNavigateToCopilotChat(prompt)
                            } else {
                                viewModel.runDiagnostic(prompt)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan.copy(alpha = 0.2f))
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.padding(end = 6.dp))
                        Text("DEEP ANALYZE IN CHAT", color = colors.accentCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        // Parsed Structured OCR Report
        ocrReport?.let { report ->
            item {
                StructuredOcrReportCard(
                    report = report,
                    onNavigateToTool = onNavigateToTool
                )
            }
        }
    }
}

@Composable
fun StructuredOcrReportCard(
    report: StructuredOcrReport,
    onNavigateToTool: ((route: String) -> Unit)? = null
) {
    val colors = LocalSlingerGlassColors.current
    val categoryColor = when (report.category) {
        OcrCategory.WINDOWS_BSOD -> colors.accentRed
        OcrCategory.LINUX_KERNEL_PANIC -> colors.accentRed
        OcrCategory.SWITCH_PORT_LEDS -> colors.accentAmber
        OcrCategory.SFP_DOM_TRANSCEIVER -> colors.accentCyan
        OcrCategory.RACK_ASSET_MAC_LABEL -> colors.accentCyan
        OcrCategory.FLOORPLAN_WALL_EXTRACTION -> colors.accentEmerald
        OcrCategory.GENERAL_EQUIPMENT_LABEL -> colors.textSecondary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
            .border(1.dp, categoryColor, RoundedCornerShape(8.dp))
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = report.category.name.replace("_", " "),
                    color = categoryColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                NocStatusBadge(status = NocStatus.HEALTHY, label = "PARSED")
            }

            Text(
                text = report.headline,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Primary Code: ${report.primaryCodeOrId}",
                color = colors.accentCyan,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )

            // Extracted Entity Action Chips
            if (report.extractedEntities.isNotEmpty()) {
                HorizontalDivider(color = colors.borderHairline)
                Text(
                    text = "ACTIONABLE DETECTED ENTITIES (TAP FOR CROSS-HUB HANDOFF):",
                    color = colors.accentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(report.extractedEntities) { entity ->
                        EntityActionChip(
                            entity = entity,
                            onChain = { ent, target ->
                                onNavigateToTool?.invoke(target.route)
                            }
                        )
                    }
                }
            }

            // Optical Fiber Toolkit 1-Tap Chaining Button
            if (report.opticalToolkitTarget != null) {
                OutlinedButton(
                    onClick = {
                        onNavigateToTool?.invoke(report.opticalToolkitTarget)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                    Text("1-TAP CHAIN TO PROBE: CALCULATORS & CRYPTO SUITE", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // Technical Details Grid
            HorizontalDivider(color = colors.borderHairline)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                report.technicalDetails.forEach { (key, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = key, color = colors.textSecondary, fontSize = 11.sp)
                        Text(text = value, color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            HorizontalDivider(color = colors.borderHairline)
            Text(
                text = "Root Cause: ${report.rootCauseSummary}",
                color = colors.accentAmber,
                fontSize = 12.sp
            )

            // Recommended Remediation Actions
            Text(
                text = "RECOMMENDED REMEDIATION ACTIONS:",
                color = colors.accentEmerald,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            report.recommendedActions.forEachIndexed { i, action ->
                Text(
                    text = "${i + 1}. $action",
                    color = colors.textPrimary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}

@Composable
fun VoiceRackModeTabContent(viewModel: AiOpsViewModel) {
    val context = LocalContext.current
    val colors = LocalSlingerGlassColors.current
    val isListening by viewModel.isVoiceListening.collectAsState()
    val transcript by viewModel.lastVoiceTranscript.collectAsState()
    val response by viewModel.lastVoiceResponse.collectAsState()
    val isBtConnected by viewModel.isBluetoothConnected.collectAsState()
    val isWriteGateSuspended by viewModel.isVoiceWriteGateTriggered.collectAsState()
    val audioRmsDb by viewModel.voiceAudioRmsDb.collectAsState()
    val isMuted by viewModel.isVoiceMuted.collectAsState()

    var customVoiceCmd by remember { mutableStateOf("") }

    var audioPermissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        audioPermissionGranted = isGranted
        if (isGranted) {
            viewModel.startVoiceListening()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Bluetooth Audio Status Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(
                        1.dp,
                        if (isBtConnected) colors.accentEmerald else colors.accentAmber,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isBtConnected) Icons.Default.Bluetooth else Icons.Default.Headset,
                            contentDescription = null,
                            tint = if (isBtConnected) colors.accentEmerald else colors.accentAmber,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Column {
                            Text(
                                text = if (isBtConnected) "BLUETOOTH AUDIO ROUTING: SCO / A2DP ACTIVE" else "BLUETOOTH AUDIO: PHONE MIC & SPEAKER",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = if (isBtConnected) "Audio routed to paired technician headset" else "Pair Bluetooth earbuds for hands-free rack operation",
                                color = colors.textSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }

                    NocStatusBadge(
                        status = if (isBtConnected) NocStatus.HEALTHY else NocStatus.WARNING,
                        label = if (isBtConnected) "BT CONNECTED" else "PHONE AUDIO"
                    )
                }
            }
        }

        // Voice Microphone Controller & Waveform HUD
        item {
            val onAccentFg = if (colors.isDark) colors.backgroundStart else Color.White
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isListening) "VOICE HUD LISTENING (CONTINUOUS)" else "HANDS-FREE RACK MODE STANDBY",
                    color = if (isListening) colors.accentEmerald else colors.accentCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                // 8-Bar Audio RMS Waveform Visualizer
                if (isListening) {
                    AudioRmsWaveform(rmsDb = audioRmsDb)
                }

                // Microphone Push-to-Talk / Toggle Button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(
                            if (isListening) colors.accentEmerald else colors.accentCyan,
                            CircleShape
                        )
                        .clickable {
                            if (!audioPermissionGranted) {
                                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.toggleVoiceListening()
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Mic else Icons.Default.MicOff,
                        contentDescription = null,
                        tint = onAccentFg,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Text(
                    text = if (isListening) "Tap to pause continuous speech recognition" else "Tap to activate hands-free diagnostic speech HUD",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { viewModel.setVoiceMuted(!isMuted) },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isMuted) colors.accentAmber else colors.accentCyan
                        )
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.VolumeMute else Icons.Default.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.padding(end = 4.dp)
                        )
                        Text(if (isMuted) "Unmute TTS" else "Mute TTS", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }

                    OutlinedButton(
                        onClick = { viewModel.stopSpeaking() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textSecondary)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text("Stop Speaking", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }

        // Write-Gate Warning Alert
        if (isWriteGateSuspended) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                        .border(1.dp, colors.accentRed, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = colors.accentRed, modifier = Modifier.padding(end = 8.dp))
                        Column {
                            Text(
                                text = "WRITE-ACTION INTERCEPTED BY VOICE GUARDRAIL",
                                color = colors.accentRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Voice commands cannot mutate network state. Biometric authorization required.",
                                color = colors.textPrimary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }

        // Live Transcript & Speech Response Cards
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "LAST SPOKEN TRANSCRIPT:",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = transcript ?: "(No speech input received yet)",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )

                HorizontalDivider(color = colors.borderHairline)

                Text(
                    text = "AUDIO TTS RESPONSE READBACK:",
                    color = colors.accentCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = response ?: "(Awaiting voice diagnostic query)",
                    color = colors.accentCyan,
                    fontSize = 12.sp
                )
            }
        }

        // Quick Spoken Command Pills
        item {
            val onCyanFg = if (colors.isDark) colors.backgroundStart else Color.White
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "TEST VOICE COMMANDS VIA QUICK-DISPATCH",
                    color = colors.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickPill("Ping Gateway") { viewModel.submitVoiceCommand("Ping 10.0.10.1") }
                    QuickPill("Check DNS") { viewModel.submitVoiceCommand("Resolve cloudflare.com") }
                    QuickPill("Scan Subnet") { viewModel.submitVoiceCommand("Scan subnet 10.0.10.1") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickPill("Show Interfaces") { viewModel.submitVoiceCommand("Show network interfaces") }
                    QuickPill("Health Check") { viewModel.submitVoiceCommand("Check rack health status") }
                    QuickPill("Reboot Switch (Write)") { viewModel.submitVoiceCommand("Reboot core switch 1") }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customVoiceCmd,
                        onValueChange = { customVoiceCmd = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Speak or type command...", color = colors.textSecondary, fontSize = 11.sp) },
                        textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentCyan,
                            unfocusedBorderColor = colors.borderHairline,
                            focusedContainerColor = colors.surfaceGlass,
                            unfocusedContainerColor = colors.surfaceGlass
                        )
                    )
                    Button(
                        onClick = {
                            viewModel.submitVoiceCommand(customVoiceCmd)
                            customVoiceCmd = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = onCyanFg)
                    }
                }
            }
        }
    }
}

@Composable
fun AudioRmsWaveform(rmsDb: Float) {
    val colors = LocalSlingerGlassColors.current
    val barCount = 8
    val normalizedRms = (rmsDb / 10f).coerceIn(0.1f, 1.0f)

    Row(
        modifier = Modifier
            .height(28.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(barCount) { index ->
            val factor = if (index % 2 == 0) normalizedRms else normalizedRms * 0.7f
            val heightPercent = (factor * (0.3f + (index % 4) * 0.2f)).coerceIn(0.15f, 1.0f)
            val animatedHeight by animateFloatAsState(
                targetValue = heightPercent,
                animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing),
                label = "bar_$index"
            )

            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((24 * animatedHeight).dp)
                    .background(colors.accentCyan, RoundedCornerShape(2.dp))
            )
        }
    }
}

@Composable
fun QuickPill(label: String, onClick: () -> Unit) {
    val colors = LocalSlingerGlassColors.current
    Box(
        modifier = Modifier
            .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
            .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = colors.accentCyan,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
