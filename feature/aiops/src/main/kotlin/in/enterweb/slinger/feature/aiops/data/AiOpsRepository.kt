package `in`.enterweb.slinger.feature.aiops.data

import android.net.Uri
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.local.AiChatMessageDao
import `in`.enterweb.slinger.core.data.local.AiChatMessageEntity
import `in`.enterweb.slinger.core.data.local.AiChatThreadDao
import `in`.enterweb.slinger.core.data.local.AiChatThreadEntity
import `in`.enterweb.slinger.core.network.CompanionAgentClient
import `in`.enterweb.slinger.core.network.CompanionTask
import `in`.enterweb.slinger.core.network.CompanionTaskOutput
import `in`.enterweb.slinger.core.security.PiiRedactionProxy
import `in`.enterweb.slinger.feature.aiops.engine.BlastRadiusReport
import `in`.enterweb.slinger.feature.aiops.engine.ConfigTranslatorEngine
import `in`.enterweb.slinger.feature.aiops.engine.DecodedSyslog
import `in`.enterweb.slinger.feature.aiops.engine.HealthAuditPostMortemEngine
import `in`.enterweb.slinger.feature.aiops.engine.IncidentPostMortem
import `in`.enterweb.slinger.feature.aiops.engine.MultimodalVisionVoiceEngine
import `in`.enterweb.slinger.feature.aiops.engine.NetworkHealthAuditReport
import `in`.enterweb.slinger.feature.aiops.engine.NetworkRagContextBuilder
import `in`.enterweb.slinger.feature.aiops.engine.NetworkVendor
import `in`.enterweb.slinger.feature.aiops.engine.OnDeviceEngineStatus
import `in`.enterweb.slinger.feature.aiops.engine.OnDeviceLlmEngine
import `in`.enterweb.slinger.feature.aiops.engine.RagContextSources
import `in`.enterweb.slinger.feature.aiops.engine.ReActAgentEngine
import `in`.enterweb.slinger.feature.aiops.engine.ReActAgentResult
import `in`.enterweb.slinger.feature.aiops.engine.StructuredOcrReport
import `in`.enterweb.slinger.feature.aiops.engine.TranslationResult
import `in`.enterweb.slinger.feature.aiops.engine.VoiceRackModeController
import `in`.enterweb.slinger.feature.aiops.engine.WriteGatePolicyInterceptor
import `in`.enterweb.slinger.feature.aiops.llm.AioPsLlmRouter
import `in`.enterweb.slinger.feature.aiops.llm.LlmChatMessage
import `in`.enterweb.slinger.feature.aiops.llm.LlmProviderConfig
import `in`.enterweb.slinger.feature.aiops.llm.LlmProviderType
import `in`.enterweb.slinger.feature.aiops.llm.LlmRequest
import `in`.enterweb.slinger.feature.aiops.llm.LlmStreamChunk
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiOpsRepository @Inject constructor(
    val reActAgentEngine: ReActAgentEngine,
    val onDeviceLlmEngine: OnDeviceLlmEngine,
    val visionVoiceEngine: MultimodalVisionVoiceEngine,
    val voiceRackModeController: VoiceRackModeController,
    val configTranslatorEngine: ConfigTranslatorEngine,
    val healthAuditPostMortemEngine: HealthAuditPostMortemEngine,
    val companionAgentClient: CompanionAgentClient,
    val piiRedactionProxy: PiiRedactionProxy,
    val writeGatePolicyInterceptor: WriteGatePolicyInterceptor,
    val ragContextBuilder: NetworkRagContextBuilder,
    val llmRouter: AioPsLlmRouter,
    val aiChatThreadDao: AiChatThreadDao,
    val aiChatMessageDao: AiChatMessageDao
) {

    // 1. Autonomous ReAct Multi-Tool Agent
    suspend fun runReActDiagnostic(prompt: String): ReActAgentResult =
        reActAgentEngine.executeDiagnosticLoop(prompt)

    // 2. Chat Persistence & RAG Engine
    fun getChatThreadsFlow(workspaceId: String): Flow<List<AiChatThreadEntity>> =
        aiChatThreadDao.getThreadsForWorkspaceFlow(workspaceId)

    suspend fun getChatThread(threadId: String): AiChatThreadEntity? =
        aiChatThreadDao.getThreadById(threadId)

    suspend fun saveChatThread(thread: AiChatThreadEntity) =
        aiChatThreadDao.insertOrUpdateThread(thread)

    suspend fun deleteChatThread(threadId: String) {
        aiChatMessageDao.deleteMessagesForThread(threadId)
        aiChatThreadDao.deleteThreadById(threadId)
    }

    suspend fun updateThreadTitle(threadId: String, newTitle: String) =
        aiChatThreadDao.updateThreadTitle(threadId, newTitle)

    suspend fun pinIncidentCase(threadId: String, incidentId: String?) =
        aiChatThreadDao.pinIncidentCase(threadId, incidentId)

    fun getMessagesFlow(threadId: String): Flow<List<AiChatMessageEntity>> =
        aiChatMessageDao.getMessagesForThreadFlow(threadId)

    suspend fun getMessages(threadId: String): List<AiChatMessageEntity> =
        aiChatMessageDao.getMessagesForThread(threadId)

    suspend fun saveMessage(message: AiChatMessageEntity) =
        aiChatMessageDao.insertMessage(message)

    // 3. Live Network RAG Context Assembly
    suspend fun buildLiveRagContext(
        query: String,
        sources: RagContextSources,
        workspaceId: String,
        pinnedIncidentId: String? = null,
        recentDiagnosticsSummary: String? = null,
        injectedLogLines: String? = null
    ): String = ragContextBuilder.buildRagContext(
        query = query,
        sources = sources,
        workspaceId = workspaceId,
        pinnedIncidentId = pinnedIncidentId,
        recentDiagnosticsSummary = recentDiagnosticsSummary,
        injectedLogLines = injectedLogLines
    )

    // 4. Streaming Multi-Provider LLM (enforces PiiRedactionProxy for all outbound Cloud AI requests)
    fun streamChat(
        request: LlmRequest,
        config: LlmProviderConfig,
        redactOutbound: Boolean = true
    ): Flow<LlmStreamChunk> {
        val mustRedact = redactOutbound || config.providerType != LlmProviderType.ON_DEVICE
        if (!mustRedact) {
            return llmRouter.streamGenerate(request, config, detokenizer = null)
        }
        var sharedMap: Map<String, String> = emptyMap()
        val sysResult = piiRedactionProxy.redactPii(request.systemInstruction, sharedMap)
        sharedMap = sysResult.replacementsMap
        val redactedMessages = request.messages.map { msg ->
            val res = piiRedactionProxy.redactPii(msg.content, sharedMap)
            sharedMap = res.replacementsMap
            msg.copy(content = res.redactedPrompt)
        }
        val redactedRequest = request.copy(
            messages = redactedMessages,
            systemInstruction = sysResult.redactedPrompt
        )
        val detokenizer = piiRedactionProxy.createStreamingDetokenizer(sharedMap)
        return llmRouter.streamGenerate(redactedRequest, config, detokenizer)
    }

    suspend fun saveProviderApiKey(provider: LlmProviderType, apiKey: String) =
        llmRouter.saveApiKey(provider, apiKey)

    suspend fun getStoredApiKey(provider: LlmProviderType): String? =
        llmRouter.getStoredApiKey(provider)

    suspend fun testProviderConnection(config: LlmProviderConfig): Result<String> =
        llmRouter.testProviderConnection(config)

    // 5. Offline On-Device LLM & Syslog Decoder
    fun getOnDeviceLlmStatus(): OnDeviceEngineStatus = onDeviceLlmEngine.checkStatus()
    fun decodeSyslog(rawLog: String): DecodedSyslog = onDeviceLlmEngine.decodeSyslogOffline(rawLog)
    fun generateVendorCliOffline(intent: String, vendor: String): String =
        onDeviceLlmEngine.generateVendorCliOffline(intent, vendor)

    // 6. Zero-Leakage PII Redaction Proxy
    fun redactPii(prompt: String) = piiRedactionProxy.redactPii(prompt)
    fun redactOutbound(prompt: String, ragContext: String?) =
        piiRedactionProxy.redactOutbound(prompt, ragContext)
    fun restorePii(redacted: String, map: Map<String, String>) =
        piiRedactionProxy.restorePii(redacted, map)

    // 7. Multimodal Vision OCR
    fun parseOcr(text: String): StructuredOcrReport = visionVoiceEngine.parseOcrText(text)

    // 8. Hands-Free Voice Rack Mode
    fun processVoiceInput(spoken: String) = voiceRackModeController.processSpokenText(spoken)
    fun toggleVoiceListening() = voiceRackModeController.toggleListening()
    fun startVoiceListening() = voiceRackModeController.startListening()
    fun stopVoiceListening() = voiceRackModeController.stopListening()
    fun setVoiceMuted(muted: Boolean) = voiceRackModeController.setMuted(muted)
    fun stopSpeaking() = voiceRackModeController.stopSpeaking()
    val isVoiceListening get() = voiceRackModeController.isListening
    val lastVoiceTranscript get() = voiceRackModeController.lastTranscript
    val lastVoiceResponse get() = voiceRackModeController.lastSpokenResponse
    val isBluetoothAudioConnected get() = voiceRackModeController.isBluetoothConnected
    val isVoiceWriteGateTriggered get() = voiceRackModeController.writeGateSuspended
    val audioRmsDb get() = voiceRackModeController.audioRmsDb
    val isVoiceMuted get() = voiceRackModeController.isMuted

    // 9. Cross-Vendor Config Translator & Blast-Radius Linter
    fun translateConfig(
        config: String,
        src: NetworkVendor,
        dst: NetworkVendor
    ): TranslationResult = configTranslatorEngine.translate(config, src, dst)

    fun lintConfig(config: String, vendor: NetworkVendor): BlastRadiusReport =
        configTranslatorEngine.lintConfig(config, vendor)

    // 10. Automated Health Audits & Post-Mortem Generator
    suspend fun runHealthAudit(gatewayIp: String): NetworkHealthAuditReport =
        healthAuditPostMortemEngine.runComprehensiveAudit(gatewayIp)

    fun generatePostMortem(
        title: String,
        target: String,
        rca: String,
        downtimeMinutes: Int
    ): IncidentPostMortem = healthAuditPostMortemEngine.generatePostMortem(title, target, rca, downtimeMinutes)

    suspend fun exportPostMortem(
        uri: Uri,
        format: ExportFormat,
        postMortem: IncidentPostMortem
    ): Boolean = healthAuditPostMortemEngine.exportPostMortemToFile(uri, format, postMortem)

    // 11. Tier-4 Hardened mTLS Go Companion Agent
    fun configureCompanion(host: String, port: Int, fingerprint: String?) =
        companionAgentClient.configureEndpoint(host, port, fingerprint)

    fun getCompanionEndpoint() = companionAgentClient.getTargetEndpoint()
    fun getCompanionFingerprint() = companionAgentClient.getPinnedFingerprint()
    fun isCompanionConnected() = companionAgentClient.isConnected()

    suspend fun executeCompanionTask(task: CompanionTask): Flow<CompanionTaskOutput> =
        companionAgentClient.executeTask(task)
}
