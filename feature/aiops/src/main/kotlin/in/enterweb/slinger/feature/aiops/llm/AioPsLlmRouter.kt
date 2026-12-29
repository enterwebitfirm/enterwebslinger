package `in`.enterweb.slinger.feature.aiops.llm

import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.StreamingPiiDetokenizer
import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.feature.aiops.engine.OnDeviceLlmEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AioPsLlmRouter @Inject constructor(
    private val geminiApiClient: GeminiApiClient,
    private val openAiOllamaClient: OpenAiOllamaClient,
    private val onDeviceLlmEngine: OnDeviceLlmEngine,
    private val credentialVault: CredentialVault
) {

    suspend fun saveApiKey(provider: LlmProviderType, apiKey: String) {
        val alias = "aiops_${provider.name.lowercase()}_api_key"
        val cleaned = GeminiApiClient.sanitizeApiKey(apiKey)
        if (cleaned.isBlank()) {
            credentialVault.deleteSecret(alias)
        } else {
            credentialVault.storeSecret(alias, cleaned)
        }
    }

    suspend fun getStoredApiKey(provider: LlmProviderType): String? {
        val alias = "aiops_${provider.name.lowercase()}_api_key"
        return credentialVault.getSecret(alias)?.let { GeminiApiClient.sanitizeApiKey(it) }
    }

    suspend fun testProviderConnection(config: LlmProviderConfig): Result<String> {
        return when (config.providerType) {
            LlmProviderType.GEMINI_API -> {
                val apiKey = GeminiApiClient.sanitizeApiKey(config.apiKey)
                    .ifBlank { getStoredApiKey(LlmProviderType.GEMINI_API) ?: "" }
                geminiApiClient.testConnection(apiKey, config.modelId, config.baseUrl)
            }
            LlmProviderType.OPENAI_OLLAMA -> {
                val apiKey = GeminiApiClient.sanitizeApiKey(config.apiKey)
                    .ifBlank { getStoredApiKey(LlmProviderType.OPENAI_OLLAMA) ?: "" }
                    .ifBlank { null }
                openAiOllamaClient.testConnection(config.baseUrl, apiKey)
            }
            LlmProviderType.ON_DEVICE -> {
                val status = onDeviceLlmEngine.checkStatus()
                if (status.isNanoAvailable || status.isLiteRtAvailable) {
                    Result.success("On-Device Engine Ready: ${status.activeEngineName} (${status.statusMessage})")
                } else {
                    Result.failure(Exception("On-Device Engine Unavailable: ${status.statusMessage}. Switch to Gemini API or local Ollama."))
                }
            }
        }
    }

    fun streamGenerate(
        request: LlmRequest,
        config: LlmProviderConfig,
        detokenizer: StreamingPiiDetokenizer? = null
    ): Flow<LlmStreamChunk> {
        val baseFlow: Flow<LlmStreamChunk> = when (config.providerType) {
            LlmProviderType.GEMINI_API -> flow {
                val key = GeminiApiClient.sanitizeApiKey(config.apiKey)
                    .ifBlank { getStoredApiKey(LlmProviderType.GEMINI_API) ?: "" }
                if (key.isBlank()) {
                    val err = SlingerError.AuthFailure(
                        code = "ERR_GEMINI_KEY_MISSING",
                        userMessage = "Gemini API key not configured. Tap the Settings icon to configure your Google Gemini API key.",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = "Gemini API key missing from config and vault",
                        protocol = "GEMINI"
                    )
                    emit(
                        LlmStreamChunk(
                            errorMessage = "${err.userMessage} [${err.code}]",
                            error = err,
                            isComplete = true
                        )
                    )
                    return@flow
                }
                geminiApiClient.streamGenerateContent(request, key, config.baseUrl).collect { emit(it) }
            }

            LlmProviderType.OPENAI_OLLAMA -> flow {
                val key = GeminiApiClient.sanitizeApiKey(config.apiKey)
                    .ifBlank { getStoredApiKey(LlmProviderType.OPENAI_OLLAMA) ?: "" }
                    .ifBlank { null }
                openAiOllamaClient.streamChatCompletions(request, config.baseUrl, key).collect { emit(it) }
            }

            LlmProviderType.ON_DEVICE -> flow {
                val status = onDeviceLlmEngine.checkStatus()
                if (!status.isNanoAvailable && !status.isLiteRtAvailable) {
                    emit(
                        LlmStreamChunk(
                            errorMessage = "On-Device Model Unavailable on This Hardware (${status.statusMessage}). Please select Gemini Cloud API or Local Ollama in AIOps Provider Settings.",
                            isComplete = true
                        )
                    )
                    return@flow
                }
                emit(LlmStreamChunk(textDelta = "On-Device Engine (${status.activeEngineName}) active: ", isComplete = false))
                val offlineCli = onDeviceLlmEngine.generateVendorCliOffline(request.messages.lastOrNull()?.content ?: "", "CISCO")
                emit(LlmStreamChunk(textDelta = "\n```bash\n$offlineCli\n```\n", isComplete = true))
            }
        }

        // Always flush trailing detokenizer buffer even if SSE closes cleanly without finishReason / [DONE]
        return if (detokenizer == null) {
            baseFlow
        } else {
            flow {
                var flushed = false
                baseFlow.collect { chunk ->
                    val detokText = if (chunk.textDelta.isNotEmpty()) detokenizer.detokenizeChunk(chunk.textDelta) else ""
                    val detokReasoning = if (chunk.reasoningDelta.isNotEmpty()) detokenizer.detokenizeChunk(chunk.reasoningDelta) else ""
                    val tail = if (chunk.isComplete && !flushed) {
                        flushed = true
                        detokenizer.flush()
                    } else ""
                    emit(
                        chunk.copy(
                            textDelta = detokText + tail,
                            reasoningDelta = detokReasoning
                        )
                    )
                }
                if (!flushed) {
                    val remaining = detokenizer.flush()
                    if (remaining.isNotEmpty()) {
                        emit(LlmStreamChunk(textDelta = remaining, isComplete = true))
                    }
                }
            }
        }
    }
}
