package `in`.enterweb.slinger.feature.probe.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URL
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class TlsCertificateInfo(
    val subjectDn: String,
    val issuerDn: String,
    val notBefore: String,
    val notAfter: String,
    val isExpired: Boolean,
    val signatureAlgorithm: String,
    val subjectAltNames: List<String>
)

data class TlsGradeResult(
    val domain: String,
    val grade: String,
    val tlsVersion: String,
    val cipherSuite: String,
    val isHstsActive: Boolean,
    val hstsMaxAge: Long? = null,
    val isCspActive: Boolean = false,
    val xFrameOptions: String? = null,
    val certificateChain: List<TlsCertificateInfo> = emptyList(),
    val supportedTlsVersions: List<String> = emptyList(),
    val findings: List<String> = emptyList(),
    val isSuccess: Boolean = true,
    val errorMessage: String? = null
)

@Singleton
class TlsGraderEngine @Inject constructor() {

    suspend fun gradeEndpoint(domainOrUrl: String, port: Int = 443): TlsGradeResult = withContext(Dispatchers.IO) {
        val cleanDomain = domainOrUrl.removePrefix("http://").removePrefix("https://").split("/").first().split(":").first()
        val findings = mutableListOf<String>()
        val supportedVersions = mutableListOf<String>()
        val certChain = mutableListOf<TlsCertificateInfo>()

        var negotiatedProtocol = "Unknown"
        var negotiatedCipher = "Unknown"
        var isHsts = false
        var hstsMaxAge: Long? = null
        var isCsp = false
        var xfo: String? = null
        var certExpired = false

        // 1. SSLSocket inspection for Handshake, Ciphers, and Cert Chain
        try {
            (SSLSocketFactory.getDefault().createSocket() as SSLSocket).use { sslSocket ->
                sslSocket.connect(InetSocketAddress(cleanDomain, port), 4000)
                sslSocket.soTimeout = 4000
                sslSocket.startHandshake()

                val session = sslSocket.session
                negotiatedProtocol = session.protocol
                negotiatedCipher = session.cipherSuite

                val peerCerts = session.peerCertificates
                val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val now = Date()

                for (cert in peerCerts) {
                    if (cert is X509Certificate) {
                        val notAfter = cert.notAfter
                        val expired = now.after(notAfter) || now.before(cert.notBefore)
                        if (expired) certExpired = true

                        val sanList = mutableListOf<String>()
                        try {
                            cert.subjectAlternativeNames?.forEach { item ->
                                if (item.size >= 2) {
                                    sanList.add(item[1].toString())
                                }
                            }
                        } catch (_: Exception) {}

                        certChain.add(
                            TlsCertificateInfo(
                                subjectDn = cert.subjectDN.name,
                                issuerDn = cert.issuerDN.name,
                                notBefore = dateFormat.format(cert.notBefore),
                                notAfter = dateFormat.format(notAfter),
                                isExpired = expired,
                                signatureAlgorithm = cert.sigAlgName,
                                subjectAltNames = sanList
                            )
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext TlsGradeResult(
                domain = cleanDomain,
                grade = "F",
                tlsVersion = "Connection Failed",
                cipherSuite = "None",
                isHstsActive = false,
                isSuccess = false,
                errorMessage = "TLS handshake failed: ${e.message}"
            )
        }

        // 2. Probe supported TLS versions
        for (ver in listOf("TLSv1.3", "TLSv1.2", "TLSv1.1", "TLSv1")) {
            try {
                (SSLSocketFactory.getDefault().createSocket() as SSLSocket).use { sock ->
                    sock.connect(InetSocketAddress(cleanDomain, port), 2000)
                    sock.soTimeout = 2000
                    sock.enabledProtocols = arrayOf(ver)
                    sock.startHandshake()
                    supportedVersions.add(ver.replace("TLSv", "TLS "))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Not supported
            }
        }

        // 3. HTTP Security Hardening Headers Probe
        var conn: HttpsURLConnection? = null
        try {
            val url = URL("https://$cleanDomain:$port")
            conn = url.openConnection() as HttpsURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            conn.requestMethod = "HEAD"
            conn.connect()

            val hstsHeader = conn.getHeaderField("Strict-Transport-Security")
            if (!hstsHeader.isNullOrBlank()) {
                isHsts = true
                val maxAgeMatch = Regex("""max-age=(\d+)""").find(hstsHeader)
                hstsMaxAge = maxAgeMatch?.groupValues?.get(1)?.toLongOrNull()
                findings.add("HSTS is active (${hstsHeader.trim()})")
            } else {
                findings.add("Missing Strict-Transport-Security (HSTS) header.")
            }

            val cspHeader = conn.getHeaderField("Content-Security-Policy")
            if (!cspHeader.isNullOrBlank()) {
                isCsp = true
                findings.add("Content-Security-Policy (CSP) is configured.")
            }

            xfo = conn.getHeaderField("X-Frame-Options")
            if (!xfo.isNullOrBlank()) {
                findings.add("X-Frame-Options set to $xfo.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            findings.add("Could not query HTTPS headers.")
        } finally {
            conn?.disconnect()
        }

        // 4. Calculate Letter Grade
        val grade = when {
            certExpired -> {
                findings.add("CRITICAL: Certificate is expired or not yet valid.")
                "F"
            }
            supportedVersions.contains("TLS 1.0") || supportedVersions.contains("TLS 1.1") -> {
                findings.add("WARNING: Legacy TLS 1.0/1.1 accepted by server.")
                "C"
            }
            !isHsts -> {
                findings.add("Notice: HSTS not enforced.")
                "B"
            }
            supportedVersions.contains("TLS 1.3") && isHsts && (hstsMaxAge ?: 0) >= 10886400L && isCsp -> {
                findings.add("Optimal security posture: TLS 1.3, long-lived HSTS, and CSP enabled.")
                "A+"
            }
            isHsts -> "A"
            else -> "B"
        }

        TlsGradeResult(
            domain = cleanDomain,
            grade = grade,
            tlsVersion = negotiatedProtocol.replace("TLSv", "TLS "),
            cipherSuite = negotiatedCipher,
            isHstsActive = isHsts,
            hstsMaxAge = hstsMaxAge,
            isCspActive = isCsp,
            xFrameOptions = xfo,
            certificateChain = certChain,
            supportedTlsVersions = supportedVersions,
            findings = findings,
            isSuccess = true
        )
    }
}
