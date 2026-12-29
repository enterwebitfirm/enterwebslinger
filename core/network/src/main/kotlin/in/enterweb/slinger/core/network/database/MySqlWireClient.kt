package `in`.enterweb.slinger.core.network.database

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class MySqlQueryResult(
    val isSuccess: Boolean,
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    val affectedRows: Long = 0L,
    val executionTimeMs: Long = 0L,
    val errorMessage: String? = null
)

@Singleton
class MySqlWireClient @Inject constructor() {

    suspend fun executeQuery(
        host: String,
        port: Int = 3306,
        user: String = "root",
        password: String = "",
        database: String = "",
        sql: String,
        timeoutMs: Int = 5000
    ): MySqlQueryResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        var socket: Socket? = null

        try {
            socket = Socket()
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            socket.soTimeout = timeoutMs

            val inputStream = socket.getInputStream()
            val outputStream = socket.getOutputStream()

            // 1. Read Initial Handshake Packet (Protocol 10)
            val handshakePacket = readPacket(inputStream)
            val protoVersion = handshakePacket[0].toInt() and 0xFF
            if (protoVersion == 0xFF) { // Error packet
                val err = parseErrorPacket(handshakePacket)
                return@withContext MySqlQueryResult(isSuccess = false, errorMessage = err)
            }

            // Find server version (null-terminated)
            var idx = 1
            while (idx < handshakePacket.size && handshakePacket[idx] != 0.toByte()) {
                idx++
            }
            idx++ // skip null byte

            // thread id (4 bytes)
            idx += 4

            // auth-plugin-data-part-1 (8 bytes)
            val authPart1 = handshakePacket.copyOfRange(idx, idx + 8)
            idx += 8
            idx++ // filler 0x00

            // capability flags (lower 2 bytes)
            idx += 2
            // character set (1 byte) + status flags (2 bytes) + capability flags (upper 2 bytes)
            idx += 5
            // auth_plugin_data_len (1 byte)
            val authPluginDataLen = handshakePacket[idx].toInt() and 0xFF
            idx++
            // reserved (10 bytes)
            idx += 10

            // auth-plugin-data-part-2 (max(13, authPluginDataLen - 8) bytes)
            val part2Len = maxOf(12, authPluginDataLen - 8)
            val authPart2 = if (idx + part2Len <= handshakePacket.size) {
                handshakePacket.copyOfRange(idx, idx + part2Len).filter { it != 0.toByte() }.toByteArray()
            } else {
                ByteArray(0)
            }

            val authPluginData = authPart1 + authPart2

            // 2. Compute auth response: SHA1(password) XOR SHA1(authPluginData + SHA1(SHA1(password)))
            val authResponse = if (password.isNotEmpty()) {
                computeNativePasswordAuth(password, authPluginData)
            } else {
                ByteArray(0)
            }

            // 3. Send HandshakeResponse41
            // Capabilities: CLIENT_LONG_PASSWORD | CLIENT_FOUND_ROWS | CLIENT_LONG_FLAG | CLIENT_CONNECT_WITH_DB | CLIENT_PROTOCOL_41 | CLIENT_SECURE_CONNECTION
            var clientCapabilities = 0x00000001 or 0x00000002 or 0x00000004 or 0x00000200 or 0x00008000
            if (database.isNotEmpty()) {
                clientCapabilities = clientCapabilities or 0x00000008
            }

            val maxPacketSize = 16777216 // 16MB
            val charsetUtf8 = 33 // utf8_general_ci

            val responseBody = mutableListOf<Byte>()
            // capabilities (4 bytes LE)
            responseBody.add((clientCapabilities and 0xFF).toByte())
            responseBody.add(((clientCapabilities shr 8) and 0xFF).toByte())
            responseBody.add(((clientCapabilities shr 16) and 0xFF).toByte())
            responseBody.add(((clientCapabilities shr 24) and 0xFF).toByte())

            // max packet size (4 bytes LE)
            responseBody.add((maxPacketSize and 0xFF).toByte())
            responseBody.add(((maxPacketSize shr 8) and 0xFF).toByte())
            responseBody.add(((maxPacketSize shr 16) and 0xFF).toByte())
            responseBody.add(((maxPacketSize shr 24) and 0xFF).toByte())

            // charset (1 byte)
            responseBody.add(charsetUtf8.toByte())

            // reserved (23 bytes 0x00)
            for (i in 0 until 23) responseBody.add(0)

            // username (null terminated)
            for (b in user.toByteArray(Charsets.UTF_8)) responseBody.add(b)
            responseBody.add(0)

            // auth response (len byte + bytes)
            responseBody.add(authResponse.size.toByte())
            for (b in authResponse) responseBody.add(b)

            // database if provided
            if (database.isNotEmpty()) {
                for (b in database.toByteArray(Charsets.UTF_8)) responseBody.add(b)
                responseBody.add(0)
            }

            // auth plugin name
            for (b in "mysql_native_password".toByteArray(Charsets.UTF_8)) responseBody.add(b)
            responseBody.add(0)

            sendPacket(outputStream, responseBody.toByteArray(), 1)

            // 4. Read Auth OK / Error
            val authResult = readPacket(inputStream)
            if (authResult[0].toInt() and 0xFF == 0xFF) {
                return@withContext MySqlQueryResult(
                    isSuccess = false,
                    errorMessage = parseErrorPacket(authResult),
                    executionTimeMs = System.currentTimeMillis() - startTime
                )
            }

            // 5. Send COM_QUERY (0x03)
            val queryBody = byteArrayOf(0x03) + sql.toByteArray(Charsets.UTF_8)
            sendPacket(outputStream, queryBody, 0)

            // 6. Read Query Result
            val resultPacket = readPacket(inputStream)
            val packetType = resultPacket[0].toInt() and 0xFF

            if (packetType == 0xFF) { // Error
                return@withContext MySqlQueryResult(
                    isSuccess = false,
                    errorMessage = parseErrorPacket(resultPacket),
                    executionTimeMs = System.currentTimeMillis() - startTime
                )
            } else if (packetType == 0x00) { // OK Packet (e.g. INSERT, UPDATE)
                val affected = resultPacket.getOrNull(1)?.toLong() ?: 0L
                return@withContext MySqlQueryResult(
                    isSuccess = true,
                    affectedRows = affected,
                    executionTimeMs = System.currentTimeMillis() - startTime
                )
            }

            // ResultSet: resultPacket contains column count
            val columnCount = packetType
            val columns = mutableListOf<String>()

            // Read column definition packets
            for (c in 0 until columnCount) {
                val colDef = readPacket(inputStream)
                // Skip catalog, schema, table, org_table; extract name
                val name = extractLengthEncodedString(colDef, 4) // field index 4 is column name
                columns.add(name.ifEmpty { "col_$c" })
            }

            // Read EOF packet (0xFE)
            val eof1 = readPacket(inputStream)
            if ((eof1[0].toInt() and 0xFF) != 0xFE && (eof1[0].toInt() and 0xFF) != 0x00) {
                // Not standard EOF, continue
            }

            // Read Row packets until EOF
            val rows = mutableListOf<List<String>>()
            while (true) {
                val rowPacket = readPacket(inputStream)
                if ((rowPacket[0].toInt() and 0xFF) == 0xFE && rowPacket.size < 9) {
                    break // EOF
                }
                if ((rowPacket[0].toInt() and 0xFF) == 0xFF) {
                    break // Error during rows
                }

                val row = mutableListOf<String>()
                var offset = 0
                while (offset < rowPacket.size && row.size < columnCount) {
                    val lenByte = rowPacket[offset].toInt() and 0xFF
                    if (lenByte == 0xFB) { // NULL
                        row.add("NULL")
                        offset++
                    } else {
                        offset++
                        val strLen = lenByte
                        if (offset + strLen <= rowPacket.size) {
                            val v = String(rowPacket, offset, strLen, Charsets.UTF_8)
                            row.add(v)
                            offset += strLen
                        } else {
                            break
                        }
                    }
                }
                rows.add(row)
            }

            val elapsed = System.currentTimeMillis() - startTime
            MySqlQueryResult(
                isSuccess = true,
                columns = columns,
                rows = rows,
                affectedRows = rows.size.toLong(),
                executionTimeMs = elapsed
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            MySqlQueryResult(
                isSuccess = false,
                errorMessage = e.message ?: "MySQL query error",
                executionTimeMs = System.currentTimeMillis() - startTime
            )
        } finally {
            try { socket?.close() } catch (_: Exception) {}
        }
    }

    private fun computeNativePasswordAuth(password: String, seed: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-1")
        val passBytes = password.toByteArray(Charsets.UTF_8)
        val stage1 = md.digest(passBytes)
        md.reset()
        val stage2 = md.digest(stage1)
        md.reset()
        md.update(seed.take(20).toByteArray())
        md.update(stage2)
        val stage3 = md.digest()

        val result = ByteArray(20)
        for (i in 0 until 20) {
            result[i] = (stage1[i].toInt() xor stage3[i].toInt()).toByte()
        }
        return result
    }

    private fun readPacket(input: InputStream): ByteArray {
        val header = ByteArray(4)
        var read = 0
        while (read < 4) {
            val count = input.read(header, read, 4 - read)
            if (count == -1) break
            read += count
        }
        if (read < 4) return ByteArray(0)

        val length = (header[0].toInt() and 0xFF) or
                ((header[1].toInt() and 0xFF) shl 8) or
                ((header[2].toInt() and 0xFF) shl 16)

        val payload = ByteArray(length)
        var payloadRead = 0
        while (payloadRead < length) {
            val count = input.read(payload, payloadRead, length - payloadRead)
            if (count == -1) break
            payloadRead += count
        }
        return payload
    }

    private fun sendPacket(output: OutputStream, payload: ByteArray, seq: Int) {
        val len = payload.size
        val header = byteArrayOf(
            (len and 0xFF).toByte(),
            ((len shr 8) and 0xFF).toByte(),
            ((len shr 16) and 0xFF).toByte(),
            seq.toByte()
        )
        output.write(header)
        output.write(payload)
        output.flush()
    }

    private fun parseErrorPacket(packet: ByteArray): String {
        return if (packet.size >= 9) {
            val code = (packet[1].toInt() and 0xFF) or ((packet[2].toInt() and 0xFF) shl 8)
            val msg = String(packet, 9, packet.size - 9, Charsets.UTF_8)
            "Error #$code: $msg"
        } else {
            "Unknown MySQL Error"
        }
    }

    private fun extractLengthEncodedString(packet: ByteArray, targetIndex: Int): String {
        var offset = 0
        var currentIdx = 0
        while (offset < packet.size && currentIdx <= targetIndex) {
            val len = packet[offset].toInt() and 0xFF
            offset++
            if (currentIdx == targetIndex) {
                return if (offset + len <= packet.size) {
                    String(packet, offset, len, Charsets.UTF_8)
                } else ""
            }
            offset += len
            currentIdx++
        }
        return ""
    }
}
