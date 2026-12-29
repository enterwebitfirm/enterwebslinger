package `in`.enterweb.slinger.core.network.tls

import `in`.enterweb.slinger.core.data.local.PinnedCertificateDao
import `in`.enterweb.slinger.core.data.local.PinnedCertificateEntity
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class UntrustedCertificateException(
    val hostPort: String,
    val sha256Fingerprint: String,
    val commonName: String,
    val issuer: String,
    cause: Throwable
) : CertificateException("Untrusted certificate for $hostPort [SHA-256: $sha256Fingerprint, CN: $commonName]", cause)

@android.annotation.SuppressLint("CustomX509TrustManager")
class PinnedCertTrustManager(
    private val hostPort: String,
    private val pinnedCertificateDao: PinnedCertificateDao?
) : X509TrustManager {

    private val defaultTrustManager: X509TrustManager

    init {
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        tmf.init(null as KeyStore?)
        defaultTrustManager = tmf.trustManagers.first { it is X509TrustManager } as X509TrustManager
    }

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        defaultTrustManager.checkClientTrusted(chain, authType)
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        if (chain.isNullOrEmpty()) {
            throw CertificateException("Empty server certificate chain for $hostPort")
        }

        try {
            // First check standard Android CA trust store
            defaultTrustManager.checkServerTrusted(chain, authType)
        } catch (e: CertificateException) {
            // If standard CA check fails, check if this host's leaf cert is pinned in Room
            val leafCert = chain[0]
            // Always reject expired/not-yet-valid pinned certificates
            leafCert.checkValidity()
            val actualFp = computeSha256Fingerprint(leafCert)
            val cn = extractCommonName(leafCert)
            val issuer = leafCert.issuerX500Principal.name

            val isPinned = runBlocking {
                val entity = pinnedCertificateDao?.getByHostPort(hostPort)
                entity != null && entity.certSha256Fingerprint.equals(actualFp, ignoreCase = true)
            }

            if (!isPinned) {
                throw UntrustedCertificateException(
                    hostPort = hostPort,
                    sha256Fingerprint = actualFp,
                    commonName = cn,
                    issuer = issuer,
                    cause = e
                )
            }
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTrustManager.acceptedIssuers

    companion object {
        fun computeSha256Fingerprint(cert: X509Certificate): String {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(cert.encoded)
            return digest.joinToString(":") { "%02X".format(it) }
        }

        fun extractCommonName(cert: X509Certificate): String {
            val dn = cert.subjectX500Principal.name
            val tokens = dn.split(",")
            for (token in tokens) {
                val trimmed = token.trim()
                if (trimmed.startsWith("CN=", ignoreCase = true)) {
                    return trimmed.substring(3)
                }
            }
            return dn
        }
    }
}

@Singleton
class SecureClientFactory @Inject constructor(
    private val pinnedCertificateDao: PinnedCertificateDao
) {
    private val sharedBaseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Builds an OkHttpClient configured with host-specific certificate pinning,
     * maintaining strict TLS verification while enabling user-approved self-signed certs.
     */
    fun createPinnedHttpClient(host: String, port: Int = 443): OkHttpClient {
        val hostPort = "$host:$port"
        val trustManager = PinnedCertTrustManager(hostPort, pinnedCertificateDao)
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf(trustManager), null)

        return sharedBaseClient.newBuilder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .hostnameVerifier { hostname, session ->
                if (javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)) {
                    true
                } else {
                    try {
                        val peerCerts = session.peerCertificates
                        if (peerCerts.isNotEmpty() && peerCerts[0] is X509Certificate) {
                            val leaf = peerCerts[0] as X509Certificate
                            leaf.checkValidity()
                            val actualFp = PinnedCertTrustManager.computeSha256Fingerprint(leaf)
                            runBlocking {
                                val pinned = pinnedCertificateDao.getByHostPort(hostPort)
                                pinned != null && pinned.certSha256Fingerprint.equals(actualFp, ignoreCase = true)
                            }
                        } else {
                            false
                        }
                    } catch (_: Exception) {
                        false
                    }
                }
            }
            .build()
    }

    suspend fun pinCertificate(
        host: String,
        port: Int = 443,
        sha256Fingerprint: String,
        commonName: String,
        issuer: String
    ) {
        val hostPort = "$host:$port"
        pinnedCertificateDao.insertOrUpdate(
            PinnedCertificateEntity(
                hostPort = hostPort,
                certSha256Fingerprint = sha256Fingerprint,
                commonName = commonName,
                issuer = issuer,
                pinnedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun unpinCertificate(host: String, port: Int = 443) {
        val hostPort = "$host:$port"
        pinnedCertificateDao.deleteByHostPort(hostPort)
    }
}
