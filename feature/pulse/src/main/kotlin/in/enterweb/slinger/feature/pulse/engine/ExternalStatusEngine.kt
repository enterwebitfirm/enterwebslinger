package `in`.enterweb.slinger.feature.pulse.engine

import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedDao
import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedEntity
import `in`.enterweb.slinger.core.security.CredentialVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExternalStatusEngine @Inject constructor(
    private val externalStatusFeedDao: ExternalStatusFeedDao,
    private val credentialVault: CredentialVault
) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val pollSemaphore = Semaphore(6)

    suspend fun pollFeed(feed: ExternalStatusFeedEntity): ExternalStatusFeedEntity = withContext(Dispatchers.IO) {
        val startNanos = System.nanoTime()
        var status = "UNKNOWN"
        var activeIncidents = 0

        try {
            val apiKey = feed.credentialVaultKey?.let { credentialVault.getSecret(it) }

            when (feed.providerType.uppercase()) {
                "STATUSGATOR" -> {
                    // StatusGator API v3
                    val requestBuilder = Request.Builder().url(feed.endpointUrl)
                    if (!apiKey.isNullOrBlank()) {
                        requestBuilder.header("Authorization", "Bearer $apiKey")
                    }
                    requestBuilder.header("Accept", "application/json")

                    httpClient.newCall(requestBuilder.build()).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyStr = response.body?.string() ?: ""
                            status = parseStatusGatorStatus(bodyStr)
                        } else {
                            status = "DEGRADED"
                        }
                    }
                }

                "INSTATUS" -> {
                    // Instatus summary.json or v1/pages
                    val requestBuilder = Request.Builder().url(feed.endpointUrl)
                    if (!apiKey.isNullOrBlank()) {
                        requestBuilder.header("Authorization", "Bearer $apiKey")
                    }
                    requestBuilder.header("Accept", "application/json")

                    httpClient.newCall(requestBuilder.build()).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyStr = response.body?.string() ?: ""
                            status = parseInstatusStatus(bodyStr)
                        } else {
                            status = "DEGRADED"
                        }
                    }
                }

                "UPTIMEROBOT" -> {
                    // UptimeRobot REST API: POST /v2/getMonitors
                    val resolvedKey = apiKey ?: ""
                    val formBody = "api_key=$resolvedKey&format=json"
                    val request = Request.Builder()
                        .url(feed.endpointUrl.ifBlank { "https://api.uptimerobot.com/v2/getMonitors" })
                        .post(formBody.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                        .build()

                    httpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyStr = response.body?.string() ?: ""
                            status = parseUptimeRobotStatus(bodyStr)
                        } else {
                            status = "DEGRADED"
                        }
                    }
                }

                "UPTIME_KUMA" -> {
                    // Uptime Kuma public status-page or heartbeats
                    val request = Request.Builder()
                        .url(feed.endpointUrl)
                        .header("Accept", "application/json")
                        .build()

                    httpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyStr = response.body?.string() ?: ""
                            status = parseUptimeKumaStatus(bodyStr)
                        } else {
                            status = "DEGRADED"
                        }
                    }
                }

                else -> {
                    // Generic HTTP check
                    val request = Request.Builder().url(feed.endpointUrl).build()
                    httpClient.newCall(request).execute().use { response ->
                        status = if (response.isSuccessful) "OPERATIONAL" else "DEGRADED"
                    }
                }
            }
        } catch (_: Exception) {
            status = "OUTAGE"
        }

        val latencyMs = ((System.nanoTime() - startNanos) / 1_000_000).coerceAtLeast(1)
        if (status == "OUTAGE" || status == "DEGRADED") {
            activeIncidents = 1
        }

        val updated = feed.copy(
            lastStatus = status,
            lastLatencyMs = latencyMs,
            lastCheckedEpochMs = System.currentTimeMillis(),
            activeIncidentsCount = activeIncidents
        )

        externalStatusFeedDao.insertOrUpdate(updated)
        updated
    }

    suspend fun pollAllFeeds(): List<ExternalStatusFeedEntity> = withContext(Dispatchers.IO) {
        val allFeeds = externalStatusFeedDao.getAllFeedsSync()
        allFeeds.map { feed ->
            async {
                pollSemaphore.withPermit {
                    pollFeed(feed)
                }
            }
        }.awaitAll()
    }

    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun parseStatusGatorStatus(jsonStr: String): String {
        return try {
            val element = jsonParser.parseToJsonElement(jsonStr).jsonObject
            val overall = element["status"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: ""
            when {
                overall.contains("UP") || overall.contains("OPERATIONAL") || overall.contains("OK") -> "OPERATIONAL"
                overall.contains("WARN") || overall.contains("DEGRADED") || overall.contains("MAINTENANCE") -> "DEGRADED"
                overall.contains("DOWN") || overall.contains("OUTAGE") || overall.contains("CRITICAL") -> "OUTAGE"
                else -> {
                    val monitors = element["monitors"]?.jsonArray
                    if (monitors != null && monitors.isNotEmpty()) "DEGRADED" else "OPERATIONAL"
                }
            }
        } catch (_: Exception) {
            "OPERATIONAL"
        }
    }

    private fun parseInstatusStatus(jsonStr: String): String {
        return try {
            val element = jsonParser.parseToJsonElement(jsonStr).jsonObject
            val page = element["page"]?.jsonObject
            val status = (page?.get("status")?.jsonPrimitive?.contentOrNull
                ?: element["status"]?.jsonPrimitive?.contentOrNull ?: "").uppercase()
            when {
                status.contains("UP") || status.contains("OPERATIONAL") -> "OPERATIONAL"
                status.contains("DEGRADED") || status.contains("PARTIAL") -> "DEGRADED"
                status.contains("OUTAGE") || status.contains("MAJOR") -> "OUTAGE"
                else -> "OPERATIONAL"
            }
        } catch (_: Exception) {
            "OPERATIONAL"
        }
    }

    private fun parseUptimeRobotStatus(jsonStr: String): String {
        return try {
            val element = jsonParser.parseToJsonElement(jsonStr).jsonObject
            val stat = element["stat"]?.jsonPrimitive?.contentOrNull?.uppercase() ?: ""
            if (stat != "OK") return "DEGRADED"

            val monitors = element["monitors"]?.jsonArray ?: return "OPERATIONAL"
            var hasDown = false
            for (m in monitors) {
                val mStatus = m.jsonObject["status"]?.jsonPrimitive?.intOrNull ?: 2
                if (mStatus == 8 || mStatus == 9) { // 8: seems down, 9: down
                    hasDown = true
                    break
                }
            }
            if (hasDown) "OUTAGE" else "OPERATIONAL"
        } catch (_: Exception) {
            "OPERATIONAL"
        }
    }

    private fun parseUptimeKumaStatus(jsonStr: String): String {
        return try {
            val element = jsonParser.parseToJsonElement(jsonStr).jsonObject
            val incident = element["incident"]
            if (incident != null && incident !is JsonNull) return "DEGRADED"

            val heartbeatList = element["heartbeatList"]?.jsonObject
            if (heartbeatList != null) {
                for ((_, beatsElement) in heartbeatList) {
                    val beats = beatsElement.jsonArray
                    if (beats.isNotEmpty()) {
                        val lastBeat = beats.last().jsonObject
                        val status = lastBeat["status"]?.jsonPrimitive?.intOrNull ?: 1
                        if (status == 0) return "OUTAGE" // 0: DOWN
                    }
                }
            }
            "OPERATIONAL"
        } catch (_: Exception) {
            "OPERATIONAL"
        }
    }
}
