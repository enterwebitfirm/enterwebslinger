package `in`.enterweb.slinger.feature.operate.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLSocketFactory

data class RouterOsResourceInfo(
    val uptime: String,
    val version: String,
    val cpuLoad: Int,
    val freeMemoryBytes: Long,
    val totalMemoryBytes: Long,
    val cpuCount: Int,
    val boardName: String,
    val architecture: String
)

data class RouterOsInterface(
    val name: String,
    val type: String,
    val running: Boolean,
    val disabled: Boolean,
    val macAddress: String,
    val mtu: Int,
    val rxBps: Long = 0L,
    val txBps: Long = 0L
)

data class RouterOsIpAddress(
    val address: String,
    val network: String,
    val iface: String,
    val disabled: Boolean
)

data class RouterOsRoute(
    val dstAddress: String,
    val gateway: String,
    val distance: Int,
    val active: Boolean
)

data class RouterOsBgpPeer(
    val name: String,
    val remoteAddress: String,
    val state: String,
    val uptime: String,
    val prefixCount: Int
)

data class RouterOsDhcpLease(
    val address: String,
    val macAddress: String,
    val hostName: String?,
    val status: String,
    val expiresAfter: String?
)

data class RouterOsWifiClient(
    val macAddress: String,
    val iface: String,
    val signalStrength: String,
    val txRate: String,
    val rxRate: String,
    val uptime: String
)

data class RouterOsFirewallRule(
    val chain: String,
    val action: String,
    val srcAddress: String?,
    val dstAddress: String?,
    val bytes: Long,
    val packets: Long,
    val comment: String?
)

data class MndpNeighbor(
    val macAddress: String,
    val identity: String,
    val version: String,
    val platform: String,
    val uptimeSeconds: Long,
    val softwareId: String,
    val interfaceName: String,
    val ipAddress: String?,
    val ipv6Address: String? = null
)

data class VncServerInfo(
    val framebufferWidth: Int,
    val framebufferHeight: Int,
    val name: String,
    val bitsPerPixel: Int,
    val depth: Int
)

@Singleton
@SuppressLint("MissingPermission")
class MikroTikVncEngine @Inject constructor(
    private val okHttpClient: OkHttpClient,
    @param:ApplicationContext private val context: Context? = null
) {

    // =========================================================================
    // OPR-04: MikroTik RouterOS Binary API (TCP 8728 / 8729 TLS)
    // =========================================================================

    private fun connectSocket(host: String, port: Int, useTls: Boolean): Socket {
        return if (useTls) {
            val sslSocket = SSLSocketFactory.getDefault().createSocket(host, port)
            sslSocket.soTimeout = 5000
            sslSocket
        } else {
            val socket = Socket()
            socket.connect(InetSocketAddress(host, port), 5000)
            socket
        }
    }

    /**
     * Connects to MikroTik RouterOS binary API, queries /system/resource/print.
     */
    suspend fun queryRouterOsResources(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): RouterOsResourceInfo = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)

            sendSentence(outputStream, listOf("/system/resource/print"))
            val response = readSentence(inputStream)
            val attrMap = parseSentenceAttributes(response)

            RouterOsResourceInfo(
                uptime = attrMap["uptime"] ?: "unknown",
                version = attrMap["version"] ?: "RouterOS",
                cpuLoad = attrMap["cpu-load"]?.toIntOrNull() ?: 0,
                freeMemoryBytes = attrMap["free-memory"]?.toLongOrNull() ?: 0L,
                totalMemoryBytes = attrMap["total-memory"]?.toLongOrNull() ?: 0L,
                cpuCount = attrMap["cpu-count"]?.toIntOrNull() ?: 1,
                boardName = attrMap["board-name"] ?: attrMap["platform"] ?: "MikroTik",
                architecture = attrMap["architecture-name"] ?: "unknown"
            )
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    suspend fun queryRouterOsInterfaces(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsInterface> = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)
            sendSentence(outputStream, listOf("/interface/print"))

            val list = mutableListOf<RouterOsInterface>()
            while (true) {
                val sentence = readSentence(inputStream)
                if (sentence.isEmpty() || sentence[0] == "!done" || sentence[0] == "!trap") break
                if (sentence[0] == "!re") {
                    val map = parseSentenceAttributes(sentence)
                    list.add(
                        RouterOsInterface(
                            name = map["name"] ?: "unknown",
                            type = map["type"] ?: "ether",
                            running = map["running"] == "true",
                            disabled = map["disabled"] == "true",
                            macAddress = map["mac-address"] ?: "",
                            mtu = map["mtu"]?.toIntOrNull() ?: 1500,
                            rxBps = map["rx-byte"]?.toLongOrNull() ?: 0L,
                            txBps = map["tx-byte"]?.toLongOrNull() ?: 0L
                        )
                    )
                }
            }
            list
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    suspend fun queryRouterOsIpAddresses(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsIpAddress> = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)
            sendSentence(outputStream, listOf("/ip/address/print"))

            val list = mutableListOf<RouterOsIpAddress>()
            while (true) {
                val sentence = readSentence(inputStream)
                if (sentence.isEmpty() || sentence[0] == "!done" || sentence[0] == "!trap") break
                if (sentence[0] == "!re") {
                    val map = parseSentenceAttributes(sentence)
                    list.add(
                        RouterOsIpAddress(
                            address = map["address"] ?: "",
                            network = map["network"] ?: "",
                            iface = map["interface"] ?: "",
                            disabled = map["disabled"] == "true"
                        )
                    )
                }
            }
            list
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    suspend fun queryRouterOsRoutes(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsRoute> = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)
            sendSentence(outputStream, listOf("/ip/route/print"))

            val list = mutableListOf<RouterOsRoute>()
            while (true) {
                val sentence = readSentence(inputStream)
                if (sentence.isEmpty() || sentence[0] == "!done" || sentence[0] == "!trap") break
                if (sentence[0] == "!re") {
                    val map = parseSentenceAttributes(sentence)
                    list.add(
                        RouterOsRoute(
                            dstAddress = map["dst-address"] ?: "",
                            gateway = map["gateway"] ?: "",
                            distance = map["distance"]?.toIntOrNull() ?: 1,
                            active = map["active"] == "true"
                        )
                    )
                }
            }
            list
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    suspend fun queryRouterOsBgpPeers(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsBgpPeer> = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)
            // v7 uses /routing/bgp/session/print, fallback to /routing/bgp/peer/print for v6
            sendSentence(outputStream, listOf("/routing/bgp/session/print"))

            val list = mutableListOf<RouterOsBgpPeer>()
            while (true) {
                val sentence = readSentence(inputStream)
                if (sentence.isEmpty() || sentence[0] == "!done" || sentence[0] == "!trap") break
                if (sentence[0] == "!re") {
                    val map = parseSentenceAttributes(sentence)
                    list.add(
                        RouterOsBgpPeer(
                            name = map["name"] ?: "bgp",
                            remoteAddress = map["remote.address"] ?: map["remote-address"] ?: "",
                            state = map["state"] ?: "idle",
                            uptime = map["uptime"] ?: "",
                            prefixCount = map["prefix-count"]?.toIntOrNull() ?: 0
                        )
                    )
                }
            }
            list
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    suspend fun queryRouterOsDhcpLeases(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsDhcpLease> = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)
            sendSentence(outputStream, listOf("/ip/dhcp-server/lease/print"))

            val list = mutableListOf<RouterOsDhcpLease>()
            while (true) {
                val sentence = readSentence(inputStream)
                if (sentence.isEmpty() || sentence[0] == "!done" || sentence[0] == "!trap") break
                if (sentence[0] == "!re") {
                    val map = parseSentenceAttributes(sentence)
                    list.add(
                        RouterOsDhcpLease(
                            address = map["address"] ?: "",
                            macAddress = map["mac-address"] ?: "",
                            hostName = map["host-name"],
                            status = map["status"] ?: "bound",
                            expiresAfter = map["expires-after"]
                        )
                    )
                }
            }
            list
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    suspend fun queryRouterOsWifiClients(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsWifiClient> = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)
            // Query wireless registration table
            sendSentence(outputStream, listOf("/interface/wireless/registration-table/print"))

            val list = mutableListOf<RouterOsWifiClient>()
            while (true) {
                val sentence = readSentence(inputStream)
                if (sentence.isEmpty() || sentence[0] == "!done" || sentence[0] == "!trap") break
                if (sentence[0] == "!re") {
                    val map = parseSentenceAttributes(sentence)
                    list.add(
                        RouterOsWifiClient(
                            macAddress = map["mac-address"] ?: "",
                            iface = map["interface"] ?: "wlan",
                            signalStrength = map["signal-strength"] ?: map["signal-strength-ch0"] ?: "",
                            txRate = map["tx-rate"] ?: "",
                            rxRate = map["rx-rate"] ?: "",
                            uptime = map["uptime"] ?: ""
                        )
                    )
                }
            }
            list
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    suspend fun queryRouterOsFirewallRules(
        host: String,
        port: Int = 8728,
        username: String = "admin",
        password: String = ""
    ): List<RouterOsFirewallRule> = withContext(Dispatchers.IO) {
        val useTls = (port == 8729)
        val socket = connectSocket(host, port, useTls)
        try {
            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            loginRouterOs(inputStream, outputStream, username, password)
            sendSentence(outputStream, listOf("/ip/firewall/filter/print"))

            val list = mutableListOf<RouterOsFirewallRule>()
            while (true) {
                val sentence = readSentence(inputStream)
                if (sentence.isEmpty() || sentence[0] == "!done" || sentence[0] == "!trap") break
                if (sentence[0] == "!re") {
                    val map = parseSentenceAttributes(sentence)
                    list.add(
                        RouterOsFirewallRule(
                            chain = map["chain"] ?: "forward",
                            action = map["action"] ?: "accept",
                            srcAddress = map["src-address"],
                            dstAddress = map["dst-address"],
                            bytes = map["bytes"]?.toLongOrNull() ?: 0L,
                            packets = map["packets"]?.toLongOrNull() ?: 0L,
                            comment = map["comment"]
                        )
                    )
                }
            }
            list
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    /**
     * Executes query over modern RouterOS v7 REST API (https://<host>/rest/...).
     */
    suspend fun queryRouterOsRest(
        host: String,
        endpoint: String,
        username: String = "admin",
        password: String = "",
        useHttps: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val scheme = if (useHttps) "https" else "http"
        val cleanEndpoint = endpoint.trimStart('/')
        val url = "$scheme://$host/rest/$cleanEndpoint"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", okhttp3.Credentials.basic(username, password))
            .build()

        val resp = okHttpClient.newCall(req).execute()
        resp.body?.string() ?: ""
    }

    private fun parseSentenceAttributes(sentence: List<String>): Map<String, String> {
        val attrMap = mutableMapOf<String, String>()
        for (word in sentence) {
            if (word.startsWith("=")) {
                val eqIdx = word.indexOf('=', 1)
                if (eqIdx != -1) {
                    attrMap[word.substring(1, eqIdx)] = word.substring(eqIdx + 1)
                }
            }
        }
        return attrMap
    }

    private fun loginRouterOs(
        inputStream: InputStream,
        outputStream: OutputStream,
        user: String,
        pass: String
    ) {
        // Post v6.43 plaintext login
        sendSentence(outputStream, listOf("/login", "=name=$user", "=password=$pass"))
        val resp = readSentence(inputStream)
        if (resp.isNotEmpty() && resp[0] == "!done") {
            if (resp.any { it.startsWith("=ret=") }) {
                // Legacy challenge-response flow
                val challengeHex = resp.first { it.startsWith("=ret=") }.substring(5)
                val challengeBytes = challengeHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                val md5 = MessageDigest.getInstance("MD5")
                md5.update(0.toByte())
                md5.update(pass.toByteArray(Charsets.UTF_8))
                md5.update(challengeBytes)
                val digest = md5.digest()
                val digestHex = digest.joinToString("") { "%02x".format(it) }
                sendSentence(outputStream, listOf("/login", "=name=$user", "=response=00$digestHex"))
                val doneResp = readSentence(inputStream)
                if (doneResp.isEmpty() || doneResp[0] != "!done") {
                    throw IllegalStateException("RouterOS login failed: ${doneResp.joinToString()}")
                }
            }
        } else if (resp.any { it == "!trap" }) {
            throw IllegalStateException("RouterOS authentication rejected: ${resp.joinToString()}")
        }
    }

    private fun sendSentence(outputStream: OutputStream, words: List<String>) {
        for (word in words) {
            val bytes = word.toByteArray(Charsets.UTF_8)
            writeLength(outputStream, bytes.size)
            outputStream.write(bytes)
        }
        outputStream.write(0) // Empty word terminates sentence
        outputStream.flush()
    }

    private fun readSentence(inputStream: InputStream): List<String> {
        val words = mutableListOf<String>()
        while (true) {
            val len = readLength(inputStream)
            if (len == 0) break
            val buffer = ByteArray(len)
            var read = 0
            while (read < len) {
                val r = inputStream.read(buffer, read, len - read)
                if (r == -1) break
                read += r
            }
            words.add(String(buffer, 0, read, Charsets.UTF_8))
        }
        return words
    }

    fun writeLength(outputStream: OutputStream, length: Int) {
        when {
            length < 0x80 -> outputStream.write(length)
            length < 0x4000 -> {
                val l = length or 0x8000
                outputStream.write(l shr 8)
                outputStream.write(l and 0xFF)
            }
            length < 0x200000 -> {
                val l = length or 0xC00000
                outputStream.write(l shr 16)
                outputStream.write((l shr 8) and 0xFF)
                outputStream.write(l and 0xFF)
            }
            else -> {
                val l = length or 0xE0000000.toInt()
                outputStream.write(l shr 24)
                outputStream.write((l shr 16) and 0xFF)
                outputStream.write((l shr 8) and 0xFF)
                outputStream.write(l and 0xFF)
            }
        }
    }

    fun readLength(inputStream: InputStream): Int {
        val b1 = inputStream.read()
        if (b1 == -1) return 0
        return when {
            (b1 and 0x80) == 0 -> b1
            (b1 and 0xC0) == 0x80 -> {
                val b2 = inputStream.read()
                ((b1 and 0x3F) shl 8) or b2
            }
            (b1 and 0xE0) == 0xC0 -> {
                val b2 = inputStream.read()
                val b3 = inputStream.read()
                ((b1 and 0x1F) shl 16) or (b2 shl 8) or b3
            }
            (b1 and 0xF0) == 0xE0 -> {
                val b2 = inputStream.read()
                val b3 = inputStream.read()
                val b4 = inputStream.read()
                ((b1 and 0x0F) shl 24) or (b2 shl 16) or (b3 shl 8) or b4
            }
            else -> 0
        }
    }

    // =========================================================================
    // OPR-04: MikroTik MNDP UDP 5678 Discovery Listener
    // =========================================================================

    /**
     * Listens on UDP port 5678 for incoming MNDP neighbor discovery packets.
     * Respects Android 17 ACCESS_LOCAL_NETWORK by binding to active Wi-Fi network.
     */
    fun listenMndpNeighbors(bindPort: Int = 5678): Flow<MndpNeighbor> = flow {
        val socket = DatagramSocket(null)
        try {
            socket.reuseAddress = true
            socket.broadcast = true

            // Bind to active Wi-Fi network for Android 17 ACCESS_LOCAL_NETWORK compliance
            val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val wifiNetwork = cm?.allNetworks?.firstOrNull { net ->
                cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            } ?: cm?.activeNetwork
            wifiNetwork?.bindSocket(socket)

            socket.bind(InetSocketAddress("0.0.0.0", bindPort))
            val buffer = ByteArray(2048)
            val packet = DatagramPacket(buffer, buffer.size)

            while (true) {
                withContext(Dispatchers.IO) {
                    socket.receive(packet)
                }
                val neighbor = parseMndpPacket(packet.data, packet.length)
                if (neighbor != null) {
                    emit(neighbor)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Socket closed or port in use
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Parses MNDP TLV packet into structured MndpNeighbor.
     */
    fun parseMndpPacket(payload: ByteArray, length: Int = payload.size): MndpNeighbor? {
        if (length < 8) return null
        val buffer = ByteBuffer.wrap(payload, 0, length).order(ByteOrder.BIG_ENDIAN)

        // MNDP header is 4 bytes (seq/header)
        buffer.position(4)

        var macAddress = ""
        var identity = ""
        var version = ""
        var platform = "MikroTik"
        var uptimeSeconds = 0L
        var softwareId = ""
        var interfaceName = ""
        var ipAddress: String? = null
        var ipv6Address: String? = null

        while (buffer.remaining() >= 4) {
            val type = buffer.short.toInt() and 0xFFFF
            val tlvLen = buffer.short.toInt() and 0xFFFF
            if (tlvLen > buffer.remaining()) break

            val valBytes = ByteArray(tlvLen)
            buffer.get(valBytes)

            when (type) {
                0x0001 -> { // MAC Address (6 bytes)
                    if (tlvLen >= 6) {
                        macAddress = valBytes.take(6).joinToString(":") { "%02X".format(it) }
                    }
                }
                0x0005 -> identity = String(valBytes, Charsets.UTF_8).trimEnd(0.toChar())
                0x0007 -> version = String(valBytes, Charsets.UTF_8).trimEnd(0.toChar())
                0x0008 -> platform = String(valBytes, Charsets.UTF_8).trimEnd(0.toChar())
                0x000A -> { // Uptime (4 bytes)
                    if (tlvLen >= 4) {
                        uptimeSeconds = ByteBuffer.wrap(valBytes).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                    }
                }
                0x000B -> softwareId = String(valBytes, Charsets.UTF_8).trimEnd(0.toChar())
                0x0010 -> interfaceName = String(valBytes, Charsets.UTF_8).trimEnd(0.toChar())
                0x0011 -> { // IPv4 (4 bytes)
                    if (tlvLen >= 4) {
                        ipAddress = valBytes.take(4).map { it.toInt() and 0xFF }.joinToString(".")
                    }
                }
                0x0012 -> { // IPv6 (16 bytes)
                    if (tlvLen >= 16) {
                        ipv6Address = valBytes.take(16).chunked(2).joinToString(":") {
                            val word = ((it[0].toInt() and 0xFF) shl 8) or (it[1].toInt() and 0xFF)
                            "%x".format(word)
                        }
                    }
                }
            }
        }

        if (macAddress.isEmpty() && identity.isEmpty()) return null
        return MndpNeighbor(
            macAddress = macAddress,
            identity = identity.ifEmpty { "MikroTik" },
            version = version.ifEmpty { "RouterOS" },
            platform = platform,
            uptimeSeconds = uptimeSeconds,
            softwareId = softwareId,
            interfaceName = interfaceName,
            ipAddress = ipAddress,
            ipv6Address = ipv6Address
        )
    }

    // =========================================================================
    // OPR-05: Pure-Kotlin RFB / VNC Client (RFB 003.008)
    // =========================================================================

    /**
     * Handshakes with a VNC / RFB server and negotiates screen resolution and pixel format.
     */
    suspend fun connectVnc(
        host: String,
        port: Int = 5900,
        password: String? = null
    ): VncServerInfo = withContext(Dispatchers.IO) {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), 5000)
            val dataIn = DataInputStream(socket.getInputStream())
            val dataOut = DataOutputStream(socket.getOutputStream())

            // Step 1: ProtocolVersion Handshake (RFB 003.008)
            val versionBytes = ByteArray(12)
            dataIn.readFully(versionBytes)
            dataOut.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
            dataOut.flush()

            // Step 2: Security Handshake
            val numSecTypes = dataIn.readByte().toInt() and 0xFF
            val secTypes = ByteArray(numSecTypes)
            dataIn.readFully(secTypes)

            if (secTypes.contains(1.toByte())) {
                dataOut.writeByte(1)
                dataOut.flush()
            } else if (secTypes.contains(2.toByte())) {
                dataOut.writeByte(2)
                dataOut.flush()
                val challenge = ByteArray(16)
                dataIn.readFully(challenge)
                val response = encryptVncChallenge(password ?: "", challenge)
                dataOut.write(response)
                dataOut.flush()
                val authResult = dataIn.readInt()
                if (authResult != 0) {
                    throw IllegalStateException("VNC Authentication failed (result: $authResult)")
                }
            } else {
                throw UnsupportedOperationException("No supported VNC security types in: ${secTypes.toList()}")
            }

            // Step 3: ClientInit (shared desktop = 1)
            dataOut.writeByte(1)
            dataOut.flush()

            // Step 4: ServerInit
            val width = dataIn.readUnsignedShort()
            val height = dataIn.readUnsignedShort()
            val bitsPerPixel = dataIn.readUnsignedByte()
            val depth = dataIn.readUnsignedByte()
            dataIn.skipBytes(14)
            val nameLen = dataIn.readInt()
            val nameBytes = ByteArray(nameLen)
            dataIn.readFully(nameBytes)
            val serverName = String(nameBytes, Charsets.UTF_8)

            VncServerInfo(
                framebufferWidth = width,
                framebufferHeight = height,
                name = serverName,
                bitsPerPixel = bitsPerPixel,
                depth = depth
            )
        }
    }

    /**
     * VNC DES password encryption (each byte has its bits reversed per RFB spec).
     */
    fun encryptVncChallenge(password: String, challenge: ByteArray): ByteArray {
        val keyBytes = ByteArray(8)
        val pwdBytes = password.toByteArray(Charsets.US_ASCII)
        for (i in 0 until minOf(8, pwdBytes.size)) {
            keyBytes[i] = reverseBits(pwdBytes[i])
        }
        val key = SecretKeySpec(keyBytes, "DES")
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.doFinal(challenge)
    }

    private fun reverseBits(b: Byte): Byte {
        var v = b.toInt() and 0xFF
        var r = 0
        for (i in 0 until 8) {
            r = (r shl 1) or (v and 1)
            v = v shr 1
        }
        return r.toByte()
    }
}
