package `in`.enterweb.slinger.feature.pulse.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class OnvifDiscoveredDevice(
    val ip: String,
    val xaddrs: String?,
    val scopes: String?,
    val modelOrName: String?
)

@Singleton
class OnvifDiscoveryProbe @Inject constructor() {

    /**
     * Sends an ONVIF WS-Discovery SOAP Probe (UDP multicast 239.255.255.250:3702).
     * Discovers IP cameras and NVRs on the local L2 broadcast domain.
     */
    suspend fun discoverCameras(timeoutMs: Int = 1200): List<OnvifDiscoveredDevice> = withContext(Dispatchers.IO) {
        val devices = mutableListOf<OnvifDiscoveredDevice>()
        val messageId = UUID.randomUUID().toString()

        val probeXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <Envelope xmlns:dn="http://www.onvif.org/ver10/network/wsdl" xmlns="http://www.w3.org/2003/05/soap-envelope">
              <Header>
                <wsa:MessageID xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">urn:uuid:$messageId</wsa:MessageID>
                <wsa:To xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">urn:schemas-xmlsoap-org:ws:2005:04:discovery</wsa:To>
                <wsa:Action xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</wsa:Action>
              </Header>
              <Body>
                <Probe xmlns="http://schemas.xmlsoap.org/ws/2005/04/discovery">
                  <Types xmlns:dn="http://www.onvif.org/ver10/network/wsdl">dn:NetworkVideoTransmitter</Types>
                </Probe>
              </Body>
            </Envelope>
        """.trimIndent()

        val sendBytes = probeXml.toByteArray(Charsets.UTF_8)

        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val group = InetAddress.getByName("239.255.255.250")
                val sendPacket = DatagramPacket(sendBytes, sendBytes.size, group, 3702)
                socket.send(sendPacket)

                val buffer = ByteArray(4096)
                val endTime = System.currentTimeMillis() + timeoutMs

                while (System.currentTimeMillis() < endTime) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val sourceIp = packet.address.hostAddress ?: continue
                        val responseXml = String(packet.data, 0, packet.length, Charsets.UTF_8)

                        val xaddrs = extractTag(responseXml, "XAddrs")
                        val scopes = extractTag(responseXml, "Scopes")

                        var modelName: String? = null
                        if (scopes != null) {
                            val items = scopes.split(" ")
                            val nameItem = items.firstOrNull { it.contains("name/", ignoreCase = true) }
                            val hwItem = items.firstOrNull { it.contains("hardware/", ignoreCase = true) }
                            modelName = nameItem?.substringAfterLast("/") ?: hwItem?.substringAfterLast("/")
                        }

                        if (devices.none { it.ip == sourceIp }) {
                            devices.add(
                                OnvifDiscoveredDevice(
                                    ip = sourceIp,
                                    xaddrs = xaddrs,
                                    scopes = scopes,
                                    modelOrName = modelName
                                )
                            )
                        }
                    } catch (_: SocketTimeoutException) {
                        break
                    }
                }
            }
        } catch (_: Exception) {
            // Multicast socket error fallback
        }

        devices
    }

    private fun extractTag(xml: String, tagName: String): String? {
        val startTag = "<$tagName"
        val endTag = "</"
        val startIndex = xml.indexOf(startTag)
        if (startIndex == -1) return null
        val tagClose = xml.indexOf(">", startIndex)
        if (tagClose == -1) return null
        val endIndex = xml.indexOf(endTag, tagClose)
        if (endIndex == -1) return null
        return xml.substring(tagClose + 1, endIndex).trim()
    }
}
