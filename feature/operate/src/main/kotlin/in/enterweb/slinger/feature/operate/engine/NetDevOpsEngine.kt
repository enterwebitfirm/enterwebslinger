package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.network.iot.CoapClient
import `in`.enterweb.slinger.core.network.iot.CoapMethod
import `in`.enterweb.slinger.core.network.iot.CoapResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class HttpWorkbenchResponse(
    val statusCode: Int,
    val statusMessage: String,
    val latencyMs: Long,
    val headers: Map<String, String>,
    val body: String,
    val tlsVersion: String? = null,
    val cipherSuite: String? = null,
    val isSuccess: Boolean = true,
    val errorMessage: String? = null
)

data class WebSocketFrame(
    val timestampMs: Long,
    val isIncoming: Boolean,
    val text: String,
    val isBinary: Boolean = false
)

data class MqttEventMessage(
    val topic: String,
    val payload: String,
    val qos: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

@Singleton
class NetDevOpsEngine @Inject constructor(
    private val terminalEngine: TerminalEngine,
    private val okHttpClient: OkHttpClient,
    private val coapClient: CoapClient,
    private val auditLogRepository: AuditLogRepository
) {

    // =========================================================================
    // OPR-15: HTTP / REST / RESTCONF / GraphQL / SOAP Workbench
    // =========================================================================

    suspend fun executeHttpRequest(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        contentType: String = "application/json"
    ): HttpWorkbenchResponse = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        try {
            val reqBuilder = Request.Builder().url(url)

            for ((k, v) in headers) {
                reqBuilder.header(k, v)
            }

            val requestBody = if (body != null && (method == "POST" || method == "PUT" || method == "PATCH")) {
                body.toRequestBody(contentType.toMediaType())
            } else null

            when (method.uppercase()) {
                "GET" -> reqBuilder.get()
                "POST" -> reqBuilder.post(requestBody ?: "".toRequestBody(contentType.toMediaType()))
                "PUT" -> reqBuilder.put(requestBody ?: "".toRequestBody(contentType.toMediaType()))
                "PATCH" -> reqBuilder.patch(requestBody ?: "".toRequestBody(contentType.toMediaType()))
                "DELETE" -> reqBuilder.delete(requestBody)
                "HEAD" -> reqBuilder.head()
                else -> reqBuilder.method(method, requestBody)
            }

            val resp = okHttpClient.newCall(reqBuilder.build()).execute()
            val latency = System.currentTimeMillis() - startTime
            val rawBody = resp.body?.string() ?: ""

            val prettyBody = formatResponseBody(rawBody, resp.header("Content-Type") ?: contentType)
            val headerMap = resp.headers.toMap()

            val handshake = resp.handshake
            val tlsVer = handshake?.tlsVersion?.javaName
            val cipher = handshake?.cipherSuite?.javaName

            auditLogRepository.recordEvent(
                category = "API_WORKBENCH",
                target = url,
                actionSummary = "HTTP $method -> ${resp.code}",
                diffOrPayload = "Status: ${resp.code} Latency: ${latency}ms",
                outcome = if (resp.isSuccessful) "SUCCESS" else "FAILED"
            )

            HttpWorkbenchResponse(
                statusCode = resp.code,
                statusMessage = resp.message,
                latencyMs = latency,
                headers = headerMap,
                body = prettyBody,
                tlsVersion = tlsVer,
                cipherSuite = cipher,
                isSuccess = resp.isSuccessful
            )
        } catch (e: Exception) {
            HttpWorkbenchResponse(
                statusCode = 0,
                statusMessage = "Error",
                latencyMs = System.currentTimeMillis() - startTime,
                headers = emptyMap(),
                body = "",
                isSuccess = false,
                errorMessage = e.message ?: "Network or connection error"
            )
        }
    }

    private fun formatResponseBody(raw: String, contentType: String): String {
        if (raw.isBlank()) return raw
        return try {
            if (contentType.contains("json") || raw.trim().startsWith("{") || raw.trim().startsWith("[")) {
                if (raw.trim().startsWith("[")) {
                    JSONArray(raw).toString(2)
                } else {
                    JSONObject(raw).toString(2)
                }
            } else {
                raw
            }
        } catch (_: Exception) {
            raw
        }
    }

    // =========================================================================
    // WebSocket Client
    // =========================================================================

    fun connectWebSocket(url: String): Flow<WebSocketFrame> = callbackFlow {
        val req = Request.Builder().url(url).build()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(WebSocketFrame(System.currentTimeMillis(), isIncoming = true, text = "[Connected to $url]"))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                trySend(WebSocketFrame(System.currentTimeMillis(), isIncoming = true, text = text))
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                trySend(WebSocketFrame(System.currentTimeMillis(), isIncoming = true, text = "[Closing: $reason]"))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                trySend(WebSocketFrame(System.currentTimeMillis(), isIncoming = true, text = "[Error: ${t.message}]"))
            }
        }

        val ws = okHttpClient.newWebSocket(req, listener)

        awaitClose {
            ws.close(1000, "Closed by Slinger")
        }
    }

    // =========================================================================
    // MQTT 3.1.1 / 5.0 (Android 14-17 Safe)
    // =========================================================================

    fun subscribeMqtt(
        brokerUrl: String,
        topic: String,
        username: String? = null,
        password: String? = null
    ): Flow<MqttEventMessage> = callbackFlow {
        val clientId = "slinger-sub-${UUID.randomUUID().toString().take(8)}"
        val client = MqttClient(brokerUrl, clientId, MemoryPersistence())
        val options = MqttConnectOptions().apply {
            isCleanSession = true
            connectionTimeout = 5
            if (!username.isNullOrEmpty()) this.userName = username
            if (!password.isNullOrEmpty()) this.password = password.toCharArray()
        }

        try {
            client.connect(options)
            client.subscribe(topic, 1) { receivedTopic, message ->
                val payload = String(message.payload, Charsets.UTF_8)
                trySend(MqttEventMessage(receivedTopic, payload, message.qos))
            }
        } catch (e: Exception) {
            trySend(MqttEventMessage(topic, "Connection Failed: ${e.message}", 0))
        }

        awaitClose {
            try {
                if (client.isConnected) client.disconnect()
                client.close()
            } catch (_: Exception) {}
        }
    }

    suspend fun publishMqttMessage(
        brokerUrl: String,
        topic: String,
        payload: String,
        qos: Int = 1,
        retained: Boolean = false,
        username: String? = null,
        password: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        val clientId = "slinger-pub-${UUID.randomUUID().toString().take(8)}"
        val client = MqttClient(brokerUrl, clientId, MemoryPersistence())
        val options = MqttConnectOptions().apply {
            isCleanSession = true
            connectionTimeout = 5
            if (!username.isNullOrEmpty()) this.userName = username
            if (!password.isNullOrEmpty()) this.password = password.toCharArray()
        }
        try {
            client.connect(options)
            val message = MqttMessage(payload.toByteArray(Charsets.UTF_8)).apply {
                this.qos = qos
                this.isRetained = retained
            }
            client.publish(topic, message)
            client.disconnect()
            true
        } catch (_: Exception) {
            false
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    // =========================================================================
    // CoAP RFC 7252 (UDP 5683 / 5684)
    // =========================================================================

    suspend fun executeCoapRequest(
        host: String,
        port: Int = 5683,
        method: CoapMethod = CoapMethod.GET,
        path: String = ".well-known/core",
        payload: String? = null
    ): CoapResponse = withContext(Dispatchers.IO) {
        coapClient.sendRequest(host, port, method, path, payload)
    }

    // =========================================================================
    // NETCONF RPC over SSH 830 (RFC 6242)
    // =========================================================================

    suspend fun executeNetconfRpc(
        host: String,
        port: Int = 830,
        user: String,
        pass: String,
        xmlRpc: String
    ): String = withContext(Dispatchers.IO) {
        val clientHello = """
            <?xml version="1.0" encoding="UTF-8"?>
            <hello xmlns="urn:ietf:params:xml:ns:netconf:base:1.0">
                <capabilities>
                    <capability>urn:ietf:params:netconf:base:1.0</capability>
                </capabilities>
            </hello>
            ]]>]]>
        """.trimIndent()

        val fullCommand = "$clientHello\n$xmlRpc\n]]>]]>"
        terminalEngine.executeSshCommand(
            host = host,
            port = port,
            username = user,
            password = pass,
            command = fullCommand
        )
    }
}
