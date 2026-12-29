package `in`.enterweb.slinger.feature.aiops.llm

import `in`.enterweb.slinger.core.security.PiiRedactor
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.UUID

object GeminiSseParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseLine(line: String): LlmStreamChunk? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null

        return try {
            val root = json.parseToJsonElement(payload) as? JsonObject ?: return null
            val errObj = root["error"] as? JsonObject
            if (errObj != null) {
                val parsed = GeminiApiClient.parseGoogleErrorPayload(payload)
                val statusLabel = listOfNotNull(
                    parsed.status?.takeIf { it.isNotBlank() },
                    parsed.reasons.takeIf { it.isNotEmpty() }?.joinToString(",")
                ).joinToString(" / ")
                val rawMsg = parsed.message?.takeIf { it.isNotBlank() } ?: "Gemini stream error"
                val combined = if (statusLabel.isNotBlank()) "[$statusLabel] $rawMsg" else rawMsg
                return LlmStreamChunk(
                    errorMessage = PiiRedactor.redact(combined),
                    isComplete = true
                )
            }

            val candidates = root["candidates"] as? JsonArray ?: return null
            if (candidates.isEmpty()) return null

            val candidate = candidates[0] as? JsonObject ?: return null
            val finishReason = (candidate["finishReason"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

            val content = candidate["content"] as? JsonObject
            val parts = content?.get("parts") as? JsonArray

            val textSb = StringBuilder()
            val reasoningSb = StringBuilder()
            val toolCalls = mutableListOf<LlmToolCall>()

            if (parts != null) {
                for (partElem in parts) {
                    val part = partElem as? JsonObject ?: continue

                    val isThought = (part["thought"] as? JsonPrimitive)?.booleanOrNull == true
                    val textVal = (part["text"] as? JsonPrimitive)?.contentOrNull ?: ""

                    if (isThought) {
                        reasoningSb.append(textVal)
                    } else if (textVal.isNotEmpty()) {
                        textSb.append(textVal)
                    }

                    val fc = part["functionCall"] as? JsonObject
                    if (fc != null) {
                        val name = (fc["name"] as? JsonPrimitive)?.contentOrNull ?: ""
                        if (name.isNotBlank()) {
                            val argsJson = fc["args"]?.toString() ?: "{}"
                            val callId = (fc["id"] as? JsonPrimitive)?.contentOrNull ?: UUID.randomUUID().toString()
                            toolCalls.add(
                                LlmToolCall(
                                    callId = callId,
                                    toolName = name,
                                    argumentsJson = argsJson
                                )
                            )
                        }
                    }
                }
            }

            LlmStreamChunk(
                textDelta = textSb.toString(),
                reasoningDelta = reasoningSb.toString(),
                toolCalls = toolCalls,
                finishReason = finishReason,
                isComplete = finishReason != null
            )
        } catch (e: SerializationException) {
            LlmStreamChunk(errorMessage = "Gemini SSE Parse Error: ${PiiRedactor.redact(e.message ?: "invalid JSON")}")
        } catch (e: IllegalArgumentException) {
            LlmStreamChunk(errorMessage = "Gemini SSE Parse Error: ${PiiRedactor.redact(e.message ?: "malformed payload")}")
        }
    }
}
