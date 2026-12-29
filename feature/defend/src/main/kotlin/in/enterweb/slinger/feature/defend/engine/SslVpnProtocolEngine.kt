package `in`.enterweb.slinger.feature.defend.engine

import `in`.enterweb.slinger.core.network.vpn.VpnStateTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

data class SslVpnAuthSession(
    val vendorDialect: String,
    val portalUrl: String,
    val sessionToken: String,
    val assignedVirtualIp: String,
    val dnsServers: List<String>,
    val mtu: Int,
    val isAuthenticated: Boolean,
    val statusLog: String,
    val pinnedCertRequired: Boolean = false,
    val certSubject: String? = null,
    val certIssuer: String? = null,
    val certFingerprintSha256: String? = null,
    val mfaRequired: Boolean = false
)

@Singleton
class SslVpnProtocolEngine @Inject constructor(
    @Suppress("unused") private val vpnStateTracker: VpnStateTracker
) {

    private val pinnedCertificates = ConcurrentHashMap<String, String>()

    fun pinCertificate(portalHost: String, sha256Fingerprint: String) {
        val hostOnly = portalHost.substringAfter("://").substringBefore(":").substringBefore("/")
        pinnedCertificates[hostOnly.lowercase()] = sha256Fingerprint.lowercase()
    }

    fun isCertificatePinned(portalHost: String, sha256Fingerprint: String): Boolean {
        val hostOnly = portalHost.substringAfter("://").substringBefore(":").substringBefore("/")
        val pinned = pinnedCertificates[hostOnly.lowercase()] ?: return false
        return pinned.equals(sha256Fingerprint.lowercase(), ignoreCase = true)
    }

    suspend fun authenticatePortal(
        portalUrl: String,
        vendorDialect: String, // Auto, AnyConnect, FortiGate, Sophos, GlobalProtect
        groupRealm: String?,
        username: String,
        passwordVaultSecret: String,
        otpToken: String? = null
    ): SslVpnAuthSession = withContext(Dispatchers.IO) {
        val logBuilder = StringBuilder()
        logBuilder.appendLine("[SSL VPN] Initiating authentication sequence...")
        logBuilder.appendLine("[SSL VPN] Portal: $portalUrl | Dialect: $vendorDialect | User: $username")

        var token = ""
        val virtualIp = "10.254.0.2"
        val dnsList = listOf("1.1.1.1", "8.8.8.8")
        val mtu = 1400
        var isAuth = false
        var detectedSubject: String? = null
        var detectedIssuer: String? = null
        var detectedFingerprint: String? = null
        var mfaNeeded = false

        val parsedUrl = try {
            URL(portalUrl)
        } catch (e: Exception) {
            logBuilder.appendLine("[SSL VPN Error] Invalid portal URL: ${e.message}")
            return@withContext SslVpnAuthSession(
                vendorDialect = vendorDialect,
                portalUrl = portalUrl,
                sessionToken = "",
                assignedVirtualIp = virtualIp,
                dnsServers = dnsList,
                mtu = mtu,
                isAuthenticated = false,
                statusLog = logBuilder.toString()
            )
        }

        val hostOnly = parsedUrl.host
        val port = if (parsedUrl.port > 0) parsedUrl.port else 443

        try {
            // 1. Pre-flight TLS inspection BEFORE transmitting any credentials
            val preflight = inspectPeerCertificate(hostOnly, port)
            detectedSubject = preflight.subject
            detectedIssuer = preflight.issuer
            detectedFingerprint = preflight.sha256Fingerprint

            if (!preflight.caTrusted) {
                val fp = preflight.sha256Fingerprint
                if (fp == null || !isCertificatePinned(hostOnly, fp)) {
                    logBuilder.appendLine(
                        "[SSL VPN Certificate] Untrusted TLS certificate ($fp). " +
                            "Credentials withheld until user explicitly pins certificate."
                    )
                    return@withContext SslVpnAuthSession(
                        vendorDialect = vendorDialect,
                        portalUrl = portalUrl,
                        sessionToken = "",
                        assignedVirtualIp = virtualIp,
                        dnsServers = dnsList,
                        mtu = mtu,
                        isAuthenticated = false,
                        statusLog = logBuilder.toString(),
                        pinnedCertRequired = true,
                        certSubject = detectedSubject,
                        certIssuer = detectedIssuer,
                        certFingerprintSha256 = detectedFingerprint,
                        mfaRequired = false
                    )
                }
            }

            // 2. Build strict OkHttpClient using system CA store OR pinned leaf certificate
            val client = buildStrictOrPinnedClient(hostOnly, preflight.caTrusted)

            when (vendorDialect.lowercase()) {
                "fortigate", "fortissl" -> {
                    logBuilder.appendLine("[FortiSSL] Executing POST /remote/login")
                    val formBody = okhttp3.FormBody.Builder()
                        .add("username", username)
                        .add("credential", passwordVaultSecret)
                        .apply { if (!otpToken.isNullOrBlank()) add("magic", otpToken) }
                        .build()
                    val request = Request.Builder()
                        .url("${portalUrl.trimEnd('/')}/remote/login")
                        .post(formBody)
                        .build()

                    client.newCall(request).execute().use { response ->
                        val respBody = response.body?.string().orEmpty()
                        val svpnCookie = response.headers("Set-Cookie").firstOrNull { it.contains("SVPNCOOKIE") }
                        if ((response.isSuccessful || response.code == 302) && svpnCookie != null) {
                            token = svpnCookie
                            isAuth = true
                            logBuilder.appendLine("[FortiSSL] Authentication Successful. SVPNCOOKIE acquired (note: no data-plane tunnel active).")
                        } else if (response.code == 401 || respBody.contains("magic", ignoreCase = true)) {
                            mfaNeeded = true
                            logBuilder.appendLine("[FortiSSL] Gateway requested 2FA/MFA token challenge.")
                        } else {
                            logBuilder.appendLine("[FortiSSL] Authentication failed or no SVPNCOOKIE issued (HTTP ${response.code}).")
                        }
                    }
                }
                "globalprotect", "paloalto" -> {
                    logBuilder.appendLine("[GlobalProtect] Executing SSL pre-login & auth request")
                    val formBody = okhttp3.FormBody.Builder()
                        .add("user", username)
                        .add("passwd", passwordVaultSecret)
                        .build()
                    val request = Request.Builder()
                        .url("${portalUrl.trimEnd('/')}/global-protect/login.esp")
                        .post(formBody)
                        .build()

                    client.newCall(request).execute().use { response ->
                        val respBody = response.body?.string().orEmpty()
                        val authCookie = response.headers("Set-Cookie").firstOrNull {
                            it.contains("PHPSESSID", true) || it.contains("gp", true)
                        }
                        if (response.isSuccessful && authCookie != null && !respBody.contains("Login failed", ignoreCase = true)) {
                            token = authCookie
                            isAuth = true
                            logBuilder.appendLine("[GlobalProtect] Portal session cookie acquired (note: no data-plane tunnel active).")
                        } else {
                            logBuilder.appendLine("[GlobalProtect] Login did not return a valid session token (HTTP ${response.code}).")
                        }
                    }
                }
                else -> {
                    logBuilder.appendLine("[AnyConnect/CSTP] Handshaking CSTP XML Auth")
                    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                    val groupAttr = if (!groupRealm.isNullOrBlank()) "<group-select>${esc(groupRealm)}</group-select>" else ""
                    val xmlBody = if (otpToken != null) {
                        "<config-auth client=\"vpn\" type=\"auth-reply\">$groupAttr<auth><username>${esc(username)}</username><password>${esc(passwordVaultSecret)}</password><second-password>${esc(otpToken)}</second-password></auth></config-auth>"
                    } else {
                        "<config-auth client=\"vpn\" type=\"auth-reply\">$groupAttr<auth><username>${esc(username)}</username><password>${esc(passwordVaultSecret)}</password></auth></config-auth>"
                    }
                    val request = Request.Builder()
                        .url(portalUrl)
                        .addHeader("X-CSTP-Version", "1")
                        .addHeader("X-CSTP-User-Agent", "AnyConnect Windows 4.10.05095")
                        .post(xmlBody.toRequestBody("application/xml".toMediaType()))
                        .build()

                    client.newCall(request).execute().use { response ->
                        val respBody = response.body?.string().orEmpty()
                        if (respBody.contains("auth-challenge", ignoreCase = true) || respBody.contains("second_password", ignoreCase = true)) {
                            mfaNeeded = true
                            logBuilder.appendLine("[AnyConnect/CSTP] Server requested Second-Password / MFA Token.")
                        } else {
                            val realToken = response.header("X-CSTP-Session-Token")
                                ?: response.headers("Set-Cookie").firstOrNull { it.contains("webvpn=", ignoreCase = true) }
                            if (response.code in 200..302 && !realToken.isNullOrBlank()) {
                                token = realToken
                                isAuth = true
                                logBuilder.appendLine("[AnyConnect/CSTP] Session token received (HTTP ${response.code}).")
                            } else {
                                logBuilder.appendLine("[AnyConnect/CSTP] No session token received (HTTP ${response.code}).")
                            }
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logBuilder.appendLine("[SSL VPN Error] ${e.javaClass.simpleName}: ${e.message}")
        }

        SslVpnAuthSession(
            vendorDialect = vendorDialect,
            portalUrl = portalUrl,
            sessionToken = token,
            assignedVirtualIp = virtualIp,
            dnsServers = dnsList,
            mtu = mtu,
            isAuthenticated = isAuth,
            statusLog = logBuilder.toString(),
            pinnedCertRequired = false,
            certSubject = detectedSubject,
            certIssuer = detectedIssuer,
            certFingerprintSha256 = detectedFingerprint,
            mfaRequired = mfaNeeded
        )
    }

    private data class CertPreflightResult(
        val caTrusted: Boolean,
        val subject: String?,
        val issuer: String?,
        val sha256Fingerprint: String?
    )

    @android.annotation.SuppressLint("CustomX509TrustManager")
    private fun inspectPeerCertificate(host: String, port: Int): CertPreflightResult {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        val defaultTm = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()

        var leafCert: X509Certificate? = null
        var caTrusted = false

        val capturingTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                defaultTm.checkClientTrusted(chain, authType)
            }
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                if (chain.isNullOrEmpty()) throw CertificateException("Empty certificate chain")
                leafCert = chain[0]
                caTrusted = try {
                    defaultTm.checkServerTrusted(chain, authType)
                    true
                } catch (_: CertificateException) {
                    false
                }
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(capturingTm), SecureRandom())
        }
        Socket().use { rawSocket ->
            rawSocket.connect(InetSocketAddress(host, port), 5_000)
            rawSocket.soTimeout = 5_000
            (sslContext.socketFactory.createSocket(rawSocket, host, port, true) as SSLSocket).use { socket ->
                socket.soTimeout = 5_000
                socket.startHandshake()
                if (caTrusted) {
                    caTrusted = HttpsURLConnection.getDefaultHostnameVerifier().verify(host, socket.session)
                }
            }
        }

        val cert = leafCert
        val fp = cert?.let { computeSha256(it) }
        return CertPreflightResult(
            caTrusted = caTrusted,
            subject = cert?.subjectX500Principal?.name,
            issuer = cert?.issuerX500Principal?.name,
            sha256Fingerprint = fp
        )
    }

    @android.annotation.SuppressLint("CustomX509TrustManager")
    private fun buildStrictOrPinnedClient(host: String, useSystemCa: Boolean): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)

        if (useSystemCa) {
            return builder.build()
        }

        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        val defaultTm = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()

        val pinnedTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                defaultTm.checkClientTrusted(chain, authType)
            }
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                if (chain.isNullOrEmpty()) throw CertificateException("Empty server certificate chain")
                val fp = computeSha256(chain[0])
                if (!isCertificatePinned(host, fp)) {
                    throw SSLPeerUnverifiedException("Server certificate $fp is not pinned for $host")
                }
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(pinnedTm), SecureRandom())
        }

        return builder
            .sslSocketFactory(sslContext.socketFactory, pinnedTm)
            .hostnameVerifier { hostname, session ->
                if (HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)) {
                    true
                } else {
                    val cert = session.peerCertificates.firstOrNull() as? X509Certificate ?: return@hostnameVerifier false
                    isCertificatePinned(host, computeSha256(cert))
                }
            }
            .build()
    }

    private fun computeSha256(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
