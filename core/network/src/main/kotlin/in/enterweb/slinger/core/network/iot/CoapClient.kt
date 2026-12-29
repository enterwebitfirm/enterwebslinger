package `in`.enterweb.slinger.core.network.iot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

enum class CoapMethod(val code: Int) {
    GET(1),
    POST(2),
    PUT(3),
    DELETE(4)
}

data class CoapResource(
    val path: String,
    val resourceType: String?,
    val title: String?,
    val interfaceDesc: String?
)

data class CoapResponse(
    val isSuccess: Boolean,
    val responseCode: String,
    val codeValue: Int,
    val messageId: Int,
    val payload: String,
    val latencyMs: Long,
    val resources: List<CoapResource> = emptyList(),
    val errorMessage: String? = null
)

@Singleton
class CoapClient @Inject constructor() {

    private val messageIdCounter = AtomicInteger(100)

    suspend fun sendRequest(
        host: String,
        port: Int = 5683,
        method: CoapMethod = CoapMethod.GET,
        uriPath: String = ".well-known/core",
        payload: String? = null,
        timeoutMs: Int = 3000
    ): CoapResponse = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var socket: DatagramSocket? = null

        try {
            socket = DatagramSocket()
            socket.soTimeout = timeoutMs

            val msgId = messageIdCounter.incrementAndGet() and 0xFFFF
            val packetBytes = buildCoapPacket(method.code, msgId, uriPath, payload)

            val address = InetAddress.getByName(host)
            val sendPacket = DatagramPacket(packetBytes, packetBytes.size, address, port)
            socket.send(sendPacket)

            val receiveBuffer = ByteArray(2048)
            val receivePacket = DatagramPacket(receiveBuffer, receiveBuffer.size)
            socket.receive(receivePacket)

            val elapsed = System.currentTimeMillis() - startTime
            val respData = receivePacket.data.copyOfRange(0, receivePacket.length)

            parseCoapResponse(respData, elapsed)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            CoapResponse(
                isSuccess = false,
                responseCode = "ERROR",
                codeValue = 0,
                messageId = 0,
                payload = "",
                latencyMs = System.currentTimeMillis() - startTime,
                errorMessage = e.message ?: "CoAP request timeout or network error"
            )
        } finally {
            socket?.close()
        }
    }

    private fun buildCoapPacket(code: Int, msgId: Int, uriPath: String, payload: String?): ByteArray {
        val bytes = mutableListOf<Byte>()
        // Header: Ver=1 (01b), Type=Confirmable(00b), TokenLen=0 -> 0x40
        bytes.add(0x40.toByte())
        // Code (e.g. 1 for GET)
        bytes.add(code.toByte())
        // Message ID (16-bit big endian)
        bytes.add(((msgId shr 8) and 0xFF).toByte())
        bytes.add((msgId and 0xFF).toByte())

        // Add Uri-Path options (Option #11)
        val pathSegments = uriPath.trim('/').split('/').filter { it.isNotEmpty() }
        var lastOptionNum = 0
        for (segment in pathSegments) {
            val segBytes = segment.toByteArray(Charsets.UTF_8)
            val optionDelta = 11 - lastOptionNum
            lastOptionNum = 11

            val optionHeader = if (segBytes.size < 13) {
                ((optionDelta shl 4) or segBytes.size).toByte()
            } else {
                ((optionDelta shl 4) or 13).toByte()
            }
            bytes.add(optionHeader)
            if (segBytes.size >= 13) {
                bytes.add((segBytes.size - 13).toByte())
            }
            for (b in segBytes) bytes.add(b)
        }

        // Add payload if present
        if (!payload.isNullOrEmpty()) {
            bytes.add(0xFF.toByte()) // Payload marker
            val pBytes = payload.toByteArray(Charsets.UTF_8)
            for (b in pBytes) bytes.add(b)
        }

        return bytes.toByteArray()
    }

    private fun parseCoapResponse(bytes: ByteArray, latencyMs: Long): CoapResponse {
        if (bytes.size < 4) {
            return CoapResponse(
                isSuccess = false,
                responseCode = "MALFORMED",
                codeValue = 0,
                messageId = 0,
                payload = "",
                latencyMs = latencyMs,
                errorMessage = "Response too short (< 4 bytes)"
            )
        }

        val codeByte = bytes[1].toInt() and 0xFF
        val codeClass = codeByte shr 5
        val codeDetail = codeByte and 0x1F
        val formattedCode = "$codeClass.%02d".format(codeDetail)

        val msgId = ((bytes[2].toInt() and 0xFF) shl 8) or (bytes[3].toInt() and 0xFF)
        val tokenLen = bytes[0].toInt() and 0x0F

        var offset = 4 + tokenLen

        // Parse options until 0xFF (payload marker) or end
        while (offset < bytes.size && bytes[offset] != 0xFF.toByte()) {
            val optHeader = bytes[offset].toInt() and 0xFF
            offset++
            var optLen = optHeader and 0x0F
            val optDelta = optHeader shr 4

            if (optDelta == 13) offset++
            else if (optDelta == 14) offset += 2

            if (optLen == 13) {
                optLen = (bytes[offset].toInt() and 0xFF) + 13
                offset++
            } else if (optLen == 14) {
                optLen = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF) + 269
                offset += 2
            }
            offset += optLen
        }

        val payload = if (offset < bytes.size && bytes[offset] == 0xFF.toByte()) {
            String(bytes, offset + 1, bytes.size - offset - 1, Charsets.UTF_8)
        } else {
            ""
        }

        val resources = if (payload.contains("<") && payload.contains(">")) {
            parseCoreLinkFormat(payload)
        } else {
            emptyList()
        }

        val isSuccess = codeClass == 2 // 2.xx Success
        return CoapResponse(
            isSuccess = isSuccess,
            responseCode = "$formattedCode ${getCoapStatusText(codeClass, codeDetail)}",
            codeValue = codeByte,
            messageId = msgId,
            payload = payload,
            latencyMs = latencyMs,
            resources = resources
        )
    }

    private fun parseCoreLinkFormat(payload: String): List<CoapResource> {
        val list = mutableListOf<CoapResource>()
        val entries = payload.split(',')
        for (entry in entries) {
            val trimmed = entry.trim()
            val uriMatch = Regex("""<([^>]+)>""").find(trimmed)
            if (uriMatch != null) {
                val path = uriMatch.groupValues[1]
                val rt = Regex("""rt="?([^";]+)"?""").find(trimmed)?.groupValues?.get(1)
                val title = Regex("""title="?([^";]+)"?""").find(trimmed)?.groupValues?.get(1)
                val ifDesc = Regex("""if="?([^";]+)"?""").find(trimmed)?.groupValues?.get(1)
                list.add(CoapResource(path, rt, title, ifDesc))
            }
        }
        return list
    }

    private fun getCoapStatusText(codeClass: Int, detail: Int): String {
        return when (codeClass) {
            2 -> when (detail) {
                1 -> "Created"
                2 -> "Deleted"
                3 -> "Valid"
                4 -> "Changed"
                5 -> "Content"
                else -> "Success"
            }
            4 -> when (detail) {
                0 -> "Bad Request"
                1 -> "Unauthorized"
                4 -> "Not Found"
                5 -> "Method Not Allowed"
                else -> "Client Error"
            }
            5 -> when (detail) {
                0 -> "Internal Server Error"
                1 -> "Not Implemented"
                2 -> "Bad Gateway"
                3 -> "Service Unavailable"
                else -> "Server Error"
            }
            else -> "Response"
        }
    }
}
