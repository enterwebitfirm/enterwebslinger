package `in`.enterweb.slinger.feature.aiops.llm

import `in`.enterweb.slinger.core.security.errors.SlingerError

/**
 * Default Gemini model ID.
 * `gemini-2.5-flash` was deprecated in Google AI Studio and automatically routed to
 * `gemini-3.5-flash-lite` effective 2026-12-01 (pending live probe confirmation once QA key is provided).
 */
const val DEFAULT_GEMINI_MODEL_ID = "gemini-3.5-flash-lite"
const val DEFAULT_GEMINI_BASE_URL = "https://generativelanguage.googleapis.com"

enum class LlmProviderType(val displayName: String) {
    GEMINI_API("Google Gemini Cloud API"),
    OPENAI_OLLAMA("OpenAI / Local Ollama / vLLM"),
    ON_DEVICE("Offline On-Device Engine (Gemini Nano / LiteRT)")
}

data class LlmProviderConfig(
    val providerType: LlmProviderType = LlmProviderType.GEMINI_API,
    val modelId: String = DEFAULT_GEMINI_MODEL_ID,
    val baseUrl: String = DEFAULT_GEMINI_BASE_URL,
    val apiKey: String = "",
    val enableThinking: Boolean = true
)

data class LlmImageAttachment(
    val mimeType: String, // image/jpeg, image/png
    val base64Data: String
)

data class LlmToolCall(
    val callId: String,
    val toolName: String,
    val argumentsJson: String
)

data class LlmToolDeclaration(
    val name: String,
    val description: String,
    val parametersJson: String
)

data class LlmChatMessage(
    val role: String, // user, model, system, tool
    val content: String,
    val reasoning: String? = null,
    val toolCalls: List<LlmToolCall>? = null,
    val toolCallId: String? = null,
    val attachments: List<LlmImageAttachment> = emptyList()
)

data class LlmRequest(
    val messages: List<LlmChatMessage>,
    val systemInstruction: String,
    val modelId: String,
    val tools: List<LlmToolDeclaration> = emptyList(),
    val enableThinking: Boolean = true
)

data class LlmStreamChunk(
    val textDelta: String = "",
    val reasoningDelta: String = "",
    val toolCalls: List<LlmToolCall> = emptyList(),
    val finishReason: String? = null,
    val isComplete: Boolean = false,
    val errorMessage: String? = null,
    val error: SlingerError? = null
)
