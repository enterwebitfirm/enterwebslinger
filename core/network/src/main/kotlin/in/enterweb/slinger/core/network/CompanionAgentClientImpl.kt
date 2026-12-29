package `in`.enterweb.slinger.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

@Singleton
class CompanionAgentClientImpl @Inject constructor() : CompanionAgentClient {

    private data class EndpointConfig(
        val host: String = "127.0.0.1",
        val port: Int = 8443,
        val pinnedFingerprint: String? = null
    )

    @Volatile
    private var endpoint: EndpointConfig = EndpointConfig()

    @Volatile
    private var connected: Boolean = false

    private val json = Json { ignoreUnknownKeys = true }

    override fun isConnected(): Boolean = connected

    override fun configureEndpoint(host: String, port: Int, pinnedFingerprintSha256: String?) {
        val cleanPort = port.coerceIn(1, 65535)
        endpoint = EndpointConfig(
            host = host.trim(),
            port = cleanPort,
            pinnedFingerprint = pinnedFingerprintSha256?.trim()?.replace(":", "")?.uppercase()?.takeIf { it.isNotEmpty() }
        )
    }

    override fun getTargetEndpoint(): Pair<String, Int> {
        val cfg = endpoint
        return Pair(cfg.host, cfg.port)
    }

    override fun getPinnedFingerprint(): String? = endpoint.pinnedFingerprint

    override suspend fun executeTask(task: CompanionTask): Flow<CompanionTaskOutput> = flow {
        val cfg = endpoint
        val taskId = "task_${System.currentTimeMillis()}"
        emit(
            CompanionTaskOutput(
                taskId = taskId,
                line = "[TLS] Initiating TLS handshake to Companion Agent at ${cfg.host}:${cfg.port}...",
                isError = false
            )
        )

        var socket: Socket? = null
        try {
            val sslContext = createSslContext(cfg.pinnedFingerprint)
            val sslSocket = sslContext.socketFactory.createSocket() as SSLSocket
            socket = sslSocket

            try {
                sslSocket.enabledProtocols = arrayOf("TLSv1.3", "TLSv1.2")
            } catch (_: Exception) {
                // Keep platform default enabled TLS protocols
            }

            // Enable HTTPS hostname identification whenever relying on system CA trust
            if (cfg.pinnedFingerprint == null) {
                val params = sslSocket.sslParameters
                params.endpointIdentificationAlgorithm = "HTTPS"
                sslSocket.sslParameters = params
            }

            val connectTimeoutMs = if (cfg.host == "127.0.0.1" || cfg.host == "localhost") 1000 else 5000
            sslSocket.soTimeout = 15_000
            sslSocket.connect(InetSocketAddress(cfg.host, cfg.port), connectTimeoutMs)
            sslSocket.startHandshake()
            connected = true

            val session = sslSocket.session
            emit(
                CompanionTaskOutput(
                    taskId = taskId,
                    line = "[TLS] Connected (${session.protocol}, ${session.cipherSuite}). Note: server-authenticated TLS (client cert not yet enrolled).",
                    isError = false
                )
            )

            if (cfg.pinnedFingerprint != null) {
                val peerCerts = session.peerCertificates
                if (peerCerts.isNotEmpty()) {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val fingerprint = digest.digest(peerCerts[0].encoded).joinToString("") { "%02X".format(it) }
                    emit(
                        CompanionTaskOutput(
                            taskId = taskId,
                            line = "[TLS PINNING] Server Cert Fingerprint Verified: $fingerprint",
                            isError = false
                        )
                    )
                }
            }

            val writer = PrintWriter(sslSocket.outputStream, true)
            val reader = BufferedReader(InputStreamReader(sslSocket.inputStream))

            writer.println(formatTaskRequest(task))

            var line: String? = reader.readLine()
            while (line != null) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty()) {
                    val output = parseResponseLine(taskId, trimmed)
                    emit(output)
                    if (output.isFinished) break
                }
                line = reader.readLine()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            connected = false
            emit(
                CompanionTaskOutput(
                    taskId = taskId,
                    line = "[CONNECTION ERROR] Companion Agent daemon unreachable at ${cfg.host}:${cfg.port} (${e.message ?: e.javaClass.simpleName}). " +
                        "Start the companion-agent Go daemon on your workstation/gateway and verify TLS pairing.",
                    isError = true,
                    isFinished = true
                )
            )
            return@flow
        } finally {
            connected = false
            try {
                socket?.close()
            } catch (_: Exception) {}
        }

        emit(
            CompanionTaskOutput(
                taskId = taskId,
                line = "[COMPLETE] Task execution finished.",
                isError = false,
                isFinished = true
            )
        )
    }.flowOn(Dispatchers.IO)

    private fun formatTaskRequest(task: CompanionTask): String {
        val obj = when (task) {
            is CompanionTask.Dhcp67Stage -> buildJsonObject {
                put("type", "dhcp67")
                put("interface_name", task.interfaceName)
                put("subnet_cidr", task.subnetCidr)
            }
            is CompanionTask.Tftp69Stage -> buildJsonObject {
                put("type", "tftp69")
                put("root_path", task.rootPath)
            }
            is CompanionTask.PromiscuousTcpdump -> buildJsonObject {
                put("type", "tcpdump")
                put("filter", task.filter)
            }
            is CompanionTask.RawNmapScan -> buildJsonObject {
                put("type", "nmap")
                put("target", task.target)
                put("flags", task.flags)
            }
            is CompanionTask.Arping -> buildJsonObject {
                put("type", "arping")
                put("target", task.targetIp)
                put("count", task.count)
            }
            is CompanionTask.PassiveCdpLldp -> buildJsonObject {
                put("type", "cdp_lldp")
                put("interface_name", task.interfaceName)
            }
            is CompanionTask.AnsiblePlaybook -> buildJsonObject {
                put("type", "ansible")
                put("playbook_path", task.playbookPath)
                put("inventory_path", task.inventoryPath)
            }
        }
        return obj.toString()
    }

    private fun parseResponseLine(taskId: String, line: String): CompanionTaskOutput {
        return try {
            val jsonElement = json.parseToJsonElement(line)
            if (jsonElement is JsonObject) {
                val respTaskId = jsonElement["task_id"]?.jsonPrimitive?.content ?: taskId
                val respLine = jsonElement["line"]?.jsonPrimitive?.content ?: line
                val isErr = jsonElement["is_error"]?.jsonPrimitive?.booleanOrNull ?: false
                val isDone = jsonElement["is_finished"]?.jsonPrimitive?.booleanOrNull ?: false
                CompanionTaskOutput(taskId = respTaskId, line = respLine, isError = isErr, isFinished = isDone)
            } else {
                CompanionTaskOutput(taskId = taskId, line = line)
            }
        } catch (_: Exception) {
            CompanionTaskOutput(taskId = taskId, line = line)
        }
    }

    @android.annotation.SuppressLint("CustomX509TrustManager")
    private fun createSslContext(pinned: String?): SSLContext {
        val defaultTm = try {
            val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            tmf.init(null as KeyStore?)
            tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
        } catch (_: Exception) {
            null
        }

        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val tm = defaultTm ?: throw CertificateException("System TrustManager unavailable")
                tm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                if (chain.isNullOrEmpty()) {
                    throw CertificateException("Empty server certificate chain")
                }
                if (pinned != null) {
                    val cert = chain[0]
                    cert.checkValidity()
                    val digest = MessageDigest.getInstance("SHA-256")
                    val actualBytes = digest.digest(cert.encoded)
                    val pinnedBytes = hexToBytesOrNull(pinned)
                        ?: throw SSLPeerUnverifiedException("Invalid pinned SHA-256 fingerprint format")
                    if (!MessageDigest.isEqual(actualBytes, pinnedBytes)) {
                        val actualHex = actualBytes.joinToString("") { "%02X".format(it) }
                        throw SSLPeerUnverifiedException("Pinned SHA-256 fingerprint mismatch! Actual: $actualHex")
                    }
                } else {
                    val tm = defaultTm ?: throw CertificateException("No pinned fingerprint and system TrustManager unavailable")
                    tm.checkServerTrusted(chain, authType)
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm?.acceptedIssuers ?: arrayOf()
        }

        val sslContext = try {
            SSLContext.getInstance("TLSv1.3")
        } catch (_: Exception) {
            SSLContext.getInstance("TLS")
        }
        sslContext.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        return sslContext
    }

    private fun hexToBytesOrNull(hex: String): ByteArray? {
        val clean = hex.replace(":", "").trim()
        if (clean.length != 64) return null
        return try {
            ByteArray(32) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        } catch (_: NumberFormatException) {
            null
        }
    }
}
