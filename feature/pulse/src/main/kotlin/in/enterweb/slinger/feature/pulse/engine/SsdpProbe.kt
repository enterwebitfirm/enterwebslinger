package `in`.enterweb.slinger.feature.pulse.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

data class SsdpDevice(
    val ip: String,
    val server: String?,
    val location: String?,
    val deviceType: String?
)

@Singleton
class SsdpProbe @Inject constructor() {

    suspend fun discoverDevices(timeoutMs: Int = 1000): List<SsdpDevice> = withContext(Dispatchers.IO) {
        val devices = mutableListOf<SsdpDevice>()
        val searchMessage = """
            M-SEARCH * HTTP/1.1
            HOST: 239.255.255.250:1900
            MAN: "ssdp:discover"
            MX: 1
            ST: ssdp:all

        """.trimIndent().replace("\n", "\r\n")

        val sendData = searchMessage.toByteArray(Charsets.UTF_8)

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val group = InetAddress.getByName("239.255.255.250")
                val packet = DatagramPacket(sendData, sendData.size, group, 1900)
                socket.send(packet)

                val buffer = ByteArray(2048)
                val endTime = System.currentTimeMillis() + timeoutMs

                while (System.currentTimeMillis() < endTime) {
                    try {
                        val responsePacket = DatagramPacket(buffer, buffer.size)
                        socket.receive(responsePacket)

                        val responseText = String(responsePacket.data, 0, responsePacket.length, Charsets.UTF_8)
                        val sourceIp = responsePacket.address.hostAddress ?: continue

                        var server: String? = null
                        var location: String? = null
                        var st: String? = null

                        responseText.lines().forEach { line ->
                            val lower = line.lowercase()
                            when {
                                lower.startsWith("server:") -> server = line.substringAfter(":").trim()
                                lower.startsWith("location:") -> location = line.substringAfter(":").trim()
                                lower.startsWith("st:") -> st = line.substringAfter(":").trim()
                            }
                        }

                        if (devices.none { it.ip == sourceIp }) {
                            devices.add(SsdpDevice(sourceIp, server, location, st))
                        }
                    } catch (_: SocketTimeoutException) {
                        break
                    }
                }
            }
        } catch (_: Exception) {
            // Multicast or socket error
        }

        devices
    }
}
