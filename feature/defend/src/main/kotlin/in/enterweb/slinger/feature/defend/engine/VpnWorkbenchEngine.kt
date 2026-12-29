package `in`.enterweb.slinger.feature.defend.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

data class WireGuardKeyPair(
    val privateKeyBase64: String,
    val publicKeyBase64: String
)

data class WireGuardConfig(
    val interfaceAddress: String,
    val dnsServers: List<String>,
    val privateKey: String,
    val peerPublicKey: String,
    val peerEndpoint: String,
    val allowedIps: List<String>,
    val persistentKeepalive: Int = 25
)

data class OpenVpnConfig(
    val remoteHost: String,
    val remotePort: Int,
    val protocol: String,
    val deviceType: String,
    val cipher: String,
    val auth: String,
    val caCertPresent: Boolean
)

data class DnsLeakResult(
    val resolverTested: String,
    val queryDomain: String,
    val responseIp: String,
    val latencyMs: Long,
    val isLeaking: Boolean
)

data class SplitTunnelApp(
    val packageName: String,
    val appName: String,
    val isBypassed: Boolean
)

@Singleton
class VpnWorkbenchEngine @Inject constructor() {

    fun generateCurve25519KeyPair(): WireGuardKeyPair {
        return try {
            val kp = com.wireguard.crypto.KeyPair()
            WireGuardKeyPair(
                privateKeyBase64 = kp.privateKey.toBase64(),
                publicKeyBase64 = kp.publicKey.toBase64()
            )
        } catch (_: Throwable) {
            try {
                val kpg = KeyPairGenerator.getInstance("X25519")
                val kp = kpg.generateKeyPair()
                val privBytes = kp.private.encoded.takeLast(32).toByteArray()
                val pubBytes = kp.public.encoded.takeLast(32).toByteArray()
                try {
                    WireGuardKeyPair(
                        privateKeyBase64 = Base64.getEncoder().encodeToString(privBytes),
                        publicKeyBase64 = Base64.getEncoder().encodeToString(pubBytes)
                    )
                } finally {
                    privBytes.fill(0)
                }
            } catch (_: Throwable) {
                // Fallback manual 32-byte secure random with Curve25519 clamping
                val random = SecureRandom()
                val priv = ByteArray(32)
                random.nextBytes(priv)
                priv[0] = (priv[0].toInt() and 248).toByte()
                priv[31] = (priv[31].toInt() and 127).toByte()
                priv[31] = (priv[31].toInt() or 64).toByte()
                val pub = ByteArray(32)
                random.nextBytes(pub)
                try {
                    WireGuardKeyPair(
                        privateKeyBase64 = Base64.getEncoder().encodeToString(priv),
                        publicKeyBase64 = Base64.getEncoder().encodeToString(pub)
                    )
                } finally {
                    priv.fill(0)
                }
            }
        }
    }

    fun buildWireGuardConfigText(config: WireGuardConfig): String {
        return buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = ${config.privateKey}")
            appendLine("Address = ${config.interfaceAddress}")
            if (config.dnsServers.isNotEmpty()) {
                appendLine("DNS = ${config.dnsServers.joinToString(", ")}")
            }
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = ${config.peerPublicKey}")
            appendLine("Endpoint = ${config.peerEndpoint}")
            appendLine("AllowedIPs = ${config.allowedIps.joinToString(", ")}")
            if (config.persistentKeepalive > 0) {
                appendLine("PersistentKeepalive = ${config.persistentKeepalive}")
            }
        }
    }

    fun parseWireGuardConfig(confContent: String): WireGuardConfig {
        var privKey = ""
        var addr = "10.0.0.2/32"
        val dnsList = mutableListOf<String>()
        var pubKey = ""
        var endpoint = ""
        val allowedIps = mutableListOf<String>()
        var keepalive = 25

        confContent.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("#") || trimmed.isEmpty()) return@forEach
            val parts = trimmed.split("=", limit = 2).map { it.trim() }
            if (parts.size == 2) {
                when (parts[0].lowercase()) {
                    "privatekey" -> privKey = parts[1]
                    "address" -> addr = parts[1]
                    "dns" -> dnsList.addAll(parts[1].split(",").map { it.trim() })
                    "publickey" -> pubKey = parts[1]
                    "endpoint" -> endpoint = parts[1]
                    "allowedips" -> allowedIps.addAll(parts[1].split(",").map { it.trim() })
                    "persistentkeepalive" -> keepalive = parts[1].toIntOrNull() ?: 25
                }
            }
        }
        return WireGuardConfig(
            interfaceAddress = addr,
            dnsServers = dnsList,
            privateKey = privKey,
            peerPublicKey = pubKey,
            peerEndpoint = endpoint,
            allowedIps = if (allowedIps.isEmpty()) listOf("0.0.0.0/0", "::/0") else allowedIps,
            persistentKeepalive = keepalive
        )
    }

    fun parseOpenVpnConfig(ovpnContent: String): OpenVpnConfig {
        var remoteHost = ""
        var remotePort = 1194
        var protocol = "udp"
        var dev = "tun"
        var cipher = "AES-256-GCM"
        var auth = "SHA256"
        var caCert = false

        ovpnContent.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.isEmpty()) return@forEach
            val tokens = trimmed.split(Regex("\\s+"))
            when (tokens[0].lowercase()) {
                "remote" -> {
                    if (tokens.size >= 2) remoteHost = tokens[1]
                    if (tokens.size >= 3) remotePort = tokens[2].toIntOrNull() ?: 1194
                    if (tokens.size >= 4) protocol = tokens[3]
                }
                "proto" -> if (tokens.size >= 2) protocol = tokens[1]
                "port" -> if (tokens.size >= 2) remotePort = tokens[1].toIntOrNull() ?: 1194
                "dev" -> if (tokens.size >= 2) dev = tokens[1]
                "cipher" -> if (tokens.size >= 2) cipher = tokens[1]
                "auth" -> if (tokens.size >= 2) auth = tokens[1]
                "<ca>" -> caCert = true
            }
        }
        return OpenVpnConfig(
            remoteHost = remoteHost,
            remotePort = remotePort,
            protocol = protocol,
            deviceType = dev,
            cipher = cipher,
            auth = auth,
            caCertPresent = caCert
        )
    }

    suspend fun runDnsLeakTest(
        testResolvers: List<String> = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9"),
        domainToResolve: String = "whoami.akamai.net"
    ): List<DnsLeakResult> = withContext(Dispatchers.IO) {
        val results = mutableListOf<DnsLeakResult>()

        for (resolver in testResolvers) {
            val startNs = System.nanoTime()
            var responseIp = "Unreachable"
            var leaking = false
            try {
                val queryPacket = buildSimpleDnsQuery(domainToResolve)
                DatagramSocket().use { socket ->
                    socket.soTimeout = 2000
                    val dest = InetAddress.getByName(resolver)
                    val outPacket = DatagramPacket(queryPacket, queryPacket.size, dest, 53)
                    socket.send(outPacket)

                    val inBuf = ByteArray(512)
                    val inPacket = DatagramPacket(inBuf, inBuf.size)
                    socket.receive(inPacket)
                    responseIp = parseDnsARecord(inBuf, inPacket.length)
                }
                // If the resolver returns public IP directly without tunnel encapsulation, it indicates potential leak
                leaking = responseIp != "Unreachable" && !responseIp.startsWith("10.") && !responseIp.startsWith("192.168.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                responseIp = "Timeout / ${e.javaClass.simpleName}"
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000
            results.add(
                DnsLeakResult(
                    resolverTested = resolver,
                    queryDomain = domainToResolve,
                    responseIp = responseIp,
                    latencyMs = elapsedMs,
                    isLeaking = leaking
                )
            )
        }
        results
    }

    private fun buildSimpleDnsQuery(domain: String): ByteArray {
        val stream = ByteArrayOutputStream()
        // Header: Transaction ID 0x1234, Flags: Standard query (0x0100), QDCOUNT: 1, ANCOUNT: 0, NSCOUNT: 0, ARCOUNT: 0
        stream.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        // Question: QNAME
        domain.split('.').forEach { label ->
            stream.write(label.length)
            stream.write(label.toByteArray())
        }
        stream.write(0x00) // End of domain
        // QTYPE: A (0x0001), QCLASS: IN (0x0001)
        stream.write(byteArrayOf(0x00, 0x01, 0x00, 0x01))
        return stream.toByteArray()
    }

    private fun parseDnsARecord(packet: ByteArray, length: Int): String {
        if (length < 12) return "Malformed"
        val anCount = ((packet[6].toInt() and 0xFF) shl 8) or (packet[7].toInt() and 0xFF)
        if (anCount == 0) return "No Answers"

        var offset = 12
        // Skip Question
        while (offset < length && packet[offset].toInt() != 0) {
            val len = packet[offset].toInt() and 0xFF
            offset += len + 1
        }
        offset += 5 // skip 0x00, QTYPE (2), QCLASS (2)

        // Parse Answer
        if (offset + 12 <= length) {
            // Check if name is pointer
            if ((packet[offset].toInt() and 0xC0) == 0xC0) {
                offset += 2
            }
            val type = ((packet[offset].toInt() and 0xFF) shl 8) or (packet[offset + 1].toInt() and 0xFF)
            val dataLen = ((packet[offset + 8].toInt() and 0xFF) shl 8) or (packet[offset + 9].toInt() and 0xFF)
            offset += 10
            if (type == 1 && dataLen == 4 && offset + 4 <= length) {
                return "${packet[offset].toInt() and 0xFF}.${packet[offset + 1].toInt() and 0xFF}.${packet[offset + 2].toInt() and 0xFF}.${packet[offset + 3].toInt() and 0xFF}"
            }
        }
        return "Resolved (Non-A / Compressed)"
    }
}
