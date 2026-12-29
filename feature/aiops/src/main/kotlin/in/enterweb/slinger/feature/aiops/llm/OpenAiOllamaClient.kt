package `in`.enterweb.slinger.feature.aiops.llm

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Singleton
class OpenAiOllamaClient @Inject constructor() {

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun streamChatCompletions(
        request: LlmRequest,
        baseUrl: String,
        apiKey: String?
    ): Flow<LlmStreamChunk> = callbackFlow {
        val rootUrl = baseUrl.trim().removeSuffix("/")
        val isAllowedScheme = try {
            val uri = URI(rootUrl)
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            scheme == "https" || (scheme == "http" && (host == "localhost" || host == "127.0.0.1"))
        } catch (_: Exception) {
            false
        }
        if (!isAllowedScheme) {
            trySend(LlmStreamChunk(errorMessage = "Refusing insecure non-HTTPS remote endpoint: $rootUrl (HTTP allowed only for localhost/127.0.0.1).", isComplete = true))
            close()
            return@callbackFlow
        }

        val endpoint = if (rootUrl.endsWith("/v1")) "$rootUrl/chat/completions" else "$rootUrl/v1/chat/completions"

        val jsonBody = JSONObject().apply {
            put("model", request.modelId.ifBlank { "llama3.2" })
            put("stream", true)

            val messagesArr = JSONArray()
            if (request.systemInstruction.isNotBlank()) {
                messagesArr.put(JSONObject().put("role", "system").put("content", request.systemInstruction))
            }
            for (msg in request.messages) {
                val role = when (msg.role.lowercase()) {
                    "model", "assistant" -> "assistant"
                    "user" -> "user"
                    "system" -> "system"
                    else -> "user"
                }
                messagesArr.put(JSONObject().put("role", role).put("content", msg.content))
            }
            put("messages", messagesArr)
        }

        val requestBuilder = Request.Builder()
            .url(endpoint)
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toString().toRequestBody("application/json".toMediaType()))

        if (!apiKey.isNullOrBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }

        val call = okHttpClient.newCall(requestBuilder.build())
        val job = launch(Dispatchers.IO) {
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string()?.take(250) ?: ""
                        val retryAfter = resp.header("Retry-After")?.let { " Retry after ${it}s." } ?: ""
                        val friendly = when (resp.code) {
                            401, 403 -> "Unauthorized endpoint access (HTTP ${resp.code}). Verify API key."
                            429 -> "Rate limit exceeded (HTTP 429).$retryAfter"
                            503 -> "Model endpoint unavailable (HTTP 503)."
                            else -> "OpenAI/Ollama API Error (${resp.code}): $errBody"
                        }
                        trySend(LlmStreamChunk(errorMessage = friendly, isComplete = true))
                        return@use
                    }

                    val body = resp.body
                    if (body == null) {
                        trySend(LlmStreamChunk(errorMessage = "Empty response body from Ollama/OpenAI", isComplete = true))
                        return@use
                    }

                    BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                        var line: String? = reader.readLine()
                        while (line != null) {
                            currentCoroutineContext().ensureActive()
                            if (line.startsWith("data:")) {
                                val chunk = OpenAiSseParser.parseLine(line)
                                if (chunk != null) {
                                    trySend(chunk)
                                    if (chunk.isComplete) break
                                }
                            }
                            line = reader.readLine()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                trySend(LlmStreamChunk(errorMessage = "Endpoint streaming interrupted: ${e.message ?: e.javaClass.simpleName}", isComplete = true))
            } finally {
                close()
            }
        }

        awaitClose {
            call.cancel()
            job.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testConnection(baseUrl: String, apiKey: String?): Result<String> = withContext(Dispatchers.IO) {
        val rootUrl = baseUrl.trim().removeSuffix("/")
        if (rootUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Base URL cannot be empty."))
        }
        val modelsEndpoint = if (rootUrl.endsWith("/v1")) "$rootUrl/models" else "$rootUrl/v1/models"

        val requestBuilder = Request.Builder()
            .url(modelsEndpoint)
            .get()

        if (!apiKey.isNullOrBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }

        try {
            val call = okHttpClient.newCall(requestBuilder.build())
            executeCancellable(call).use { response ->
                val code = response.code
                val body = response.body?.string()?.take(500) ?: ""

                if (code in 200..299) {
                    Result.success("Connection Successful: Endpoint reached ($code).")
                } else {
                    Result.failure(Exception("Endpoint returned HTTP $code: $body"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception("Network error connecting to $modelsEndpoint: ${e.message}"))
        }
    }

    private suspend fun executeCancellable(call: Call) = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { call.cancel() }
        try {
            val response = call.execute()
            if (cont.isActive) {
                cont.resume(response) { _, value, _ -> value.close() }
            } else {
                response.close()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cont.isActive) cont.resumeWithException(e)
        }
    }
}
