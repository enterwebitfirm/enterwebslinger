package `in`.enterweb.slinger.feature.defend.engine

import `in`.enterweb.slinger.core.security.CredentialVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class CloudControllerPlatform(val displayName: String, val apiEndpointExample: String) {
    CISCO_MERAKI("Cisco Meraki Dashboard", "https://api.meraki.com/api/v1"),
    CATALYST_CENTER("Cisco Catalyst Center (DNA-C)", "https://catalyst.local/dna/intent/api/v1"),
    FORTIMANAGER("Fortinet FortiManager", "https://fortimanager.corp.in/jsonrpc"),
    PANORAMA("Palo Alto Panorama", "https://panorama.corp.in/restapi/v10.2"),
    ARUBA_CENTRAL("HPE Aruba Central / ClearPass", "https://apigw.central.arubanetworks.com"),
    JUNIPER_MIST("Juniper Mist AI", "https://api.mist.com/api/v1"),
    ARISTA_CLOUDVISION("Arista CloudVision eAPI", "https://cvp.corp.in/api/v3"),
    UNIFI_NETWORK("Ubiquiti UniFi / UISP", "https://unifi.local:8443/proxy/network/api"),
    SOPHOS_CENTRAL("Sophos Central", "https://api.central.sophos.com/endpoint/v1")
}

data class CloudControllerStatus(
    val platform: CloudControllerPlatform,
    val endpointUrl: String,
    val isConnected: Boolean,
    val managedDevicesCount: Int,
    val firewallPoliciesCount: Int,
    val activeAlertsCount: Int,
    val syncStatus: String,
    val lastSyncTime: String,
    val httpLatencyMs: Long,
    val errorMessage: String? = null
)

@Singleton
class CloudControllerEngine @Inject constructor(
    private val credentialVault: CredentialVault
) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun queryControllerStatus(
        platform: CloudControllerPlatform,
        customEndpoint: String? = null,
        apiToken: String? = null
    ): CloudControllerStatus = withContext(Dispatchers.IO) {
        val endpoint = customEndpoint?.ifBlank { null } ?: platform.apiEndpointExample
        val startNs = System.nanoTime()

        if (apiToken.isNullOrBlank()) {
            return@withContext CloudControllerStatus(
                platform = platform,
                endpointUrl = endpoint,
                isConnected = false,
                managedDevicesCount = 0,
                firewallPoliciesCount = 0,
                activeAlertsCount = 0,
                syncStatus = "NOT_CONFIGURED",
                lastSyncTime = "Never",
                httpLatencyMs = 0L,
                errorMessage = "API Token / Key not configured in Credential Vault"
            )
        }

        var connected = false
        var managedDevices = 0
        var policies = 0
        var alerts = 0
        var sync = "PENDING_AUTH"
        var errorMsg: String? = null

        try {
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .addHeader("User-Agent", "Enterweb-Slinger-NOC-Connector/1.0")

            when (platform) {
                CloudControllerPlatform.CISCO_MERAKI -> reqBuilder.addHeader("X-Cisco-Meraki-API-Key", apiToken)
                CloudControllerPlatform.JUNIPER_MIST -> reqBuilder.addHeader("Authorization", "Token $apiToken")
                CloudControllerPlatform.UNIFI_NETWORK -> reqBuilder.addHeader("X-API-KEY", apiToken)
                else -> reqBuilder.addHeader("Authorization", "Bearer $apiToken")
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val code = resp.code
                val bodyStr = resp.body?.string().orEmpty()
                connected = code in 200..299

                when (code) {
                    in 200..299 -> {
                        sync = "SYNCD_HEALTHY"
                        // Parse JSON response if available
                        try {
                            if (bodyStr.trim().startsWith("[")) {
                                val arr = JSONArray(bodyStr)
                                managedDevices = arr.length()
                            } else if (bodyStr.trim().startsWith("{")) {
                                val obj = JSONObject(bodyStr)
                                managedDevices = obj.optJSONArray("devices")?.length()
                                    ?: obj.optJSONArray("data")?.length()
                                    ?: obj.optInt("totalDevices", 0)
                                policies = obj.optJSONArray("policies")?.length()
                                    ?: obj.optInt("totalPolicies", 0)
                                alerts = obj.optJSONArray("alerts")?.length()
                                    ?: obj.optInt("totalAlerts", 0)
                            }
                        } catch (_: Exception) {}
                    }
                    401 -> {
                        sync = "AUTH_FAILED"
                        errorMsg = "HTTP 401 Unauthorized: Invalid API Token or Key"
                    }
                    403 -> {
                        sync = "FORBIDDEN"
                        errorMsg = "HTTP 403 Forbidden: Insufficient permissions for API endpoint"
                    }
                    404 -> {
                        sync = "ENDPOINT_NOT_FOUND"
                        errorMsg = "HTTP 404 Not Found: Check controller Base URL path"
                    }
                    else -> {
                        sync = "HTTP_$code"
                        errorMsg = "HTTP $code: ${resp.message}"
                    }
                }
            }
        } catch (e: Exception) {
            sync = "OFFLINE"
            errorMsg = "Connection failed: ${e.message ?: e.javaClass.simpleName}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000

        CloudControllerStatus(
            platform = platform,
            endpointUrl = endpoint,
            isConnected = connected,
            managedDevicesCount = managedDevices,
            firewallPoliciesCount = policies,
            activeAlertsCount = alerts,
            syncStatus = sync,
            lastSyncTime = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date()),
            httpLatencyMs = elapsedMs,
            errorMessage = errorMsg
        )
    }

    suspend fun listAllControllerStatuses(): List<CloudControllerStatus> = withContext(Dispatchers.IO) {
        coroutineScope {
            val jobs = CloudControllerPlatform.entries.map { platform ->
                async {
                    val token = credentialVault.getSecret("CONTROLLER_${platform.name}")
                    val customUrl = credentialVault.getSecret("CONTROLLER_${platform.name}_URL")
                    queryControllerStatus(platform, customUrl, token)
                }
            }
            jobs.awaitAll()
        }
    }
}
