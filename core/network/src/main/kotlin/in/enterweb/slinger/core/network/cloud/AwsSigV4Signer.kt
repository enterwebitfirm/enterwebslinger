package `in`.enterweb.slinger.core.network.cloud

import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AwsSigV4Signer @Inject constructor() {

    fun signRequest(
        method: String,
        uriString: String,
        headers: Map<String, String>,
        payload: String,
        region: String,
        service: String,
        accessKey: String,
        secretKey: String,
        date: Date = Date()
    ): Map<String, String> {
        val uri = URI(uriString)
        val host = uri.host

        val amzFormat = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val dateStampFormat = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val amzDate = amzFormat.format(date)
        val dateStamp = dateStampFormat.format(date)

        val updatedHeaders = headers.toMutableMap()
        updatedHeaders["host"] = host
        updatedHeaders["x-amz-date"] = amzDate

        val payloadHash = sha256Hex(payload)
        updatedHeaders["x-amz-content-sha256"] = payloadHash

        // Canonical URI
        val canonicalUri = if (uri.path.isNullOrEmpty()) "/" else uri.path

        // Canonical Query String
        val query = uri.query
        val canonicalQuery = if (query.isNullOrEmpty()) "" else {
            query.split('&')
                .map {
                    val parts = it.split('=', limit = 2)
                    val k = URLEncoder.encode(parts[0], "UTF-8")
                    val v = if (parts.size > 1) URLEncoder.encode(parts[1], "UTF-8") else ""
                    "$k=$v"
                }
                .sorted()
                .joinToString("&")
        }

        // Canonical Headers & Signed Headers
        val sortedHeaders = updatedHeaders.mapKeys { it.key.lowercase(Locale.US).trim() }
            .toSortedMap()

        val canonicalHeaders = sortedHeaders.entries.joinToString("") { "${it.key}:${it.value.trim()}\n" }
        val signedHeaders = sortedHeaders.keys.joinToString(";")

        val canonicalRequest = "$method\n$canonicalUri\n$canonicalQuery\n$canonicalHeaders\n$signedHeaders\n$payloadHash"

        // String to sign
        val algorithm = "AWS4-HMAC-SHA256"
        val credentialScope = "$dateStamp/$region/$service/aws4_request"
        val stringToSign = "$algorithm\n$amzDate\n$credentialScope\n${sha256Hex(canonicalRequest)}"

        // Signature
        val signingKey = getSignatureKey(secretKey, dateStamp, region, service)
        val signature = hmacSha256Hex(signingKey, stringToSign)

        val authHeader = "$algorithm Credential=$accessKey/$credentialScope, SignedHeaders=$signedHeaders, Signature=$signature"
        updatedHeaders["Authorization"] = authHeader

        return updatedHeaders
    }

    private fun sha256Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun hmacSha256(key: ByteArray, data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val secretKeySpec = SecretKeySpec(key, "HmacSHA256")
        mac.init(secretKeySpec)
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    private fun hmacSha256Hex(key: ByteArray, data: String): String {
        val bytes = hmacSha256(key, data)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun getSignatureKey(key: String, dateStamp: String, regionName: String, serviceName: String): ByteArray {
        val kSecret = ("AWS4$key").toByteArray(Charsets.UTF_8)
        val kDate = hmacSha256(kSecret, dateStamp)
        val kRegion = hmacSha256(kDate, regionName)
        val kService = hmacSha256(kRegion, serviceName)
        return hmacSha256(kService, "aws4_request")
    }
}
