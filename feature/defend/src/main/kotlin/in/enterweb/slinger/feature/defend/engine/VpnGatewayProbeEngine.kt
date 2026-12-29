package `in`.enterweb.slinger.feature.defend.engine

import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class IkeProbeResult(
    val gatewayHost: String,
    val port: Int,
    val ikeVersion: String,
    val responded: Boolean,
    val latencyMs: Long,
    val responderSpiHex: String = "",
    val natTSupported: Boolean = false,
    val detectedVendors: List<String> = emptyList(),
    val rawResponseHex: String,
    val statusMessage: String
)

data class SslVpnPortalProbeResult(
    val gatewayHost: String,
    val port: Int,
    val vendorDetected: String,
    val portalPath: String,
    val httpStatusCode: Int,
    val tlsVersion: String,
    val cipherSuite: String,
    val certSubject: String,
    val certIssuer: String = "",
    val certSans: List<String> = emptyList(),
    val certExpiry: String = "",
    val isReachable: Boolean,
    val error: SlingerError? = null
)

@Singleton
class VpnGatewayProbeEngine @Inject constructor() {

    private val random = SecureRandom()
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    suspend fun probeIkeGateway(
        host: String,
        port: Int = 500,
        useIkeVersion2: Boolean = true
    ): IkeProbeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val initiatorSpi = ByteArray(8).apply { random.nextBytes(this) }
        val probeBytes = if (useIkeVersion2) {
            buildIkeSaInitV2Packet(initiatorSpi)
        } else {
            buildIkePhase1V1Packet(initiatorSpi)
        }

        var responded = false
        var hexResponse = ""
        var msg = "No response (filtered or offline)"
        var respSpiHex = ""
        var natT = false
        val vendors = mutableListOf<String>()

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 3000
                val dest = InetAddress.getByName(host)
                val packetToSend = if (port == 4500) {
                    byteArrayOf(0, 0, 0, 0) + probeBytes
                } else {
                    probeBytes
                }
                val outPacket = DatagramPacket(packetToSend, packetToSend.size, dest, port)
                socket.send(outPacket)

                val inBuf = ByteArray(2048)
                val inPacket = DatagramPacket(inBuf, inBuf.size)
                socket.receive(inPacket)

                responded = true
                val rawLen = inPacket.length
                val offsetZero = if (rawLen >= 4 && inBuf[0] == 0.toByte() && inBuf[1] == 0.toByte() && inBuf[2] == 0.toByte() && inBuf[3] == 0.toByte()) 4 else 0
                val receivedLen = rawLen - offsetZero
                val receivedBytes = inBuf.copyOfRange(offsetZero, rawLen)
                hexResponse = receivedBytes.take(64).joinToString("") { "%02X".format(it) }

                // Parse Responder SPI (bytes 8..15)
                if (receivedLen >= 16) {
                    val spiBytes = receivedBytes.copyOfRange(8, 16)
                    respSpiHex = spiBytes.joinToString("") { "%02X".format(it) }
                }

                // Parse Payloads for Vendor ID & NAT-T
                if (receivedLen >= 28) {
                    var nextPayload = receivedBytes[16].toInt() and 0xFF
                    var offset = 28
                    while (offset + 4 <= receivedLen && nextPayload != 0) {
                        val payloadType = nextPayload
                        nextPayload = receivedBytes[offset].toInt() and 0xFF
                        val payloadLen = ((receivedBytes[offset + 2].toInt() and 0xFF) shl 8) or (receivedBytes[offset + 3].toInt() and 0xFF)
                        if (payloadLen < 4 || offset + payloadLen > receivedLen) break

                        val payloadData = receivedBytes.copyOfRange(offset + 4, offset + payloadLen)
                        if (useIkeVersion2) {
                            if (payloadType == 43) { // Vendor ID
                                matchVendorId(payloadData)?.let { if (!vendors.contains(it)) vendors.add(it) }
                            } else if (payloadType == 44 || payloadType == 45) { // NAT-D
                                natT = true
                            }
                        } else {
                            if (payloadType == 13) { // Vendor ID in IKEv1
                                matchVendorId(payloadData)?.let { if (!vendors.contains(it)) vendors.add(it) }
                                if (isNatTVendorId(payloadData)) {
                                    natT = true
                                }
                            }
                        }
                        offset += payloadLen
                    }
                }

                val vendorStr = if (vendors.isNotEmpty()) " [Vendors: ${vendors.joinToString(", ")}]" else ""
                val natTStr = if (natT) " (NAT-T Supported)" else ""
                msg = if (useIkeVersion2) "IKEv2 SA_INIT response ($receivedLen bytes, SPI: $respSpiHex)$vendorStr$natTStr"
                      else "IKEv1 Main Mode SA response ($receivedLen bytes, SPI: $respSpiHex)$vendorStr$natTStr"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            msg = "Probe error / timeout: ${e.message ?: e.javaClass.simpleName}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        IkeProbeResult(
            gatewayHost = host,
            port = port,
            ikeVersion = if (useIkeVersion2) "IKEv2" else "IKEv1",
            responded = responded,
            latencyMs = elapsedMs,
            responderSpiHex = respSpiHex,
            natTSupported = natT,
            detectedVendors = vendors,
            rawResponseHex = hexResponse,
            statusMessage = msg
        )
    }

    suspend fun probeSslVpnPortal(
        host: String,
        port: Int = 443,
        connectTimeoutMs: Int = SSL_CONNECT_TIMEOUT_MS,
        soTimeoutMs: Int = SSL_SO_TIMEOUT_MS
    ): SslVpnPortalProbeResult = withContext(Dispatchers.IO) {
        var tlsVersion = "Unknown"
        var cipherSuite = "Unknown"
        var certSubject = "Unknown"
        var certIssuer = ""
        var certSans = emptyList<String>()
        var certExpiry = ""
        var probeError: SlingerError? = null
        var abortHttpProbe = false

        val totalTimeoutMs = maxOf(connectTimeoutMs, soTimeoutMs).toLong() + 2_000L

        // 1. Inspect TLS Handshake with explicit bounded connectTimeout & soTimeout
        try {
            withTimeout(totalTimeoutMs) {
                val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
                    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                    override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
                })
                val sslContext = SSLContext.getInstance("TLS").apply {
                    init(null, trustAllCerts, SecureRandom())
                }
                Socket().use { rawSocket ->
                    rawSocket.connect(InetSocketAddress(host, port), connectTimeoutMs)
                    rawSocket.soTimeout = soTimeoutMs
                    (sslContext.socketFactory.createSocket(rawSocket, host, port, true) as SSLSocket).use { socket ->
                        socket.soTimeout = soTimeoutMs
                        socket.startHandshake()

                        val session = socket.session
                        tlsVersion = session.protocol
                        cipherSuite = session.cipherSuite
                        val certs = session.peerCertificates
                        if (certs.isNotEmpty() && certs[0] is X509Certificate) {
                            val x509 = certs[0] as X509Certificate
                            certSubject = x509.subjectX500Principal.name
                            certIssuer = x509.issuerX500Principal.name
                            certExpiry = x509.notAfter.toString()
                            val sans = mutableListOf<String>()
                            try {
                                x509.subjectAlternativeNames?.forEach { item ->
                                    if (item.size >= 2) sans.add(item[1].toString())
                                }
                            } catch (_: Exception) {}
                            certSans = sans
                        }
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            probeError = SlingerError.NetworkTimeout(
                userMessage = "SSL VPN gateway $host:$port timed out after ${connectTimeoutMs / 1000}s.",
                technicalCause = "probeSslVpnPortal timed out connecting to $host:$port (${e.message})",
                protocol = "SSL_VPN",
                cause = e
            )
            abortHttpProbe = true
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "DEFEND", "VpnGatewayProbe", "SSL VPN TLS handshake timed out on $host:$port", "TLS", errorCode = probeError.code
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocketTimeoutException) {
            probeError = SlingerError.NetworkTimeout(
                userMessage = "SSL VPN gateway $host:$port timed out after ${connectTimeoutMs / 1000}s.",
                technicalCause = "probeSslVpnPortal SocketTimeoutException on $host:$port - ${e.message}",
                protocol = "SSL_VPN",
                cause = e
            )
            abortHttpProbe = true
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "DEFEND", "VpnGatewayProbe", "SSL VPN TLS handshake timed out on $host:$port: ${e.message}", "TLS", errorCode = probeError.code
            )
        } catch (e: Exception) {
            if (e is ConnectException || e is NoRouteToHostException || e is UnknownHostException) {
                probeError = SlingerErrorMapper.fromThrowable(
                    throwable = e,
                    protocol = "SSL_VPN",
                    operation = "probeSslVpnPortal $host:$port"
                )
                abortHttpProbe = true
            }
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "DEFEND", "VpnGatewayProbe", "SSL VPN TLS handshake failed on $host:$port: ${e.javaClass.simpleName} - ${e.message}", "TLS",
                errorCode = probeError?.code
            )
        }

        // 2. Probe Known SSL VPN Vendor Portal Endpoints (skip when host is unreachable/timed out)
        val testPaths = listOf(
            "/+CSCOE+/logon.html" to "Cisco AnyConnect / ASA",
            "/global-protect/login.esp" to "Palo Alto GlobalProtect",
            "/remote/login" to "Fortinet FortiClient",
            "/userportal/webpages/myaccount/login.jsp" to "Sophos User Portal",
            "/dana-na/auth/url_default/welcome.cgi" to "Pulse Secure / Ivanti",
            "/" to "Generic / Unknown SSL VPN"
        )

        var detectedVendor = "Undetected"
        var matchedPath = "/"
        var statusCode = 0
        var isReachable = false

        if (!abortHttpProbe) {
            for ((path, vendor) in testPaths) {
                coroutineContext.ensureActive()
                try {
                    val request = Request.Builder()
                        .url("https://$host:$port$path")
                        .addHeader("User-Agent", "Enterweb-Slinger-VPN-Auditor/1.0")
                        .build()

                    httpClient.newCall(request).execute().use { response ->
                        statusCode = response.code
                        isReachable = true
                        val body = response.body?.string().orEmpty()
                        val serverHeader = response.header("Server").orEmpty()
                        val setCookie = response.header("Set-Cookie").orEmpty()

                        if (body.contains("AnyConnect", ignoreCase = true) || body.contains("+CSCOE+", ignoreCase = true) || serverHeader.contains("Cisco", ignoreCase = true) || setCookie.contains("webvpn", ignoreCase = true)) {
                            detectedVendor = "Cisco AnyConnect / ASA"
                            matchedPath = path
                            return@use
                        } else if (body.contains("GlobalProtect", ignoreCase = true) || body.contains("PanGP", ignoreCase = true)) {
                            detectedVendor = "Palo Alto GlobalProtect"
                            matchedPath = path
                            return@use
                        } else if (body.contains("FortiClient", ignoreCase = true) || body.contains("FortiGate", ignoreCase = true) || setCookie.contains("SVPNCOOKIE", ignoreCase = true)) {
                            detectedVendor = "Fortinet FortiClient"
                            matchedPath = path
                            return@use
                        } else if (body.contains("Sophos", ignoreCase = true) || path.contains("userportal")) {
                            detectedVendor = "Sophos SSL VPN Portal"
                            matchedPath = path
                            return@use
                        } else if (body.contains("Pulse Secure", ignoreCase = true) || body.contains("Ivanti", ignoreCase = true) || setCookie.contains("DSSIGNIN", ignoreCase = true) || setCookie.contains("DSID", ignoreCase = true)) {
                            detectedVendor = "Pulse / Ivanti Connect Secure"
                            matchedPath = path
                            return@use
                        } else if (statusCode in 200..499) {
                            detectedVendor = vendor
                            matchedPath = path
                        }
                    }
                    if (detectedVendor != "Undetected" && detectedVendor != "Generic / Unknown SSL VPN") break
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Continue scanning alternate vendor paths
                }
            }
        }

        SslVpnPortalProbeResult(
            gatewayHost = host,
            port = port,
            vendorDetected = detectedVendor,
            portalPath = matchedPath,
            httpStatusCode = statusCode,
            tlsVersion = tlsVersion,
            cipherSuite = cipherSuite,
            certSubject = certSubject,
            certIssuer = certIssuer,
            certSans = certSans,
            certExpiry = certExpiry,
            isReachable = isReachable,
            error = probeError
        )
    }

    internal fun matchVendorId(data: ByteArray): String? {
        val hex = data.joinToString("") { "%02X".format(it) }
        val text = try { String(data, Charsets.US_ASCII) } catch (_: Exception) { "" }
        return when {
            hex.startsWith("12F5F28C457168A9702D9FE274CC0100") || text.contains("Cisco", ignoreCase = true) -> "Cisco Systems"
            hex.startsWith("AFCAD71368A1F1C96B8696FC77570100") -> "Cisco VPN 3000"
            hex.startsWith("8299031757A36082C6EA0B467394BE70") || text.contains("Fortinet", ignoreCase = true) -> "Fortinet FortiGate"
            hex.startsWith("4048B7D5") || text.contains("Palo Alto", ignoreCase = true) || text.contains("PAN", ignoreCase = true) -> "Palo Alto Networks"
            hex.startsWith("404BF4CB36BF0F04356D38055FC5E5E1") || text.contains("SonicWall", ignoreCase = true) -> "SonicWall"
            hex.startsWith("882FE56D146E9F761A9EE10D9609A47F") || text.contains("strongSwan", ignoreCase = true) -> "strongSwan"
            else -> null
        }
    }

    internal fun isNatTVendorId(data: ByteArray): Boolean {
        val hex = data.joinToString("") { "%02X".format(it) }
        return hex.startsWith("4A131C81070358455CA14E28A6D0E128") || // RFC 3947
               hex.startsWith("90CB80913EBB696E086381B5EC427B1F") || // draft-02/03
               hex.startsWith("CD60464335DF21F87CF3E2265026AB26")    // draft-00
    }

    fun buildIkeSaInitV2Packet(initiatorSpi: ByteArray): ByteArray {
        val stream = ByteArrayOutputStream()
        // IKE Header (28 bytes)
        stream.write(initiatorSpi) // Initiator SPI (8)
        stream.write(ByteArray(8)) // Responder SPI (8 zeros)
        stream.write(33) // Next Payload: SA (33)
        stream.write(0x20) // Version: 2.0
        stream.write(34) // Exchange Type: IKE_SA_INIT (34)
        stream.write(0x08) // Flags: Initiator (0x08)
        stream.write(byteArrayOf(0x00, 0x00, 0x00, 0x00)) // Message ID: 0

        // Security Association (SA) Payload Header (4 bytes)
        val saPayload = ByteArrayOutputStream()
        saPayload.write(0x00) // Next payload: None (0)
        saPayload.write(0x00) // Critical flag: 0
        // Placeholder for SA Length (2 bytes, filled later)

        // Proposal 1: ENCR: AES-CBC-256, INTEG: AUTH_HMAC_SHA2_256_128, PRF: PRF_HMAC_SHA2_256, DH: 14 (2048-bit MODP)
        val proposal = ByteArrayOutputStream()
        proposal.write(byteArrayOf(0x00, 0x00)) // Last proposal (0), reserved
        proposal.write(byteArrayOf(0x00, 0x28)) // Proposal length (40 bytes)
        proposal.write(1) // Proposal #1
        proposal.write(1) // Protocol ID: IKE (1)
        proposal.write(0) // SPI size: 0
        proposal.write(4) // Num transforms: 4

        // Transform 1: ENCR (AES-CBC)
        proposal.write(byteArrayOf(0x03, 0x00, 0x00, 0x0C, 0x01, 0x00, 0x00, 0x0C, 0x80.toByte(), 0x0E, 0x01, 0x00))
        // Transform 2: PRF (SHA256)
        proposal.write(byteArrayOf(0x03, 0x00, 0x00, 0x08, 0x02, 0x00, 0x00, 0x05))
        // Transform 3: INTEG (SHA256-128)
        proposal.write(byteArrayOf(0x03, 0x00, 0x00, 0x08, 0x03, 0x00, 0x00, 0x0C))
        // Transform 4: DH (Group 14)
        proposal.write(byteArrayOf(0x00, 0x00, 0x00, 0x08, 0x04, 0x00, 0x00, 0x0E))

        val propBytes = proposal.toByteArray()
        val saTotalLen = 4 + propBytes.size
        saPayload.write((saTotalLen shr 8) and 0xFF)
        saPayload.write(saTotalLen and 0xFF)
        saPayload.write(propBytes)

        val saBytes = saPayload.toByteArray()
        val totalLength = 28 + saBytes.size

        val header = stream.toByteArray()
        val fullPacket = ByteArray(totalLength)
        System.arraycopy(header, 0, fullPacket, 0, 24)
        // Write total packet length into header offset 24..27
        fullPacket[24] = ((totalLength shr 24) and 0xFF).toByte()
        fullPacket[25] = ((totalLength shr 16) and 0xFF).toByte()
        fullPacket[26] = ((totalLength shr 8) and 0xFF).toByte()
        fullPacket[27] = (totalLength and 0xFF).toByte()
        System.arraycopy(saBytes, 0, fullPacket, 28, saBytes.size)

        return fullPacket
    }

    fun buildIkePhase1V1Packet(initiatorSpi: ByteArray): ByteArray {
        val stream = ByteArrayOutputStream()
        // IKEv1 Header (28 bytes)
        stream.write(initiatorSpi)
        stream.write(ByteArray(8)) // Responder SPI 0
        stream.write(1) // Next payload: SA (1)
        stream.write(0x10) // Version: 1.0
        stream.write(2) // Exchange Type: Identity Protection (Main Mode = 2)
        stream.write(0) // Flags: 0
        stream.write(byteArrayOf(0x00, 0x00, 0x00, 0x00)) // Message ID 0

        // SA Payload with DOI = 1 (IPsec)
        val sa = ByteArrayOutputStream()
        sa.write(byteArrayOf(0x00, 0x00)) // Next: None, Reserved
        sa.write(byteArrayOf(0x00, 0x24)) // Length 36
        sa.write(byteArrayOf(0x00, 0x00, 0x00, 0x01)) // DOI: 1 (IPsec)
        sa.write(byteArrayOf(0x00, 0x00, 0x00, 0x01)) // Situation: 1 (Identity)

        // Proposal
        sa.write(byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x01, 0x01, 0x00, 0x01))
        // Transform: AES-CBC, SHA-1, PSK, Group 2
        sa.write(byteArrayOf(0x00, 0x00, 0x00, 0x10, 0x01, 0x01, 0x00, 0x00))
        sa.write(byteArrayOf(0x80.toByte(), 0x01, 0x00, 0x07, 0x80.toByte(), 0x02, 0x00, 0x02))

        val saBytes = sa.toByteArray()
        val totalLength = 28 + saBytes.size
        val fullPacket = ByteArray(totalLength)
        val hdr = stream.toByteArray()
        System.arraycopy(hdr, 0, fullPacket, 0, 24)
        fullPacket[24] = ((totalLength shr 24) and 0xFF).toByte()
        fullPacket[25] = ((totalLength shr 16) and 0xFF).toByte()
        fullPacket[26] = ((totalLength shr 8) and 0xFF).toByte()
        fullPacket[27] = (totalLength and 0xFF).toByte()
        System.arraycopy(saBytes, 0, fullPacket, 28, saBytes.size)

        return fullPacket
    }

    companion object {
        internal const val SSL_CONNECT_TIMEOUT_MS = 5_000
        internal const val SSL_SO_TIMEOUT_MS = 5_000
    }
}
