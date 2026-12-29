package `in`.enterweb.slinger.core.network.firewall.adapter

import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.security.errors.SlingerHttpException
import `in`.enterweb.slinger.core.security.logging.SlingerLogger
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared HTTP validation and defensive parsing helper for multi-vendor firewall & router adapters.
 * Distinctly surfaces HTTP 401/403/429/5xx codes and logs malformed payloads without crashing.
 */
object FirewallHttpHelper {

    fun validateResponse(
        response: Response,
        vendor: FirewallVendor,
        host: String,
        operation: String = "poll"
    ): String {
        val body = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
        if (response.isSuccessful) return body

        val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
        val detail = when (response.code) {
            401 -> "Unauthorized (invalid API key or password)"
            403 -> "Forbidden (insufficient role or API ACL)"
            429 -> "Rate limit exceeded"
            in 500..599 -> "Server error during $operation"
            else -> body.take(140).ifBlank { response.message }
        }

        val err = SlingerHttpException(
            statusCode = response.code,
            vendor = vendor.displayName,
            host = host,
            detail = detail,
            retryAfterSeconds = retryAfter
        )
        SlingerLogger.w(
            hub = "PULSE",
            module = vendor.name,
            message = "HTTP ${response.code} on $host during $operation: $detail",
            protocol = "HTTPS",
            errorCode = "ERR_HTTP_${response.code}"
        )
        throw err
    }

    fun parseJsonObjectSafely(
        raw: String,
        vendor: FirewallVendor,
        context: String
    ): JSONObject? {
        if (raw.isBlank()) return null
        return try {
            JSONObject(raw)
        } catch (e: Exception) {
            SlingerLogger.w(
                hub = "PULSE",
                module = vendor.name,
                message = "Malformed JSON object in $context: ${e.message}",
                protocol = "JSON",
                errorCode = "ERR_MALFORMED_JSON"
            )
            null
        }
    }

    fun parseJsonArrayOrFirstSafely(
        raw: String,
        vendor: FirewallVendor,
        context: String
    ): JSONObject? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                if (arr.length() > 0) arr.optJSONObject(0) else null
            } else {
                JSONObject(trimmed)
            }
        } catch (e: Exception) {
            SlingerLogger.w(
                hub = "PULSE",
                module = vendor.name,
                message = "Malformed JSON payload in $context: ${e.message}",
                protocol = "JSON",
                errorCode = "ERR_MALFORMED_JSON"
            )
            null
        }
    }

    fun logParseWarning(vendor: FirewallVendor, context: String, error: Throwable) {
        SlingerLogger.w(
            hub = "PULSE",
            module = vendor.name,
            message = "Partial/malformed response in $context: ${error.javaClass.simpleName} - ${error.message}",
            protocol = "PARSER",
            errorCode = "ERR_MALFORMED_PAYLOAD"
        )
    }
}
