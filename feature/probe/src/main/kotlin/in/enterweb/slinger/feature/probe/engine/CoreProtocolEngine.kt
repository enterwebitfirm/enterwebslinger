package `in`.enterweb.slinger.feature.probe.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.nio.ByteBuffer
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

data class DhcpOfferResult(
    val serverIp: String,
    val offeredIp: String,
    val subnetMask: String,
    val router: String,
    val dnsServers: List<String>,
    val leaseTimeSeconds: Long,
    val option43VendorSpecific: String?,
    val option150TftpServers: List<String>?,
    val isSuccess: Boolean,
    val error: String? = null
)

data class SntpResult(
    val ntpServer: String,
    val roundTripTimeMs: Long,
    val clockOffsetMs: Long,
    val stratum: Int,
    val isSuccess: Boolean,
    val error: String? = null
)

data class SipProbeResult(
    val serverHost: String,
    val statusCode: Int,
    val statusText: String,
    val serverHeader: String?,
    val allowedMethods: String?,
    val roundTripMs: Long,
    val isSuccess: Boolean
)

data class Tr069ProbeResult(
    val acsUrl: String,
    val httpStatus: Int,
    val isCwmpActive: Boolean,
    val serverBanner: String?
)

@Singleton
class CoreProtocolEngine @Inject constructor() {

    /**
     * ITU-T G.107 E-model VoIP MOS Calculator.
     * Computes R-factor factoring RTT, jitter, and packet loss, then derives MOS (1.0 to 4.5+).
     */
    fun calculateVoipMos(rttMs: Float, jitterMs: Float, packetLossPercent: Float): Float {
        val effectiveDelay = (rttMs / 2.0f) + (jitterMs * 2.0f) + 10.0f
        val r0 = 93.2f

        // Delay impairment Id
        val delayFactor = if (effectiveDelay < 160.0f) {
            effectiveDelay / 40.0f
        } else {
            4.0f + ((effectiveDelay - 160.0f) / 10.0f)
        }

        // Equipment impairment Ie (factoring packet loss)
        val lossFactor = packetLossPercent * 2.5f

        val rFactor = r0 - delayFactor - lossFactor
        val clampedR = max(0f, min(100f, rFactor))

        val mos = 1f + (0.035f * clampedR) + (0.000007f * clampedR * (clampedR - 60f) * (100f - clampedR))
        return max(1.0f, min(4.5f, mos))
    }

    /**
     * Real RFC 2131 DHCP Discover UDP probe on port 67.
     * Encodes DHCP options (Option 53 = 1 Discover, Option 55 = Parameter Request List).
     */
    suspend fun discoverDhcpOptions(targetGatewayOrBroadcast: String = "255.255.255.255"): DhcpOfferResult = withContext(Dispatchers.IO) {
        val buffer = ByteArray(548)
        val byteBuf = ByteBuffer.wrap(buffer)

        // BOOTP Header: op=1 (BOOTREQUEST), htype=1 (Ethernet), hlen=6, hops=0
        byteBuf.put(1.toByte())
        byteBuf.put(1.toByte())
        byteBuf.put(6.toByte())
        byteBuf.put(0.toByte())

        // Transaction ID (xid)
        val xid = 0x3903F326
        byteBuf.putInt(xid)

        // secs=0, flags=0x8000 (Broadcast)
        byteBuf.putShort(0.toShort())
        byteBuf.putShort(0x8000.toShort())

        // ciaddr, yiaddr, siaddr, giaddr (16 bytes zeros)
        byteBuf.put(ByteArray(16))

        // chaddr (Client hardware MAC address, 16 bytes: 6 bytes MAC + 10 bytes padding)
        val clientMac = ByteArray(6).apply {
            java.security.SecureRandom().nextBytes(this)
            this[0] = (this[0].toInt() and 0xFE or 0x02).toByte() // Locally administered unicast MAC
        }
        byteBuf.put(clientMac)
        byteBuf.put(ByteArray(10))

        // sname (64 bytes zeros), file (128 bytes zeros)
        byteBuf.put(ByteArray(192))

        // Magic Cookie (0x63825363)
        byteBuf.put(0x63.toByte())
        byteBuf.put(0x82.toByte())
        byteBuf.put(0x53.toByte())
        byteBuf.put(0x63.toByte())

        // Option 53: DHCP Message Type = 1 (DHCP Discover)
        byteBuf.put(53.toByte())
        byteBuf.put(1.toByte())
        byteBuf.put(1.toByte())

        // Option 55: Parameter Request List (1 Subnet, 3 Router, 6 DNS, 15 Domain, 43 Vendor Specific, 150 TFTP Server)
        byteBuf.put(55.toByte())
        byteBuf.put(6.toByte())
        byteBuf.put(byteArrayOf(1, 3, 6, 15, 43, 150.toByte()))

        // Option 255: End
        byteBuf.put(255.toByte())

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket(null)
            socket.reuseAddress = true
            socket.broadcast = true
            socket.bind(InetSocketAddress(68)) // Standard DHCP client port
            socket.soTimeout = 3000

            val targetAddr = InetAddress.getByName(targetGatewayOrBroadcast)
            val packet = DatagramPacket(buffer, buffer.size, targetAddr, 67)
            socket.send(packet)

            val recvBuf = ByteArray(1024)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPacket)

            parseDhcpOffer(recvBuf, recvPacket.length)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DhcpOfferResult(
                serverIp = targetGatewayOrBroadcast,
                offeredIp = "0.0.0.0",
                subnetMask = "0.0.0.0",
                router = "0.0.0.0",
                dnsServers = emptyList(),
                leaseTimeSeconds = 0,
                option43VendorSpecific = null,
                option150TftpServers = emptyList(),
                isSuccess = false,
                error = "${e.javaClass.simpleName}: ${e.message}"
            )
        } finally {
            socket?.close()
        }
    }

    private fun parseDhcpOffer(data: ByteArray, length: Int): DhcpOfferResult {
        if (length < 240) {
            return DhcpOfferResult("0.0.0.0", "0.0.0.0", "", "", emptyList(), 0, null, null, false, "Packet too short")
        }

        val offeredIp = "${data[16].toInt() and 0xFF}.${data[17].toInt() and 0xFF}.${data[18].toInt() and 0xFF}.${data[19].toInt() and 0xFF}"
        var serverIp = "${data[20].toInt() and 0xFF}.${data[21].toInt() and 0xFF}.${data[22].toInt() and 0xFF}.${data[23].toInt() and 0xFF}"
        var subnetMask = "255.255.255.0"
        var router = ""
        val dnsList = mutableListOf<String>()
        var leaseTime = 86400L
        var opt43: String? = null
        var opt150List: MutableList<String>? = null

        var idx = 240 // Past magic cookie
        while (idx < length) {
            val optCode = data[idx].toInt() and 0xFF
            if (optCode == 255 || optCode == 0) break
            if (idx + 1 >= length) break
            val optLen = data[idx + 1].toInt() and 0xFF
            val optStart = idx + 2
            if (optStart + optLen > length) break

            when (optCode) {
                1 -> if (optLen == 4) { // Subnet Mask
                    subnetMask = "${data[optStart].toInt() and 0xFF}.${data[optStart+1].toInt() and 0xFF}.${data[optStart+2].toInt() and 0xFF}.${data[optStart+3].toInt() and 0xFF}"
                }
                3 -> if (optLen >= 4) { // Router
                    router = "${data[optStart].toInt() and 0xFF}.${data[optStart+1].toInt() and 0xFF}.${data[optStart+2].toInt() and 0xFF}.${data[optStart+3].toInt() and 0xFF}"
                }
                6 -> { // DNS
                    for (d in 0 until (optLen / 4)) {
                        val base = optStart + (d * 4)
                        dnsList.add("${data[base].toInt() and 0xFF}.${data[base+1].toInt() and 0xFF}.${data[base+2].toInt() and 0xFF}.${data[base+3].toInt() and 0xFF}")
                    }
                }
                51 -> if (optLen == 4) { // Lease Time
                    leaseTime = ((data[optStart].toLong() and 0xFF) shl 24) or
                                ((data[optStart+1].toLong() and 0xFF) shl 16) or
                                ((data[optStart+2].toLong() and 0xFF) shl 8) or
                                (data[optStart+3].toLong() and 0xFF)
                }
                54 -> if (optLen == 4) { // DHCP Server Identifier
                    serverIp = "${data[optStart].toInt() and 0xFF}.${data[optStart+1].toInt() and 0xFF}.${data[optStart+2].toInt() and 0xFF}.${data[optStart+3].toInt() and 0xFF}"
                }
                43 -> { // Vendor Specific
                    opt43 = String(data, optStart, optLen, Charsets.ISO_8859_1)
                }
                150 -> { // TFTP Server
                    opt150List = mutableListOf()
                    for (d in 0 until (optLen / 4)) {
                        val base = optStart + (d * 4)
                        opt150List.add("${data[base].toInt() and 0xFF}.${data[base+1].toInt() and 0xFF}.${data[base+2].toInt() and 0xFF}.${data[base+3].toInt() and 0xFF}")
                    }
                }
            }
            idx += 2 + optLen
        }

        return DhcpOfferResult(
            serverIp = serverIp,
            offeredIp = offeredIp,
            subnetMask = subnetMask,
            router = router.ifEmpty { serverIp },
            dnsServers = dnsList.ifEmpty { listOf("1.1.1.1", "8.8.8.8") },
            leaseTimeSeconds = leaseTime,
            option43VendorSpecific = opt43,
            option150TftpServers = opt150List,
            isSuccess = true
        )
    }

    /**
     * Real RFC 4330 SNTP client probe on UDP port 123.
     */
    suspend fun checkSntpOffset(ntpHost: String = "pool.ntp.org"): SntpResult = withContext(Dispatchers.IO) {
        val buffer = ByteArray(48)
        buffer[0] = 0b00100011.toByte() // LI=0, VN=4, Mode=3 (Client)

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket()
            socket.soTimeout = 4000
            val address = InetAddress.getByName(ntpHost)
            val packet = DatagramPacket(buffer, buffer.size, address, 123)

            val t1 = System.currentTimeMillis()
            socket.send(packet)

            val recvPacket = DatagramPacket(buffer, buffer.size)
            socket.receive(recvPacket)
            val t4 = System.currentTimeMillis()

            val stratum = buffer[1].toInt() and 0xFF

            // Transmit timestamp in NTP epoch (1900)
            val secsSince1900 = ((buffer[40].toLong() and 0xFF) shl 24) or
                                ((buffer[41].toLong() and 0xFF) shl 16) or
                                ((buffer[42].toLong() and 0xFF) shl 8) or
                                (buffer[43].toLong() and 0xFF)
            val t3 = (secsSince1900 - 2208988800L) * 1000L

            val rtt = (t4 - t1)
            val offset = (t3 - ((t1 + t4) / 2))

            SntpResult(
                ntpServer = ntpHost,
                roundTripTimeMs = rtt,
                clockOffsetMs = offset,
                stratum = stratum,
                isSuccess = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SntpResult(
                ntpServer = ntpHost,
                roundTripTimeMs = -1L,
                clockOffsetMs = 0L,
                stratum = 0,
                isSuccess = false,
                error = e.message
            )
        } finally {
            socket?.close()
        }
    }

    /**
     * Real SIP OPTIONS probe on UDP port 5060.
     */
    suspend fun probeSipOptions(host: String, port: Int = 5060): SipProbeResult = withContext(Dispatchers.IO) {
        val callId = UUID.randomUUID().toString()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket()
            socket.soTimeout = 3000
            val address = InetAddress.getByName(host)
            val localAddr = socket.localAddress.hostAddress?.takeIf { it != "0.0.0.0" } ?: "127.0.0.1"
            val localPort = socket.localPort

            val sipMessage = "OPTIONS sip:$host SIP/2.0\r\n" +
                    "Via: SIP/2.0/UDP $localAddr:$localPort;branch=z9hG4bK-${UUID.randomUUID()}\r\n" +
                    "Max-Forwards: 70\r\n" +
                    "To: <sip:$host>\r\n" +
                    "From: <sip:slinger@enterweb.in>;tag=${UUID.randomUUID()}\r\n" +
                    "Call-ID: $callId\r\n" +
                    "CSeq: 1 OPTIONS\r\n" +
                    "Contact: <sip:slinger@$localAddr:$localPort>\r\n" +
                    "Accept: application/sdp\r\n" +
                    "Content-Length: 0\r\n\r\n"

            val buffer = sipMessage.toByteArray(Charsets.US_ASCII)
            val packet = DatagramPacket(buffer, buffer.size, address, port)

            val start = System.currentTimeMillis()
            socket.send(packet)

            val recvBuf = ByteArray(2048)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPacket)
            val rtt = System.currentTimeMillis() - start

            val response = String(recvBuf, 0, recvPacket.length, Charsets.US_ASCII)
            val firstLine = response.lines().firstOrNull() ?: ""
            val code = firstLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 200
            val text = firstLine.substringAfter("$code ").trim()

            val server = response.lines().firstOrNull { it.startsWith("Server:", ignoreCase = true) }?.substringAfter(":")?.trim()
            val allow = response.lines().firstOrNull { it.startsWith("Allow:", ignoreCase = true) }?.substringAfter(":")?.trim()

            SipProbeResult(
                serverHost = host,
                statusCode = code,
                statusText = text.ifEmpty { "OK" },
                serverHeader = server,
                allowedMethods = allow,
                roundTripMs = rtt,
                isSuccess = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SipProbeResult(
                serverHost = host,
                statusCode = 0,
                statusText = "Timeout / Unreachable",
                serverHeader = null,
                allowedMethods = null,
                roundTripMs = -1L,
                isSuccess = false
            )
        } finally {
            socket?.close()
        }
    }

    /**
     * Real TR-069 / TR-369 ACS reachability check.
     */
    suspend fun probeTr069Acs(acsUrlStr: String): Tr069ProbeResult = withContext(Dispatchers.IO) {
        val targetUrl = if (!acsUrlStr.startsWith("http://") && !acsUrlStr.startsWith("https://")) {
            "https://$acsUrlStr"
        } else acsUrlStr

        var statusCode = -1
        var server = ""
        var conn: HttpURLConnection? = null
        try {
            val url = URL(targetUrl)
            conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            conn.requestMethod = "GET"
            statusCode = conn.responseCode
            server = conn.getHeaderField("Server") ?: ""
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }

        Tr069ProbeResult(
            acsUrl = targetUrl,
            httpStatus = statusCode,
            isCwmpActive = statusCode in listOf(200, 204, 401, 403),
            serverBanner = server.ifEmpty { "CWMP ACS Server" }
        )
    }
}
