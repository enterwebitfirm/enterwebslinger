package `in`.enterweb.slinger.core.security.errors

import android.system.ErrnoException
import android.system.OsConstants
import `in`.enterweb.slinger.core.security.PiiRedactor
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import java.io.EOFException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.GeneralSecurityException
import java.security.KeyStoreException
import java.security.UnrecoverableKeyException
import java.security.cert.CertificateException
import javax.crypto.AEADBadTagException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * One-tap recovery actions surfaced in UI error banners and dialogs.
 */
enum class RecoveryAction(val label: String) {
    RETRY("Retry"),
    CHECK_CREDENTIALS("Check Credentials"),
    GRANT_PERMISSION("Grant Permission"),
    VERIFY_CERTIFICATE("Verify Certificate"),
    VIEW_LOGS("View Logs"),
    NONE("Dismiss")
}

/**
 * Centralized typed error taxonomy for Enterweb Slinger.
 * Every caught non-cancellation exception across protocols, storage, and ViewModels
 * maps to one of these subtypes with a non-technical user message, a recovery action,
 * and a redacted technical cause routed to [in.enterweb.slinger.core.security.logging.SlingerLogger].
 */
sealed class SlingerError(
    open val code: String,
    open val userMessage: String,
    open val recoveryAction: RecoveryAction,
    open val technicalCause: String,
    open val protocol: String? = null,
    open val cause: Throwable? = null
) {
    data class NetworkTimeout(
        override val code: String = "ERR_NET_TIMEOUT",
        override val userMessage: String = "The connection timed out. Check reachability and try again.",
        override val recoveryAction: RecoveryAction = RecoveryAction.RETRY,
        override val technicalCause: String,
        override val protocol: String? = null,
        override val cause: Throwable? = null
    ) : SlingerError(code, userMessage, recoveryAction, technicalCause, protocol, cause)

    data class AuthFailure(
        override val code: String = "ERR_AUTH_FAILED",
        override val userMessage: String = "Authentication was rejected. Verify your username, password, or API token.",
        override val recoveryAction: RecoveryAction = RecoveryAction.CHECK_CREDENTIALS,
        override val technicalCause: String,
        override val protocol: String? = null,
        override val cause: Throwable? = null
    ) : SlingerError(code, userMessage, recoveryAction, technicalCause, protocol, cause)

    data class PermissionDenied(
        override val code: String = "ERR_PERM_DENIED",
        override val userMessage: String = "A required device or local network permission is missing.",
        override val recoveryAction: RecoveryAction = RecoveryAction.GRANT_PERMISSION,
        override val technicalCause: String,
        override val protocol: String? = null,
        override val cause: Throwable? = null
    ) : SlingerError(code, userMessage, recoveryAction, technicalCause, protocol, cause)

    data class ProtocolMismatch(
        override val code: String = "ERR_PROTO_MISMATCH",
        override val userMessage: String = "The remote device sent an unexpected response or mismatched security handshake.",
        override val recoveryAction: RecoveryAction = RecoveryAction.VIEW_LOGS,
        override val technicalCause: String,
        override val protocol: String? = null,
        override val cause: Throwable? = null
    ) : SlingerError(code, userMessage, recoveryAction, technicalCause, protocol, cause)

    data class KeystoreFailure(
        override val code: String = "ERR_KEYSTORE",
        override val userMessage: String = "Secure hardware vault operation failed. Unlock the vault or inspect logs.",
        override val recoveryAction: RecoveryAction = RecoveryAction.VIEW_LOGS,
        override val technicalCause: String,
        override val protocol: String? = null,
        override val cause: Throwable? = null
    ) : SlingerError(code, userMessage, recoveryAction, technicalCause, protocol, cause)

    data class UnsupportedDevice(
        override val code: String = "ERR_UNSUPPORTED",
        override val userMessage: String = "This operation is not supported by the current device or build.",
        override val recoveryAction: RecoveryAction = RecoveryAction.VIEW_LOGS,
        override val technicalCause: String,
        override val protocol: String? = null,
        override val cause: Throwable? = null
    ) : SlingerError(code, userMessage, recoveryAction, technicalCause, protocol, cause)

    data class Unknown(
        override val code: String = "ERR_UNKNOWN",
        override val userMessage: String = "Something went wrong while completing this request.",
        override val recoveryAction: RecoveryAction = RecoveryAction.VIEW_LOGS,
        override val technicalCause: String,
        override val protocol: String? = null,
        override val cause: Throwable? = null
    ) : SlingerError(code, userMessage, recoveryAction, technicalCause, protocol, cause)
}

/**
 * Typed HTTP failure thrown by REST/XML API adapters so HTTP 401/403/429/5xx are handled distinctly.
 */
class SlingerHttpException(
    val statusCode: Int,
    val vendor: String,
    val host: String,
    val detail: String = "",
    val retryAfterSeconds: Long? = null
) : IOException(
    buildString {
        append("$vendor HTTP $statusCode on $host")
        if (retryAfterSeconds != null) append(" (Retry-After: ${retryAfterSeconds}s)")
        if (detail.isNotBlank()) append(": ${PiiRedactor.redact(detail).take(160)}")
    }
)

/**
 * Typed SSH host-key mismatch exception enabling explicit operator confirmation instead of opaque failures.
 */
class SshHostKeyMismatchException(
    val host: String,
    val port: Int,
    val expectedFingerprint: String,
    val actualFingerprint: String
) : IOException("SSH host key mismatch for $host:$port (expected=$expectedFingerprint, actual=$actualFingerprint)")

object SlingerErrorMapper {

    /**
     * Maps any caught [Throwable] to a [SlingerError].
     * Always rethrows [CancellationException] to preserve structured coroutine cancellation.
     */
    fun fromThrowable(
        throwable: Throwable,
        protocol: String? = null,
        operation: String? = null
    ): SlingerError {
        if (throwable is CancellationException) {
            throw throwable
        }

        val prefix = if (!operation.isNullOrBlank()) "$operation: " else ""
        val rawCause = buildString {
            append(prefix)
            append(throwable.javaClass.simpleName)
            val msg = throwable.message
            if (!msg.isNullOrBlank()) {
                append(" - ")
                append(msg)
            }
        }
        val safeCause = PiiRedactor.redact(rawCause).take(512)

        // Check causal chain for specific high-priority errors
        val chain = generateSequence(throwable) { it.cause }.take(8).toList()

        chain.firstOrNull { it is SlingerHttpException }?.let { err ->
            val http = err as SlingerHttpException
            return fromHttpStatus(
                statusCode = http.statusCode,
                vendor = http.vendor,
                host = http.host,
                detail = http.detail,
                retryAfterSeconds = http.retryAfterSeconds,
                protocol = protocol ?: http.vendor,
                cause = http
            )
        }

        chain.firstOrNull { it is SshHostKeyMismatchException }?.let { err ->
            val mismatch = err as SshHostKeyMismatchException
            return SlingerError.ProtocolMismatch(
                code = "ERR_SSH_HOST_KEY_MISMATCH",
                userMessage = "Security warning: SSH host key for ${mismatch.host}:${mismatch.port} changed. Confirm fingerprint before trusting.",
                recoveryAction = RecoveryAction.VERIFY_CERTIFICATE,
                technicalCause = safeCause,
                protocol = protocol ?: "SSH",
                cause = mismatch
            )
        }

        chain.firstOrNull { it is ErrnoException }?.let { err ->
            val errno = (err as ErrnoException).errno
            if (errno == OsConstants.EPERM || errno == OsConstants.EACCES) {
                return SlingerError.PermissionDenied(
                    code = "ERR_LOCAL_NET_EPERM",
                    userMessage = "Local network access was blocked by Android. Grant Local Network permission in Settings and retry.",
                    recoveryAction = RecoveryAction.GRANT_PERMISSION,
                    technicalCause = safeCause,
                    protocol = protocol,
                    cause = throwable
                )
            }
        }

        if (chain.any { it is SecurityException }) {
            return SlingerError.PermissionDenied(
                code = "ERR_SECURITY_PERMISSION",
                userMessage = "Permission denied for this network or device operation. Grant required permissions and retry.",
                recoveryAction = RecoveryAction.GRANT_PERMISSION,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        if (chain.any {
                it is KeyStoreException ||
                    it is UnrecoverableKeyException ||
                    it is AEADBadTagException
            } || (chain.any { it is GeneralSecurityException } && chain.none { it is CertificateException || it is SSLException })
        ) {
            return SlingerError.KeystoreFailure(
                code = "ERR_KEYSTORE_FAILURE",
                userMessage = "Could not access encrypted credentials in the Android Keystore. Re-unlock the vault or check logs.",
                recoveryAction = RecoveryAction.VIEW_LOGS,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        if (chain.any { it is SocketTimeoutException || it is InterruptedIOException }) {
            return SlingerError.NetworkTimeout(
                code = "ERR_SOCKET_TIMEOUT",
                userMessage = "The host did not respond in time. Verify connectivity, firewall rules, or VPN routing.",
                recoveryAction = RecoveryAction.RETRY,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        if (chain.any { it is ConnectException || it is NoRouteToHostException || it is UnknownHostException }) {
            val isDns = chain.any { it is UnknownHostException }
            return SlingerError.NetworkTimeout(
                code = if (isDns) "ERR_DNS_RESOLUTION" else "ERR_HOST_UNREACHABLE",
                userMessage = if (isDns) {
                    "Could not resolve hostname. Check DNS settings or server address."
                } else {
                    "Could not reach the remote host. Verify the IP, port, and network route."
                },
                recoveryAction = RecoveryAction.RETRY,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        if (chain.any { it is SSLPeerUnverifiedException || it is CertificateException }) {
            return SlingerError.ProtocolMismatch(
                code = "ERR_TLS_CERT_UNTRUSTED",
                userMessage = "The server TLS certificate is untrusted or mismatched. Inspect and pin the certificate if expected.",
                recoveryAction = RecoveryAction.VERIFY_CERTIFICATE,
                technicalCause = safeCause,
                protocol = protocol ?: "TLS",
                cause = throwable
            )
        }

        if (chain.any { it is SSLHandshakeException || it is SSLException }) {
            return SlingerError.ProtocolMismatch(
                code = "ERR_TLS_HANDSHAKE",
                userMessage = "Secure TLS negotiation failed. Check server TLS version, cipher compatibility, or proxy settings.",
                recoveryAction = RecoveryAction.VIEW_LOGS,
                technicalCause = safeCause,
                protocol = protocol ?: "TLS",
                cause = throwable
            )
        }

        if (chain.any { it is EOFException || it is SocketException }) {
            val msgLower = throwable.message?.lowercase().orEmpty()
            val isBrokenPipe = msgLower.contains("broken pipe") || msgLower.contains("reset") || chain.any { it is EOFException }
            return if (isBrokenPipe) {
                SlingerError.ProtocolMismatch(
                    code = "ERR_CONNECTION_DROPPED",
                    userMessage = "The connection was closed unexpectedly by the remote host. Reconnect to resume.",
                    recoveryAction = RecoveryAction.RETRY,
                    technicalCause = safeCause,
                    protocol = protocol,
                    cause = throwable
                )
            } else {
                SlingerError.NetworkTimeout(
                    code = "ERR_SOCKET_IO",
                    userMessage = "Network socket interrupted. Check your connection and retry.",
                    recoveryAction = RecoveryAction.RETRY,
                    technicalCause = safeCause,
                    protocol = protocol,
                    cause = throwable
                )
            }
        }

        if (chain.any { it is JSONException }) {
            return SlingerError.ProtocolMismatch(
                code = "ERR_MALFORMED_PAYLOAD",
                userMessage = "Received an unexpected or partial response format from the device.",
                recoveryAction = RecoveryAction.VIEW_LOGS,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        if (chain.any { it is UnsupportedOperationException }) {
            return SlingerError.UnsupportedDevice(
                code = "ERR_UNSUPPORTED_OP",
                userMessage = throwable.message?.take(140)?.let { PiiRedactor.redact(it) }
                    ?: "This feature is not supported on this device or appliance.",
                recoveryAction = RecoveryAction.VIEW_LOGS,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        val lowerMsg = rawCause.lowercase()
        if (lowerMsg.contains("auth") || lowerMsg.contains("401") || lowerMsg.contains("403") || lowerMsg.contains("invalid credential") || lowerMsg.contains("permission denied")) {
            return SlingerError.AuthFailure(
                code = "ERR_AUTH_REJECTED",
                userMessage = "Authentication failed. Check your saved credentials or API token.",
                recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        if (lowerMsg.contains("timeout") || lowerMsg.contains("timed out")) {
            return SlingerError.NetworkTimeout(
                code = "ERR_TIMEOUT",
                userMessage = "The operation timed out. Check network stability and retry.",
                recoveryAction = RecoveryAction.RETRY,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        if (lowerMsg.contains("host key") || lowerMsg.contains("mismatch") || lowerMsg.contains("parse") || lowerMsg.contains("xml")) {
            return SlingerError.ProtocolMismatch(
                code = "ERR_PROTOCOL_ERROR",
                userMessage = "Protocol error while talking to the target device. Inspect diagnostic logs for details.",
                recoveryAction = RecoveryAction.VIEW_LOGS,
                technicalCause = safeCause,
                protocol = protocol,
                cause = throwable
            )
        }

        return SlingerError.Unknown(
            code = "ERR_UNKNOWN",
            userMessage = "An unexpected error occurred. Inspect diagnostic logs for details.",
            recoveryAction = RecoveryAction.VIEW_LOGS,
            technicalCause = safeCause,
            protocol = protocol,
            cause = throwable
        )
    }

    /**
     * Maps HTTP status codes distinctly (401, 403, 429, 5xx, 408/504, etc.).
     */
    fun fromHttpStatus(
        statusCode: Int,
        vendor: String,
        host: String,
        detail: String = "",
        retryAfterSeconds: Long? = null,
        protocol: String? = vendor,
        cause: Throwable? = null
    ): SlingerError {
        val safeDetail = PiiRedactor.redact(detail).take(200)
        val causeSummary = "$vendor HTTP $statusCode on $host" +
            (if (retryAfterSeconds != null) " retryAfter=${retryAfterSeconds}s" else "") +
            (if (safeDetail.isNotBlank()) " detail=$safeDetail" else "")

        return when (statusCode) {
            401 -> SlingerError.AuthFailure(
                code = "ERR_HTTP_401",
                userMessage = "$vendor rejected credentials on $host (HTTP 401). Update your API token or password.",
                recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                technicalCause = causeSummary,
                protocol = protocol,
                cause = cause
            )
            403 -> SlingerError.AuthFailure(
                code = "ERR_HTTP_403",
                userMessage = "$vendor denied access on $host (HTTP 403). Check account role or API permissions.",
                recoveryAction = RecoveryAction.CHECK_CREDENTIALS,
                technicalCause = causeSummary,
                protocol = protocol,
                cause = cause
            )
            408, 504 -> SlingerError.NetworkTimeout(
                code = "ERR_HTTP_$statusCode",
                userMessage = "$vendor timed out on $host (HTTP $statusCode). Try again shortly.",
                recoveryAction = RecoveryAction.RETRY,
                technicalCause = causeSummary,
                protocol = protocol,
                cause = cause
            )
            429 -> {
                val waitHint = if (retryAfterSeconds != null) " Retry after ${retryAfterSeconds}s." else " Wait a moment before retrying."
                SlingerError.ProtocolMismatch(
                    code = "ERR_HTTP_429",
                    userMessage = "$vendor rate-limited requests on $host (HTTP 429).$waitHint",
                    recoveryAction = RecoveryAction.RETRY,
                    technicalCause = causeSummary,
                    protocol = protocol,
                    cause = cause
                )
            }
            in 500..599 -> SlingerError.ProtocolMismatch(
                code = "ERR_HTTP_$statusCode",
                userMessage = "$vendor returned a server error on $host (HTTP $statusCode). Check appliance health.",
                recoveryAction = RecoveryAction.VIEW_LOGS,
                technicalCause = causeSummary,
                protocol = protocol,
                cause = cause
            )
            else -> SlingerError.ProtocolMismatch(
                code = "ERR_HTTP_$statusCode",
                userMessage = "$vendor returned HTTP $statusCode from $host.",
                recoveryAction = RecoveryAction.VIEW_LOGS,
                technicalCause = causeSummary,
                protocol = protocol,
                cause = cause
            )
        }
    }
}
