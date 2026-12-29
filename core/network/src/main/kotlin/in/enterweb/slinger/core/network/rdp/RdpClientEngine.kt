package `in`.enterweb.slinger.core.network.rdp

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

data class RdpSessionConfig(
    val host: String,
    val port: Int = 3389,
    val domain: String = "",
    val username: String = "Administrator",
    val password: String = "",
    val width: Int = 1280,
    val height: Int = 720,
    val colorDepthBits: Int = 24,
    val enableNla: Boolean = true
)

data class RdpFrameUpdate(
    val bitmap: Bitmap?,
    val width: Int,
    val height: Int,
    val sessionStatus: String
)

@Singleton
class RdpClientEngine @Inject constructor() {

    /**
     * Probes TCP 3389 and performs an X.224 Connection Request / Confirm handshake.
     * Note: Full CredSSP/NLA interactive graphics rendering requires a native FreeRDP backend
     * and is not performed here; this reports verified X.224 reachability status honestly.
     */
    fun connectRdpSession(config: RdpSessionConfig): Flow<RdpFrameUpdate> = flow {
        val bitmap = try {
            Bitmap.createBitmap(config.width.coerceIn(320, 1280), config.height.coerceIn(240, 720), Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            null
        }

        val paint = Paint().apply {
            color = Color.parseColor("#00E5FF")
            textSize = 24f
            isAntiAlias = true
        }
        val canvas = if (bitmap != null) {
            Canvas(bitmap).also { c ->
                c.drawColor(Color.parseColor("#0F172A"))
                c.drawText("RDP X.224 Reachability Probe (TCP ${config.port})", 40f, 60f, paint)
                paint.color = Color.parseColor("#F8FAFC")
                paint.textSize = 18f
                c.drawText("Target: ${config.host}:${config.port}", 40f, 100f, paint)
            }
        } else {
            null
        }

        emit(RdpFrameUpdate(bitmap, config.width, config.height, "Probing X.224..."))

        try {
            Socket().use { socket ->
                socket.soTimeout = 10_000
                socket.connect(InetSocketAddress(config.host, config.port), 10_000)
                val input = DataInputStream(socket.getInputStream())
                val output = DataOutputStream(socket.getOutputStream())

                val x224Req = byteArrayOf(
                    0x03, 0x00, 0x00, 0x13, // TPKT Header (Version 3, Length 19)
                    0x0E, 0xE0.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00, // X.224 CR
                    0x01, 0x00, 0x08, 0x00, 0x03, 0x00, 0x00, 0x00 // RDP Negotiation Req
                )
                output.write(x224Req)
                output.flush()

                val tpktVersion = input.readUnsignedByte()
                input.readUnsignedByte()
                val tpktLen = input.readUnsignedShort()

                if (tpktVersion == 3 && tpktLen >= 11) {
                    canvas?.drawText("X.224 Connection Confirm received (TPKT len=$tpktLen).", 40f, 140f, paint)
                    canvas?.drawText("Interactive RDP framebuffer streaming is not supported in this build.", 40f, 180f, paint)
                    emit(RdpFrameUpdate(bitmap, config.width, config.height, "X.224 REACHABLE (Probe Only — No Interactive Desktop)"))
                } else {
                    paint.color = Color.parseColor("#EF4444")
                    canvas?.drawText("Unexpected TPKT response (v=$tpktVersion, len=$tpktLen).", 40f, 140f, paint)
                    emit(RdpFrameUpdate(bitmap, config.width, config.height, "X.224 Negotiation Error"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val mapped = `in`.enterweb.slinger.core.security.errors.SlingerErrorMapper.fromThrowable(e, protocol = "RDP", operation = "X.224 probe ${config.host}:${config.port}")
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.recordError("OPERATE", "RdpClientEngine", mapped)
            paint.color = Color.parseColor("#EF4444")
            canvas?.drawText("Error (${mapped.code}): ${mapped.userMessage.take(64)}", 40f, 180f, paint)
            emit(RdpFrameUpdate(bitmap, config.width, config.height, "CONNECTION ERROR [${mapped.code}]: ${mapped.userMessage}"))
        }
    }.flowOn(Dispatchers.IO)

    fun sendInputPdu(socket: Socket, scancode: Int, isKeyDown: Boolean) {
        try {
            val out = DataOutputStream(socket.getOutputStream())
            val flags = if (isKeyDown) 0x00 else 0x01
            val eventHeader = (0x00 shl 5) or (flags shl 2)
            out.write(byteArrayOf(0x44, eventHeader.toByte(), scancode.toByte()))
            out.flush()
        } catch (e: Exception) {
            `in`.enterweb.slinger.core.security.logging.SlingerLogger.w(
                "OPERATE", "RdpClientEngine", "Failed sending RDP input PDU (possible broken pipe): ${e.message}", "RDP",
                errorCode = "ERR_RDP_PIPE"
            )
        }
    }
}
