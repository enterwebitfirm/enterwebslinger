package `in`.enterweb.slinger.feature.aiops.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.data.local.AiChatMessageEntity
import `in`.enterweb.slinger.core.data.local.AiChatThreadEntity
import `in`.enterweb.slinger.core.designsystem.components.BiometricWriteGateModal
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.feature.aiops.AiOpsViewModel
import `in`.enterweb.slinger.feature.aiops.engine.ReActStep
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import `in`.enterweb.slinger.feature.aiops.llm.DEFAULT_GEMINI_BASE_URL
import `in`.enterweb.slinger.feature.aiops.llm.DEFAULT_GEMINI_MODEL_ID
import `in`.enterweb.slinger.feature.aiops.llm.GeminiApiClient
import `in`.enterweb.slinger.feature.aiops.llm.LlmProviderConfig
import `in`.enterweb.slinger.feature.aiops.llm.LlmProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
fun AioPsChatScreen(
    onNavigateToTranslator: ((String) -> Unit)? = null,
    onNavigateToLogs: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: AiOpsViewModel = hiltViewModel()
) {
    val colors = LocalSlingerGlassColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val base64 = withContext(Dispatchers.IO) { encodeAttachmentImage(context, uri) }
                if (base64 != null) {
                    viewModel.attachImage("image/jpeg", base64)
                }
            }
        }
    }

    val threads by viewModel.threads.collectAsState()
    val activeThread by viewModel.activeThread.collectAsState()
    val messages by viewModel.messages.collectAsState()
    val isGenerating by viewModel.isGenerating.collectAsState()
    val streamingText by viewModel.streamingMessageContent.collectAsState()
    val streamingReasoning by viewModel.streamingReasoningContent.collectAsState()
    val streamingToolSteps by viewModel.streamingToolSteps.collectAsState()
    val ragSources by viewModel.ragSources.collectAsState()
    val ragPreview by viewModel.ragPreviewText.collectAsState()
    val isRagInspectorOpen by viewModel.isRagInspectorOpen.collectAsState()
    val injectedLogsCount by viewModel.injectedLogsCount.collectAsState()
    val providerConfig by viewModel.providerConfig.collectAsState()
    val piiShieldEnabled by viewModel.piiShieldEnabled.collectAsState()
    val selectedAttachment by viewModel.selectedAttachment.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val activeSessions by viewModel.activeSessions.collectAsState()

    var inputPrompt by remember { mutableStateOf("") }
    var showProviderSettings by remember { mutableStateOf(false) }
    var showSendToSessionDialog by remember { mutableStateOf<String?>(null) }
    var showThreadRenameDialog by remember { mutableStateOf<AiChatThreadEntity?>(null) }
    var showDrawer by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    // Auto-scroll to bottom on new messages or streaming text
    LaunchedEffect(messages.size, streamingText.length) {
        if (messages.isNotEmpty() || streamingText.isNotEmpty()) {
            listState.animateScrollToItem((messages.size + if (isGenerating) 1 else 0).coerceAtLeast(0))
        }
    }

    // Write-Gate confirmation modal is mounted globally in SlingerAdaptiveShell with real BiometricPrompt

    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colors.surfaceGlassElevated,
            title = { Text("Clear Chat Session?", color = colors.textPrimary) },
            text = { Text("This deletes all messages in the current thread.", color = colors.textSecondary, fontSize = 12.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearActiveSession()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentRed, contentColor = colors.onCritical)
                ) {
                    Text("Clear", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel", color = colors.textPrimary)
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(colors.surfaceGlass.copy(alpha = 0.2f))
    ) {
        // --- 1. Glass Top Navigation Bar ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showDrawer = true }) {
                    Icon(Icons.Default.Menu, contentDescription = "Chat Threads", tint = colors.textPrimary)
                }
                Column(modifier = Modifier.padding(start = 4.dp)) {
                    Text(
                        text = activeThread?.title ?: "Enterweb Slinger AIOps",
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${providerConfig.providerType.displayName} | ${providerConfig.modelId}",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // PII Shield Status (always enforced for Cloud AI providers)
                IconButton(
                    onClick = {
                        if (providerConfig.providerType == LlmProviderType.ON_DEVICE) {
                            viewModel.togglePiiShield(!piiShieldEnabled)
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = if (providerConfig.providerType != LlmProviderType.ON_DEVICE) "PII Shield Mandatory (Cloud AI)" else "PII Shield",
                        tint = if (piiShieldEnabled || providerConfig.providerType != LlmProviderType.ON_DEVICE) colors.accentEmerald else colors.textSecondary
                    )
                }
                // Provider Settings
                IconButton(onClick = { showProviderSettings = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "Provider Settings", tint = colors.textSecondary)
                }
                // Clear Session (with confirmation dialog)
                IconButton(
                    onClick = { showClearConfirm = true },
                    enabled = messages.isNotEmpty() || isGenerating
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "Clear Session",
                        tint = if (messages.isNotEmpty()) colors.accentAmber else colors.textSecondary.copy(alpha = 0.4f)
                    )
                }
                // New Chat
                IconButton(onClick = { viewModel.createNewThread("New Incident Diagnosis") }) {
                    Icon(Icons.Default.Add, contentDescription = "New Chat", tint = colors.accentCyan)
                }
            }
        }

        HorizontalDivider(color = colors.borderHairline.copy(alpha = 0.3f), thickness = 1.dp)

        // Error message banner
        errorMessage?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.accentRed.copy(alpha = 0.15f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = err, color = colors.accentRed, fontSize = 11.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.clearError() }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = colors.accentRed, modifier = Modifier.size(16.dp))
                }
            }
        }

        // --- 2. Chat Stream List ---
        Box(modifier = Modifier.weight(1f)) {
            if (messages.isEmpty() && !isGenerating) {
                EmptyChatWelcome(
                    onSuggestedPrompt = { prompt ->
                        viewModel.sendMessage(prompt)
                    }
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    items(messages) { message ->
                        ChatMessageItem(
                            message = message,
                            onCopy = { code -> clipboardManager.setText(AnnotatedString(code)) },
                            onSendToSession = { code -> showSendToSessionDialog = code },
                            onLintTranslate = { code -> onNavigateToTranslator?.invoke(code) }
                        )
                    }

                    // Active streaming turn
                    if (isGenerating) {
                        item {
                            StreamingTurnBubble(
                                reasoningText = streamingReasoning,
                                textDelta = streamingText,
                                toolSteps = streamingToolSteps,
                                onCopy = { code -> clipboardManager.setText(AnnotatedString(code)) }
                            )
                        }
                    }
                }
            }
        }

        // --- 3. Live RAG Context Inspector Chip Bar ---
        RagContextChipBar(
            sources = ragSources,
            injectedLogsCount = injectedLogsCount,
            onInjectLogs = {
                viewModel.injectRecentLogsIntoRag(limit = 40)
                if (inputPrompt.isBlank()) {
                    inputPrompt = "Why did my latest WireGuard/VPN or firewall connection fail? Analyze the injected diagnostic logs."
                }
            },
            onOpenInspector = { viewModel.toggleRagInspector(true) },
            onNavigateToLogs = onNavigateToLogs
        )

        // --- 4. Multimodal Composer Bar ---
        ChatComposer(
            input = inputPrompt,
            onInputChange = { inputPrompt = it },
            isGenerating = isGenerating,
            selectedAttachment = selectedAttachment,
            onClearAttachment = { viewModel.clearAttachment() },
            onAttachImage = { imagePickerLauncher.launch("image/*") },
            onSend = {
                val toSend = inputPrompt
                inputPrompt = ""
                viewModel.sendMessage(toSend)
            },
            onStop = { viewModel.stopGenerating() }
        )
    }

    // --- Modals & Drawers ---

    // 1. Thread Navigation Drawer
    if (showDrawer) {
        ThreadDrawerSheet(
            threads = threads,
            activeThreadId = activeThread?.id,
            onSelectThread = { id ->
                viewModel.selectThread(id)
                showDrawer = false
            },
            onNewThread = {
                viewModel.createNewThread()
                showDrawer = false
            },
            onRenameThread = { thread -> showThreadRenameDialog = thread },
            onDeleteThread = { id -> viewModel.deleteThread(id) },
            onDismiss = { showDrawer = false }
        )
    }

    // 2. RAG Context Inspector Sheet
    if (isRagInspectorOpen) {
        RagContextInspectorSheet(
            sources = ragSources,
            previewPayload = ragPreview,
            onToggleSource = { key, enabled -> viewModel.toggleRagSource(key, enabled) },
            onRefresh = { viewModel.refreshRagPreview() },
            onNavigateToLogs = onNavigateToLogs?.let { navigate ->
                {
                    viewModel.toggleRagInspector(false)
                    navigate()
                }
            },
            onDismiss = { viewModel.toggleRagInspector(false) }
        )
    }

    // 3. Provider Settings Sheet
    if (showProviderSettings) {
        ProviderSettingsSheet(
            config = providerConfig,
            onSaveApiKey = { provider, key -> viewModel.saveProviderApiKey(key, provider) },
            onUpdateConfig = { cfg -> viewModel.setProviderConfig(cfg) },
            onTestConnection = { testCfg, onResult -> viewModel.testProviderConnection(testCfg, onResult) },
            onDismiss = { showProviderSettings = false }
        )
    }

    // 4. Send to Active SSH / Termux Session Dialog
    showSendToSessionDialog?.let { codeBlock ->
        SendToActiveSessionDialog(
            codeBlock = codeBlock,
            activeSessions = activeSessions,
            onConfirmSend = { sessionId ->
                viewModel.sendToActiveSession(sessionId, codeBlock)
                showSendToSessionDialog = null
            },
            onDismiss = { showSendToSessionDialog = null }
        )
    }

    // 5. Rename Thread Dialog
    showThreadRenameDialog?.let { thread ->
        var newTitle by remember { mutableStateOf(thread.title) }
        AlertDialog(
            onDismissRequest = { showThreadRenameDialog = null },
            title = { Text("Rename Chat Thread", color = colors.textPrimary) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentCyan,
                        unfocusedBorderColor = colors.borderHairline
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameThread(thread.id, newTitle)
                        showThreadRenameDialog = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = colors.onAccent)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showThreadRenameDialog = null }) {
                    Text("Cancel", color = colors.textPrimary)
                }
            }
        )
    }
}

// --- SUB-COMPONENTS ---

@Composable
private fun EmptyChatWelcome(
    onSuggestedPrompt: (String) -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val suggestions = listOf(
        "Diagnose latency & packet loss to gateway 10.0.10.1",
        "Audit open ports on subnet 192.168.1.0/24",
        "Generate FortiOS firewall policy for TCP port 443",
        "Inspect TLS certificate chain for cloudflare.com",
        "Translate Cisco IOS access-list into Juniper Junos"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Psychology,
            contentDescription = null,
            tint = colors.accentCyan,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "ENTERWEB SLINGER AIOPS",
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = "Grounded Autonomous Multi-Vendor Network & Security Engineer",
            color = colors.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
        )

        Text(
            text = "SUGGESTED INVESTIGATIONS",
            color = colors.accentCyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        for (prompt in suggestions) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                onClick = { onSuggestedPrompt(prompt) }
            ) {
                Text(
                    text = prompt,
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatMessageItem(
    message: AiChatMessageEntity,
    onCopy: (String) -> Unit,
    onSendToSession: (String) -> Unit,
    onLintTranslate: (String) -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val isUser = message.role.lowercase() == "user"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(if (isUser) 0.88f else 0.98f)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isUser) colors.surfaceGlassElevated else colors.surfaceGlass)
                .border(1.dp, colors.borderHairline, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            // Role & Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isUser) "OPERATOR" else "SLINGER AIOPS",
                    color = if (isUser) colors.accentCyan else colors.accentEmerald,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                if (message.isRedacted && isUser) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = colors.accentEmerald, modifier = Modifier.size(12.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("PII SHIELDED", color = colors.accentEmerald, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }

            // Reasoning Accordion (for assistant messages)
            message.reasoningContent?.let { reasoning ->
                if (reasoning.isNotBlank()) {
                    var expanded by remember { mutableStateOf(false) }
                    Spacer(modifier = Modifier.height(6.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceGlass.copy(alpha = 0.5f))
                            .border(1.dp, colors.borderHairline.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded = !expanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Psychology, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reasoning & Systemic Triage", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = colors.textSecondary)
                        }
                        if (expanded) {
                            Text(
                                text = reasoning,
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            // Tool Traces
            message.toolCallsJson?.let { tools ->
                Spacer(modifier = Modifier.height(6.dp))
                NocStatusBadge(status = NocStatus.ACTIVE, label = "EXECUTED PROBE: $tools")
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Body Message with Parsed Code Blocks
            RenderMessageWithCodeBlocks(
                content = message.content,
                onCopy = onCopy,
                onSendToSession = onSendToSession,
                onLintTranslate = onLintTranslate
            )
        }
    }
}

@Composable
private fun StreamingTurnBubble(
    reasoningText: String,
    textDelta: String,
    toolSteps: List<ReActStep>,
    onCopy: (String) -> Unit
) {
    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth(0.98f)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceGlass)
            .border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SLINGER AIOPS (STREAMING...)", color = colors.accentEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            CircularProgressIndicator(color = colors.accentCyan, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
        }

        // Live Reasoning
        if (reasoningText.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Reasoning: $reasoningText",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        // Executing Tool Steps
        for (step in toolSteps) {
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = "Tool: ${step.actionTool} (${step.actionInput})",
                    color = colors.accentCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = step.observation,
                    color = colors.textPrimary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = textDelta.ifBlank { "Synthesizing live diagnostic..." },
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun RenderMessageWithCodeBlocks(
    content: String,
    onCopy: (String) -> Unit,
    onSendToSession: (String) -> Unit,
    onLintTranslate: (String) -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    val parts = content.split("```")

    for ((index, part) in parts.withIndex()) {
        if (index % 2 == 1) {
            // Code block
            val lines = part.trim().lines()
            val language = lines.firstOrNull()?.trim() ?: ""
            val codeBody = if (lines.size > 1) lines.drop(1).joinToString("\n") else part.trim()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceGlassElevated)
                    .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                // Header with actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = language.ifBlank { "COMMAND / CONFIG" }.uppercase(),
                        color = colors.accentCyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )

                    Row {
                        IconButton(onClick = { onCopy(codeBody) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onSendToSession(codeBody) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Terminal, contentDescription = "Send to Session", tint = colors.accentEmerald, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = { onLintTranslate(codeBody) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Translate, contentDescription = "Lint & Translate", tint = colors.accentCyan, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Text(
                    text = codeBody,
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        } else {
            // Normal text
            if (part.isNotBlank()) {
                Text(
                    text = part.trim(),
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun RagContextChipBar(
    sources: `in`.enterweb.slinger.feature.aiops.engine.RagContextSources,
    injectedLogsCount: Int,
    onInjectLogs: () -> Unit,
    onOpenInspector: () -> Unit,
    onNavigateToLogs: (() -> Unit)? = null
) {
    val colors = LocalSlingerGlassColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clickable { onOpenInspector() }
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null, tint = colors.accentCyan, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = sources.summaryLabel(14, 2),
                color = colors.accentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (injectedLogsCount > 0) "Logs ($injectedLogsCount)" else "Inject Recent Logs",
                color = colors.accentEmerald,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .background(colors.accentEmerald.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                    .border(1.dp, colors.accentEmerald.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .clickable { onInjectLogs() }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
            if (onNavigateToLogs != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(colors.accentCyan.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                        .border(1.dp, colors.accentCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable { onNavigateToLogs() }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = "Open Diagnostic Logs",
                        tint = colors.accentCyan,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "/logs",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatComposer(
    input: String,
    onInputChange: (String) -> Unit,
    isGenerating: Boolean,
    selectedAttachment: `in`.enterweb.slinger.feature.aiops.llm.LlmImageAttachment?,
    onClearAttachment: () -> Unit,
    onAttachImage: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .background(colors.surfaceGlassElevated)
            .border(1.dp, colors.borderHairline)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Attachment preview chip if present
        selectedAttachment?.let { att ->
            Row(
                modifier = Modifier
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.surfaceGlass)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Image attached (${att.mimeType})", color = colors.accentCyan, fontSize = 11.sp)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Remove",
                    tint = colors.textSecondary,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { onClearAttachment() }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onAttachImage) {
                Icon(Icons.Default.AttachFile, contentDescription = "Attach Diagnostic Screenshot", tint = colors.textSecondary)
            }

            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ask AIOps to diagnose or generate CLI...", color = colors.textSecondary, fontSize = 12.sp) },
                textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentCyan,
                    unfocusedBorderColor = colors.borderHairline,
                    focusedContainerColor = colors.surfaceGlass,
                    unfocusedContainerColor = colors.surfaceGlass
                )
            )

            Spacer(modifier = Modifier.width(6.dp))

            if (isGenerating) {
                IconButton(onClick = onStop) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop Generating", tint = colors.accentRed)
                }
            } else {
                IconButton(
                    onClick = onSend,
                    enabled = input.isNotBlank() || selectedAttachment != null
                ) {
                    Icon(
                        imageVector = Icons.Default.Send,
                        contentDescription = "Send",
                        tint = if (input.isNotBlank() || selectedAttachment != null) colors.accentCyan else colors.textSecondary
                    )
                }
            }
        }
    }
}

// --- MODAL SHEETS ---

@Composable
private fun ThreadDrawerSheet(
    threads: List<AiChatThreadEntity>,
    activeThreadId: String?,
    onSelectThread: (String) -> Unit,
    onNewThread: () -> Unit,
    onRenameThread: (AiChatThreadEntity) -> Unit,
    onDeleteThread: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Chat Investigation Threads", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onNewThread) {
                    Icon(Icons.Default.Add, contentDescription = "New Thread", tint = colors.accentCyan)
                }
            }
        },
        text = {
            LazyColumn(modifier = Modifier.height(320.dp)) {
                items(threads) { thread ->
                    val isSelected = thread.id == activeThreadId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected) colors.surfaceGlassElevated else Color.Transparent)
                            .clickable { onSelectThread(thread.id) }
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = thread.title,
                                color = if (isSelected) colors.accentCyan else colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${thread.providerType} | ${thread.modelId}",
                                color = colors.textSecondary,
                                fontSize = 10.sp
                            )
                        }

                        Row {
                            IconButton(onClick = { onRenameThread(thread) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename", tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                            }
                            IconButton(onClick = { onDeleteThread(thread.id) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = colors.accentRed, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Close", color = colors.textPrimary)
            }
        }
    )
}

@Composable
private fun RagContextInspectorSheet(
    sources: `in`.enterweb.slinger.feature.aiops.engine.RagContextSources,
    previewPayload: String?,
    onToggleSource: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onNavigateToLogs: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("RAG Context Inspector", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.accentCyan)
                }
            }
        },
        text = {
            Column(modifier = Modifier.height(350.dp)) {
                Text("Active Telemetry Providers:", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                SourceToggleRow("Active Network & SpeedTest", sources.activeNetwork) { onToggleSource("activeNetwork", it) }
                SourceToggleRow("Discovered LAN Devices (HostProfileDao)", sources.lanHosts) { onToggleSource("lanHosts", it) }
                SourceToggleRow("Firewall & Fleet Health", sources.firewallFleet) { onToggleSource("firewallFleet", it) }
                SourceToggleRow("Recent Diagnostic Probes", sources.recentDiagnostics) { onToggleSource("recentDiagnostics", it) }
                SourceToggleRow("Active Incident Evidence", sources.activeIncident) { onToggleSource("activeIncident", it) }
                SourceToggleRow("Local CLI Knowledge Base", sources.localKb) { onToggleSource("localKb", it) }
                SourceToggleRow("Recent Diagnostic Logs (PII Redacted)", sources.diagnosticLogs) { onToggleSource("diagnosticLogs", it) }
                if (onNavigateToLogs != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(top = 2.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onNavigateToLogs() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BugReport,
                            contentDescription = null,
                            tint = colors.accentCyan,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Inspect Redacted Diagnostic Ring Buffer (/logs)",
                            color = colors.accentCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Formatted Context Payload:", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(colors.surfaceGlassElevated, RoundedCornerShape(6.dp))
                        .padding(8.dp)
                ) {
                    item {
                        Text(
                            text = previewPayload ?: "Loading telemetry...",
                            color = colors.textPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = colors.onAccent)) {
                Text("Done")
            }
        }
    )
}

@Composable
private fun SourceToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalSlingerGlassColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = colors.textPrimary, fontSize = 11.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = colors.accentCyan, checkedTrackColor = colors.accentCyan.copy(alpha = 0.5f))
        )
    }
}

@Composable
private fun ProviderSettingsSheet(
    config: LlmProviderConfig,
    onSaveApiKey: (LlmProviderType, String) -> Unit,
    onUpdateConfig: (LlmProviderConfig) -> Unit,
    onTestConnection: (LlmProviderConfig, (Result<String>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    var selectedType by remember { mutableStateOf(config.providerType) }
    var modelId by remember { mutableStateOf(config.modelId) }
    var baseUrl by remember { mutableStateOf(config.baseUrl) }
    var apiKey by remember { mutableStateOf(config.apiKey) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
        title = { Text("AIOps Provider Settings", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .height(400.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Select AI Inference Provider:", color = colors.accentCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = selectedType == LlmProviderType.GEMINI_API,
                        onClick = {
                            if (selectedType != LlmProviderType.GEMINI_API) {
                                selectedType = LlmProviderType.GEMINI_API
                                modelId = DEFAULT_GEMINI_MODEL_ID
                                baseUrl = DEFAULT_GEMINI_BASE_URL
                                apiKey = ""
                            }
                        },
                        colors = RadioButtonDefaults.colors(selectedColor = colors.accentCyan)
                    )
                    Text("Google Gemini API", color = colors.textPrimary, fontSize = 12.sp)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = selectedType == LlmProviderType.OPENAI_OLLAMA,
                        onClick = {
                            if (selectedType != LlmProviderType.OPENAI_OLLAMA) {
                                selectedType = LlmProviderType.OPENAI_OLLAMA
                                modelId = "llama3.2"
                                baseUrl = "http://localhost:11434"
                                apiKey = ""
                            }
                        },
                        colors = RadioButtonDefaults.colors(selectedColor = colors.accentCyan)
                    )
                    Text("OpenAI / Local Ollama", color = colors.textPrimary, fontSize = 12.sp)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = selectedType == LlmProviderType.ON_DEVICE,
                        onClick = { selectedType = LlmProviderType.ON_DEVICE },
                        colors = RadioButtonDefaults.colors(selectedColor = colors.accentCyan)
                    )
                    Text("Offline On-Device (Gemini Nano / LiteRT)", color = colors.textPrimary, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedType != LlmProviderType.ON_DEVICE) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key (Encrypted in Vault)", fontSize = 11.sp) },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                            autoCorrectEnabled = false
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (selectedType == LlmProviderType.OPENAI_OLLAMA || selectedType == LlmProviderType.GEMINI_API) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = {
                            Text(
                                if (selectedType == LlmProviderType.GEMINI_API) {
                                    "Base URL (AI Studio or Vertex Express)"
                                } else {
                                    "Base URL"
                                },
                                fontSize = 11.sp
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = {
                        isTesting = true
                        testResult = null
                        val cleanedKey = GeminiApiClient.sanitizeApiKey(apiKey)
                        val testConfig = config.copy(
                            providerType = selectedType,
                            modelId = modelId.trim(),
                            baseUrl = baseUrl.trim(),
                            apiKey = cleanedKey
                        )
                        onTestConnection(testConfig) { res ->
                            isTesting = false
                            testResult = if (res.isSuccess) res.getOrNull() else res.exceptionOrNull()?.message
                        }
                    },
                    enabled = !isTesting
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Test Connection", fontSize = 11.sp)
                    }
                }

                testResult?.let { msg ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = msg,
                        color = if (msg.contains("Successful") || msg.contains("Ready")) colors.accentEmerald else colors.accentRed,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanedKey = GeminiApiClient.sanitizeApiKey(apiKey)
                    val newConfig = config.copy(
                        providerType = selectedType,
                        modelId = modelId.trim(),
                        baseUrl = baseUrl.trim(),
                        apiKey = cleanedKey
                    )
                    onUpdateConfig(newConfig)
                    if (selectedType != LlmProviderType.ON_DEVICE) {
                        onSaveApiKey(selectedType, cleanedKey)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentCyan, contentColor = colors.onAccent)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textPrimary)
            }
        }
    )
}

@Composable
private fun SendToActiveSessionDialog(
    codeBlock: String,
    activeSessions: List<ActiveSession>,
    onConfirmSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Send to Active Session", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Command to transmit:", color = colors.accentCyan, fontSize = 11.sp)
                Text(codeBlock.take(120), color = colors.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 4.dp))

                Spacer(modifier = Modifier.height(8.dp))
                Text("Select target live session:", color = colors.accentCyan, fontSize = 11.sp)

                if (activeSessions.isEmpty()) {
                    Text("No active SSH, Telnet, or Termux sessions found in ActiveSessionRegistry.", color = colors.accentRed, fontSize = 11.sp)
                } else {
                    for (session in activeSessions) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onConfirmSend(session.sessionId) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Terminal, contentDescription = null, tint = colors.accentEmerald, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(session.sessionId, color = colors.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textPrimary)
            }
        }
    )
}

private fun encodeAttachmentImage(context: Context, uri: Uri): String? {
    return try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = 1024
        var inSampleSize = 1
        if (boundsOpts.outWidth > maxDim || boundsOpts.outHeight > maxDim) {
            val halfW = boundsOpts.outWidth / 2
            val halfH = boundsOpts.outHeight / 2
            while (halfW / inSampleSize >= maxDim && halfH / inSampleSize >= maxDim) {
                inSampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bmp.recycle()
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}
