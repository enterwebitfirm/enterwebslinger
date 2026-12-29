package `in`.enterweb.slinger.core.network.database

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLSocketFactory

data class PostgreSqlQueryResult(
    val isSuccess: Boolean,
    val commandTag: String = "",
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val rowCount: Int = 0,
    val executionTimeMs: Long = 0L,
    val errorMessage: String? = null
)

@Singleton
class PostgreSqlWireClient @Inject constructor() {

    suspend fun executeQuery(
        host: String,
        port: Int = 5432,
        user: String = "postgres",
        password: String = "",
        database: String = "postgres",
        sql: String,
        useSsl: Boolean = false,
        timeoutMs: Int = 5000
    ): PostgreSqlQueryResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var socket: Socket? = null

        try {
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs

            var rawIn = socket.getInputStream()
            var rawOut = socket.getOutputStream()

            if (useSsl) {
                // Send SSLRequest: length 8, code 80877103 (1234.5679)
                val dos = DataOutputStream(rawOut)
                dos.writeInt(8)
                dos.writeInt(80877103)
                dos.flush()

                val sslResponse = rawIn.read()
                if (sslResponse == 'S'.code) {
                    val sslSocket = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(socket, host, port, true) as javax.net.ssl.SSLSocket
                    val params = sslSocket.sslParameters
                    params.endpointIdentificationAlgorithm = "HTTPS"
                    sslSocket.sslParameters = params
                    sslSocket.startHandshake()
                    socket = sslSocket
                    rawIn = sslSocket.getInputStream()
                    rawOut = sslSocket.getOutputStream()
                } else {
                    return@withContext PostgreSqlQueryResult(
                        isSuccess = false,
                        errorMessage = "SSL was requested, but server refused TLS upgrade (response: $sslResponse). Refusing plaintext downgrade.",
                        executionTimeMs = System.currentTimeMillis() - startTime
                    )
                }
            }

            val dis = DataInputStream(rawIn)
            val dos = DataOutputStream(rawOut)

            // Send StartupMessage: protocol 196608 (v3.0)
            val params = mutableMapOf(
                "user" to user,
                "database" to database,
                "client_encoding" to "UTF8"
            )
            val paramBytes = mutableListOf<Byte>()
            for ((k, v) in params) {
                paramBytes.addAll(k.toByteArray(Charsets.UTF_8).toList())
                paramBytes.add(0)
                paramBytes.addAll(v.toByteArray(Charsets.UTF_8).toList())
                paramBytes.add(0)
            }
            paramBytes.add(0) // Final terminator

            val startupLen = 4 + 4 + paramBytes.size
            dos.writeInt(startupLen)
            dos.writeInt(196608) // v3.0
            dos.write(paramBytes.toByteArray())
            dos.flush()

            var ready = false

            // Authentication loop
            while (!ready) {
                val msgType = dis.read()
                if (msgType == -1) break
                val msgLen = dis.readInt()
                val bodyLen = msgLen - 4
                val body = ByteArray(bodyLen)
                dis.readFully(body)

                when (msgType.toChar()) {
                    'R' -> { // Authentication
                        val authType = ((body[0].toInt() and 0xFF) shl 24) or
                                ((body[1].toInt() and 0xFF) shl 16) or
                                ((body[2].toInt() and 0xFF) shl 8) or
                                (body[3].toInt() and 0xFF)

                        when (authType) {
                            0 -> { /* Ok */ }
                            3 -> { // Cleartext
                                val passBytes = password.toByteArray(Charsets.UTF_8)
                                dos.writeByte('p'.code)
                                dos.writeInt(4 + passBytes.size + 1)
                                dos.write(passBytes)
                                dos.writeByte(0)
                                dos.flush()
                            }
                            5 -> { // MD5 Password with salt
                                val salt = body.copyOfRange(4, 8)
                                val md5Token = computePostgresMd5(user, password, salt)
                                val tokenBytes = md5Token.toByteArray(Charsets.UTF_8)
                                dos.writeByte('p'.code)
                                dos.writeInt(4 + tokenBytes.size + 1)
                                dos.write(tokenBytes)
                                dos.writeByte(0)
                                dos.flush()
                            }
                            else -> {
                                return@withContext PostgreSqlQueryResult(
                                    isSuccess = false,
                                    errorMessage = "Unsupported auth method ($authType). Use MD5 or cleartext."
                                )
                            }
                        }
                    }
                    'E' -> { // ErrorResponse
                        val err = parseErrorFields(body)
                        return@withContext PostgreSqlQueryResult(
                            isSuccess = false,
                            errorMessage = "PostgreSQL Error: $err"
                        )
                    }
                    'Z' -> ready = true // ReadyForQuery
                }
            }

            // Execute Query: 'Q'
            val sqlBytes = sql.toByteArray(Charsets.UTF_8)
            dos.writeByte('Q'.code)
            dos.writeInt(4 + sqlBytes.size + 1)
            dos.write(sqlBytes)
            dos.writeByte(0)
            dos.flush()

            val columns = mutableListOf<String>()
            val rows = mutableListOf<List<String>>()
            var commandTag = ""
            var queryComplete = false
            var errorMessage: String? = null

            while (!queryComplete) {
                val msgType = dis.read()
                if (msgType == -1) break
                val msgLen = dis.readInt()
                val body = ByteArray(msgLen - 4)
                dis.readFully(body)

                when (msgType.toChar()) {
                    'T' -> { // RowDescription
                        columns.clear()
                        val fieldCount = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
                        var offset = 2
                        for (i in 0 until fieldCount) {
                            val start = offset
                            while (offset < body.size && body[offset] != 0.toByte()) {
                                offset++
                            }
                            val colName = String(body, start, offset - start, Charsets.UTF_8)
                            columns.add(colName)
                            offset++ // skip 0
                            offset += 18 // skip table OID, col attr, type OID, type len, type mod, format code
                        }
                    }
                    'D' -> { // DataRow
                        val colCount = ((body[0].toInt() and 0xFF) shl 8) or (body[1].toInt() and 0xFF)
                        var offset = 2
                        val row = mutableListOf<String>()
                        for (i in 0 until colCount) {
                            val colLen = ((body[offset].toInt() and 0xFF) shl 24) or
                                    ((body[offset + 1].toInt() and 0xFF) shl 16) or
                                    ((body[offset + 2].toInt() and 0xFF) shl 8) or
                                    (body[offset + 3].toInt() and 0xFF)
                            offset += 4
                            if (colLen == -1) {
                                row.add("NULL")
                            } else {
                                val value = String(body, offset, colLen, Charsets.UTF_8)
                                row.add(value)
                                offset += colLen
                            }
                        }
                        rows.add(row)
                    }
                    'C' -> { // CommandComplete
                        commandTag = String(body, 0, body.size - 1, Charsets.UTF_8)
                    }
                    'E' -> { // ErrorResponse
                        errorMessage = parseErrorFields(body)
                    }
                    'Z' -> { // ReadyForQuery
                        queryComplete = true
                    }
                }
            }

            // Send Terminate: 'X'
            try {
                dos.writeByte('X'.code)
                dos.writeInt(4)
                dos.flush()
            } catch (_: Exception) {}

            val elapsed = System.currentTimeMillis() - startTime
            if (errorMessage != null) {
                PostgreSqlQueryResult(
                    isSuccess = false,
                    errorMessage = errorMessage,
                    executionTimeMs = elapsed
                )
            } else {
                PostgreSqlQueryResult(
                    isSuccess = true,
                    commandTag = commandTag,
                    columns = columns,
                    rows = rows,
                    rowCount = rows.size,
                    executionTimeMs = elapsed
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            PostgreSqlQueryResult(
                isSuccess = false,
                errorMessage = e.message ?: "Connection failed",
                executionTimeMs = System.currentTimeMillis() - startTime
            )
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    private fun computePostgresMd5(user: String, pass: String, salt: ByteArray): String {
        val md = MessageDigest.getInstance("MD5")
        // step 1: md5(pass + user)
        val step1 = md.digest((pass + user).toByteArray(Charsets.UTF_8))
        val step1Hex = step1.joinToString("") { "%02x".format(it) }

        // step 2: md5(step1Hex + salt)
        md.reset()
        md.update(step1Hex.toByteArray(Charsets.UTF_8))
        md.update(salt)
        val step2 = md.digest()
        return "md5" + step2.joinToString("") { "%02x".format(it) }
    }

    private fun parseErrorFields(body: ByteArray): String {
        val sb = StringBuilder()
        var offset = 0
        while (offset < body.size && body[offset] != 0.toByte()) {
            val fieldType = body[offset].toChar()
            offset++
            val start = offset
            while (offset < body.size && body[offset] != 0.toByte()) {
                offset++
            }
            val msg = String(body, start, offset - start, Charsets.UTF_8)
            offset++ // skip 0
            if (fieldType == 'M') sb.append(msg)
            else if (fieldType == 'D') sb.append(" [Detail: $msg]")
        }
        return if (sb.isEmpty()) "Unknown Error" else sb.toString()
    }
}
