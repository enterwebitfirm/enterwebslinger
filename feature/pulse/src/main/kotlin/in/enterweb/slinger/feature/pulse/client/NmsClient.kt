package `in`.enterweb.slinger.feature.pulse.client

import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.CredentialVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class NmsTargetSystem {
    PROMETHEUS,
    GRAFANA_LOKI,
    ELASTICSEARCH,
    SPLUNK,
    ZABBIX,
    LIBRENMS
}

data class NmsQueryResult(
    val isSuccess: Boolean,
    val statusCode: Int,
    val responseBody: String,
    val latencyMs: Long,
    val errorMessage: String? = null
)

@Singleton
class NmsClient @Inject constructor(
    private val credentialVault: CredentialVault
) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun executeQuery(
        target: NmsTargetSystem,
        serverUrl: String,
        query: String,
        apiToken: String? = null
    ): NmsQueryResult = withContext(Dispatchers.IO) {
        val startNanos = System.nanoTime()
        val cleanUrl = serverUrl.trim().removeSuffix("/")

        try {
            val token = apiToken?.trim()?.ifEmpty { null }
                ?: credentialVault.getSecret("nms_token_${target.name.lowercase()}")

            val requestBuilder = Request.Builder()
            if (!token.isNullOrBlank()) {
                requestBuilder.header("Authorization", if (target == NmsTargetSystem.SPLUNK) "Splunk $token" else "Bearer $token")
            }

            when (target) {
                NmsTargetSystem.PROMETHEUS -> {
                    val encoded = URLEncoder.encode(query, "UTF-8")
                    val fullUrl = "$cleanUrl/api/v1/query?query=$encoded"
                    requestBuilder.url(fullUrl).get()
                }

                NmsTargetSystem.GRAFANA_LOKI -> {
                    val encoded = URLEncoder.encode(query, "UTF-8")
                    val fullUrl = "$cleanUrl/loki/api/v1/query?query=$encoded"
                    requestBuilder.url(fullUrl).get()
                }

                NmsTargetSystem.ELASTICSEARCH -> {
                    val fullUrl = "$cleanUrl/_search"
                    val jsonBody = if (query.startsWith("{")) query else """{"query": {"query_string": {"query": "$query"}}}"""
                    requestBuilder.url(fullUrl).post(jsonBody.toRequestBody("application/json".toMediaType()))
                }

                NmsTargetSystem.SPLUNK -> {
                    val fullUrl = "$cleanUrl/services/search/jobs/export"
                    val formBody = "search=search $query&output_mode=json".toRequestBody("application/x-www-form-urlencoded".toMediaType())
                    requestBuilder.url(fullUrl).post(formBody)
                }

                NmsTargetSystem.ZABBIX -> {
                    val fullUrl = if (cleanUrl.endsWith(".php")) cleanUrl else "$cleanUrl/api_jsonrpc.php"
                    val jsonRpc = """
                        {
                            "jsonrpc": "2.0",
                            "method": "host.get",
                            "params": {
                                "output": ["hostid", "host", "name", "status"]
                            },
                            "id": 1,
                            "auth": "${token ?: ""}"
                        }
                    """.trimIndent()
                    requestBuilder.url(fullUrl).post(jsonRpc.toRequestBody("application/json".toMediaType()))
                }

                NmsTargetSystem.LIBRENMS -> {
                    val fullUrl = "$cleanUrl/api/v0/devices"
                    requestBuilder.url(fullUrl).get()
                    if (!token.isNullOrBlank()) {
                        requestBuilder.header("X-Auth-Token", token)
                    }
                }
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body?.string() ?: ""
                val latency = (System.nanoTime() - startNanos) / 1_000_000
                NmsQueryResult(
                    isSuccess = response.isSuccessful,
                    statusCode = response.code,
                    responseBody = body,
                    latencyMs = latency
                )
            }
        } catch (e: Exception) {
            val latency = (System.nanoTime() - startNanos) / 1_000_000
            NmsQueryResult(
                isSuccess = false,
                statusCode = 0,
                responseBody = "",
                latencyMs = latency,
                errorMessage = "${e.javaClass.simpleName}: ${e.message}"
            )
        }
    }
}
