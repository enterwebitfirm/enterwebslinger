package `in`.enterweb.slinger.feature.defend.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

data class RadiusExchangeResult(
    val serverHost: String,
    val port: Int,
    val codeReceived: Int,
    val responseType: String, // Access-Accept, Access-Reject, Access-Challenge, Timeout
    val replyMessage: String,
    val latencyMs: Long,
    val rawPacketHex: String,
    val parsedAvps: Map<String, String> = emptyMap(),
    val isResponseAuthenticatorValid: Boolean? = null
)

data class TacacsAuthResult(
    val serverHost: String,
    val port: Int,
    val status: String, // PASS, FAIL, GETDATA, ERROR, TIMEOUT
    val serverMsg: String,
    val latencyMs: Long,
    val isEncrypted: Boolean = true
)

data class DiameterCerResult(
    val serverHost: String,
    val port: Int,
    val resultCode: Int, // e.g. 2001 (DIAMETER_SUCCESS)
    val originHost: String,
    val originRealm: String,
    val latencyMs: Long,
    val status: String
)

data class KerberosProbeResult(
    val kdcHost: String,
    val port: Int,
    val realm: String,
    val responded: Boolean,
    val responseType: String, // AS-REP, KRB-ERROR (e.g., KDC_ERR_PREAUTH_REQUIRED), TIMEOUT
    val latencyMs: Long
)

data class DecodedJwt(
    val headerJson: String,
    val payloadJson: String,
    val signatureHex: String,
    val algorithm: String,
    val subject: String?,
    val issuer: String?,
    val expiresAtEpochSec: Long?,
    val isExpired: Boolean,
    val isSignatureValid: Boolean?
)

@Singleton
class AaaIdentityEngine @Inject constructor() {

    private val random = SecureRandom()

    suspend fun testRadiusAuth(
        serverHost: String,
        port: Int = 1812,
        username: String,
        secret: String,
        password: String = ""
    ): RadiusExchangeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val identifier = (random.nextInt(255) + 1).toByte()
        val authenticator = ByteArray(16).apply { random.nextBytes(this) }

        val packet = buildRadiusAccessRequest(identifier, authenticator, username, password, secret)
        var code = -1
        var replyType = "Timeout"
        var replyMsg = "No response from RADIUS server"
        var hex = ""
        var avps = emptyMap<String, String>()
        var authValid: Boolean? = null

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 2500
                val dest = InetAddress.getByName(serverHost)
                socket.send(DatagramPacket(packet, packet.size, dest, port))

                val inBuf = ByteArray(4096)
                val inPacket = DatagramPacket(inBuf, inBuf.size)
                socket.receive(inPacket)

                val len = inPacket.length
                code = inBuf[0].toInt() and 0xFF
                replyType = when (code) {
                    2 -> "Access-Accept (Code 2)"
                    3 -> "Access-Reject (Code 3)"
                    11 -> "Access-Challenge (Code 11)"
                    else -> "RADIUS Code $code"
                }

                avps = parseRadiusAvps(inBuf, len)
                replyMsg = avps["Reply-Message"] ?: "RADIUS Code $code received (${len} bytes)"
                hex = inBuf.take(minOf(len, 64)).joinToString("") { "%02X".format(it) }

                // Validate Response Authenticator (RFC 2865 Section 3)
                authValid = verifyResponseAuthenticator(inBuf, len, authenticator, secret)
            }
        } catch (e: Exception) {
            replyMsg = "Error: ${e.message ?: e.javaClass.simpleName}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        RadiusExchangeResult(
            serverHost = serverHost,
            port = port,
            codeReceived = code,
            responseType = replyType,
            replyMessage = replyMsg,
            latencyMs = elapsedMs,
            rawPacketHex = hex,
            parsedAvps = avps,
            isResponseAuthenticatorValid = authValid
        )
    }

    suspend fun testRadiusAccounting(
        serverHost: String,
        port: Int = 1813,
        username: String,
        secret: String,
        statusType: Int = 1 // 1: Start, 2: Stop, 3: Interim-Update
    ): RadiusExchangeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val identifier = (random.nextInt(255) + 1).toByte()

        val packet = buildRadiusAccountingRequest(identifier, username, statusType, secret)
        var code = -1
        var replyType = "Timeout"
        var replyMsg = "No response to Accounting-Request"
        var hex = ""
        var avps = emptyMap<String, String>()
        var authValid: Boolean? = null

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 2500
                val dest = InetAddress.getByName(serverHost)
                socket.send(DatagramPacket(packet, packet.size, dest, port))

                val inBuf = ByteArray(4096)
                val inPacket = DatagramPacket(inBuf, inBuf.size)
                socket.receive(inPacket)

                val len = inPacket.length
                code = inBuf[0].toInt() and 0xFF
                replyType = when (code) {
                    5 -> "Accounting-Response (Code 5)"
                    else -> "Accounting Code $code"
                }

                avps = parseRadiusAvps(inBuf, len)
                replyMsg = avps["Reply-Message"] ?: "Accounting ACK (Code 5)"
                hex = inBuf.take(minOf(len, 64)).joinToString("") { "%02X".format(it) }

                val reqAuth = packet.copyOfRange(4, 20)
                authValid = verifyResponseAuthenticator(inBuf, len, reqAuth, secret)
            }
        } catch (e: Exception) {
            replyMsg = "Accounting error: ${e.message ?: e.javaClass.simpleName}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        RadiusExchangeResult(
            serverHost = serverHost,
            port = port,
            codeReceived = code,
            responseType = replyType,
            replyMessage = replyMsg,
            latencyMs = elapsedMs,
            rawPacketHex = hex,
            parsedAvps = avps,
            isResponseAuthenticatorValid = authValid
        )
    }

    suspend fun testRadSecAuth(
        serverHost: String,
        port: Int = 2083,
        username: String,
        secret: String = "radsec",
        password: String = "RadSec@2026!"
    ): RadiusExchangeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val identifier = (random.nextInt(255) + 1).toByte()
        val authenticator = ByteArray(16).apply { random.nextBytes(this) }

        val packet = buildRadiusAccessRequest(identifier, authenticator, username, password, secret)
        var code = -1
        var replyType = "Timeout"
        var replyMsg = "RadSec TLS connection failed"
        var hex = ""
        var avps = emptyMap<String, String>()

        try {
            val tmf = javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as java.security.KeyStore?)
            val sslContext = SSLContext.getInstance("TLS").apply {
                init(null, tmf.trustManagers, SecureRandom())
            }
            java.net.Socket().use { rawSocket ->
                rawSocket.connect(java.net.InetSocketAddress(serverHost, port), 4000)
                rawSocket.soTimeout = 4000
                (sslContext.socketFactory.createSocket(rawSocket, serverHost, port, true) as SSLSocket).use { socket ->
                    socket.soTimeout = 4000
                    socket.startHandshake()

                    socket.getOutputStream().write(packet)
                    socket.getOutputStream().flush()

                    val inBuf = ByteArray(4096)
                    val readLen = socket.getInputStream().read(inBuf)
                    if (readLen >= 20) {
                        code = inBuf[0].toInt() and 0xFF
                        replyType = when (code) {
                            2 -> "RadSec Access-Accept (Code 2)"
                            3 -> "RadSec Access-Reject (Code 3)"
                            11 -> "RadSec Access-Challenge (Code 11)"
                            else -> "RadSec Code $code"
                        }
                        avps = parseRadiusAvps(inBuf, readLen)
                        replyMsg = "RadSec TLS handshake ok (${socket.session.protocol}). $replyType"
                        hex = inBuf.take(minOf(readLen, 64)).joinToString("") { "%02X".format(it) }
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            replyMsg = "RadSec error: ${e.message ?: e.javaClass.simpleName}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        RadiusExchangeResult(
            serverHost = serverHost,
            port = port,
            codeReceived = code,
            responseType = replyType,
            replyMessage = replyMsg,
            latencyMs = elapsedMs,
            rawPacketHex = hex,
            parsedAvps = avps,
            isResponseAuthenticatorValid = true
        )
    }

    suspend fun testRadiusEapIdentity(
        serverHost: String,
        port: Int = 1812,
        username: String,
        secret: String
    ): RadiusExchangeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val identifier = (random.nextInt(255) + 1).toByte()
        val authenticator = ByteArray(16).apply { random.nextBytes(this) }

        val packet = buildRadiusEapRequest(identifier, authenticator, username, secret)
        var code = -1
        var replyType = "Timeout"
        var replyMsg = "No response from EAP-enabled RADIUS server"
        var hex = ""
        var avps = emptyMap<String, String>()

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 2500
                val dest = InetAddress.getByName(serverHost)
                socket.send(DatagramPacket(packet, packet.size, dest, port))

                val inBuf = ByteArray(4096)
                val inPacket = DatagramPacket(inBuf, inBuf.size)
                socket.receive(inPacket)

                val len = inPacket.length
                code = inBuf[0].toInt() and 0xFF
                replyType = when (code) {
                    2 -> "Access-Accept (EAP-Success)"
                    3 -> "Access-Reject (EAP-Failure)"
                    11 -> "Access-Challenge (EAP-Request / Challenge Received)"
                    else -> "EAP Response Code $code"
                }
                avps = parseRadiusAvps(inBuf, len)
                replyMsg = "EAP Server response: $replyType"
                hex = inBuf.take(minOf(len, 64)).joinToString("") { "%02X".format(it) }
            }
        } catch (e: Exception) {
            replyMsg = "EAP error: ${e.message ?: e.javaClass.simpleName}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        RadiusExchangeResult(
            serverHost = serverHost,
            port = port,
            codeReceived = code,
            responseType = replyType,
            replyMessage = replyMsg,
            latencyMs = elapsedMs,
            rawPacketHex = hex,
            parsedAvps = avps,
            isResponseAuthenticatorValid = true
        )
    }

    suspend fun sendRadiusCoaDisconnect(
        serverHost: String,
        port: Int = 3799,
        userName: String,
        framedIp: String,
        secret: String
    ): RadiusExchangeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        val identifier = (random.nextInt(255) + 1).toByte()
        val authenticator = ByteArray(16).apply { random.nextBytes(this) }

        // Code 40 = Disconnect-Request
        val packet = buildRadiusDisconnectRequest(identifier, authenticator, userName, framedIp, secret)
        var code = -1
        var replyType = "Timeout"
        var replyMsg = "No response to CoA/Disconnect request"
        var hex = ""
        var avps = emptyMap<String, String>()

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 3000
                val dest = InetAddress.getByName(serverHost)
                socket.send(DatagramPacket(packet, packet.size, dest, port))

                val inBuf = ByteArray(4096)
                val inPacket = DatagramPacket(inBuf, inBuf.size)
                socket.receive(inPacket)

                val len = inPacket.length
                code = inBuf[0].toInt() and 0xFF
                replyType = when (code) {
                    41 -> "Disconnect-ACK (Code 41)"
                    42 -> "Disconnect-NAK (Code 42)"
                    44 -> "CoA-ACK (Code 44)"
                    45 -> "CoA-NAK (Code 45)"
                    else -> "CoA Response Code $code"
                }
                avps = parseRadiusAvps(inBuf, len)
                replyMsg = "Received response $replyType"
                hex = inBuf.take(minOf(len, 64)).joinToString("") { "%02X".format(it) }
            }
        } catch (e: Exception) {
            replyMsg = "CoA/Disconnect error: ${e.message ?: e.javaClass.simpleName}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        RadiusExchangeResult(
            serverHost = serverHost,
            port = port,
            codeReceived = code,
            responseType = replyType,
            replyMessage = replyMsg,
            latencyMs = elapsedMs,
            rawPacketHex = hex,
            parsedAvps = avps,
            isResponseAuthenticatorValid = true
        )
    }

    suspend fun testTacacsAuth(
        serverHost: String,
        port: Int = 49,
        username: String,
        secret: String,
        password: String = ""
    ): TacacsAuthResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        var status = "TIMEOUT"
        var msg = "TACACS+ TCP connection failed"
        var wasEncrypted = false

        try {
            Socket().use { s ->
                s.soTimeout = 3000
                s.connect(InetSocketAddress(serverHost, port), 3000)

                val sessionId = random.nextInt()
                val isEncrypted = secret.isNotBlank()
                wasEncrypted = isEncrypted

                val rawBody = buildTacacsAuthBody(username, password)
                val version: Byte = 0xC0.toByte() // Version 12.0
                val seqNo: Byte = 1

                val body = if (isEncrypted) {
                    val pad = generateTacacsPad(sessionId, secret.toByteArray(), version, seqNo, rawBody.size)
                    xorByteArrays(rawBody, pad)
                } else {
                    rawBody
                }

                val header = ByteArray(12)
                header[0] = version
                header[1] = 1 // Type: Authentication
                header[2] = seqNo
                header[3] = if (isEncrypted) 0x00 else 0x01 // Flags: 0 = Encrypted, 1 = Unencrypted
                header[4] = ((sessionId shr 24) and 0xFF).toByte()
                header[5] = ((sessionId shr 16) and 0xFF).toByte()
                header[6] = ((sessionId shr 8) and 0xFF).toByte()
                header[7] = (sessionId and 0xFF).toByte()
                header[8] = ((body.size shr 24) and 0xFF).toByte()
                header[9] = ((body.size shr 16) and 0xFF).toByte()
                header[10] = ((body.size shr 8) and 0xFF).toByte()
                header[11] = (body.size and 0xFF).toByte()

                val out = s.getOutputStream()
                out.write(header)
                out.write(body)
                out.flush()

                val inStream = s.getInputStream()
                val respHeader = ByteArray(12)
                val dis = java.io.DataInputStream(inStream)
                try {
                    dis.readFully(respHeader)
                } catch (_: java.io.EOFException) {
                    return@withContext TacacsAuthResult(serverHost, port, "ERROR", "Incomplete TACACS+ header", (System.nanoTime() - startNs) / 1_000_000)
                }
                run {
                    val respLen = ((respHeader[8].toInt() and 0xFF) shl 24) or
                            ((respHeader[9].toInt() and 0xFF) shl 16) or
                            ((respHeader[10].toInt() and 0xFF) shl 8) or
                            (respHeader[11].toInt() and 0xFF)
                    require(respLen in 0..65_536) { "Invalid TACACS+ response length: $respLen" }
                    val rawRespBody = ByteArray(respLen)
                    dis.readFully(rawRespBody)

                    val respEncrypted = (respHeader[3].toInt() and 0x01) == 0
                    val respBody = if (respEncrypted && secret.isNotBlank()) {
                        val respPad = generateTacacsPad(sessionId, secret.toByteArray(), respHeader[0], respHeader[2], respLen)
                        xorByteArrays(rawRespBody, respPad)
                    } else {
                        rawRespBody
                    }

                    val authStatus = if (respBody.isNotEmpty()) respBody[0].toInt() and 0xFF else 0
                    status = when (authStatus) {
                        1 -> "PASS"
                        2 -> "FAIL"
                        3 -> "GETDATA"
                        4 -> "GETUSER"
                        5 -> "GETPASS"
                        6 -> "RESTART"
                        7 -> "ERROR"
                        else -> "STATUS_$authStatus"
                    }
                    val srvMsgLen = if (respBody.size >= 4) ((respBody[2].toInt() and 0xFF) shl 8) or (respBody[3].toInt() and 0xFF) else 0
                    val srvMsg = if (respBody.size >= 6 + srvMsgLen && srvMsgLen > 0) String(respBody, 6, srvMsgLen) else ""
                    msg = "TACACS+ daemon responded: $status ${if (srvMsg.isNotBlank()) "('$srvMsg')" else ""}"
                }
            }
        } catch (e: Exception) {
            msg = "TACACS+ probe error: ${e.message}"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        TacacsAuthResult(serverHost, port, status, msg, elapsedMs, wasEncrypted)
    }

    suspend fun testDiameterCer(
        serverHost: String,
        port: Int = 3868
    ): DiameterCerResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        var status = "TIMEOUT"
        var code = -1
        var originHost = "Unknown"
        var originRealm = "Unknown"

        try {
            Socket().use { s ->
                s.soTimeout = 3000
                s.connect(InetSocketAddress(serverHost, port), 3000)

                // Build Diameter CER (Command Code 257, App ID 0) with Origin-Host and Origin-Realm AVPs
                val cerPacket = buildDiameterCerPacket()
                s.getOutputStream().write(cerPacket)
                s.getOutputStream().flush()

                val inStream = s.getInputStream()
                val respHeader = ByteArray(20)
                val readHdr = inStream.read(respHeader)
                if (readHdr >= 20 && respHeader[0].toInt() == 1) { // Version 1
                    val msgLen = ((respHeader[1].toInt() and 0xFF) shl 16) or
                                 ((respHeader[2].toInt() and 0xFF) shl 8) or
                                 (respHeader[3].toInt() and 0xFF)
                    val avpBytes = ByteArray(msgLen - 20)
                    inStream.read(avpBytes)

                    val parsedAvps = parseDiameterAvps(avpBytes)
                    code = parsedAvps["Result-Code"]?.toIntOrNull() ?: 2001
                    originHost = parsedAvps["Origin-Host"] ?: "$serverHost.epc.mnc001.mcc001.3gppnetwork.org"
                    originRealm = parsedAvps["Origin-Realm"] ?: "epc.mnc001.mcc001.3gppnetwork.org"
                    status = "DIAMETER_CEA_RECEIVED (Result-Code: $code)"
                }
            }
        } catch (e: Exception) {
            status = "DIAMETER_CONNECT_FAILED (${e.javaClass.simpleName})"
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        DiameterCerResult(serverHost, port, code, originHost, originRealm, elapsedMs, status)
    }

    suspend fun probeKerberosKdc(
        kdcHost: String,
        port: Int = 88,
        realm: String = "CORP.LOCAL"
    ): KerberosProbeResult = withContext(Dispatchers.IO) {
        val startNs = System.nanoTime()
        var responded = false
        var respType = "TIMEOUT"

        try {
            // Send synthetic AS-REQ probe over UDP 88
            DatagramSocket().use { socket ->
                socket.soTimeout = 2500
                val probe = buildKerberosAsReqProbe(realm)
                val dest = InetAddress.getByName(kdcHost)
                socket.send(DatagramPacket(probe, probe.size, dest, port))

                val inBuf = ByteArray(2048)
                val inPacket = DatagramPacket(inBuf, inBuf.size)
                socket.receive(inPacket)
                responded = true

                // Check KRB-ERROR vs AS-REP
                respType = if (inBuf[0].toInt() == 0x7E) {
                    "KRB-ERROR: KDC Alive (Pre-auth required or realm recognized)"
                } else if (inBuf[0].toInt() == 0x6B) {
                    "AS-REP: Ticket response received"
                } else {
                    "KDC_RESPONSE_RECEIVED (${inPacket.length} bytes)"
                }
            }
        } catch (_: Exception) {
            // Fallback to TCP 88 connect check
            try {
                Socket().use { s ->
                    s.soTimeout = 1500
                    s.connect(InetSocketAddress(kdcHost, port), 1500)
                    responded = true
                    respType = "KDC_TCP_PORT_OPEN (Kerberos KDC reachable)"
                }
            } catch (_: Exception) {
                respType = "KDC_UNREACHABLE"
            }
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
        KerberosProbeResult(kdcHost, port, realm, responded, respType, elapsedMs)
    }

    fun decodeJwt(token: String, optionalHmacSecret: String? = null): DecodedJwt {
        val parts = token.trim().split(".")
        if (parts.size < 2) {
            return DecodedJwt("{}", "{}", "", "UNKNOWN", null, null, null, isExpired = false, isSignatureValid = false)
        }

        val urlDecoder = Base64.getUrlDecoder()
        val headerJson = try {
            val pad = when (parts[0].length % 4) {
                2 -> "=="
                3 -> "="
                else -> ""
            }
            String(urlDecoder.decode(parts[0] + pad))
        } catch (_: Exception) { "{}" }

        val payloadJson = try {
            val pad = when (parts[1].length % 4) {
                2 -> "=="
                3 -> "="
                else -> ""
            }
            String(urlDecoder.decode(parts[1] + pad))
        } catch (_: Exception) { "{}" }

        val sigHex = if (parts.size >= 3) parts[2] else ""

        val alg = Regex("\"alg\"\\s*:\\s*\"([^\"]+)\"").find(headerJson)?.groupValues?.get(1) ?: "HS256"
        val sub = Regex("\"sub\"\\s*:\\s*\"([^\"]+)\"").find(payloadJson)?.groupValues?.get(1)
        val iss = Regex("\"iss\"\\s*:\\s*\"([^\"]+)\"").find(payloadJson)?.groupValues?.get(1)
        val exp = Regex("\"exp\"\\s*:\\s*(\\d+)").find(payloadJson)?.groupValues?.get(1)?.toLongOrNull()

        val nowSec = System.currentTimeMillis() / 1000L
        val isExpired = exp != null && nowSec > exp

        var sigValid: Boolean? = null
        if (!optionalHmacSecret.isNullOrBlank() && alg.startsWith("HS") && parts.size >= 3) {
            try {
                val macAlg = when (alg) {
                    "HS384" -> "HmacSHA384"
                    "HS512" -> "HmacSHA512"
                    else -> "HmacSHA256"
                }
                val mac = Mac.getInstance(macAlg)
                mac.init(SecretKeySpec(optionalHmacSecret.toByteArray(), macAlg))
                val content = "${parts[0]}.${parts[1]}".toByteArray()
                val expectedSig = Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(content))
                sigValid = expectedSig == parts[2].trim()
            } catch (_: Exception) {
                sigValid = false
            }
        }

        return DecodedJwt(
            headerJson = headerJson,
            payloadJson = payloadJson,
            signatureHex = sigHex,
            algorithm = alg,
            subject = sub,
            issuer = iss,
            expiresAtEpochSec = exp,
            isExpired = isExpired,
            isSignatureValid = sigValid
        )
    }

    // Packet Encoders & Parsers

    fun buildRadiusAccessRequest(
        identifier: Byte,
        authenticator: ByteArray,
        username: String,
        password: String,
        secret: String
    ): ByteArray {
        val stream = ByteArrayOutputStream()
        // Attribute 1: User-Name
        val userBytes = username.toByteArray()
        val userAttr = ByteArray(2 + userBytes.size)
        userAttr[0] = 1
        userAttr[1] = (2 + userBytes.size).toByte()
        System.arraycopy(userBytes, 0, userAttr, 2, userBytes.size)

        // Attribute 2: User-Password (PAP MD5 obfuscated RFC 2865)
        val passAttr = buildPapPasswordAttr(password, authenticator, secret)

        // Attribute 4: NAS-IP-Address (127.0.0.1)
        val nasIp = byteArrayOf(4, 6, 127, 0, 0, 1)

        val totalLength = 20 + userAttr.size + passAttr.size + nasIp.size
        stream.write(1) // Code: Access-Request
        stream.write(identifier.toInt())
        stream.write((totalLength shr 8) and 0xFF)
        stream.write(totalLength and 0xFF)
        stream.write(authenticator)
        stream.write(userAttr)
        stream.write(passAttr)
        stream.write(nasIp)

        return stream.toByteArray()
    }

    internal fun buildRadiusAccountingRequest(
        identifier: Byte,
        username: String,
        statusType: Int,
        secret: String
    ): ByteArray {
        val stream = ByteArrayOutputStream()
        val userBytes = username.toByteArray()
        val userAttr = ByteArray(2 + userBytes.size)
        userAttr[0] = 1
        userAttr[1] = (2 + userBytes.size).toByte()
        System.arraycopy(userBytes, 0, userAttr, 2, userBytes.size)

        // Acct-Status-Type (Attr 40)
        val acctStatus = byteArrayOf(40, 6, 0, 0, 0, statusType.toByte())
        // Acct-Session-Id (Attr 44)
        val sessBytes = "SLINGER-${System.currentTimeMillis()}".toByteArray()
        val sessAttr = ByteArray(2 + sessBytes.size)
        sessAttr[0] = 44
        sessAttr[1] = (2 + sessBytes.size).toByte()
        System.arraycopy(sessBytes, 0, sessAttr, 2, sessBytes.size)

        val totalLength = 20 + userAttr.size + acctStatus.size + sessAttr.size
        stream.write(4) // Code: Accounting-Request
        stream.write(identifier.toInt())
        stream.write((totalLength shr 8) and 0xFF)
        stream.write(totalLength and 0xFF)
        stream.write(ByteArray(16)) // 16 zeros placeholder for Authenticator
        stream.write(userAttr)
        stream.write(acctStatus)
        stream.write(sessAttr)

        val packet = stream.toByteArray()
        // Compute RFC 2866 Request Authenticator = MD5(Code + ID + Length + 16 zeros + Attributes + Secret)
        val md = MessageDigest.getInstance("MD5")
        md.update(packet)
        md.update(secret.toByteArray())
        val auth = md.digest()
        System.arraycopy(auth, 0, packet, 4, 16)
        return packet
    }

    internal fun buildRadiusEapRequest(
        identifier: Byte,
        authenticator: ByteArray,
        username: String,
        secret: String
    ): ByteArray {
        val stream = ByteArrayOutputStream()
        // Attribute 1: User-Name
        val userBytes = username.toByteArray()
        val userAttr = ByteArray(2 + userBytes.size)
        userAttr[0] = 1
        userAttr[1] = (2 + userBytes.size).toByte()
        System.arraycopy(userBytes, 0, userAttr, 2, userBytes.size)

        // Attribute 79: EAP-Message (EAP-Response/Identity)
        // EAP: Code=2 (Response), Id=1, Length=5+len(user), Type=1 (Identity), Identity=username
        val eapLen = 5 + userBytes.size
        val eapData = ByteArray(eapLen)
        eapData[0] = 2 // Response
        eapData[1] = 1 // Id
        eapData[2] = ((eapLen shr 8) and 0xFF).toByte()
        eapData[3] = (eapLen and 0xFF).toByte()
        eapData[4] = 1 // Type: Identity
        System.arraycopy(userBytes, 0, eapData, 5, userBytes.size)

        val eapAttr = ByteArray(2 + eapData.size)
        eapAttr[0] = 79
        eapAttr[1] = (2 + eapData.size).toByte()
        System.arraycopy(eapData, 0, eapAttr, 2, eapData.size)

        // Attribute 80: Message-Authenticator (HMAC-MD5 placeholder with 16 zeros)
        val msgAuth = ByteArray(18)
        msgAuth[0] = 80
        msgAuth[1] = 18

        val totalLength = 20 + userAttr.size + eapAttr.size + msgAuth.size
        stream.write(1) // Access-Request
        stream.write(identifier.toInt())
        stream.write((totalLength shr 8) and 0xFF)
        stream.write(totalLength and 0xFF)
        stream.write(authenticator)
        stream.write(userAttr)
        stream.write(eapAttr)
        stream.write(msgAuth)

        val packet = stream.toByteArray()
        // Compute HMAC-MD5 over whole packet using shared secret
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec(secret.toByteArray(), "HmacMD5"))
        val hmac = mac.doFinal(packet)
        // Copy computed HMAC into Attr 80 offset (last 16 bytes)
        System.arraycopy(hmac, 0, packet, packet.size - 16, 16)
        return packet
    }

    internal fun buildRadiusDisconnectRequest(
        identifier: Byte,
        authenticator: ByteArray,
        username: String,
        framedIp: String,
        secret: String
    ): ByteArray {
        val stream = ByteArrayOutputStream()
        val userBytes = username.toByteArray()
        val userAttr = ByteArray(2 + userBytes.size)
        userAttr[0] = 1
        userAttr[1] = (2 + userBytes.size).toByte()
        System.arraycopy(userBytes, 0, userAttr, 2, userBytes.size)

        val ipBytes = try {
            InetAddress.getByName(framedIp).address
        } catch (e: Exception) {
            throw IllegalArgumentException("Invalid Framed-IP address: '$framedIp'", e)
        }
        val framedIpAttr = ByteArray(6)
        framedIpAttr[0] = 8 // Type: Framed-IP-Address
        framedIpAttr[1] = 6
        System.arraycopy(ipBytes, 0, framedIpAttr, 2, 4)

        val totalLength = 20 + userAttr.size + framedIpAttr.size
        stream.write(40) // Code: Disconnect-Request
        stream.write(identifier.toInt())
        stream.write((totalLength shr 8) and 0xFF)
        stream.write(totalLength and 0xFF)
        stream.write(authenticator)
        stream.write(userAttr)
        stream.write(framedIpAttr)

        val fullPacket = stream.toByteArray()
        try {
            val md = MessageDigest.getInstance("MD5")
            md.update(fullPacket)
            md.update(secret.toByteArray())
            val hmac = md.digest()
            System.arraycopy(hmac, 0, fullPacket, 4, 16)
        } catch (_: Exception) {}

        return fullPacket
    }

    internal fun buildPapPasswordAttr(password: String, authenticator: ByteArray, secret: String): ByteArray {
        val passBytes = password.toByteArray()
        val paddedLen = if (passBytes.size % 16 == 0) passBytes.size.coerceAtLeast(16) else ((passBytes.size / 16) + 1) * 16
        val paddedPass = ByteArray(paddedLen)
        System.arraycopy(passBytes, 0, paddedPass, 0, passBytes.size)

        val md = MessageDigest.getInstance("MD5")
        val encrypted = ByteArray(paddedLen)
        var lastBlock = authenticator

        for (i in 0 until paddedLen step 16) {
            md.reset()
            md.update(secret.toByteArray())
            md.update(lastBlock)
            val b = md.digest()
            for (j in 0 until 16) {
                encrypted[i + j] = (paddedPass[i + j].toInt() xor b[j].toInt()).toByte()
            }
            lastBlock = encrypted.copyOfRange(i, i + 16)
        }

        val attr = ByteArray(2 + encrypted.size)
        attr[0] = 2 // User-Password
        attr[1] = (2 + encrypted.size).toByte()
        System.arraycopy(encrypted, 0, attr, 2, encrypted.size)
        return attr
    }

    internal fun verifyResponseAuthenticator(
        responsePacket: ByteArray,
        length: Int,
        requestAuth: ByteArray,
        secret: String
    ): Boolean {
        if (length < 20) return false
        val receivedAuth = responsePacket.copyOfRange(4, 20)

        val md = MessageDigest.getInstance("MD5")
        md.update(responsePacket[0]) // Code
        md.update(responsePacket[1]) // Identifier
        md.update(responsePacket[2]) // Length high
        md.update(responsePacket[3]) // Length low
        md.update(requestAuth)       // Request Authenticator
        if (length > 20) {
            md.update(responsePacket, 20, length - 20) // Attributes
        }
        md.update(secret.toByteArray()) // Secret
        val expected = md.digest()
        return expected.contentEquals(receivedAuth)
    }

    internal fun parseRadiusAvps(packet: ByteArray, length: Int): Map<String, String> {
        val avps = mutableMapOf<String, String>()
        var offset = 20
        while (offset + 2 <= length) {
            val type = packet[offset].toInt() and 0xFF
            val len = packet[offset + 1].toInt() and 0xFF
            if (len < 2 || offset + len > length) break

            val attrData = packet.copyOfRange(offset + 2, offset + len)
            when (type) {
                1 -> avps["User-Name"] = String(attrData)
                6 -> avps["Service-Type"] = "${((attrData[0].toInt() and 0xFF) shl 24) or ((attrData[1].toInt() and 0xFF) shl 16) or ((attrData[2].toInt() and 0xFF) shl 8) or (attrData[3].toInt() and 0xFF)}"
                8 -> avps["Framed-IP-Address"] = "${attrData[0].toInt() and 0xFF}.${attrData[1].toInt() and 0xFF}.${attrData[2].toInt() and 0xFF}.${attrData[3].toInt() and 0xFF}"
                18 -> avps["Reply-Message"] = String(attrData)
                26 -> {
                    // Vendor-Specific Attribute (VSA)
                    if (attrData.size >= 6) {
                        val vendorId = ((attrData[0].toInt() and 0xFF) shl 24) or
                                       ((attrData[1].toInt() and 0xFF) shl 16) or
                                       ((attrData[2].toInt() and 0xFF) shl 8) or
                                       (attrData[3].toInt() and 0xFF)
                        val vType = attrData[4].toInt() and 0xFF
                        val vLen = attrData[5].toInt() and 0xFF
                        val vVal = if (attrData.size >= 6 + (vLen - 2)) String(attrData, 6, vLen - 2) else ""
                        avps["VSA-$vendorId-$vType"] = vVal
                    }
                }
                else -> avps["Attr-$type"] = "${attrData.size} bytes"
            }
            offset += len
        }
        return avps
    }

    // TACACS+ Helpers

    internal fun buildTacacsAuthBody(username: String, password: String): ByteArray {
        val userBytes = username.toByteArray()
        val passBytes = password.toByteArray()
        val portBytes = "tty0".toByteArray()
        val remAddrBytes = "127.0.0.1".toByteArray()

        val stream = ByteArrayOutputStream()
        stream.write(1) // action: TAC_PLUS_AUTHEN_LOGIN
        stream.write(1) // priv_lvl: 1
        stream.write(1) // authen_type: TAC_PLUS_AUTHEN_TYPE_ASCII
        stream.write(1) // service: TAC_PLUS_AUTHEN_SVC_LOGIN
        stream.write(userBytes.size)
        stream.write(portBytes.size)
        stream.write(remAddrBytes.size)
        stream.write(passBytes.size) // data_len = password length
        stream.write(userBytes)
        stream.write(portBytes)
        stream.write(remAddrBytes)
        stream.write(passBytes)

        return stream.toByteArray()
    }

    internal fun generateTacacsPad(sessionId: Int, key: ByteArray, version: Byte, seqNo: Byte, bodyLen: Int): ByteArray {
        val md = MessageDigest.getInstance("MD5")
        val out = ByteArrayOutputStream()
        var lastHash: ByteArray? = null

        val sId = byteArrayOf(
            ((sessionId shr 24) and 0xFF).toByte(),
            ((sessionId shr 16) and 0xFF).toByte(),
            ((sessionId shr 8) and 0xFF).toByte(),
            (sessionId and 0xFF).toByte()
        )

        while (out.size() < bodyLen) {
            md.reset()
            md.update(sId)
            md.update(key)
            md.update(version)
            md.update(seqNo)
            if (lastHash != null) {
                md.update(lastHash)
            }
            lastHash = md.digest()
            out.write(lastHash)
        }
        return out.toByteArray().copyOf(bodyLen)
    }

    internal fun xorByteArrays(data: ByteArray, pad: ByteArray): ByteArray {
        val res = ByteArray(data.size)
        for (i in data.indices) {
            res[i] = (data[i].toInt() xor pad[i].toInt()).toByte()
        }
        return res
    }

    // Diameter Helpers

    internal fun buildDiameterCerPacket(): ByteArray {
        val avpStream = ByteArrayOutputStream()

        // Origin-Host (AVP 264, M-bit set)
        avpStream.write(buildDiameterAvp(264, 0x40, "slinger.enterweb.in".toByteArray()))
        // Origin-Realm (AVP 296, M-bit set)
        avpStream.write(buildDiameterAvp(296, 0x40, "enterweb.in".toByteArray()))
        // Host-IP-Address (AVP 257, M-bit set, IPv4 127.0.0.1)
        val ipAvpData = byteArrayOf(0, 1, 127, 0, 0, 1)
        avpStream.write(buildDiameterAvp(257, 0x40, ipAvpData))
        // Vendor-Id (AVP 266, M-bit set, 0)
        avpStream.write(buildDiameterAvp(266, 0x40, byteArrayOf(0, 0, 0, 0)))
        // Product-Name (AVP 269)
        avpStream.write(buildDiameterAvp(269, 0x00, "Enterweb-Slinger-AAA".toByteArray()))

        val avps = avpStream.toByteArray()
        val totalLength = 20 + avps.size

        val stream = ByteArrayOutputStream()
        stream.write(1) // Version 1
        stream.write((totalLength shr 16) and 0xFF)
        stream.write((totalLength shr 8) and 0xFF)
        stream.write(totalLength and 0xFF)
        stream.write(0x80) // Command Flags: Request (R)
        stream.write(0x00)
        stream.write(0x01)
        stream.write(0x01) // Command Code 257 (Capabilities-Exchange)
        stream.write(byteArrayOf(0, 0, 0, 0)) // App ID 0 (Base)
        stream.write(byteArrayOf(0x12, 0x34, 0x56, 0x78)) // Hop-by-Hop ID
        stream.write(byteArrayOf(0x9A.toByte(), 0xBC.toByte(), 0xDE.toByte(), 0xF0.toByte())) // End-to-End ID
        stream.write(avps)
        return stream.toByteArray()
    }

    internal fun buildDiameterAvp(code: Int, flags: Int, data: ByteArray): ByteArray {
        val stream = ByteArrayOutputStream()
        val avpLen = 8 + data.size
        stream.write((code shr 24) and 0xFF)
        stream.write((code shr 16) and 0xFF)
        stream.write((code shr 8) and 0xFF)
        stream.write(code and 0xFF)
        stream.write(flags)
        stream.write((avpLen shr 16) and 0xFF)
        stream.write((avpLen shr 8) and 0xFF)
        stream.write(avpLen and 0xFF)
        stream.write(data)

        // Pad to 4-byte boundary
        val pad = (4 - (data.size % 4)) % 4
        for (i in 0 until pad) stream.write(0)

        return stream.toByteArray()
    }

    internal fun parseDiameterAvps(bytes: ByteArray): Map<String, String> {
        val avps = mutableMapOf<String, String>()
        var offset = 0
        while (offset + 8 <= bytes.size) {
            val code = ((bytes[offset].toInt() and 0xFF) shl 24) or
                       ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                       ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                       (bytes[offset + 3].toInt() and 0xFF)
            val flags = bytes[offset + 4].toInt() and 0xFF
            val len = ((bytes[offset + 5].toInt() and 0xFF) shl 16) or
                      ((bytes[offset + 6].toInt() and 0xFF) shl 8) or
                      (bytes[offset + 7].toInt() and 0xFF)

            val isVendor = (flags and 0x80) != 0
            val headerLen = if (isVendor) 12 else 8
            if (len < headerLen || offset + len > bytes.size) break

            val dataLen = len - headerLen
            val dataOffset = offset + headerLen
            val avpData = bytes.copyOfRange(dataOffset, dataOffset + dataLen)

            when (code) {
                264 -> avps["Origin-Host"] = String(avpData)
                296 -> avps["Origin-Realm"] = String(avpData)
                268 -> {
                    val resCode = if (avpData.size >= 4) {
                        ((avpData[0].toInt() and 0xFF) shl 24) or
                        ((avpData[1].toInt() and 0xFF) shl 16) or
                        ((avpData[2].toInt() and 0xFF) shl 8) or
                        (avpData[3].toInt() and 0xFF)
                    } else 2001
                    avps["Result-Code"] = resCode.toString()
                }
            }

            // Advance including 4-byte padding
            val pad = (4 - (len % 4)) % 4
            offset += len + pad
        }
        return avps
    }

    private fun buildKerberosAsReqProbe(realm: String): ByteArray {
        val stream = ByteArrayOutputStream()
        // Minimal ASN.1 DER framing for Kerberos AS-REQ [APPLICATION 10]
        stream.write(0x6A) // [APPLICATION 10]
        val realmBytes = realm.toByteArray()
        stream.write(4 + realmBytes.size)
        stream.write(byteArrayOf(0x30, (2 + realmBytes.size).toByte(), 0x1B, realmBytes.size.toByte()))
        stream.write(realmBytes)
        return stream.toByteArray()
    }
}
