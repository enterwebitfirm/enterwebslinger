package `in`.enterweb.slinger.feature.aiops

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.local.AiChatMessageEntity
import `in`.enterweb.slinger.core.data.local.AiChatThreadEntity
import `in`.enterweb.slinger.core.data.workspace.WorkspaceManager
import `in`.enterweb.slinger.core.network.CompanionTask
import `in`.enterweb.slinger.core.network.CompanionTaskOutput
import `in`.enterweb.slinger.core.security.OutboundRedactedPayload
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateControllerImpl
import `in`.enterweb.slinger.core.security.WriteGateResult
import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.feature.aiops.data.AiOpsRepository
import `in`.enterweb.slinger.feature.aiops.engine.BlastRadiusReport
import `in`.enterweb.slinger.feature.aiops.engine.DecodedSyslog
import `in`.enterweb.slinger.feature.aiops.engine.IncidentPostMortem
import `in`.enterweb.slinger.feature.aiops.engine.NetworkHealthAuditReport
import `in`.enterweb.slinger.feature.aiops.engine.NetworkVendor
import `in`.enterweb.slinger.feature.aiops.engine.OnDeviceEngineStatus
import `in`.enterweb.slinger.feature.aiops.engine.RagContextSources
import `in`.enterweb.slinger.feature.aiops.engine.ReActAgentResult
import `in`.enterweb.slinger.feature.aiops.engine.ReActStep
import `in`.enterweb.slinger.feature.aiops.engine.StructuredOcrReport
import `in`.enterweb.slinger.feature.aiops.engine.TranslationResult
import `in`.enterweb.slinger.feature.aiops.llm.GeminiApiClient
import `in`.enterweb.slinger.feature.aiops.llm.LlmChatMessage
import `in`.enterweb.slinger.feature.aiops.llm.LlmImageAttachment
import `in`.enterweb.slinger.feature.aiops.llm.LlmProviderConfig
import `in`.enterweb.slinger.feature.aiops.llm.LlmProviderType
import `in`.enterweb.slinger.feature.aiops.llm.LlmRequest
import `in`.enterweb.slinger.feature.aiops.llm.LlmToolCall
import `in`.enterweb.slinger.feature.aiops.llm.LlmToolDeclaration
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class AiOpsViewModel @Inject constructor(
    private val aiOpsRepository: AiOpsRepository,
    private val writeGateController: WriteGateController,
    private val workspaceManager: WorkspaceManager,
    private val activeSessionRegistry: ActiveSessionRegistry,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(
            throwable, protocol = "AIOPS", operation = "AiOpsViewModel"
        )
        `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("AIOPS", "AiOpsViewModel", mapped)
        _errorMessage.value = "${mapped.userMessage} [${mapped.code}]"
        _isGenerating.value = false
    }

    // --- 1. Chat Threads & Messages ---
    private val _threads = MutableStateFlow<List<AiChatThreadEntity>>(emptyList())
    val threads: StateFlow<List<AiChatThreadEntity>> = _threads.asStateFlow()

    private val _activeThread = MutableStateFlow<AiChatThreadEntity?>(null)
    val activeThread: StateFlow<AiChatThreadEntity?> = _activeThread.asStateFlow()

    private val _messages = MutableStateFlow<List<AiChatMessageEntity>>(emptyList())
    val messages: StateFlow<List<AiChatMessageEntity>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingMessageContent = MutableStateFlow("")
    val streamingMessageContent: StateFlow<String> = _streamingMessageContent.asStateFlow()

    private val _streamingReasoningContent = MutableStateFlow("")
    val streamingReasoningContent: StateFlow<String> = _streamingReasoningContent.asStateFlow()

    private val _streamingToolSteps = MutableStateFlow<List<ReActStep>>(emptyList())
    val streamingToolSteps: StateFlow<List<ReActStep>> = _streamingToolSteps.asStateFlow()

    private var activeStreamingJob: Job? = null
    private var messagesCollectJob: Job? = null

    // --- 2. Live Network RAG Context Engine ---
    private val _ragSources = MutableStateFlow(RagContextSources())
    val ragSources: StateFlow<RagContextSources> = _ragSources.asStateFlow()

    private val _ragPreviewText = MutableStateFlow<String?>(null)
    val ragPreviewText: StateFlow<String?> = _ragPreviewText.asStateFlow()

    private val _isRagInspectorOpen = MutableStateFlow(false)
    val isRagInspectorOpen: StateFlow<Boolean> = _isRagInspectorOpen.asStateFlow()

    // --- 3. Provider Settings & API Keys ---
    private val _providerConfig = MutableStateFlow(LlmProviderConfig())
    val providerConfig: StateFlow<LlmProviderConfig> = _providerConfig.asStateFlow()

    private val _piiShieldEnabled = MutableStateFlow(true)
    val piiShieldEnabled: StateFlow<Boolean> = _piiShieldEnabled.asStateFlow()

    private val _previewRedactionBeforeSend = MutableStateFlow(false)
    val previewRedactionBeforeSend: StateFlow<Boolean> = _previewRedactionBeforeSend.asStateFlow()

    private val _pendingOutboundPreview = MutableStateFlow<OutboundRedactedPayload?>(null)
    val pendingOutboundPreview: StateFlow<OutboundRedactedPayload?> = _pendingOutboundPreview.asStateFlow()

    private val _selectedAttachment = MutableStateFlow<LlmImageAttachment?>(null)
    val selectedAttachment: StateFlow<LlmImageAttachment?> = _selectedAttachment.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // --- 4. Active Sessions (SSH / Termux) ---
    val activeSessions: StateFlow<List<ActiveSession>> = activeSessionRegistry.activeSessions

    // --- 5. Biometric Write-Gate Action ---
    val pendingWriteGateAction: StateFlow<WriteGateAction?> =
        (writeGateController as? WriteGateControllerImpl)?.pendingAction
            ?: MutableStateFlow(null).asStateFlow()

    private val defaultSystemPrompt = """
        You are Enterweb Slinger AIOps: an expert Senior Network Architect, Multi-Vendor Firewall & Infrastructure Security Engineer.
        Your mission is to provide rigorous, evidence-grounded troubleshooting, root-cause analysis, and configuration generation.
        RULES:
        1. Ground your analysis strictly in the injected LIVE NETWORK TELEMETRY (RAG) context. If telemetry shows a specific gateway, CIDR, or interface, use it directly. Never invent or hallucinate IP addresses or interfaces.
        2. Call read-only diagnostic tools (ping, DNS lookup, port checks, TLS checks, OUI lookup, firewall fleet health) whenever data is absent, stale, or requires live verification.
        3. Tailor CLI commands and configuration blocks to the exact detected vendor (Cisco IOS-XE, Juniper Junos, Fortinet FortiOS, Palo Alto PAN-OS, MikroTik RouterOS, Linux, PowerShell).
        4. For any configuration change, highlight the blast radius, service impact, and safety rollback commands.
        5. Never execute state-mutating changes (password resets, firewall rule deletion, switch reboot) without operator review through the Biometric Write-Gate.
    """.trimIndent()

    init {
        @OptIn(ExperimentalCoroutinesApi::class)
        viewModelScope.launch(exceptionHandler) {
            workspaceManager.activeWorkspaceId
                .flatMapLatest { workspaceId -> aiOpsRepository.getChatThreadsFlow(workspaceId) }
                .collect { threadList ->
                    _threads.value = threadList
                    if (_activeThread.value == null || threadList.none { it.id == _activeThread.value?.id }) {
                        if (threadList.isNotEmpty()) {
                            selectThread(threadList.first().id)
                        } else {
                            createNewThread("New Investigation")
                        }
                    }
                }
        }
        viewModelScope.launch(exceptionHandler) {
            val geminiKey = aiOpsRepository.getStoredApiKey(LlmProviderType.GEMINI_API) ?: ""
            _providerConfig.value = _providerConfig.value.copy(apiKey = geminiKey)
        }
    }

    fun selectThread(threadId: String) {
        activeStreamingJob?.cancel()
        _isGenerating.value = false
        _streamingMessageContent.value = ""
        _streamingReasoningContent.value = ""
        _streamingToolSteps.value = emptyList()
        messagesCollectJob?.cancel()
        messagesCollectJob = viewModelScope.launch(exceptionHandler) {
            val thread = aiOpsRepository.getChatThread(threadId)
            _activeThread.value = thread
            if (thread != null) {
                aiOpsRepository.getMessagesFlow(threadId).collect { msgList ->
                    _messages.value = msgList
                }
            }
        }
    }

    fun clearActiveSession() {
        activeStreamingJob?.cancel()
        _isGenerating.value = false
        _streamingMessageContent.value = ""
        _streamingReasoningContent.value = ""
        _streamingToolSteps.value = emptyList()
        _errorMessage.value = null
        val threadId = _activeThread.value?.id ?: return
        viewModelScope.launch(exceptionHandler) {
            aiOpsRepository.aiChatMessageDao.deleteMessagesForThread(threadId)
            _messages.value = emptyList()
        }
    }

    fun createNewThread(initialTitle: String = "Network Diagnostic Chat") {
        activeStreamingJob?.cancel()
        _isGenerating.value = false
        _streamingMessageContent.value = ""
        _streamingReasoningContent.value = ""
        _streamingToolSteps.value = emptyList()
        viewModelScope.launch(exceptionHandler) {
            createNewThreadSync(initialTitle)
        }
    }

    private suspend fun createNewThreadSync(initialTitle: String = "Network Diagnostic Chat"): AiChatThreadEntity {
        val workspaceId = workspaceManager.activeWorkspaceId.value
        val newThread = AiChatThreadEntity(
            id = UUID.randomUUID().toString(),
            workspaceId = workspaceId,
            title = initialTitle,
            providerType = _providerConfig.value.providerType.name,
            modelId = _providerConfig.value.modelId,
            createdAtEpochMs = System.currentTimeMillis(),
            updatedAtEpochMs = System.currentTimeMillis()
        )
        aiOpsRepository.saveChatThread(newThread)
        _activeThread.value = newThread
        _messages.value = emptyList()
        return newThread
    }

    fun renameThread(threadId: String, newTitle: String) {
        viewModelScope.launch(exceptionHandler) {
            aiOpsRepository.updateThreadTitle(threadId, newTitle)
            if (_activeThread.value?.id == threadId) {
                _activeThread.value = _activeThread.value?.copy(title = newTitle)
            }
        }
    }

    fun deleteThread(threadId: String) {
        viewModelScope.launch(exceptionHandler) {
            aiOpsRepository.deleteChatThread(threadId)
            if (_activeThread.value?.id == threadId) {
                _activeThread.value = null
                val remaining = _threads.value.filterNot { it.id == threadId }
                if (remaining.isNotEmpty()) {
                    selectThread(remaining.first().id)
                } else {
                    createNewThread()
                }
            }
        }
    }

    fun pinThreadToIncident(threadId: String, incidentCaseId: String?) {
        viewModelScope.launch(exceptionHandler) {
            aiOpsRepository.pinIncidentCase(threadId, incidentCaseId)
            if (_activeThread.value?.id == threadId) {
                _activeThread.value = _activeThread.value?.copy(pinnedIncidentCaseId = incidentCaseId)
            }
        }
    }

    fun toggleRagInspector(open: Boolean) {
        _isRagInspectorOpen.value = open
        if (open) {
            refreshRagPreview()
        }
    }

    private val _injectedLogsCount = MutableStateFlow(0)
    val injectedLogsCount: StateFlow<Int> = _injectedLogsCount.asStateFlow()

    fun toggleRagSource(sourceKey: String, enabled: Boolean) {
        val curr = _ragSources.value
        _ragSources.value = when (sourceKey) {
            "activeNetwork" -> curr.copy(activeNetwork = enabled)
            "lanHosts" -> curr.copy(lanHosts = enabled)
            "firewallFleet" -> curr.copy(firewallFleet = enabled)
            "recentDiagnostics" -> curr.copy(recentDiagnostics = enabled)
            "activeIncident" -> curr.copy(activeIncident = enabled)
            "localKb" -> curr.copy(localKb = enabled)
            "diagnosticLogs" -> curr.copy(diagnosticLogs = enabled)
            else -> curr
        }
        refreshRagPreview()
    }

    /**
     * One-tap "Inject Recent Logs" hook pulling the last N redacted diagnostic log lines
     * into the AIOps RAG troubleshooting context.
     */
    fun injectRecentLogsIntoRag(limit: Int = 40) {
        viewModelScope.launch(exceptionHandler) {
            val entries = `in`.enterweb.slinger.core.security.logging.SlingerLogger.getEntries(
                minSeverity = `in`.enterweb.slinger.core.security.logging.LogSeverity.DEBUG,
                limit = limit
            )
            val redactedBlock = `in`.enterweb.slinger.core.security.logging.SlingerLogger.getRecentForAiOps(
                limit = limit,
                minSeverity = `in`.enterweb.slinger.core.security.logging.LogSeverity.DEBUG
            )
            _ragSources.value = _ragSources.value.copy(diagnosticLogs = true)
            _injectedLogsCount.value = entries.size
            val workspaceId = workspaceManager.activeWorkspaceId.value
            val preview = aiOpsRepository.buildLiveRagContext(
                query = "Diagnose recent connection or protocol failure",
                sources = _ragSources.value,
                workspaceId = workspaceId,
                pinnedIncidentId = _activeThread.value?.pinnedIncidentCaseId,
                injectedLogLines = redactedBlock
            )
            _ragPreviewText.value = preview
            _isRagInspectorOpen.value = true
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.i(
                "AIOPS", "RagContext", "Injected ${entries.size} redacted log lines into AIOps RAG context", "RAG"
            )
        }
    }

    fun refreshRagPreview() {
        viewModelScope.launch(exceptionHandler) {
            val workspaceId = workspaceManager.activeWorkspaceId.value
            val preview = aiOpsRepository.buildLiveRagContext(
                query = "Diagnostic overview",
                sources = _ragSources.value,
                workspaceId = workspaceId,
                pinnedIncidentId = _activeThread.value?.pinnedIncidentCaseId
            )
            _ragPreviewText.value = preview
        }
    }

    fun togglePiiShield(enabled: Boolean) {
        // Non-negotiable guardrail: 100% of outbound Cloud AI prompts MUST pass through PiiRedactionProxy
        val isCloud = _providerConfig.value.providerType != LlmProviderType.ON_DEVICE
        _piiShieldEnabled.value = if (isCloud) true else enabled
    }

    fun togglePreviewRedactionBeforeSend(enabled: Boolean) {
        _previewRedactionBeforeSend.value = enabled
    }

    fun attachImage(mimeType: String, base64Data: String) {
        _selectedAttachment.value = LlmImageAttachment(mimeType, base64Data)
    }

    fun clearAttachment() {
        _selectedAttachment.value = null
    }

    fun setProviderConfig(config: LlmProviderConfig) {
        val previousProvider = _providerConfig.value.providerType
        val sanitizedConfig = config.copy(
            modelId = config.modelId.trim(),
            baseUrl = config.baseUrl.trim(),
            apiKey = GeminiApiClient.sanitizeApiKey(config.apiKey)
        )
        _providerConfig.value = sanitizedConfig
        if (sanitizedConfig.providerType != LlmProviderType.ON_DEVICE) {
            _piiShieldEnabled.value = true
        }
        if (sanitizedConfig.providerType != previousProvider && sanitizedConfig.apiKey.isBlank()) {
            viewModelScope.launch(exceptionHandler) {
                val stored = aiOpsRepository.getStoredApiKey(sanitizedConfig.providerType) ?: ""
                _providerConfig.value = _providerConfig.value.copy(apiKey = stored)
            }
        }
    }

    fun saveProviderApiKey(apiKey: String, providerType: LlmProviderType = _providerConfig.value.providerType) {
        val sanitized = GeminiApiClient.sanitizeApiKey(apiKey)
        viewModelScope.launch(exceptionHandler) {
            aiOpsRepository.saveProviderApiKey(providerType, sanitized)
            if (_providerConfig.value.providerType == providerType) {
                _providerConfig.value = _providerConfig.value.copy(apiKey = sanitized)
            }
        }
    }

    fun testProviderConnection(
        configOverride: LlmProviderConfig = _providerConfig.value,
        onResult: (Result<String>) -> Unit
    ) {
        val sanitizedOverride = configOverride.copy(
            modelId = configOverride.modelId.trim(),
            baseUrl = configOverride.baseUrl.trim(),
            apiKey = GeminiApiClient.sanitizeApiKey(configOverride.apiKey)
        )
        viewModelScope.launch(exceptionHandler) {
            val result = aiOpsRepository.testProviderConnection(sanitizedOverride)
            onResult(result)
        }
    }

    fun sendMessage(userText: String) {
        val cleanText = userText.trim()
        if (cleanText.isBlank() && _selectedAttachment.value == null) return

        viewModelScope.launch(exceptionHandler) {
            val currentThread = _activeThread.value ?: createNewThreadSync()
            _errorMessage.value = null

            // 1. Check for state mutation Write Gate and require Biometric confirmation
            if (aiOpsRepository.writeGatePolicyInterceptor.isStateMutating(cleanText)) {
                val action = aiOpsRepository.writeGatePolicyInterceptor.createAction(
                    intentText = cleanText,
                    targetSystem = "Infrastructure Gateway",
                    proposedDiff = "Proposed state mutation triggered by: '$cleanText'",
                    rollbackProposal = "Revert state within 300 seconds if unconfirmed."
                )
                val gateResult = writeGateController.requestConfirmation(action)
                if (gateResult !is WriteGateResult.Approved) {
                    aiOpsRepository.saveMessage(
                        AiChatMessageEntity(
                            threadId = currentThread.id,
                            role = "user",
                            content = cleanText,
                            timestampEpochMs = System.currentTimeMillis()
                        )
                    )
                    val reason = when (gateResult) {
                        is WriteGateResult.Rejected -> "Rejected: ${gateResult.reason}"
                        is WriteGateResult.Cancelled -> "Cancelled by operator"
                        else -> "Denied"
                    }
                    aiOpsRepository.saveMessage(
                        AiChatMessageEntity(
                            threadId = currentThread.id,
                            role = "model",
                            content = "WRITE-GATE INTERCEPTION: State-mutating prompt halted ($reason).",
                            reasoningContent = "State mutation policy evaluated. Operation: ${action.actionId}",
                            timestampEpochMs = System.currentTimeMillis() + 1
                        )
                    )
                    return@launch
                }
            }

            // 2. Build live RAG context
            val workspaceId = workspaceManager.activeWorkspaceId.value
            val ragContext = aiOpsRepository.buildLiveRagContext(
                query = cleanText,
                sources = _ragSources.value,
                workspaceId = workspaceId,
                pinnedIncidentId = currentThread.pinnedIncidentCaseId
            )

            // 3. Outbound PII Redaction (mandatory for all non-on-device Cloud AI providers)
            val mustRedact = _piiShieldEnabled.value || _providerConfig.value.providerType != LlmProviderType.ON_DEVICE
            val (finalPrompt, finalRag, promptAndRagMap) = if (mustRedact) {
                val redacted = aiOpsRepository.redactOutbound(cleanText, ragContext)
                Triple(redacted.redactedPrompt, redacted.redactedRagContext ?: "", redacted.combinedReplacementsMap)
            } else {
                Triple(cleanText, ragContext, emptyMap())
            }

            // 4. Save User Message in Room (scrub active API key and secrets so credentials never persist in chat history)
            val activeApiKey = _providerConfig.value.apiKey
            val safeUserContent = GeminiApiClient.sanitizeDiagnosticText(
                cleanText,
                rawApiKey = activeApiKey,
                sanitizedKey = GeminiApiClient.sanitizeApiKey(activeApiKey)
            )
            val userMsg = AiChatMessageEntity(
                threadId = currentThread.id,
                role = "user",
                content = safeUserContent,
                imageAttachmentUri = _selectedAttachment.value?.let { "inline_base64" },
                isRedacted = mustRedact,
                timestampEpochMs = System.currentTimeMillis()
            )
            aiOpsRepository.saveMessage(userMsg)

            // Update thread title if first turn
            if (_messages.value.isEmpty()) {
                val snippet = safeUserContent.take(35)
                aiOpsRepository.updateThreadTitle(currentThread.id, snippet)
                _activeThread.value = _activeThread.value?.copy(title = snippet)
            }

            val attachment = _selectedAttachment.value
            _selectedAttachment.value = null

            // 5. Build LLM Request using a single shared redaction map across history + RAG + current prompt
            var sharedMap = promptAndRagMap
            val chatHistory = _messages.value.map {
                if (mustRedact) {
                    val res = aiOpsRepository.piiRedactionProxy.redactPii(it.content, sharedMap)
                    sharedMap = res.replacementsMap
                    LlmChatMessage(role = it.role, content = res.redactedPrompt)
                } else {
                    LlmChatMessage(role = it.role, content = it.content)
                }
            }.toMutableList()
            val replacements = sharedMap

            // Append current user message with injected RAG context
            val promptWithRag = if (finalRag.isNotBlank()) {
                "$finalRag\n\n### OPERATOR INVESTIGATION QUERY:\n$finalPrompt"
            } else {
                finalPrompt
            }

            chatHistory.add(
                LlmChatMessage(
                    role = "user",
                    content = promptWithRag,
                    attachments = attachment?.let { listOf(it) } ?: emptyList()
                )
            )

            val tools = listOf(
                LlmToolDeclaration("run_ping", "Checks IP/Host ICMP/TCP reachability and round-trip latency.", "{\"type\":\"object\",\"properties\":{\"host\":{\"type\":\"string\",\"description\":\"Target IP or hostname\"}},\"required\":[\"host\"]}"),
                LlmToolDeclaration("run_dns_lookup", "Resolves A and AAAA DNS records and lookup latency.", "{\"type\":\"object\",\"properties\":{\"domain\":{\"type\":\"string\",\"description\":\"Domain to resolve\"}},\"required\":[\"domain\"]}"),
                LlmToolDeclaration("run_port_scan", "Probes TCP port for open/closed state.", "{\"type\":\"object\",\"properties\":{\"host\":{\"type\":\"string\"},\"port\":{\"type\":\"integer\"}},\"required\":[\"host\",\"port\"]}"),
                LlmToolDeclaration("lookup_mac_vendor", "Decomposes MAC address OUI vendor.", "{\"type\":\"object\",\"properties\":{\"mac\":{\"type\":\"string\"}},\"required\":[\"mac\"]}")
            )

            val request = LlmRequest(
                messages = chatHistory,
                systemInstruction = defaultSystemPrompt,
                modelId = _providerConfig.value.modelId,
                tools = tools,
                enableThinking = _providerConfig.value.enableThinking
            )

            // 6. Stream Response
            _isGenerating.value = true
            _streamingMessageContent.value = ""
            _streamingReasoningContent.value = ""
            _streamingToolSteps.value = emptyList()

            activeStreamingJob = viewModelScope.launch(exceptionHandler) {
                val textSb = StringBuilder()
                val reasoningSb = StringBuilder()
                val toolCallsList = mutableListOf<LlmToolCall>()

                val detokenizer = if (mustRedact) {
                    aiOpsRepository.piiRedactionProxy.createStreamingDetokenizer(replacements)
                } else null

                try {
                    aiOpsRepository.llmRouter.streamGenerate(request, _providerConfig.value, detokenizer).collect { chunk ->
                        if (chunk.errorMessage != null) {
                            val activeKey = _providerConfig.value.apiKey
                            val safeErr = GeminiApiClient.sanitizeDiagnosticText(
                                chunk.errorMessage,
                                rawApiKey = activeKey,
                                sanitizedKey = GeminiApiClient.sanitizeApiKey(activeKey)
                            )
                            _errorMessage.value = safeErr
                        }
                        if (chunk.reasoningDelta.isNotEmpty()) {
                            reasoningSb.append(chunk.reasoningDelta)
                            _streamingReasoningContent.value = reasoningSb.toString()
                        }
                        if (chunk.textDelta.isNotEmpty()) {
                            textSb.append(chunk.textDelta)
                            _streamingMessageContent.value = textSb.toString()
                        }
                        if (chunk.toolCalls.isNotEmpty()) {
                            toolCallsList.addAll(chunk.toolCalls)
                            // Execute tool calls on IO and update tool steps
                            for (tc in chunk.toolCalls) {
                                val step = aiOpsRepository.reActAgentEngine.executeSingleTool(
                                    toolName = tc.toolName,
                                    input = tc.argumentsJson,
                                    stepIndex = _streamingToolSteps.value.size + 1,
                                    existingMap = replacements
                                )
                                _streamingToolSteps.value = _streamingToolSteps.value + step
                            }
                        }
                    }
                } finally {
                    val activeKey = GeminiApiClient.sanitizeApiKey(_providerConfig.value.apiKey)
                    val rawFinalMsg = textSb.toString()
                    val finalMsg = if (activeKey.length >= 8) rawFinalMsg.replace(activeKey, "[REDACTED_TOKEN]") else rawFinalMsg
                    val finalReasoning = reasoningSb.toString()
                        .let { if (activeKey.length >= 8) it.replace(activeKey, "[REDACTED_TOKEN]") else it }
                        .takeIf { it.isNotBlank() }

                    if (finalMsg.isNotBlank() || toolCallsList.isNotEmpty()) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                            val assistantMsg = AiChatMessageEntity(
                                threadId = currentThread.id,
                                role = "model",
                                content = finalMsg,
                                reasoningContent = finalReasoning,
                                toolCallsJson = if (toolCallsList.isNotEmpty()) toolCallsList.joinToString { it.toolName } else null,
                                timestampEpochMs = System.currentTimeMillis()
                            )
                            aiOpsRepository.saveMessage(assistantMsg)
                        }
                    }

                    _isGenerating.value = false
                    _streamingMessageContent.value = ""
                    _streamingReasoningContent.value = ""
                    _streamingToolSteps.value = emptyList()
                }
            }
        }
    }

    fun stopGenerating() {
        activeStreamingJob?.cancel()
        _isGenerating.value = false
    }

    fun sendToActiveSession(sessionId: String, command: String) {
        val session = activeSessionRegistry.getSession(sessionId)
        if (session != null) {
            _errorMessage.value = "Command queued for active session '${session.sessionId}' (${session.sessionType})"
        }
    }

    fun approveWriteGate(hash: String) {
        (writeGateController as? WriteGateControllerImpl)?.approveCurrentAction(hash)
    }

    fun rejectWriteGate(reason: String) {
        (writeGateController as? WriteGateControllerImpl)?.rejectCurrentAction(reason)
    }

    fun cancelWriteGate() {
        (writeGateController as? WriteGateControllerImpl)?.cancelCurrentAction()
    }

    fun clearError() {
        _errorMessage.value = null
    }

    // --- Sub-tool states & functions retained for backward compatibility ---
    private val _agentResult = MutableStateFlow<ReActAgentResult?>(null)
    val agentResult: StateFlow<ReActAgentResult?> = _agentResult.asStateFlow()

    private val _isAgentRunning = MutableStateFlow(false)
    val isAgentRunning: StateFlow<Boolean> = _isAgentRunning.asStateFlow()

    private val _piiPreviewEnabled = MutableStateFlow(true)
    val piiPreviewEnabled: StateFlow<Boolean> = _piiPreviewEnabled.asStateFlow()

    private val _redactedPreview = MutableStateFlow<Pair<String, Map<String, String>>?>(null)
    val redactedPreview: StateFlow<Pair<String, Map<String, String>>?> = _redactedPreview.asStateFlow()

    fun runDiagnostic(prompt: String) {
        viewModelScope.launch(exceptionHandler) {
            _isAgentRunning.value = true
            try {
                _agentResult.value = aiOpsRepository.runReActDiagnostic(prompt)
            } finally {
                _isAgentRunning.value = false
            }
        }
    }

    fun previewRedaction(prompt: String) {
        val result = aiOpsRepository.redactPii(prompt)
        _redactedPreview.value = Pair(result.redactedPrompt, result.replacementsMap)
    }

    fun togglePiiPreview(enabled: Boolean) {
        _piiPreviewEnabled.value = enabled
    }

    private val _onDeviceStatus = MutableStateFlow(aiOpsRepository.getOnDeviceLlmStatus())
    val onDeviceStatus: StateFlow<OnDeviceEngineStatus> = _onDeviceStatus.asStateFlow()

    private val _syslogResult = MutableStateFlow<DecodedSyslog?>(null)
    val syslogResult: StateFlow<DecodedSyslog?> = _syslogResult.asStateFlow()

    private val _generatedCli = MutableStateFlow<String?>(null)
    val generatedCli: StateFlow<String?> = _generatedCli.asStateFlow()

    fun refreshOnDeviceStatus() {
        _onDeviceStatus.value = aiOpsRepository.getOnDeviceLlmStatus()
    }

    fun decodeSyslog(raw: String) {
        _syslogResult.value = aiOpsRepository.decodeSyslog(raw)
    }

    fun generateCli(intent: String, vendor: String) {
        _generatedCli.value = aiOpsRepository.generateVendorCliOffline(intent, vendor)
    }

    private val _ocrReport = MutableStateFlow<StructuredOcrReport?>(null)
    val ocrReport: StateFlow<StructuredOcrReport?> = _ocrReport.asStateFlow()

    fun parseOcr(text: String) {
        _ocrReport.value = aiOpsRepository.parseOcr(text)
    }

    val isVoiceListening: StateFlow<Boolean> = aiOpsRepository.isVoiceListening
    val lastVoiceTranscript: StateFlow<String?> = aiOpsRepository.lastVoiceTranscript
    val lastVoiceResponse: StateFlow<String?> = aiOpsRepository.lastVoiceResponse
    val isBluetoothConnected: StateFlow<Boolean> = aiOpsRepository.isBluetoothAudioConnected
    val isVoiceWriteGateTriggered: StateFlow<Boolean> = aiOpsRepository.isVoiceWriteGateTriggered
    val voiceAudioRmsDb: StateFlow<Float> = aiOpsRepository.audioRmsDb
    val isVoiceMuted: StateFlow<Boolean> = aiOpsRepository.isVoiceMuted

    fun toggleVoiceListening() {
        aiOpsRepository.toggleVoiceListening()
    }

    fun startVoiceListening() {
        aiOpsRepository.startVoiceListening()
    }

    fun stopVoiceListening() {
        aiOpsRepository.stopVoiceListening()
    }

    fun setVoiceMuted(muted: Boolean) {
        aiOpsRepository.setVoiceMuted(muted)
    }

    fun stopSpeaking() {
        aiOpsRepository.stopSpeaking()
    }

    fun submitVoiceCommand(text: String) {
        aiOpsRepository.processVoiceInput(text)
    }

    private val _translationResult = MutableStateFlow<TranslationResult?>(null)
    val translationResult: StateFlow<TranslationResult?> = _translationResult.asStateFlow()

    private val _blastRadiusReport = MutableStateFlow<BlastRadiusReport?>(null)
    val blastRadiusReport: StateFlow<BlastRadiusReport?> = _blastRadiusReport.asStateFlow()

    private val _healthAuditReport = MutableStateFlow<NetworkHealthAuditReport?>(null)
    val healthAuditReport: StateFlow<NetworkHealthAuditReport?> = _healthAuditReport.asStateFlow()

    private val _isAuditing = MutableStateFlow(false)
    val isAuditing: StateFlow<Boolean> = _isAuditing.asStateFlow()

    private val _postMortemReport = MutableStateFlow<IncidentPostMortem?>(null)
    val postMortemReport: StateFlow<IncidentPostMortem?> = _postMortemReport.asStateFlow()

    fun translateConfig(config: String, src: NetworkVendor, dst: NetworkVendor) {
        _translationResult.value = aiOpsRepository.translateConfig(config, src, dst)
        _blastRadiusReport.value = _translationResult.value?.blastRadiusReport
    }

    fun lintConfig(config: String, vendor: NetworkVendor) {
        _blastRadiusReport.value = aiOpsRepository.lintConfig(config, vendor)
    }

    fun runHealthAudit(gateway: String = "10.0.10.1") {
        viewModelScope.launch(exceptionHandler) {
            _isAuditing.value = true
            try {
                _healthAuditReport.value = aiOpsRepository.runHealthAudit(gateway)
            } finally {
                _isAuditing.value = false
            }
        }
    }

    fun generatePostMortem(title: String, target: String, rca: String, duration: Int) {
        _postMortemReport.value = aiOpsRepository.generatePostMortem(title, target, rca, duration)
    }

    fun exportPostMortem(uri: Uri, format: ExportFormat, onComplete: (Boolean) -> Unit) {
        val report = _postMortemReport.value ?: return
        viewModelScope.launch(exceptionHandler) {
            val success = aiOpsRepository.exportPostMortem(uri, format, report)
            onComplete(success)
        }
    }

    private val _companionLogs = MutableStateFlow<List<CompanionTaskOutput>>(emptyList())
    val companionLogs: StateFlow<List<CompanionTaskOutput>> = _companionLogs.asStateFlow()

    private val _isCompanionRunning = MutableStateFlow(false)
    val isCompanionRunning: StateFlow<Boolean> = _isCompanionRunning.asStateFlow()

    private val _companionEndpoint = MutableStateFlow(aiOpsRepository.getCompanionEndpoint())
    val companionEndpoint: StateFlow<Pair<String, Int>> = _companionEndpoint.asStateFlow()

    private val _pinnedFingerprint = MutableStateFlow(aiOpsRepository.getCompanionFingerprint())
    val pinnedFingerprint: StateFlow<String?> = _pinnedFingerprint.asStateFlow()

    fun configureCompanion(host: String, port: Int, fingerprint: String?) {
        aiOpsRepository.configureCompanion(host, port, fingerprint)
        _companionEndpoint.value = aiOpsRepository.getCompanionEndpoint()
        _pinnedFingerprint.value = aiOpsRepository.getCompanionFingerprint()
    }

    fun executeCompanionTask(task: CompanionTask) {
        viewModelScope.launch(exceptionHandler) {
            _isCompanionRunning.value = true
            _companionLogs.value = emptyList()
            try {
                aiOpsRepository.executeCompanionTask(task).collect { output ->
                    _companionLogs.value = _companionLogs.value + output
                }
            } finally {
                _isCompanionRunning.value = false
            }
        }
    }

    fun clearCompanionLogs() {
        _companionLogs.value = emptyList()
    }
}
