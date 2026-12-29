package `in`.enterweb.slinger.core.network.ssh

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.DirectConnection
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight pure-Kotlin RFC 1928 SOCKS5 Proxy Server bound to 127.0.0.1:[bindPort].
 * Connects TCP CONNECT requests through an active SSHClient's DirectConnection channel.
 */
class Socks5ProxyServer(
    val bindPort: Int,
    private val sshClient: SSHClient,
    private val scope: CoroutineScope
) : Closeable {

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val activeConnectionsCount = AtomicInteger(0)
    private val nextConnectionId = AtomicLong(0L)
    private val clientSockets = ConcurrentHashMap<Long, Socket>()

    val activeConnections: Int get() = activeConnectionsCount.get()
    @Volatile
    var isRunning: Boolean = false
        private set

    fun start() {
        val server = ServerSocket(bindPort, 50, InetAddress.getByName("127.0.0.1"))
        serverSocket = server
        isRunning = true

        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                while (isActive && !server.isClosed) {
                    val clientSocket = server.accept()
                    val connId = nextConnectionId.incrementAndGet()
                    clientSockets[connId] = clientSocket
                    activeConnectionsCount.incrementAndGet()

                    launch(Dispatchers.IO) {
                        try {
                            handleSocks5Client(clientSocket)
                        } catch (_: Exception) {
                        } finally {
                            activeConnectionsCount.decrementAndGet()
                            clientSockets.remove(connId)
                            try { clientSocket.close() } catch (_: Exception) {}
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                isRunning = false
            }
        }
    }

    private suspend fun handleSocks5Client(socket: Socket) = withContext(Dispatchers.IO) {
        val input = DataInputStream(socket.getInputStream())
        val output = DataOutputStream(socket.getOutputStream())

        // 1. Handshake Greeting
        val version = input.readUnsignedByte()
        if (version != 5) {
            return@withContext
        }
        val numMethods = input.readUnsignedByte()
        val methods = ByteArray(numMethods)
        input.readFully(methods)

        // Method 0x00: NO AUTHENTICATION REQUIRED
        output.writeByte(5)
        output.writeByte(0)
        output.flush()

        // 2. Request PDU
        val reqVersion = input.readUnsignedByte()
        val cmd = input.readUnsignedByte()
        input.readUnsignedByte() // Reserved byte
        val atyp = input.readUnsignedByte()

        if (reqVersion != 5 || cmd != 1) { // 1 = CONNECT
            // Unsupported command
            output.write(byteArrayOf(5, 7, 0, 1, 0, 0, 0, 0, 0, 0))
            output.flush()
            return@withContext
        }

        val destHost: String = when (atyp) {
            1 -> { // IPv4
                val bytes = ByteArray(4)
                input.readFully(bytes)
                InetAddress.getByAddress(bytes).hostAddress ?: "127.0.0.1"
            }
            3 -> { // Domain Name
                val domainLen = input.readUnsignedByte()
                val domainBytes = ByteArray(domainLen)
                input.readFully(domainBytes)
                String(domainBytes, Charsets.US_ASCII)
            }
            4 -> { // IPv6
                val bytes = ByteArray(16)
                input.readFully(bytes)
                InetAddress.getByAddress(bytes).hostAddress ?: "::1"
            }
            else -> {
                output.write(byteArrayOf(5, 8, 0, 1, 0, 0, 0, 0, 0, 0)) // Address type not supported
                output.flush()
                return@withContext
            }
        }

        val destPort = input.readUnsignedShort()

        // 3. Open Direct TCP/IP Channel over SSH
        val directConn: DirectConnection = try {
            val conn = sshClient.newDirectConnection(destHost, destPort)
            conn.open()
            conn
        } catch (_: Exception) {
            output.write(byteArrayOf(5, 5, 0, 1, 0, 0, 0, 0, 0, 0)) // Connection refused
            output.flush()
            return@withContext
        }

        // Send Success Response to SOCKS5 Client
        val response = byteArrayOf(
            5, 0, 0, 1,
            127, 0, 0, 1,
            ((bindPort shr 8) and 0xFF).toByte(),
            (bindPort and 0xFF).toByte()
        )
        output.write(response)
        output.flush()

        // 4. Bi-directional Stream Piping
        try {
            val clientIn = socket.getInputStream()
            val clientOut = socket.getOutputStream()
            val channelIn = directConn.inputStream
            val channelOut = directConn.outputStream

            val job1 = scope.launch(Dispatchers.IO) {
                pipeStream(clientIn, channelOut)
            }
            val job2 = scope.launch(Dispatchers.IO) {
                pipeStream(channelIn, clientOut)
            }

            job1.invokeOnCompletion { job2.cancel() }
            job2.invokeOnCompletion { job1.cancel() }
            job1.join()
            job2.join()
        } finally {
            try { directConn.close() } catch (_: Exception) {}
        }
    }

    private fun pipeStream(inStream: InputStream, outStream: OutputStream) {
        val buffer = ByteArray(8192)
        try {
            while (true) {
                val bytesRead = inStream.read(buffer)
                if (bytesRead == -1) break
                outStream.write(buffer, 0, bytesRead)
                outStream.flush()
            }
        } catch (_: Exception) {
        }
    }

    override fun close() {
        isRunning = false
        clientSockets.values.forEach { try { it.close() } catch (_: Exception) {} }
        clientSockets.clear()
        try { serverSocket?.close() } catch (_: Exception) {}
        acceptJob?.cancel()
    }
}
