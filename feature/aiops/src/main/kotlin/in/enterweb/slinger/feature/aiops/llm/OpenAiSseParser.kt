package `in`.enterweb.slinger.feature.aiops.llm

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.UUID

object OpenAiSseParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseLine(line: String): LlmStreamChunk? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload == "[DONE]") {
            return LlmStreamChunk(isComplete = true, finishReason = "stop")
        }
        if (payload.isEmpty()) return null

        return try {
            val root = json.parseToJsonElement(payload) as? JsonObject ?: return null
            val errObj = root["error"] as? JsonObject
            if (errObj != null) {
                val msg = (errObj["message"] as? JsonPrimitive)?.contentOrNull ?: "OpenAI/Ollama stream error"
                return LlmStreamChunk(errorMessage = msg, isComplete = true)
            }

            val choices = root["choices"] as? JsonArray ?: return null
            if (choices.isEmpty()) return null

            val choice = choices[0] as? JsonObject ?: return null
            val finishReason = (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val delta = choice["delta"] as? JsonObject

            val textDelta = (delta?.get("content") as? JsonPrimitive)?.contentOrNull ?: ""
            val reasoningDelta = (delta?.get("reasoning_content") as? JsonPrimitive)?.contentOrNull ?: ""

            val toolCalls = mutableListOf<LlmToolCall>()
            val rawTools = delta?.get("tool_calls") as? JsonArray
            if (rawTools != null) {
                for (toolElem in rawTools) {
                    val tc = toolElem as? JsonObject ?: continue
                    val fn = tc["function"] as? JsonObject
                    val name = (fn?.get("name") as? JsonPrimitive)?.contentOrNull ?: ""
                    if (name.isNotBlank()) {
                        val argsElem = fn?.get("arguments")
                        val args = (argsElem as? JsonPrimitive)?.contentOrNull ?: argsElem?.toString() ?: "{}"
                        val id = (tc["id"] as? JsonPrimitive)?.contentOrNull ?: UUID.randomUUID().toString()
                        toolCalls.add(
                            LlmToolCall(
                                callId = id,
                                toolName = name,
                                argumentsJson = args
                            )
                        )
                    }
                }
            }

            LlmStreamChunk(
                textDelta = textDelta,
                reasoningDelta = reasoningDelta,
                toolCalls = toolCalls,
                finishReason = finishReason,
                isComplete = finishReason != null
            )
        } catch (e: Exception) {
            LlmStreamChunk(errorMessage = "OpenAI SSE Parse Error: ${e.message}")
        }
    }
}
