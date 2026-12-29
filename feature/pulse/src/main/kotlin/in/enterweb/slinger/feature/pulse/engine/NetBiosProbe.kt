package `in`.enterweb.slinger.feature.pulse.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NetBiosProbe @Inject constructor() {

    /**
     * Sends a NetBIOS Name Service (NBNS) Node Status Request over UDP port 137 (RFC 1002).
     * Returns the NetBIOS machine name if host responds within timeout.
     */
    suspend fun queryNetBiosName(ip: String, timeoutMs: Int = 300): String? = withContext(Dispatchers.IO) {
        try {
            val queryBytes = byteArrayOf(
                0x80.toByte(), 0x94.toByte(), // Transaction ID
                0x00, 0x00,                 // Flags: Query
                0x00, 0x01,                 // Questions: 1
                0x00, 0x00,                 // Answer RRs: 0
                0x00, 0x00,                 // Authority RRs: 0
                0x00, 0x00,                 // Additional RRs: 0
                // Question Name: *<00...00> (encoded RFC 1002)
                0x20,
                0x43, 0x4B, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41, 0x41,
                0x00,                       // Terminator
                0x00, 0x21,                 // Type: NBSTAT (33)
                0x00, 0x01                  // Class: IN (1)
            )

            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val target = InetAddress.getByName(ip)
                val request = DatagramPacket(queryBytes, queryBytes.size, target, 137)
                socket.send(request)

                val responseBuffer = ByteArray(1024)
                val response = DatagramPacket(responseBuffer, responseBuffer.size)
                socket.receive(response)

                parseNetBiosResponse(responseBuffer, response.length)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseNetBiosResponse(data: ByteArray, length: Int): String? {
        if (length < 57) return null
        val numNames = data[56].toInt() and 0xFF
        if (numNames == 0 || length < 57 + numNames * 18) return null

        // First name entry starts at offset 57
        val nameBytes = ByteArray(15)
        System.arraycopy(data, 57, nameBytes, 0, 15)
        val rawName = String(nameBytes, Charsets.US_ASCII).trim()
        return rawName.ifEmpty { null }
    }
}
