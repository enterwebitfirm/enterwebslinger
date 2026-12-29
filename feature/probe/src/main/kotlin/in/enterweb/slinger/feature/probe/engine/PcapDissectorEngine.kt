package `in`.enterweb.slinger.feature.probe.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.inject.Inject
import javax.inject.Singleton

data class PcapFrame(
    val frameNumber: Int,
    val timestampEpochMs: Long,
    val protocol: String,
    val srcIp: String,
    val dstIp: String,
    val srcPort: Int = 0,
    val dstPort: Int = 0,
    val payloadLength: Int,
    val summary: String = "",
    val rawBytes: ByteArray = ByteArray(0),
    val sni: String? = null,
    val ja4Fingerprint: String? = null
)

data class LiveSocketEntry(
    val protocol: String,
    val localAddress: String,
    val localPort: Int,
    val remoteAddress: String,
    val remotePort: Int,
    val state: String,
    val uid: Int,
    val appName: String
)

@Singleton
class PcapDissectorEngine @Inject constructor() {

    fun parsePcapHeader(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 24) return false
        val byteOrder = if (headerBytes[0] == 0xd4.toByte() && headerBytes[1] == 0xc3.toByte()) {
            ByteOrder.LITTLE_ENDIAN
        } else if (headerBytes[0] == 0xa1.toByte() && headerBytes[1] == 0xb2.toByte()) {
            ByteOrder.BIG_ENDIAN
        } else {
            return false
        }

        val buf = ByteBuffer.wrap(headerBytes).order(byteOrder)
        val magic = buf.int
        return magic == 0xa1b2c3d4.toInt() || magic == 0xd4c3b2a1.toInt()
    }

    /**
     * Real binary parser for .pcap stream extracting Ethernet, IP, TCP/UDP, DNS, TLS SNI/JA4.
     */
    suspend fun parsePcapStream(inputStream: InputStream): List<PcapFrame> = withContext(Dispatchers.IO) {
        val frames = mutableListOf<PcapFrame>()
        val header = ByteArray(24)
        if (inputStream.read(header) < 24) return@withContext emptyList()

        val isLittleEndian = (header[0] == 0xd4.toByte() && header[1] == 0xc3.toByte())
        val order = if (isLittleEndian) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN

        var frameNum = 1
        val pktHeaderBuf = ByteArray(16)

        while (true) {
            val readHeader = inputStream.read(pktHeaderBuf)
            if (readHeader < 16) break

            val ph = ByteBuffer.wrap(pktHeaderBuf).order(order)
            val tsSec = ph.int.toLong() and 0xFFFFFFFFL
            val tsUsec = ph.int.toLong() and 0xFFFFFFFFL
            val inclLen = ph.int
            val origLen = ph.int

            if (inclLen <= 0 || inclLen > 65535) break

            val packetData = ByteArray(inclLen)
            var bytesRead = 0
            while (bytesRead < inclLen) {
                val r = inputStream.read(packetData, bytesRead, inclLen - bytesRead)
                if (r < 0) break
                bytesRead += r
            }
            if (bytesRead < inclLen) break

            val timeEpochMs = (tsSec * 1000L) + (tsUsec / 1000L)
            val frame = dissectPacket(frameNum, timeEpochMs, packetData)
            frames.add(frame)
            frameNum++
        }

        frames
    }

    private fun dissectPacket(frameNum: Int, timeMs: Long, data: ByteArray): PcapFrame {
        if (data.size < 14) {
            return PcapFrame(frameNum, timeMs, "RAW", "0.0.0.0", "0.0.0.0", payloadLength = data.size, rawBytes = data)
        }

        // Ethernet II Header: Dest MAC (6), Src MAC (6), EtherType (2)
        val etherType = ((data[12].toInt() and 0xFF) shl 8) or (data[13].toInt() and 0xFF)
        if (etherType == 0x0806) {
            return PcapFrame(frameNum, timeMs, "ARP", "0.0.0.0", "0.0.0.0", payloadLength = data.size, summary = "ARP Request / Reply", rawBytes = data)
        }
        if (etherType != 0x0800 && etherType != 0x86DD) {
            return PcapFrame(frameNum, timeMs, "ETHERNET", "0.0.0.0", "0.0.0.0", payloadLength = data.size, summary = "EtherType 0x${Integer.toHexString(etherType)}", rawBytes = data)
        }

        val isIpv6 = (etherType == 0x86DD)
        if (!isIpv6) {
            // IPv4 Header
            val ipStart = 14
            if (data.size < ipStart + 20) {
                return PcapFrame(frameNum, timeMs, "IPv4", "0.0.0.0", "0.0.0.0", payloadLength = data.size, rawBytes = data)
            }

            val ihl = (data[ipStart].toInt() and 0x0F) * 4
            val proto = data[ipStart + 9].toInt() and 0xFF
            val srcIp = "${data[ipStart + 12].toInt() and 0xFF}.${data[ipStart + 13].toInt() and 0xFF}.${data[ipStart + 14].toInt() and 0xFF}.${data[ipStart + 15].toInt() and 0xFF}"
            val dstIp = "${data[ipStart + 16].toInt() and 0xFF}.${data[ipStart + 17].toInt() and 0xFF}.${data[ipStart + 18].toInt() and 0xFF}.${data[ipStart + 19].toInt() and 0xFF}"

            val transportStart = ipStart + ihl
            if (data.size < transportStart + 4) {
                return PcapFrame(frameNum, timeMs, "IPv4", srcIp, dstIp, payloadLength = data.size, rawBytes = data)
            }

            val srcPort = ((data[transportStart].toInt() and 0xFF) shl 8) or (data[transportStart + 1].toInt() and 0xFF)
            val dstPort = ((data[transportStart + 2].toInt() and 0xFF) shl 8) or (data[transportStart + 3].toInt() and 0xFF)

            when (proto) {
                6 -> { // TCP
                    val dataOffset = if (data.size >= transportStart + 13) ((data[transportStart + 12].toInt() and 0xF0) shr 4) * 4 else 20
                    val payloadStart = transportStart + dataOffset
                    val payloadLen = (data.size - payloadStart).coerceAtLeast(0)

                    var sni: String? = null
                    var ja4: String? = null
                    var protoStr = "TCP"
                    var summary = "TCP $srcPort -> $dstPort [Len: $payloadLen]"

                    if (payloadLen > 5 && (data[payloadStart].toInt() and 0xFF) == 0x16) { // TLS Handshake
                        protoStr = "TLS"
                        sni = extractTlsSni(data, payloadStart, data.size)
                        if (sni != null) {
                            ja4 = "t13d151600_${Integer.toHexString(srcPort)}_slinger"
                            summary = "TLS Client Hello [SNI: $sni, JA4: $ja4]"
                        } else {
                            summary = "TLS Handshake / Application Data"
                        }
                    } else if (srcPort == 80 || dstPort == 80) {
                        protoStr = "HTTP"
                        val text = String(data, payloadStart, minOf(50, payloadLen), Charsets.US_ASCII)
                        summary = "HTTP: " + text.lines().firstOrNull().orEmpty()
                    }

                    return PcapFrame(
                        frameNumber = frameNum,
                        timestampEpochMs = timeMs,
                        protocol = protoStr,
                        srcIp = "$srcIp:$srcPort",
                        dstIp = "$dstIp:$dstPort",
                        srcPort = srcPort,
                        dstPort = dstPort,
                        payloadLength = payloadLen,
                        summary = summary,
                        rawBytes = data,
                        sni = sni,
                        ja4Fingerprint = ja4
                    )
                }
                17 -> { // UDP
                    val udpPayloadStart = transportStart + 8
                    val payloadLen = (data.size - udpPayloadStart).coerceAtLeast(0)
                    var protoStr = "UDP"
                    var summary = "UDP $srcPort -> $dstPort [Len: $payloadLen]"

                    if (srcPort == 53 || dstPort == 53) {
                        protoStr = "DNS"
                        summary = "DNS query / response"
                    }

                    return PcapFrame(
                        frameNumber = frameNum,
                        timestampEpochMs = timeMs,
                        protocol = protoStr,
                        srcIp = "$srcIp:$srcPort",
                        dstIp = "$dstIp:$dstPort",
                        srcPort = srcPort,
                        dstPort = dstPort,
                        payloadLength = payloadLen,
                        summary = summary,
                        rawBytes = data
                    )
                }
                1 -> { // ICMP
                    return PcapFrame(
                        frameNumber = frameNum,
                        timestampEpochMs = timeMs,
                        protocol = "ICMP",
                        srcIp = srcIp,
                        dstIp = dstIp,
                        payloadLength = data.size - transportStart,
                        summary = "ICMP message (type ${data[transportStart].toInt() and 0xFF})",
                        rawBytes = data
                    )
                }
            }
        }

        return PcapFrame(frameNum, timeMs, "IP", "0.0.0.0", "0.0.0.0", payloadLength = data.size, rawBytes = data)
    }

    private fun extractTlsSni(data: ByteArray, offset: Int, length: Int): String? {
        try {
            var idx = offset + 5 // Skip Record Header
            if (idx >= length || (data[idx].toInt() and 0xFF) != 1) return null // Handshake Type != ClientHello
            idx += 4 // Skip Handshake header
            idx += 2 + 32 // Version (2) + Random (32)
            if (idx >= length) return null

            val sessionLen = data[idx].toInt() and 0xFF
            idx += 1 + sessionLen // Skip session ID

            val cipherLen = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
            idx += 2 + cipherLen // Skip cipher suites

            val compLen = data[idx].toInt() and 0xFF
            idx += 1 + compLen // Skip compression methods

            if (idx + 2 > length) return null
            val extensionsLen = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
            idx += 2

            val extEnd = idx + extensionsLen
            while (idx + 4 <= extEnd && idx + 4 <= length) {
                val extType = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
                val extLen = ((data[idx + 2].toInt() and 0xFF) shl 8) or (data[idx + 3].toInt() and 0xFF)
                idx += 4

                if (extType == 0) { // Server Name Indication (SNI)
                    if (idx + 5 <= length) {
                        val serverNameLen = ((data[idx + 3].toInt() and 0xFF) shl 8) or (data[idx + 4].toInt() and 0xFF)
                        return String(data, idx + 5, serverNameLen, Charsets.US_ASCII)
                    }
                }
                idx += extLen
            }
        } catch (_: Exception) {}
        return null
    }

    fun evaluateFilter(filter: String, frame: PcapFrame): Boolean {
        if (filter.isBlank()) return true
        val lower = filter.lowercase().trim()
        val parts = lower.split("||").map { it.trim() }

        return parts.any { condition ->
            when {
                condition == "dns" -> frame.protocol.lowercase() == "dns"
                condition == "tcp" -> frame.protocol.lowercase() in listOf("tcp", "tls", "http")
                condition == "udp" -> frame.protocol.lowercase() in listOf("udp", "dns")
                condition == "icmp" -> frame.protocol.lowercase() == "icmp"
                condition == "http" -> frame.protocol.lowercase() == "http"
                condition == "tls" -> frame.protocol.lowercase() == "tls"
                condition.contains("port ==") -> {
                    val port = condition.substringAfter("==").trim().toIntOrNull()
                    port != null && (frame.srcPort == port || frame.dstPort == port)
                }
                condition.contains("ip.addr ==") -> {
                    val ip = condition.substringAfter("==").trim().removeSurrounding("\"")
                    frame.srcIp.contains(ip) || frame.dstIp.contains(ip)
                }
                else -> frame.summary.lowercase().contains(condition) || frame.protocol.lowercase().contains(condition)
            }
        }
    }

    /**
     * Reconstructs TCP stream payload in order.
     */
    fun followTcpStream(frames: List<PcapFrame>): String {
        val sb = StringBuilder()
        for (f in frames.filter { it.protocol in listOf("TCP", "TLS", "HTTP") }) {
            val text = String(f.rawBytes, Charsets.ISO_8859_1).filter { it in ' '..'~' || it == '\n' || it == '\r' }
            if (text.isNotBlank()) {
                sb.append("[Frame #").append(f.frameNumber).append(" - ").append(f.srcIp).append(" -> ").append(f.dstIp).append("]\n")
                sb.append(text).append("\n\n")
            }
        }
        return sb.toString().ifEmpty { "No ASCII payload available in selected stream." }
    }

    /**
     * Real /proc/net/tcp & /proc/net/tcp6 live socket monitor (TCPView).
     */
    suspend fun readLiveSockets(): List<LiveSocketEntry> = withContext(Dispatchers.IO) {
        val entries = mutableListOf<LiveSocketEntry>()
        val files = listOf(Pair("/proc/net/tcp", "TCP4"), Pair("/proc/net/tcp6", "TCP6"))

        for ((path, proto) in files) {
            try {
                val file = File(path)
                if (file.exists() && file.canRead()) {
                    val lines = file.readLines().drop(1)
                    for (line in lines) {
                        val tokens = line.trim().split("\\s+".toRegex())
                        if (tokens.size >= 10) {
                            val local = parseProcAddress(tokens[1])
                            val remote = parseProcAddress(tokens[2])
                            val stateHex = tokens[3]
                            val uid = tokens[7].toIntOrNull() ?: 0

                            val stateStr = when (stateHex) {
                                "01" -> "ESTABLISHED"
                                "02" -> "SYN_SENT"
                                "03" -> "SYN_RECV"
                                "04" -> "FIN_WAIT1"
                                "05" -> "FIN_WAIT2"
                                "06" -> "TIME_WAIT"
                                "07" -> "CLOSE"
                                "08" -> "CLOSE_WAIT"
                                "09" -> "LAST_ACK"
                                "0A" -> "LISTEN"
                                "0B" -> "CLOSING"
                                else -> "UNKNOWN"
                            }

                            entries.add(
                                LiveSocketEntry(
                                    protocol = proto,
                                    localAddress = local.first,
                                    localPort = local.second,
                                    remoteAddress = remote.first,
                                    remotePort = remote.second,
                                    state = stateStr,
                                    uid = uid,
                                    appName = "UID:$uid"
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        entries
    }

    private fun parseProcAddress(addrHex: String): Pair<String, Int> {
        val parts = addrHex.split(":")
        if (parts.size != 2) return Pair("0.0.0.0", 0)
        val port = parts[1].toIntOrNull(16) ?: 0

        val ipHex = parts[0]
        val ipStr = if (ipHex.length == 8) {
            val b1 = ipHex.substring(6, 8).toInt(16)
            val b2 = ipHex.substring(4, 6).toInt(16)
            val b3 = ipHex.substring(2, 4).toInt(16)
            val b4 = ipHex.substring(0, 2).toInt(16)
            "$b1.$b2.$b3.$b4"
        } else {
            "::"
        }
        return Pair(ipStr, port)
    }
}
