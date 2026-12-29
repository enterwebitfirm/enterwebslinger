package `in`.enterweb.slinger.feature.aiops.llm

import `in`.enterweb.slinger.core.security.PiiRedactor
import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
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
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.URI
import java.net.URISyntaxException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Typed exception carrying a structured [SlingerError] from Gemini API calls.
 */
class GeminiApiException(
    val slingerError: SlingerError
) : IOException(slingerError.userMessage)

internal data class GoogleApiErrorPayload(
    val status: String? = null,
    val message: String? = null,
    val reasons: List<String> = emptyList()
)

internal sealed class BaseUrlValidation {
    data class Valid(
        val normalizedBaseUrl: String,
        val uri: URI,
        val host: String
    ) : BaseUrlValidation()

    data class Invalid(val error: SlingerError) : BaseUrlValidation()
}

@Singleton
class GeminiApiClient @Inject constructor() {

    private var okHttpClient: OkHttpClient = defaultOkHttpClient()

    internal constructor(customOkHttpClient: OkHttpClient) : this() {
        this.okHttpClient = customOkHttpClient
    }

    fun streamGenerateContent(
        request: LlmRequest,
        apiKey: String,
        customBaseUrl: String? = null
    ): Flow<LlmStreamChunk> = callbackFlow {
        val sanitizedKey = sanitizeApiKey(apiKey)
        if (sanitizedKey.isBlank()) {
            val err = missingKeyError()
            SlingerLogger.recordError("AIOPS", "GeminiApiClient", err)
            trySend(LlmStreamChunk(errorMessage = formatChunkError(err), error = err, isComplete = true))
            close()
            return@callbackFlow
        }

        val validated = validateBaseUrl(customBaseUrl, rawApiKey = apiKey, sanitizedKey = sanitizedKey)
        if (validated is BaseUrlValidation.Invalid) {
            SlingerLogger.recordError("AIOPS", "GeminiApiClient", validated.error)
            trySend(LlmStreamChunk(errorMessage = formatChunkError(validated.error), error = validated.error, isComplete = true))
            close()
            return@callbackFlow
        }
        val validBase = validated as BaseUrlValidation.Valid
        val url = buildModelEndpointUrl(validBase, request.modelId, stream = true)

        val jsonBody = buildRequestBody(request)
        val httpRequest = Request.Builder()
            .url(url)
            .addHeader(API_KEY_HEADER, sanitizedKey)
            .addHeader("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()

        val call = okHttpClient.newCall(httpRequest)
        val job = launch(Dispatchers.IO) {
            var closedWithCause = false
            try {
                call.execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.use { it.string() }?.take(MAX_ERROR_BODY_CHARS) ?: ""
                        val retryAfter = resp.header("Retry-After")?.trim()
                        val mapped = mapHttpError(
                            statusCode = resp.code,
                            host = validBase.host,
                            rawBody = errBody,
                            retryAfterHeader = retryAfter,
                            rawApiKey = apiKey,
                            sanitizedKey = sanitizedKey
                        )
                        SlingerLogger.recordError("AIOPS", "GeminiApiClient", mapped)
                        trySend(
                            LlmStreamChunk(
                                errorMessage = formatChunkError(mapped),
                                error = mapped,
                                isComplete = true
                            )
                        )
                        return@use
                    }

                    val body = resp.body
                    if (body == null) {
                        val mapped = SlingerError.ProtocolMismatch(
                            code = "ERR_GEMINI_EMPTY_BODY",
                            userMessage = "Gemini returned an empty streaming response from ${validBase.host}.",
                            recoveryAction = RecoveryAction.RETRY,
                            technicalCause = "Empty response body on HTTP ${resp.code} from ${validBase.host}",
                            protocol = PROTOCOL_NAME
                        )
                        SlingerLogger.recordError("AIOPS", "GeminiApiClient", mapped)
                        trySend(LlmStreamChunk(errorMessage = formatChunkError(mapped), error = mapped, isComplete = true))
                        return@use
                    }

                    body.use { respBody ->
                        BufferedReader(InputStreamReader(respBody.byteStream(), Charsets.UTF_8)).use { reader ->
                            var line: String? = reader.readLine()
                            while (line != null) {
                                currentCoroutineContext().ensureActive()
                                if (line.startsWith("data:")) {
                                    val chunk = GeminiSseParser.parseLine(line)
                                    if (chunk != null) {
                                        val safeChunk = sanitizeChunk(chunk, validBase.host, apiKey, sanitizedKey)
                                        trySend(safeChunk)
                                        if (safeChunk.isComplete) break
                                    }
                                }
                                line = reader.readLine()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                closedWithCause = true
                close(e)
                throw e
            } catch (e: Exception) {
                val mapped = mapThrowableError(
                    throwable = e,
                    operation = "streamGenerateContent",
                    rawApiKey = apiKey,
                    sanitizedKey = sanitizedKey
                )
                SlingerLogger.recordError("AIOPS", "GeminiApiClient", mapped)
                trySend(
                    LlmStreamChunk(
                        errorMessage = formatChunkError(mapped),
                        error = mapped,
                        isComplete = true
                    )
                )
            } finally {
                if (!closedWithCause) {
                    close()
                }
            }
        }

        awaitClose {
            call.cancel()
            job.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testConnection(
        apiKey: String,
        modelId: String,
        customBaseUrl: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val sanitizedKey = sanitizeApiKey(apiKey)
        if (sanitizedKey.isBlank()) {
            val err = missingKeyError()
            return@withContext Result.failure(GeminiApiException(err))
        }

        val validated = validateBaseUrl(customBaseUrl, rawApiKey = apiKey, sanitizedKey = sanitizedKey)
        if (validated is BaseUrlValidation.Invalid) {
            SlingerLogger.recordError("AIOPS", "GeminiApiClient", validated.error)
            return@withContext Result.failure(GeminiApiException(validated.error))
        }
        val validBase = validated as BaseUrlValidation.Valid
        val model = normalizeModelId(modelId)
        val testUrl = buildModelEndpointUrl(validBase, model, stream = false)

        val request = Request.Builder()
            .url(testUrl)
            .addHeader(API_KEY_HEADER, sanitizedKey)
            .get()
            .build()

        try {
            val call = okHttpClient.newCall(request)
            executeCancellable(call).use { resp ->
                val code = resp.code
                val body = resp.body?.use { it.string() }?.take(MAX_ERROR_BODY_CHARS) ?: ""

                if (code == 200) {
                    Result.success("Connection Successful: Gemini model '$model' ready.")
                } else {
                    val mapped = mapHttpError(
                        statusCode = code,
                        host = validBase.host,
                        rawBody = body,
                        retryAfterHeader = resp.header("Retry-After")?.trim(),
                        rawApiKey = apiKey,
                        sanitizedKey = sanitizedKey
                    )
                    SlingerLogger.recordError("AIOPS", "GeminiApiClient", mapped)
                    Result.failure(GeminiApiException(mapped))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = mapThrowableError(
                throwable = e,
                operation = "testConnection",
                rawApiKey = apiKey,
                sanitizedKey = sanitizedKey
            )
            SlingerLogger.recordError("AIOPS", "GeminiApiClient", mapped)
            Result.failure(GeminiApiException(mapped))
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

    private fun sanitizeChunk(
        chunk: LlmStreamChunk,
        host: String,
        rawApiKey: String,
        sanitizedKey: String
    ): LlmStreamChunk {
        val rawErr = chunk.errorMessage ?: return chunk
        val safeErr = sanitizeDiagnosticText(rawErr, rawApiKey, sanitizedKey)
        val typed = chunk.error ?: SlingerError.ProtocolMismatch(
            code = "ERR_GEMINI_STREAM",
            userMessage = safeErr,
            recoveryAction = RecoveryAction.VIEW_LOGS,
            technicalCause = "Gemini SSE stream error from $host: $safeErr",
            protocol = PROTOCOL_NAME
        )
        return chunk.copy(errorMessage = safeErr, error = typed)
    }

    private fun buildRequestBody(request: LlmRequest): String {
        val root = buildJsonObject {
            if (request.systemInstruction.isNotBlank()) {
                putJsonObject("system_instruction") {
                    putJsonArray("parts") {
                        addJsonObject {
                            put("text", request.systemInstruction)
                        }
                    }
                }
            }

            putJsonArray("contents") {
                for (msg in request.messages) {
                    val geminiRole = when (msg.role.lowercase()) {
                        "user" -> "user"
                        "model", "assistant" -> "model"
                        "system" -> "user"
                        else -> "user"
                    }
                    addJsonObject {
                        put("role", geminiRole)
                        putJsonArray("parts") {
                            if (msg.content.isNotBlank()) {
                                addJsonObject {
                                    put("text", msg.content)
                                }
                            }
                            for (att in msg.attachments) {
                                addJsonObject {
                                    putJsonObject("inline_data") {
                                        put("mime_type", att.mimeType)
                                        put("data", att.base64Data)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (request.tools.isNotEmpty()) {
                putJsonArray("tools") {
                    addJsonObject {
                        putJsonArray("function_declarations") {
                            for (t in request.tools) {
                                addJsonObject {
                                    put("name", t.name)
                                    put("description", t.description)
                                    val paramsObj = try {
                                        json.parseToJsonElement(t.parametersJson) as? JsonObject
                                            ?: buildJsonObject { put("type", "object") }
                                    } catch (_: SerializationException) {
                                        buildJsonObject { put("type", "object") }
                                    } catch (_: IllegalArgumentException) {
                                        buildJsonObject { put("type", "object") }
                                    }
                                    put("parameters", paramsObj)
                                }
                            }
                        }
                    }
                }
            }
        }
        return root.toString()
    }

    companion object {
        const val API_KEY_HEADER = "x-goog-api-key"
        private const val PROTOCOL_NAME = "GEMINI"
        private const val MAX_ERROR_BODY_CHARS = 2048
        private const val MIN_SECRET_SCRUB_LENGTH = 8
        private const val VERTEX_HOST = "aiplatform.googleapis.com"

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val keyQueryParamRegex = Regex("""(?i)(?:^|&)key=""")

        private fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        /**
         * Strips embedded CR/LF newlines, surrounding whitespace, and accidental single/double quotes
         * from user-entered API keys without rejecting valid key prefixes (e.g. `AQ.` or `AIza`).
         */
        fun sanitizeApiKey(raw: String): String {
            var cleaned = raw.replace("\r", "").replace("\n", "").trim()
            while (cleaned.length >= 2) {
                val first = cleaned.first()
                val last = cleaned.last()
                val matchingQuotes = (first == '"' && last == '"') || (first == '\'' && last == '\'')
                if (matchingQuotes) {
                    cleaned = cleaned.substring(1, cleaned.length - 1).trim()
                } else {
                    break
                }
            }
            return cleaned.trim('"', '\'').trim()
        }

        internal fun normalizeModelId(modelId: String): String =
            modelId.trim().removePrefix("models/").ifBlank { DEFAULT_GEMINI_MODEL_ID }

        /**
         * Redacts the literal API key (if present) and applies [PiiRedactor] so secrets never
         * appear in logs, error banners, exceptions, or chat history.
         */
        internal fun sanitizeDiagnosticText(
            text: String,
            rawApiKey: String = "",
            sanitizedKey: String = ""
        ): String {
            var out = text
            val candidates = listOf(sanitizedKey, rawApiKey.trim())
                .filter { it.length >= MIN_SECRET_SCRUB_LENGTH }
                .distinct()
                .sortedByDescending { it.length }
            for (secret in candidates) {
                out = out.replace(secret, "[REDACTED_TOKEN]")
            }
            return PiiRedactor.redact(out)
        }

        internal fun validateBaseUrl(
            customBaseUrl: String?,
            rawApiKey: String = "",
            sanitizedKey: String = ""
        ): BaseUrlValidation {
            val rawBase = customBaseUrl?.trim()?.removeSuffix("/")?.takeIf { it.isNotBlank() }
                ?: DEFAULT_GEMINI_BASE_URL
            val uri = try {
                URI(rawBase)
            } catch (e: URISyntaxException) {
                val safeUrl = sanitizeDiagnosticText(rawBase, rawApiKey, sanitizedKey)
                return BaseUrlValidation.Invalid(
                    SlingerError.ProtocolMismatch(
                        code = "ERR_GEMINI_INVALID_URL",
                        userMessage = "Invalid Gemini base URL. Use HTTPS (e.g. $DEFAULT_GEMINI_BASE_URL).",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = "Invalid Gemini base URL '$safeUrl': ${e.reason ?: "syntax error"}",
                        protocol = PROTOCOL_NAME
                    )
                )
            } catch (e: IllegalArgumentException) {
                val safeUrl = sanitizeDiagnosticText(rawBase, rawApiKey, sanitizedKey)
                return BaseUrlValidation.Invalid(
                    SlingerError.ProtocolMismatch(
                        code = "ERR_GEMINI_INVALID_URL",
                        userMessage = "Invalid Gemini base URL. Use HTTPS (e.g. $DEFAULT_GEMINI_BASE_URL).",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = "Invalid Gemini base URL '$safeUrl': ${e.message ?: "illegal argument"}",
                        protocol = PROTOCOL_NAME
                    )
                )
            }

            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() }
            val isAllowedScheme = scheme == "https" ||
                (scheme == "http" && (host == "localhost" || host == "127.0.0.1"))
            if (host == null || !isAllowedScheme) {
                val safeUrl = sanitizeDiagnosticText(rawBase, rawApiKey, sanitizedKey)
                return BaseUrlValidation.Invalid(
                    SlingerError.ProtocolMismatch(
                        code = "ERR_GEMINI_INSECURE_URL",
                        userMessage = "Refusing insecure non-HTTPS Gemini base URL. Use https:// (or localhost/127.0.0.1 for local testing).",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = "Rejected insecure Gemini base URL: $safeUrl",
                        protocol = PROTOCOL_NAME
                    )
                )
            }

            if (!uri.rawUserInfo.isNullOrBlank()) {
                return BaseUrlValidation.Invalid(
                    SlingerError.ProtocolMismatch(
                        code = "ERR_GEMINI_INVALID_URL",
                        userMessage = "Do not embed credentials in the Gemini base URL. Enter your API key in the API Key field.",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = "Rejected Gemini base URL containing userinfo on host $host",
                        protocol = PROTOCOL_NAME
                    )
                )
            }

            val rawQuery = uri.rawQuery
            if (!rawQuery.isNullOrBlank() && keyQueryParamRegex.containsMatchIn(rawQuery)) {
                return BaseUrlValidation.Invalid(
                    SlingerError.ProtocolMismatch(
                        code = "ERR_GEMINI_INVALID_URL",
                        userMessage = "Do not pass API keys via ?key= in the Base URL. Enter your key in the API Key field (sent via $API_KEY_HEADER header).",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = "Rejected Gemini base URL containing query API key parameter on host $host",
                        protocol = PROTOCOL_NAME
                    )
                )
            }

            return BaseUrlValidation.Valid(
                normalizedBaseUrl = rawBase,
                uri = uri,
                host = host
            )
        }

        /**
         * Builds the model endpoint URL respecting the explicit [validated] base URL verbatim.
         * Never rewrites hosts based on API key prefix (`AQ.` vs `AIza`) and never appends `?key=`.
         */
        internal fun buildModelEndpointUrl(
            validated: BaseUrlValidation.Valid,
            modelId: String,
            stream: Boolean
        ): String {
            val model = normalizeModelId(modelId)
            val path = validated.uri.path?.trimEnd('/') ?: ""
            val modelPath = if (validated.host.equals(VERTEX_HOST, ignoreCase = true)) {
                when {
                    path.isEmpty() -> "${validated.normalizedBaseUrl}/v1beta1/publishers/google/models/$model"
                    path.endsWith("/publishers/google/models") -> "${validated.normalizedBaseUrl}/$model"
                    path.endsWith("/v1beta1") || path.endsWith("/v1") ->
                        "${validated.normalizedBaseUrl}/publishers/google/models/$model"
                    else -> "${validated.normalizedBaseUrl}/models/$model"
                }
            } else {
                when {
                    path.endsWith("/v1beta") || path.endsWith("/v1beta1") || path.endsWith("/v1") ->
                        "${validated.normalizedBaseUrl}/models/$model"
                    path.endsWith("/models") -> "${validated.normalizedBaseUrl}/$model"
                    else -> "${validated.normalizedBaseUrl}/v1beta/models/$model"
                }
            }
            return if (stream) "$modelPath:streamGenerateContent?alt=sse" else modelPath
        }

        internal fun parseGoogleErrorPayload(rawBody: String): GoogleApiErrorPayload {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return GoogleApiErrorPayload()
            return try {
                val elem = json.parseToJsonElement(trimmed)
                val rootObj = when (elem) {
                    is JsonObject -> elem
                    is JsonArray -> elem.firstOrNull() as? JsonObject
                    else -> null
                } ?: return GoogleApiErrorPayload(message = trimmed)

                val errObj = rootObj["error"] as? JsonObject ?: return GoogleApiErrorPayload(message = trimmed)
                val status = (errObj["status"] as? JsonPrimitive)?.contentOrNull?.trim()
                val message = (errObj["message"] as? JsonPrimitive)?.contentOrNull?.trim()
                val details = errObj["details"] as? JsonArray
                val reasons = buildList {
                    details?.forEach { item ->
                        val detailObj = item as? JsonObject ?: return@forEach
                        val reason = (detailObj["reason"] as? JsonPrimitive)?.contentOrNull?.trim()
                        if (!reason.isNullOrBlank()) add(reason)
                    }
                }
                GoogleApiErrorPayload(status = status, message = message, reasons = reasons)
            } catch (_: SerializationException) {
                GoogleApiErrorPayload(message = trimmed)
            } catch (_: IllegalArgumentException) {
                GoogleApiErrorPayload(message = trimmed)
            }
        }

        internal fun mapHttpError(
            statusCode: Int,
            host: String,
            rawBody: String,
            retryAfterHeader: String? = null,
            rawApiKey: String = "",
            sanitizedKey: String = ""
        ): SlingerError {
            val parsed = parseGoogleErrorPayload(rawBody)
            val safeMessage = parsed.message
                ?.let { sanitizeDiagnosticText(it, rawApiKey, sanitizedKey) }
                ?.take(280)
                .orEmpty()
            val safeStatus = parsed.status?.take(64).orEmpty()
            val safeReasons = parsed.reasons.map { it.take(80) }
            val reasonsJoined = safeReasons.joinToString(",")
            val retryAfterSeconds = retryAfterHeader?.toLongOrNull()

            val technicalCause = buildString {
                append("GEMINI HTTP $statusCode on $host")
                if (safeStatus.isNotBlank()) append(" status=$safeStatus")
                if (reasonsJoined.isNotBlank()) append(" reasons=[$reasonsJoined]")
                if (retryAfterSeconds != null) append(" retryAfter=${retryAfterSeconds}s")
                if (safeMessage.isNotBlank()) append(" detail=$safeMessage")
            }

            val isBlockedService = safeReasons.any {
                it.equals("API_KEY_SERVICE_BLOCKED", ignoreCase = true) ||
                    it.equals("SERVICE_DISABLED", ignoreCase = true)
            } || safeMessage.contains("API_KEY_SERVICE_BLOCKED", ignoreCase = true) ||
                safeMessage.contains("Agent Platform", ignoreCase = true)

            val isInvalidKey = safeReasons.any {
                it.equals("API_KEY_INVALID", ignoreCase = true)
            } || safeMessage.contains("API key not valid", ignoreCase = true)

            return when {
                statusCode == 401 || safeStatus.equals("UNAUTHENTICATED", ignoreCase = true) -> {
                    SlingerError.AuthFailure(
                        code = "ERR_GEMINI_AUTH_401",
                        userMessage = "Gemini authentication failed on $host (HTTP $statusCode). Verify the API key has no extra quotes/whitespace, allow ~60s for new AQ. keys to activate, and confirm it matches this Base URL.",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                statusCode == 403 && isBlockedService -> {
                    SlingerError.AuthFailure(
                        code = "ERR_GEMINI_API_BLOCKED",
                        userMessage = "Gemini API access is blocked for this key on $host (HTTP 403). Enable the Generative Language API (or Agent Platform / Vertex AI if using https://$VERTEX_HOST) and allow it in your API key restrictions.",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                statusCode == 403 || (statusCode == 400 && isInvalidKey) -> {
                    val code = if (isInvalidKey) "ERR_GEMINI_KEY_INVALID" else "ERR_HTTP_403"
                    val msg = if (isInvalidKey) {
                        "Gemini API key is invalid on $host (HTTP $statusCode). Paste a valid AI Studio or Vertex AI Express key in Provider Settings."
                    } else {
                        "Gemini access denied on $host (HTTP 403). Check API key restrictions, project billing/verification, and ensure the key matches this Base URL."
                    }
                    SlingerError.AuthFailure(
                        code = code,
                        userMessage = msg,
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                statusCode == 400 -> {
                    val detailSuffix = if (safeMessage.isNotBlank()) ": $safeMessage" else "."
                    SlingerError.ProtocolMismatch(
                        code = "ERR_GEMINI_BAD_REQUEST",
                        userMessage = "Gemini rejected the request payload (HTTP 400)$detailSuffix",
                        recoveryAction = RecoveryAction.VIEW_LOGS,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                statusCode == 404 -> {
                    SlingerError.ProtocolMismatch(
                        code = "ERR_GEMINI_MODEL_NOT_FOUND",
                        userMessage = "Gemini model or endpoint not found on $host (HTTP 404). Verify the Model ID (default: $DEFAULT_GEMINI_MODEL_ID) and Base URL in Provider Settings.",
                        recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                statusCode == 408 || statusCode == 504 -> {
                    SlingerError.NetworkTimeout(
                        code = "ERR_HTTP_$statusCode",
                        userMessage = "Gemini request timed out on $host (HTTP $statusCode). Retry shortly.",
                        recoveryAction = RecoveryAction.RETRY,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                statusCode == 429 -> {
                    val waitHint = if (retryAfterSeconds != null) {
                        " Retry after ${retryAfterSeconds}s."
                    } else {
                        " Wait briefly before retrying or check quota."
                    }
                    SlingerError.ProtocolMismatch(
                        code = "ERR_HTTP_429",
                        userMessage = "Gemini API rate limit exceeded on $host (HTTP 429).$waitHint",
                        recoveryAction = RecoveryAction.RETRY,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                statusCode in 500..599 -> {
                    SlingerError.ProtocolMismatch(
                        code = "ERR_HTTP_$statusCode",
                        userMessage = "Gemini service error on $host (HTTP $statusCode). Retry shortly or inspect logs.",
                        recoveryAction = if (statusCode == 503) RecoveryAction.RETRY else RecoveryAction.VIEW_LOGS,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
                else -> {
                    val detailSuffix = if (safeMessage.isNotBlank()) ": $safeMessage" else ""
                    SlingerError.ProtocolMismatch(
                        code = "ERR_HTTP_$statusCode",
                        userMessage = "Gemini API returned HTTP $statusCode from $host$detailSuffix",
                        recoveryAction = RecoveryAction.VIEW_LOGS,
                        technicalCause = technicalCause,
                        protocol = PROTOCOL_NAME
                    )
                }
            }
        }

        private fun mapThrowableError(
            throwable: Throwable,
            operation: String,
            rawApiKey: String,
            sanitizedKey: String
        ): SlingerError {
            val mapped = SlingerErrorMapper.fromThrowable(
                throwable = throwable,
                protocol = PROTOCOL_NAME,
                operation = operation
            )
            val safeUser = sanitizeDiagnosticText(mapped.userMessage, rawApiKey, sanitizedKey)
            val safeCause = sanitizeDiagnosticText(mapped.technicalCause, rawApiKey, sanitizedKey)
            val dropCause = throwable.message?.let { msg ->
                val scrubbed = sanitizeDiagnosticText(msg, rawApiKey, sanitizedKey)
                scrubbed != msg
            } == true
            val safeThrowable = if (dropCause) null else mapped.cause
            return when (mapped) {
                is SlingerError.NetworkTimeout -> mapped.copy(userMessage = safeUser, technicalCause = safeCause, cause = safeThrowable)
                is SlingerError.AuthFailure -> mapped.copy(userMessage = safeUser, technicalCause = safeCause, cause = safeThrowable)
                is SlingerError.PermissionDenied -> mapped.copy(userMessage = safeUser, technicalCause = safeCause, cause = safeThrowable)
                is SlingerError.ProtocolMismatch -> mapped.copy(userMessage = safeUser, technicalCause = safeCause, cause = safeThrowable)
                is SlingerError.KeystoreFailure -> mapped.copy(userMessage = safeUser, technicalCause = safeCause, cause = safeThrowable)
                is SlingerError.UnsupportedDevice -> mapped.copy(userMessage = safeUser, technicalCause = safeCause, cause = safeThrowable)
                is SlingerError.Unknown -> mapped.copy(userMessage = safeUser, technicalCause = safeCause, cause = safeThrowable)
            }
        }

        private fun missingKeyError(): SlingerError.AuthFailure = SlingerError.AuthFailure(
            code = "ERR_GEMINI_KEY_MISSING",
            userMessage = "Gemini API key not configured. Tap Settings to enter your Google Gemini API key.",
            recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
            technicalCause = "Gemini API key was blank after trimming whitespace and quotes",
            protocol = PROTOCOL_NAME
        )

        private fun formatChunkError(error: SlingerError): String = "${error.userMessage} [${error.code}]"
    }
}
