package `in`.enterweb.slinger.feature.operate.engine

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import `in`.enterweb.slinger.core.security.WriteGateAction
import `in`.enterweb.slinger.core.security.WriteGateController
import `in`.enterweb.slinger.core.security.WriteGateResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.Charset
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ScannedAssetPayload(
    val rawValue: String,
    val type: String, // ASSET_TAG, IP_ADDRESS, MAC_ADDRESS, SERIAL_NUMBER, URL, UNKNOWN
    val detectedIdentifier: String
)

data class ItsmIncident(
    val incidentId: String,
    val title: String,
    val severity: String,
    val status: String,
    val servicePlatform: String, // Jira, ServiceNow, PagerDuty
    val urgency: String = "High",
    val assignedTo: String? = null,
    val lastUpdated: String = ""
)

@Singleton
class DcimItsmEngine @Inject constructor(
    private val writeGateController: WriteGateController,
    private val okHttpClient: OkHttpClient,
    private val auditLogRepository: AuditLogRepository
) {

    // =========================================================================
    // OPR-17: Asset Scanning (Barcode/QR & NFC NDEF)
    // =========================================================================

    fun parseScannedBarcode(raw: String): ScannedAssetPayload {
        val trimmed = raw.trim()
        val ipRegex = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
        val macRegex = Regex("""^([0-9A-Fa-f]{2}[:-]){5}([0-9A-Fa-f]{2})$""")
        val assetTagRegex = Regex("""^(ASSET|AST|TAG|INV|SRV|SW|RTR)[-_0-9A-Za-z]+$""", RegexOption.IGNORE_CASE)

        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") ->
                ScannedAssetPayload(trimmed, "URL", trimmed)
            ipRegex.matches(trimmed) ->
                ScannedAssetPayload(trimmed, "IP_ADDRESS", trimmed)
            macRegex.matches(trimmed) ->
                ScannedAssetPayload(trimmed, "MAC_ADDRESS", trimmed.replace('-', ':').uppercase())
            assetTagRegex.matches(trimmed) ->
                ScannedAssetPayload(trimmed, "ASSET_TAG", trimmed)
            trimmed.length in 6..20 && trimmed.all { it.isLetterOrDigit() || it == '-' } ->
                ScannedAssetPayload(trimmed, "SERIAL_NUMBER", trimmed)
            else ->
                ScannedAssetPayload(trimmed, "UNKNOWN", trimmed)
        }
    }

    fun readNdefTagPayload(tag: Tag): String? {
        val ndef = Ndef.get(tag) ?: return null
        return try {
            ndef.connect()
            val message = ndef.cachedNdefMessage ?: ndef.ndefMessage
            ndef.close()
            val record = message.records.firstOrNull() ?: return null
            val payload = record.payload
            val statusByte = payload[0].toInt()
            val langLen = statusByte and 0x3F
            val isUtf8 = (statusByte and 0x80) == 0
            val charset = if (isUtf8) Charsets.UTF_8 else Charset.forName("UTF-16")
            String(payload, 1 + langLen, payload.size - 1 - langLen, charset)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun writeNdefTagPayload(tag: Tag, assetPayload: String): Boolean = withContext(Dispatchers.IO) {
        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "nfc-write-${System.currentTimeMillis()}",
                title = "Write NFC Asset Tag",
                targetDescription = "NFC Tag Physical Dispatch",
                proposedDiff = "+ Payload: $assetPayload",
                isHighRisk = false
            )
        )
        if (gateResult !is WriteGateResult.Approved) return@withContext false

        val ndef = Ndef.get(tag) ?: return@withContext false
        try {
            val langBytes = Locale.getDefault().language.toByteArray(Charsets.US_ASCII)
            val textBytes = assetPayload.toByteArray(Charsets.UTF_8)
            val payload = ByteArray(1 + langBytes.size + textBytes.size)
            payload[0] = langBytes.size.toByte()
            System.arraycopy(langBytes, 0, payload, 1, langBytes.size)
            System.arraycopy(textBytes, 0, payload, 1 + langBytes.size, textBytes.size)

            val record = NdefRecord(
                NdefRecord.TNF_WELL_KNOWN,
                NdefRecord.RTD_TEXT,
                ByteArray(0),
                payload
            )
            val message = NdefMessage(arrayOf(record))

            ndef.connect()
            if (!ndef.isWritable || ndef.maxSize < message.byteArrayLength) {
                ndef.close()
                return@withContext false
            }
            ndef.writeNdefMessage(message)
            ndef.close()

            auditLogRepository.recordEvent(
                category = "DCIM_NFC",
                target = "Physical NFC Tag",
                actionSummary = "Wrote NFC NDEF Asset Tag",
                diffOrPayload = assetPayload,
                outcome = "SUCCESS"
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    // =========================================================================
    // OPR-17: ITSM Console (PagerDuty, Jira Service Management, ServiceNow)
    // =========================================================================

    suspend fun getPagerDutyIncidents(
        apiToken: String,
        limit: Int = 25
    ): List<ItsmIncident> = withContext(Dispatchers.IO) {
        val url = "https://api.pagerduty.com/incidents?limit=$limit&statuses[]=triggered&statuses[]=acknowledged"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Token token=$apiToken")
            .header("Accept", "application/vnd.pagerduty+json;version=2")
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            val body = resp.body?.string() ?: ""
            val json = JSONObject(body)
            val incidents = json.optJSONArray("incidents") ?: JSONArray()
            val list = mutableListOf<ItsmIncident>()
            for (i in 0 until incidents.length()) {
                val inc = incidents.getJSONObject(i)
                val id = inc.optString("id", "")
                val title = inc.optString("title", "Incident #$id")
                val status = inc.optString("status", "triggered")
                val urgency = inc.optString("urgency", "high")
                val updated = inc.optString("last_status_change_at", "")

                list.add(
                    ItsmIncident(
                        incidentId = id,
                        title = title,
                        severity = urgency.uppercase(),
                        status = status.uppercase(),
                        servicePlatform = "PagerDuty",
                        urgency = urgency,
                        lastUpdated = updated
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun acknowledgePagerDutyIncident(
        incidentId: String,
        apiToken: String,
        fromEmail: String
    ): Boolean = withContext(Dispatchers.IO) {
        val gateResult = writeGateController.requestConfirmation(
            WriteGateAction(
                actionId = "pagerduty-ack-$incidentId",
                title = "Acknowledge PagerDuty Incident #$incidentId",
                targetDescription = "PagerDuty Incident ID: $incidentId",
                proposedDiff = "- Status: TRIGGERED\n+ Status: ACKNOWLEDGED",
                isHighRisk = true
            )
        )

        if (gateResult !is WriteGateResult.Approved) return@withContext false

        val url = "https://api.pagerduty.com/incidents/$incidentId"
        val payload = JSONObject().put(
            "incident",
            JSONObject()
                .put("type", "incident_reference")
                .put("status", "acknowledged")
        ).toString()

        val req = Request.Builder()
            .url(url)
            .put(payload.toRequestBody("application/json".toMediaType()))
            .header("Authorization", "Token token=$apiToken")
            .header("Accept", "application/vnd.pagerduty+json;version=2")
            .header("From", fromEmail)
            .build()

        val isSuccess = try {
            val resp = okHttpClient.newCall(req).execute()
            resp.isSuccessful
        } catch (_: Exception) {
            false
        }

        auditLogRepository.recordEvent(
            category = "ITSM_PAGERDUTY",
            target = "Incident #$incidentId",
            actionSummary = "Acknowledge Incident",
            diffOrPayload = "Status -> acknowledged",
            outcome = if (isSuccess) "SUCCESS" else "FAILED"
        )

        isSuccess
    }

    suspend fun getJiraIncidents(
        jiraUrl: String,
        username: String,
        apiToken: String
    ): List<ItsmIncident> = withContext(Dispatchers.IO) {
        val auth = okhttp3.Credentials.basic(username, apiToken)
        val jql = "issuetype in ('Incident', 'Service Request') AND statusCategory != Done ORDER BY created DESC"
        val url = "${jiraUrl.trimEnd('/')}/rest/api/3/search?jql=${java.net.URLEncoder.encode(jql, "UTF-8")}&maxResults=25"

        val req = Request.Builder()
            .url(url)
            .header("Authorization", auth)
            .header("Accept", "application/json")
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            val json = JSONObject(resp.body?.string() ?: "{}")
            val issues = json.optJSONArray("issues") ?: JSONArray()
            val list = mutableListOf<ItsmIncident>()
            for (i in 0 until issues.length()) {
                val issue = issues.getJSONObject(i)
                val key = issue.optString("key", "")
                val fields = issue.optJSONObject("fields")
                val summary = fields?.optString("summary", "Jira Issue") ?: "Jira Issue"
                val statusObj = fields?.optJSONObject("status")
                val statusName = statusObj?.optString("name", "Open") ?: "Open"
                val priorityObj = fields?.optJSONObject("priority")
                val priorityName = priorityObj?.optString("name", "Medium") ?: "Medium"

                list.add(
                    ItsmIncident(
                        incidentId = key,
                        title = summary,
                        severity = priorityName.uppercase(),
                        status = statusName.uppercase(),
                        servicePlatform = "Jira SM",
                        urgency = priorityName
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getServiceNowIncidents(
        instanceUrl: String,
        username: String,
        password: String
    ): List<ItsmIncident> = withContext(Dispatchers.IO) {
        val auth = okhttp3.Credentials.basic(username, password)
        val url = "${instanceUrl.trimEnd('/')}/api/now/table/incident?sysparm_query=state!=7^ORDERBYDESCsys_updated_on&sysparm_limit=25"

        val req = Request.Builder()
            .url(url)
            .header("Authorization", auth)
            .header("Accept", "application/json")
            .build()

        try {
            val resp = okHttpClient.newCall(req).execute()
            val json = JSONObject(resp.body?.string() ?: "{}")
            val results = json.optJSONArray("result") ?: JSONArray()
            val list = mutableListOf<ItsmIncident>()
            for (i in 0 until results.length()) {
                val inc = results.getJSONObject(i)
                val num = inc.optString("number", "INC")
                val desc = inc.optString("short_description", "ServiceNow Incident")
                val urgency = inc.optString("urgency", "2")
                val state = inc.optString("state", "1")
                val updated = inc.optString("sys_updated_on", "")

                val stateName = when (state) {
                    "1" -> "NEW"
                    "2" -> "IN_PROGRESS"
                    "3" -> "ON_HOLD"
                    "6" -> "RESOLVED"
                    else -> "ACTIVE"
                }

                list.add(
                    ItsmIncident(
                        incidentId = num,
                        title = desc,
                        severity = if (urgency == "1") "CRITICAL" else "HIGH",
                        status = stateName,
                        servicePlatform = "ServiceNow",
                        urgency = urgency,
                        lastUpdated = updated
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}
