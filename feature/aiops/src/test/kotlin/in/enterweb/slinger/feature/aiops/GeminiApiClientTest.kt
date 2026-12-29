package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.core.security.errors.RecoveryAction
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import `in`.enterweb.slinger.feature.aiops.llm.DEFAULT_GEMINI_BASE_URL
import `in`.enterweb.slinger.feature.aiops.llm.DEFAULT_GEMINI_MODEL_ID
import `in`.enterweb.slinger.feature.aiops.llm.GeminiApiClient
import `in`.enterweb.slinger.feature.aiops.llm.GeminiApiException
import `in`.enterweb.slinger.feature.aiops.llm.GeminiSseParser
import `in`.enterweb.slinger.feature.aiops.llm.LlmChatMessage
import `in`.enterweb.slinger.feature.aiops.llm.LlmRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class GeminiApiClientTest {

    private val fakeAqKey = "AQ.FakeTestKey1234567890_abcdefg"
    private val fakeAizaKey = "AIzaSyFakeTestKey0123456789012345678901"

    private fun sampleRequest(modelId: String = DEFAULT_GEMINI_MODEL_ID): LlmRequest = LlmRequest(
        messages = listOf(LlmChatMessage(role = "user", content = "Check gateway health")),
        systemInstruction = "Be concise.",
        modelId = modelId
    )

    private class TrackingResponseBody(
        content: String,
        private val mediaType: MediaType,
        val closed: AtomicBoolean = AtomicBoolean(false)
    ) : ResponseBody() {
        private val buffer = Buffer().writeUtf8(content)
        override fun contentType(): MediaType = mediaType
        override fun contentLength(): Long = buffer.size
        override fun source(): BufferedSource = buffer
        override fun close() {
            closed.set(true)
            super.close()
        }
    }

    private fun clientWith(handler: (Request) -> Response): GeminiApiClient {
        val interceptor = Interceptor { chain -> handler(chain.request()) }
        val okHttp = OkHttpClient.Builder().addInterceptor(interceptor).build()
        return GeminiApiClient(okHttp)
    }

    private fun buildResponse(
        request: Request,
        code: Int,
        body: ResponseBody,
        retryAfter: String? = null
    ): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body)
        if (retryAfter != null) builder.header("Retry-After", retryAfter)
        return builder.build()
    }

    @Test
    fun sanitizeApiKey_trimsWhitespaceNewlinesAndSurroundingQuotes() {
        assertEquals(fakeAqKey, GeminiApiClient.sanitizeApiKey("  \"$fakeAqKey\"\r\n"))
        assertEquals(fakeAqKey, GeminiApiClient.sanitizeApiKey("  '$fakeAqKey\n'  "))
        assertEquals(fakeAqKey, GeminiApiClient.sanitizeApiKey("'  \"AQ.FakeTest\r\nKey1234567890_abcdefg\"  '"))
        assertEquals("", GeminiApiClient.sanitizeApiKey("   \"\" \r\n "))
    }

    @Test
    fun streamGenerateContent_attachesXGoogApiKeyHeader_noBearer_noQueryKey_noPrefixRewrite() = runTest {
        val capturedRequest = AtomicReference<Request>()
        val bodyClosed = AtomicBoolean(false)
        val ssePayload = """
            data: {"candidates":[{"content":{"parts":[{"text":"Healthy"}]},"finishReason":"STOP"}]}

        """.trimIndent() + "\n"

        val client = clientWith { req ->
            capturedRequest.set(req)
            buildResponse(
                request = req,
                code = 200,
                body = TrackingResponseBody(ssePayload, "text/event-stream".toMediaType(), bodyClosed)
            )
        }

        val chunks = client.streamGenerateContent(
            request = sampleRequest(),
            apiKey = "  \"$fakeAqKey\r\n\"  ",
            customBaseUrl = DEFAULT_GEMINI_BASE_URL
        ).toList()

        val req = capturedRequest.get()
        assertNotNull(req)
        assertEquals(fakeAqKey, req.header("x-goog-api-key"))
        assertNull(req.header("Authorization"))
        assertEquals("generativelanguage.googleapis.com", req.url.host)
        assertNull(req.url.queryParameter("key"))
        assertEquals("sse", req.url.queryParameter("alt"))
        assertTrue(req.url.encodedPath.endsWith("/v1beta/models/$DEFAULT_GEMINI_MODEL_ID:streamGenerateContent"))
        assertEquals("Healthy", chunks.first().textDelta)
        assertTrue(chunks.first().isComplete)
        assertTrue(bodyClosed.get())
    }

    @Test
    fun streamGenerateContent_acceptsAizaKeyWithoutRewrite() = runTest {
        val capturedRequest = AtomicReference<Request>()
        val client = clientWith { req ->
            capturedRequest.set(req)
            buildResponse(
                request = req,
                code = 200,
                body = TrackingResponseBody(
                    "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"OK\"}]},\"finishReason\":\"STOP\"}]}\n",
                    "text/event-stream".toMediaType()
                )
            )
        }

        val chunks = client.streamGenerateContent(sampleRequest(), fakeAizaKey).toList()
        val req = capturedRequest.get()
        assertEquals(fakeAizaKey, req.header("x-goog-api-key"))
        assertNull(req.header("Authorization"))
        assertNull(req.url.queryParameter("key"))
        assertEquals("generativelanguage.googleapis.com", req.url.host)
        assertEquals("OK", chunks.single().textDelta)
    }

    @Test
    fun testConnection_respectsExplicitVertexAiBaseUrlAndNormalizesModelsPrefix() = runTest {
        val capturedRequest = AtomicReference<Request>()
        val client = clientWith { req ->
            capturedRequest.set(req)
            buildResponse(
                request = req,
                code = 200,
                body = TrackingResponseBody("{}", "application/json".toMediaType())
            )
        }

        val result = client.testConnection(
            apiKey = fakeAqKey,
            modelId = "models/$DEFAULT_GEMINI_MODEL_ID",
            customBaseUrl = "https://aiplatform.googleapis.com"
        )

        assertTrue(result.isSuccess)
        val req = capturedRequest.get()
        assertEquals("aiplatform.googleapis.com", req.url.host)
        assertEquals("/v1beta1/publishers/google/models/$DEFAULT_GEMINI_MODEL_ID", req.url.encodedPath)
        assertEquals(fakeAqKey, req.header("x-goog-api-key"))
        assertNull(req.header("Authorization"))
        assertNull(req.url.queryParameter("key"))
    }

    @Test
    fun testConnection_avoidsDuplicateV1BetaSegment() = runTest {
        val capturedRequest = AtomicReference<Request>()
        val client = clientWith { req ->
            capturedRequest.set(req)
            buildResponse(req, 200, TrackingResponseBody("{}", "application/json".toMediaType()))
        }

        val result = client.testConnection(
            apiKey = fakeAqKey,
            modelId = DEFAULT_GEMINI_MODEL_ID,
            customBaseUrl = "https://generativelanguage.googleapis.com/v1beta/"
        )

        assertTrue(result.isSuccess)
        assertEquals("/v1beta/models/$DEFAULT_GEMINI_MODEL_ID", capturedRequest.get().url.encodedPath)
    }

    @Test
    fun testConnection_andStream_rejectInsecureUrlAndQueryKeyWithoutNetworkCall() = runTest {
        val callCount = AtomicInteger(0)
        val client = clientWith { req ->
            callCount.incrementAndGet()
            buildResponse(req, 200, TrackingResponseBody("{}", "application/json".toMediaType()))
        }

        val insecure = client.testConnection(fakeAqKey, DEFAULT_GEMINI_MODEL_ID, "http://generativelanguage.googleapis.com")
        assertTrue(insecure.isFailure)
        val insecureErr = (insecure.exceptionOrNull() as GeminiApiException).slingerError
        assertTrue(insecureErr is SlingerError.ProtocolMismatch)
        assertEquals("ERR_GEMINI_INSECURE_URL", insecureErr.code)

        val queryKeyUrl = "https://generativelanguage.googleapis.com/v1beta?key=$fakeAqKey"
        val streamChunks = client.streamGenerateContent(sampleRequest(), fakeAqKey, queryKeyUrl).toList()
        assertEquals(1, streamChunks.size)
        assertEquals("ERR_GEMINI_INVALID_URL", streamChunks.first().error?.code)
        assertFalse(streamChunks.first().errorMessage.orEmpty().contains(fakeAqKey))
        assertEquals(0, callCount.get())
    }

    @Test
    fun streamGenerateContent_blankKeyAfterSanitizationFailsWithoutNetworkCall() = runTest {
        val callCount = AtomicInteger(0)
        val client = clientWith { req ->
            callCount.incrementAndGet()
            buildResponse(req, 200, TrackingResponseBody("{}", "application/json".toMediaType()))
        }

        val chunks = client.streamGenerateContent(sampleRequest(), "  \"\" \n ").toList()
        assertEquals(1, chunks.size)
        assertTrue(chunks.first().error is SlingerError.AuthFailure)
        assertEquals("ERR_GEMINI_KEY_MISSING", chunks.first().error?.code)
        assertEquals(0, callCount.get())
    }

    @Test
    fun streamGenerateContent_maps400InvalidKeyAndBadRequest() = runTest {
        val invalidKeyBody = """
            {"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}
        """.trimIndent()
        val clientInvalid = clientWith { req ->
            buildResponse(req, 400, TrackingResponseBody(invalidKeyBody, "application/json".toMediaType()))
        }
        val invalidChunk = clientInvalid.streamGenerateContent(sampleRequest(), fakeAqKey).toList().single()
        assertTrue(invalidChunk.error is SlingerError.AuthFailure)
        assertEquals("ERR_GEMINI_KEY_INVALID", invalidChunk.error?.code)
        assertEquals(RecoveryAction.CHECK_CREDENTIALS, invalidChunk.error?.recoveryAction)

        val badReqBody = """
            {"error":{"code":400,"message":"Invalid JSON payload received.","status":"INVALID_ARGUMENT"}}
        """.trimIndent()
        val clientBad = clientWith { req ->
            buildResponse(req, 400, TrackingResponseBody(badReqBody, "application/json".toMediaType()))
        }
        val badChunk = clientBad.streamGenerateContent(sampleRequest(), fakeAqKey).toList().single()
        assertTrue(badChunk.error is SlingerError.ProtocolMismatch)
        assertEquals("ERR_GEMINI_BAD_REQUEST", badChunk.error?.code)
    }

    @Test
    fun streamGenerateContent_maps401ToAuthFailureAndScrubsKeyFromErrorsAndLogs() = runTest {
        val bodyClosed = AtomicBoolean(false)
        val errJson = """
            {"error":{"code":401,"message":"Request had invalid credentials for key $fakeAqKey","status":"UNAUTHENTICATED"}}
        """.trimIndent()
        val client = clientWith { req ->
            buildResponse(req, 401, TrackingResponseBody(errJson, "application/json".toMediaType(), bodyClosed))
        }

        val chunk = client.streamGenerateContent(sampleRequest(), fakeAqKey).toList().single()
        assertTrue(bodyClosed.get())
        assertTrue(chunk.error is SlingerError.AuthFailure)
        assertEquals("ERR_GEMINI_AUTH_401", chunk.error?.code)
        assertEquals(RecoveryAction.CHECK_CREDENTIALS, chunk.error?.recoveryAction)
        assertFalse(chunk.errorMessage.orEmpty().contains(fakeAqKey))
        assertFalse(chunk.error!!.technicalCause.contains(fakeAqKey))
        assertFalse(chunk.error!!.userMessage.contains(fakeAqKey))
        assertFalse(SlingerLogger.getRecentForAiOps(limit = 50).contains(fakeAqKey))
    }

    @Test
    fun streamGenerateContent_maps403ApiKeyServiceBlockedToTypedAuthFailure() = runTest {
        val bodyClosed = AtomicBoolean(false)
        val errJson = """
            {
              "error": {
                "code": 403,
                "message": "Requests to this API generativelanguage.googleapis.com are blocked.",
                "status": "PERMISSION_DENIED",
                "details": [
                  {
                    "@type": "type.googleapis.com/google.rpc.ErrorInfo",
                    "reason": "API_KEY_SERVICE_BLOCKED",
                    "domain": "googleapis.com"
                  }
                ]
              }
            }
        """.trimIndent()
        val client = clientWith { req ->
            buildResponse(req, 403, TrackingResponseBody(errJson, "application/json".toMediaType(), bodyClosed))
        }

        val chunk = client.streamGenerateContent(sampleRequest(), fakeAqKey).toList().single()
        assertTrue(bodyClosed.get())
        assertTrue(chunk.error is SlingerError.AuthFailure)
        assertEquals("ERR_GEMINI_API_BLOCKED", chunk.error?.code)
        assertEquals(RecoveryAction.CHECK_CREDENTIALS, chunk.error?.recoveryAction)
        assertTrue(chunk.error!!.technicalCause.contains("API_KEY_SERVICE_BLOCKED"))
        assertTrue(chunk.error!!.userMessage.contains("Generative Language API"))
    }

    @Test
    fun testConnection_mapsStructured403IntoGeminiApiException() = runTest {
        val errJson = """
            [{"error":{"code":403,"message":"Agent Platform API is disabled.","status":"PERMISSION_DENIED","details":[{"reason":"SERVICE_DISABLED"}]}}]
        """.trimIndent()
        val client = clientWith { req ->
            buildResponse(req, 403, TrackingResponseBody(errJson, "application/json".toMediaType()))
        }

        val result = client.testConnection(fakeAqKey, DEFAULT_GEMINI_MODEL_ID, "https://aiplatform.googleapis.com")
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as GeminiApiException
        assertTrue(ex.slingerError is SlingerError.AuthFailure)
        assertEquals("ERR_GEMINI_API_BLOCKED", ex.slingerError.code)
        assertTrue(ex.slingerError.technicalCause.contains("SERVICE_DISABLED"))
    }

    @Test
    fun streamGenerateContent_maps404And429WithRetryAfter() = runTest {
        val client404 = clientWith { req ->
            buildResponse(
                req,
                404,
                TrackingResponseBody(
                    """{"error":{"code":404,"message":"models/bad-model is not found","status":"NOT_FOUND"}}""",
                    "application/json".toMediaType()
                )
            )
        }
        val chunk404 = client404.streamGenerateContent(sampleRequest("bad-model"), fakeAqKey).toList().single()
        assertTrue(chunk404.error is SlingerError.ProtocolMismatch)
        assertEquals("ERR_GEMINI_MODEL_NOT_FOUND", chunk404.error?.code)

        val client429 = clientWith { req ->
            buildResponse(
                req,
                429,
                TrackingResponseBody(
                    """{"error":{"code":429,"message":"Quota exceeded.","status":"RESOURCE_EXHAUSTED"}}""",
                    "application/json".toMediaType()
                ),
                retryAfter = "12"
            )
        }
        val chunk429 = client429.streamGenerateContent(sampleRequest(), fakeAqKey).toList().single()
        assertTrue(chunk429.error is SlingerError.ProtocolMismatch)
        assertEquals("ERR_HTTP_429", chunk429.error?.code)
        assertEquals(RecoveryAction.RETRY, chunk429.error?.recoveryAction)
        assertTrue(chunk429.errorMessage.orEmpty().contains("12s"))
    }

    @Test
    fun geminiSseParser_formatsStructuredInlineErrorWithoutLeakingKeys() {
        val line = """data: {"error":{"code":403,"status":"PERMISSION_DENIED","message":"Denied for $fakeAqKey","details":[{"reason":"API_KEY_SERVICE_BLOCKED"}]}}"""
        val chunk = GeminiSseParser.parseLine(line)

        assertNotNull(chunk)
        assertTrue(chunk!!.isComplete)
        assertTrue(chunk.errorMessage.orEmpty().contains("PERMISSION_DENIED"))
        assertTrue(chunk.errorMessage.orEmpty().contains("API_KEY_SERVICE_BLOCKED"))
        assertFalse(chunk.errorMessage.orEmpty().contains(fakeAqKey))
    }

    @Test
    fun streamGenerateContent_propagatesCancellationException() = runTest {
        val client = clientWith {
            throw CancellationException("caller cancelled stream")
        }

        try {
            client.streamGenerateContent(sampleRequest(), fakeAqKey).toList()
            fail("Expected CancellationException to propagate")
        } catch (_: CancellationException) {
            // Expected structured cancellation propagation
        }
    }

    @Test
    fun testConnection_propagatesCancellationException() = runTest {
        val client = clientWith {
            throw CancellationException("caller cancelled testConnection")
        }

        try {
            client.testConnection(fakeAqKey, DEFAULT_GEMINI_MODEL_ID)
            fail("Expected CancellationException to propagate")
        } catch (_: CancellationException) {
            // Expected structured cancellation propagation
        }
    }
}
