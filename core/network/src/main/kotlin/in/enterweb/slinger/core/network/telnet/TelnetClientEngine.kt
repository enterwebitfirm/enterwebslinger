package `in`.enterweb.slinger.core.network.telnet

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TelnetClientEngine @Inject constructor() {

    companion object {
        const val IAC: Int = 255
        const val DONT: Int = 254
        const val DO: Int = 253
        const val WONT: Int = 252
        const val WILL: Int = 251
        const val SB: Int = 250
        const val SE: Int = 240

        const val TELOPT_ECHO: Int = 1
        const val TELOPT_SGA: Int = 3
        const val TELOPT_TERMINAL_TYPE: Int = 24
        const val TELOPT_NAWS: Int = 31

        const val TERMINAL_TYPE_IS: Int = 0
        const val TERMINAL_TYPE_SEND: Int = 1
    }

    /**
     * Connects to a remote host over Telnet, processing RFC 854/855/1073/857/858
     * options via an IAC state machine and streaming incoming text.
     */
    fun openSession(
        host: String,
        port: Int = 23,
        cols: Int = 80,
        rows: Int = 24,
        timeoutMs: Int = 8000,
        onSocketConnected: ((Socket) -> Unit)? = null
    ): Flow<String> = flow {
        val socket = Socket()
        try {
            emit("[*] Connecting to Telnet $host:$port...\n")
            withContext(Dispatchers.IO) {
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            onSocketConnected?.invoke(socket)
            emit("[+] Connected to $host:$port [RFC 854 IAC engine active]\n")

            val inStream = socket.getInputStream()
            val outStream = socket.getOutputStream()

            val parser = TelnetNegotiationParser(outStream, cols, rows)
            val buffer = ByteArray(1024)

            while (true) {
                val len = withContext(Dispatchers.IO) { inStream.read(buffer) }
                if (len == -1) break
                val text = parser.processBytes(buffer, len)
                if (text.isNotEmpty()) {
                    emit(text)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            emit("[!] Telnet connection closed: ${e.message ?: e.javaClass.simpleName}\n")
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Opens an interactive raw Telnet connection wrapping filtered RFC 854 I/O
     * suitable for direct binding to a TerminalSession.
     */
    suspend fun openInteractiveConnection(
        host: String,
        port: Int = 23,
        cols: Int = 80,
        rows: Int = 24,
        timeoutMs: Int = 8000
    ): TelnetInteractiveConnection = withContext(Dispatchers.IO) {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            val outStream = socket.getOutputStream()
            val parser = TelnetNegotiationParser(outStream, cols, rows)
            val filteredIn = TelnetFilteredInputStream(socket.getInputStream(), parser)
            TelnetInteractiveConnection(socket, filteredIn, outStream)
        } catch (t: Throwable) {
            try { socket.close() } catch (_: Exception) {}
            throw t
        }
    }
}

data class TelnetInteractiveConnection(
    val socket: Socket,
    val inputStream: InputStream,
    val outputStream: OutputStream
) : java.io.Closeable {
    override fun close() {
        try { inputStream.close() } catch (_: Exception) {}
        try { outputStream.close() } catch (_: Exception) {}
        try { socket.close() } catch (_: Exception) {}
    }
}

class TelnetFilteredInputStream(
    private val rawStream: InputStream,
    private val parser: TelnetNegotiationParser
) : InputStream() {
    private val rawBuffer = ByteArray(1024)
    private var decodedBytes = ByteArray(0)
    private var decodedOffset = 0

    override fun read(): Int {
        while (decodedOffset >= decodedBytes.size) {
            val count = rawStream.read(rawBuffer)
            if (count == -1) return -1
            val text = parser.processBytes(rawBuffer, count)
            decodedBytes = text.toByteArray(Charsets.UTF_8)
            decodedOffset = 0
        }
        return decodedBytes[decodedOffset++].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (decodedOffset >= decodedBytes.size) {
            val count = rawStream.read(rawBuffer)
            if (count == -1) return -1
            val text = parser.processBytes(rawBuffer, count)
            decodedBytes = text.toByteArray(Charsets.UTF_8)
            decodedOffset = 0
        }
        val available = decodedBytes.size - decodedOffset
        val bytesToCopy = minOf(available, len)
        System.arraycopy(decodedBytes, decodedOffset, b, off, bytesToCopy)
        decodedOffset += bytesToCopy
        return bytesToCopy
    }

    override fun close() {
        rawStream.close()
    }
}

/**
 * Pure state machine parsing Telnet byte streams, extracting readable text and
 * handling RFC 854 IAC command sequences, NAWS window sizing, and SGA/ECHO.
 */
class TelnetNegotiationParser(
    private val outStream: OutputStream? = null,
    private val cols: Int = 80,
    private val rows: Int = 24
) {
    enum class State {
        NORMAL,
        IAC_RECEIVED,
        COMMAND_RECEIVED,
        SUBNEGOTIATION
    }

    private var state = State.NORMAL
    private var currentCommand = 0
    private val subnegBuffer = ByteArrayOutputStream()

    fun processBytes(buffer: ByteArray, length: Int): String {
        val textBuilder = StringBuilder()

        for (idx in 0 until length) {
            val b = buffer[idx].toInt() and 0xFF

            when (state) {
                State.NORMAL -> {
                    if (b == TelnetClientEngine.IAC) {
                        state = State.IAC_RECEIVED
                    } else {
                        textBuilder.append(b.toChar())
                    }
                }
                State.IAC_RECEIVED -> {
                    when (b) {
                        TelnetClientEngine.IAC -> {
                            // Escaped literal 255
                            textBuilder.append(255.toChar())
                            state = State.NORMAL
                        }
                        TelnetClientEngine.WILL,
                        TelnetClientEngine.WONT,
                        TelnetClientEngine.DO,
                        TelnetClientEngine.DONT -> {
                            currentCommand = b
                            state = State.COMMAND_RECEIVED
                        }
                        TelnetClientEngine.SB -> {
                            subnegBuffer.reset()
                            state = State.SUBNEGOTIATION
                        }
                        else -> {
                            // Single byte commands like NOP, GA, etc.
                            state = State.NORMAL
                        }
                    }
                }
                State.COMMAND_RECEIVED -> {
                    val option = b
                    handleNegotiation(currentCommand, option)
                    state = State.NORMAL
                }
                State.SUBNEGOTIATION -> {
                    if (b == TelnetClientEngine.SE) {
                        handleSubnegotiation(subnegBuffer.toByteArray())
                        state = State.NORMAL
                    } else if (b != TelnetClientEngine.IAC) {
                        subnegBuffer.write(b)
                    }
                }
            }
        }

        return textBuilder.toString()
    }

    private fun handleNegotiation(command: Int, option: Int) {
        val stream = outStream ?: return
        try {
            when (command) {
                TelnetClientEngine.DO -> {
                    when (option) {
                        TelnetClientEngine.TELOPT_NAWS -> {
                            // Agree to send window size
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.WILL.toByte(), TelnetClientEngine.TELOPT_NAWS.toByte()))
                            sendNawsWindowSize(stream, cols, rows)
                        }
                        TelnetClientEngine.TELOPT_TERMINAL_TYPE -> {
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.WILL.toByte(), TelnetClientEngine.TELOPT_TERMINAL_TYPE.toByte()))
                        }
                        TelnetClientEngine.TELOPT_SGA -> {
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.WILL.toByte(), TelnetClientEngine.TELOPT_SGA.toByte()))
                        }
                        TelnetClientEngine.TELOPT_ECHO -> {
                            // Refuse server request for client to echo
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.WONT.toByte(), TelnetClientEngine.TELOPT_ECHO.toByte()))
                        }
                        else -> {
                            // Refuse other options
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.WONT.toByte(), option.toByte()))
                        }
                    }
                    stream.flush()
                }
                TelnetClientEngine.DONT -> {
                    stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.WONT.toByte(), option.toByte()))
                    stream.flush()
                }
                TelnetClientEngine.WILL -> {
                    when (option) {
                        TelnetClientEngine.TELOPT_ECHO -> {
                            // Server will echo: agree
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.DO.toByte(), TelnetClientEngine.TELOPT_ECHO.toByte()))
                        }
                        TelnetClientEngine.TELOPT_SGA -> {
                            // Server will suppress go-ahead: agree
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.DO.toByte(), TelnetClientEngine.TELOPT_SGA.toByte()))
                        }
                        else -> {
                            // Deny unknown WILL
                            stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.DONT.toByte(), option.toByte()))
                        }
                    }
                    stream.flush()
                }
                TelnetClientEngine.WONT -> {
                    stream.write(byteArrayOf(TelnetClientEngine.IAC.toByte(), TelnetClientEngine.DONT.toByte(), option.toByte()))
                    stream.flush()
                }
            }
        } catch (_: Exception) {}
    }

    private fun handleSubnegotiation(payload: ByteArray) {
        val stream = outStream ?: return
        if (payload.isEmpty()) return
        val option = payload[0].toInt() and 0xFF
        if (option == TelnetClientEngine.TELOPT_TERMINAL_TYPE && payload.size >= 2) {
            val subCommand = payload[1].toInt() and 0xFF
            if (subCommand == TelnetClientEngine.TERMINAL_TYPE_SEND) {
                // Send "VT100" as terminal type
                val term = "VT100".toByteArray(Charsets.US_ASCII)
                val response = byteArrayOf(
                    TelnetClientEngine.IAC.toByte(),
                    TelnetClientEngine.SB.toByte(),
                    TelnetClientEngine.TELOPT_TERMINAL_TYPE.toByte(),
                    TelnetClientEngine.TERMINAL_TYPE_IS.toByte()
                ) + term + byteArrayOf(
                    TelnetClientEngine.IAC.toByte(),
                    TelnetClientEngine.SE.toByte()
                )
                try {
                    stream.write(response)
                    stream.flush()
                } catch (_: Exception) {}
            }
        }
    }

    private fun sendNawsWindowSize(stream: OutputStream, cols: Int, rows: Int) {
        val nawsPacket = byteArrayOf(
            TelnetClientEngine.IAC.toByte(),
            TelnetClientEngine.SB.toByte(),
            TelnetClientEngine.TELOPT_NAWS.toByte(),
            ((cols shr 8) and 0xFF).toByte(),
            (cols and 0xFF).toByte(),
            ((rows shr 8) and 0xFF).toByte(),
            (rows and 0xFF).toByte(),
            TelnetClientEngine.IAC.toByte(),
            TelnetClientEngine.SE.toByte()
        )
        try {
            stream.write(nawsPacket)
            stream.flush()
        } catch (_: Exception) {}
    }
}
