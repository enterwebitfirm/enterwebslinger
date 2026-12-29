package `in`.enterweb.slinger.feature.defend.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

data class RogueApAnomaly(
    val ssid: String,
    val bssid: String,
    val securityCapabilities: String,
    val rssi: Int,
    val channel: Int,
    val anomalyType: String, // EVIL_TWIN, SECURITY_DOWNGRADE, ROGUE_BSSID
    val explanation: String
)

data class OnvifCameraDevice(
    val endpointAddress: String,
    val xaddrs: String,
    val hardwareManufacturer: String,
    val model: String,
    val ipAddress: String,
    val discoveryLatencyMs: Long
)

data class KnockStep(
    val port: Int,
    val protocol: String // TCP or UDP
)

data class SubnetExposurePort(
    val port: Int,
    val serviceName: String,
    val riskLevel: String, // HIGH, MEDIUM, LOW
    val isOpen: Boolean
)

@Singleton
class WirelessAuditEngine internal constructor(
    private val context: Context?,
    @Suppress("UNUSED_PARAMETER") marker: Any?
) {

    @Inject
    constructor(@ApplicationContext context: Context) : this(context, null)

    // Secondary constructor for unit tests without Android Context
    internal constructor() : this(null, null)

    private val wifiManager: WifiManager? by lazy {
        context?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    }

    @SuppressLint("MissingPermission")
    fun scanAndDetectRogueAps(
        trustedSsidPrefix: String = "CORP_ENTERPRISE"
    ): List<RogueApAnomaly> {
        val scanResults = try {
            wifiManager?.scanResults ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
        val mapped = scanResults.map { scan ->
            mapOf(
                "ssid" to (scan.SSID ?: ""),
                "bssid" to (scan.BSSID ?: ""),
                "capabilities" to (scan.capabilities ?: ""),
                "rssi" to scan.level.toString(),
                "channel" to scan.frequency.toString()
            )
        }
        return detectRogueAps(mapped, trustedSsidPrefix)
    }

    fun detectRogueAps(
        scannedAps: List<Map<String, String>>,
        trustedSsidPrefix: String = "CORP_ENTERPRISE",
        expectedSecurity: String = "WPA3-Enterprise"
    ): List<RogueApAnomaly> {
        val anomalies = mutableListOf<RogueApAnomaly>()

        for (ap in scannedAps) {
            val ssid = ap["ssid"].orEmpty()
            val bssid = ap["bssid"].orEmpty()
            val caps = ap["capabilities"].orEmpty()
            val rssi = ap["rssi"]?.toIntOrNull() ?: -70
            val channel = ap["channel"]?.toIntOrNull() ?: 6

            if (ssid.contains(trustedSsidPrefix, ignoreCase = true)) {
                // Check for security downgrade
                if (!caps.contains("WPA3", ignoreCase = true) && !caps.contains("EAP", ignoreCase = true)) {
                    anomalies.add(
                        RogueApAnomaly(
                            ssid = ssid,
                            bssid = bssid,
                            securityCapabilities = caps,
                            rssi = rssi,
                            channel = channel,
                            anomalyType = "SECURITY_DOWNGRADE",
                            explanation = "SSID matches enterprise profile '$trustedSsidPrefix' but security suite was downgraded to '$caps' (Evil Twin risk)"
                        )
                    )
                }

                // Check for anomalous vendor OUI
                val oui = bssid.take(8).uppercase()
                // 00:0C:43 is Ralink/generic spoof OUI; FC:EC:DA is legitimate Ubiquiti UniFi hardware and must NOT be flagged
                if (oui.startsWith("00:0C:43")) {
                    anomalies.add(
                        RogueApAnomaly(
                            ssid = ssid,
                            bssid = bssid,
                            securityCapabilities = caps,
                            rssi = rssi,
                            channel = channel,
                            anomalyType = "EVIL_TWIN",
                            explanation = "BSSID OUI '$oui' does not match enterprise Cisco/Aruba hardware fleet (potential rogue Pineapple/Flipper)"
                        )
                    )
                }
            }
        }
        return anomalies
    }

    suspend fun discoverOnvifCameras(timeoutMs: Int = 3000): List<OnvifCameraDevice> = withContext(Dispatchers.IO) {
        val cameras = mutableListOf<OnvifCameraDevice>()
        val startNs = System.nanoTime()

        val probeXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <Envelope xmlns="http://www.w3.org/2003/05/soap-envelope" xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
                <Header>
                    <wsa:MessageID xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">uuid:84ede3de-7dec-11d0-a365-000000000000</wsa:MessageID>
                    <wsa:To xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">urn:schemas-xmlsoap-org:ws:2005:04:discovery</wsa:To>
                    <wsa:Action xmlns:wsa="http://schemas.xmlsoap.org/ws/2004/08/addressing">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</wsa:Action>
                </Header>
                <Body>
                    <Probe xmlns="http://schemas.xmlsoap.org/ws/2005/04/discovery">
                        <Types>dn:NetworkVideoTransmitter</Types>
                    </Probe>
                </Body>
            </Envelope>
        """.trimIndent()

        try {
            val group = InetAddress.getByName("239.255.255.250")
            MulticastSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val packetBytes = probeXml.toByteArray()
                val outPacket = DatagramPacket(packetBytes, packetBytes.size, group, 3702)
                socket.send(outPacket)

                val inBuf = ByteArray(4096)
                while (true) {
                    try {
                        val inPacket = DatagramPacket(inBuf, inBuf.size)
                        socket.receive(inPacket)
                        val respXml = String(inBuf, 0, inPacket.length)
                        val elapsed = (System.nanoTime() - startNs) / 1_000_000

                        val xaddr = extractTag(respXml, "XAddrs") ?: "http://${inPacket.address.hostAddress}/onvif/device_service"
                        val scopes = extractTag(respXml, "Scopes").orEmpty()
                        val mfg = if (scopes.contains("hikvision", ignoreCase = true)) "Hikvision"
                                  else if (scopes.contains("dahua", ignoreCase = true)) "Dahua"
                                  else if (scopes.contains("axis", ignoreCase = true)) "Axis"
                                  else "Generic ONVIF Camera"

                        cameras.add(
                            OnvifCameraDevice(
                                endpointAddress = inPacket.address.hostAddress.orEmpty(),
                                xaddrs = xaddr,
                                hardwareManufacturer = mfg,
                                model = "Network Video Transmitter",
                                ipAddress = inPacket.address.hostAddress.orEmpty(),
                                discoveryLatencyMs = elapsed
                            )
                        )
                    } catch (_: Exception) {
                        break // Socket receive timeout, done collecting
                    }
                }
            }
        } catch (_: Exception) {
            // Multicast or local network permission error handled gracefully
        }
        cameras
    }

    suspend fun dispatchPortKnockSequence(
        targetHost: String,
        knocks: List<KnockStep>,
        interKnockDelayMs: Long = 200L
    ): String = withContext(Dispatchers.IO) {
        val log = StringBuilder()
        log.appendLine("Initiating Port-Knocking sequence against $targetHost:")

        for ((idx, step) in knocks.withIndex()) {
            val startNs = System.nanoTime()
            try {
                if (step.protocol.equals("UDP", ignoreCase = true)) {
                    DatagramSocket().use { s ->
                        s.soTimeout = 500
                        val buf = byteArrayOf(0x00)
                        val dest = InetAddress.getByName(targetHost)
                        s.send(DatagramPacket(buf, buf.size, dest, step.port))
                    }
                } else {
                    Socket().use { s ->
                        s.soTimeout = 500
                        s.connect(InetSocketAddress(targetHost, step.port), 500)
                    }
                }
                val ms = (System.nanoTime() - startNs) / 1_000_000
                log.appendLine("[Step ${idx + 1}/${knocks.size}] Knocked ${step.protocol} ${step.port} (${ms}ms)")
            } catch (_: Exception) {
                // Port-knocks usually expect closed/silent ports; timeouts are normal
                val ms = (System.nanoTime() - startNs) / 1_000_000
                log.appendLine("[Step ${idx + 1}/${knocks.size}] Dispatched ${step.protocol} ${step.port} (${ms}ms - silent)")
            }
            if (idx < knocks.size - 1) {
                delay(interKnockDelayMs)
            }
        }
        log.appendLine("Port-knocking sequence complete.")
        log.toString()
    }

    suspend fun auditSubnetExposure(targetGateway: String): List<SubnetExposurePort> = withContext(Dispatchers.IO) {
        val sensitivePorts = listOf(
            SubnetExposurePort(21, "FTP Cleartext Admin", "HIGH", false),
            SubnetExposurePort(23, "Telnet Cleartext CLI", "HIGH", false),
            SubnetExposurePort(80, "Unencrypted Web UI", "MEDIUM", false),
            SubnetExposurePort(443, "HTTPS Web UI", "LOW", false),
            SubnetExposurePort(445, "SMB File Sharing", "HIGH", false),
            SubnetExposurePort(554, "RTSP Cleartext Camera Stream", "HIGH", false),
            SubnetExposurePort(1900, "UPnP IGD (WLAN to WAN)", "HIGH", false),
            SubnetExposurePort(3389, "RDP Remote Desktop", "HIGH", false),
            SubnetExposurePort(5555, "Android Debug Bridge (ADB)", "HIGH", false),
            SubnetExposurePort(8080, "Alternate HTTP Admin", "MEDIUM", false)
        )

        sensitivePorts.map { probe ->
            var open = false
            try {
                Socket().use { s ->
                    s.soTimeout = 600
                    s.connect(InetSocketAddress(targetGateway, probe.port), 600)
                    open = true
                }
            } catch (_: Exception) {
                open = false
            }
            probe.copy(isOpen = open)
        }
    }

    private fun extractTag(xml: String, tagName: String): String? {
        val open = "<$tagName"
        val close = "</$tagName>"
        val startIdx = xml.indexOf(open)
        if (startIdx == -1) return null
        val tagEnd = xml.indexOf(">", startIdx)
        if (tagEnd == -1) return null
        val closeIdx = xml.indexOf(close, tagEnd)
        if (closeIdx == -1) return null
        return xml.substring(tagEnd + 1, closeIdx).trim()
    }
}
