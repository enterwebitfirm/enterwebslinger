package `in`.enterweb.slinger.feature.pulse.engine

import android.bluetooth.le.ScanRecord
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.pow

data class DecodedIotPayload(
    val type: String,
    val summary: String,
    val metrics: Map<String, String> = emptyMap()
)

object BleIotDecoder {

    val EDDYSTONE_UUID: UUID = UUID.fromString("0000FEAA-0000-1000-8000-00805F9B34FB")
    val BTHOME_UUID: UUID = UUID.fromString("0000FCD2-0000-1000-8000-00805F9B34FB")
    val XIAOMI_UUID: UUID = UUID.fromString("0000FE95-0000-1000-8000-00805F9B34FB")
    val ENV_SENSING_UUID: UUID = UUID.fromString("0000181A-0000-1000-8000-00805F9B34FB")

    const val APPLE_MANUFACTURER_ID = 0x004C
    const val RUUVI_MANUFACTURER_ID = 0x0499

    fun decodeScanRecord(record: ScanRecord?, rssi: Int): DecodedIotPayload? {
        if (record == null) return null

        // 1. Check Apple iBeacon (Manufacturer ID 0x004C)
        val appleBytes = record.getManufacturerSpecificData(APPLE_MANUFACTURER_ID)
        if (appleBytes != null && appleBytes.size >= 23) {
            val decoded = decodeIBeacon(appleBytes, rssi)
            if (decoded != null) return decoded
        }

        // 2. Check RuuviTag (Manufacturer ID 0x0499)
        val ruuviBytes = record.getManufacturerSpecificData(RUUVI_MANUFACTURER_ID)
        if (ruuviBytes != null && ruuviBytes.isNotEmpty()) {
            val decoded = decodeRuuviTag(ruuviBytes)
            if (decoded != null) return decoded
        }

        // 3. Check Eddystone (Service UUID 0xFEAA)
        val eddystoneBytes = record.serviceData?.entries?.firstOrNull { it.key.uuid == EDDYSTONE_UUID }?.value
        if (eddystoneBytes != null && eddystoneBytes.isNotEmpty()) {
            val decoded = decodeEddystone(eddystoneBytes)
            if (decoded != null) return decoded
        }

        // 4. Check BTHome v2 (Service UUID 0xFCD2)
        val btHomeBytes = record.serviceData?.entries?.firstOrNull { it.key.uuid == BTHOME_UUID }?.value
        if (btHomeBytes != null && btHomeBytes.isNotEmpty()) {
            val decoded = decodeBTHome(btHomeBytes)
            if (decoded != null) return decoded
        }

        // 5. Check GATT Environmental Sensing (Service UUID 0x181A)
        val envBytes = record.serviceData?.entries?.firstOrNull { it.key.uuid == ENV_SENSING_UUID }?.value
        if (envBytes != null && envBytes.isNotEmpty()) {
            val decoded = decodeEnvSensing(envBytes)
            if (decoded != null) return decoded
        }

        // 6. Check Xiaomi MiBeacon (Service UUID 0xFE95)
        val xiaomiBytes = record.serviceData?.entries?.firstOrNull { it.key.uuid == XIAOMI_UUID }?.value
        if (xiaomiBytes != null && xiaomiBytes.isNotEmpty()) {
            return DecodedIotPayload(
                type = "Xiaomi MiBeacon",
                summary = "Xiaomi IoT Smart Sensor",
                metrics = mapOf("Protocol" to "MiBeacon BLE", "Raw Payload Bytes" to "${xiaomiBytes.size} bytes")
            )
        }

        return null
    }

    fun decodeIBeacon(bytes: ByteArray, rssi: Int): DecodedIotPayload? {
        if (bytes.size < 23) return null
        // iBeacon header: 0x02, 0x15 (length 21)
        if (bytes[0] != 0x02.toByte() || bytes[1] != 0x15.toByte()) return null

        val bb = ByteBuffer.wrap(bytes)
        bb.order(ByteOrder.BIG_ENDIAN)
        bb.position(2)

        val msb = bb.long
        val lsb = bb.long
        val uuid = UUID(msb, lsb).toString()

        val major = bb.short.toInt() and 0xFFFF
        val minor = bb.short.toInt() and 0xFFFF
        val txPower = bb.get().toInt()

        // Distance formula: 10 ^ ((TxPower - RSSI) / (10 * 2))
        val distance = 10.0.pow((txPower - rssi) / 20.0)
        val distFormatted = if (distance < 100.0) String.format(java.util.Locale.US, "%.1fm", distance) else ">100m"

        return DecodedIotPayload(
            type = "iBeacon",
            summary = "Major: $major | Minor: $minor | Dist: ~$distFormatted",
            metrics = mapOf(
                "UUID" to uuid,
                "Major" to major.toString(),
                "Minor" to minor.toString(),
                "Calibrated TxPower" to "$txPower dBm",
                "Est. Distance" to distFormatted
            )
        )
    }

    fun decodeEddystone(bytes: ByteArray): DecodedIotPayload? {
        if (bytes.isEmpty()) return null
        val frameType = bytes[0].toInt() and 0xFF

        return when (frameType) {
            0x00 -> {
                // Eddystone-UID: Frame (1) + TxPower (1) + Namespace (10) + Instance (6)
                if (bytes.size >= 18) {
                    val namespace = bytes.sliceArray(2..11).joinToString("") { "%02X".format(it) }
                    val instance = bytes.sliceArray(12..17).joinToString("") { "%02X".format(it) }
                    val txPower = bytes[1].toInt()
                    DecodedIotPayload(
                        type = "Eddystone-UID",
                        summary = "NS: $namespace | Inst: $instance",
                        metrics = mapOf(
                            "Namespace" to namespace,
                            "Instance" to instance,
                            "TxPower at 0m" to "$txPower dBm"
                        )
                    )
                } else null
            }
            0x10 -> {
                // Eddystone-URL: Frame (1) + TxPower (1) + URL Scheme (1) + Encoded URL
                if (bytes.size >= 3) {
                    val scheme = when (bytes[2].toInt()) {
                        0x00 -> "http://www."
                        0x01 -> "https://www."
                        0x02 -> "http://"
                        0x03 -> "https://"
                        else -> ""
                    }
                    val urlContent = StringBuilder(scheme)
                    for (i in 3 until bytes.size) {
                        when (val b = bytes[i].toInt() and 0xFF) {
                            0x00 -> urlContent.append(".com/")
                            0x01 -> urlContent.append(".org/")
                            0x02 -> urlContent.append(".edu/")
                            0x03 -> urlContent.append(".net/")
                            0x04 -> urlContent.append(".info/")
                            0x05 -> urlContent.append(".biz/")
                            0x06 -> urlContent.append(".gov/")
                            0x07 -> urlContent.append(".com")
                            0x08 -> urlContent.append(".org")
                            0x09 -> urlContent.append(".edu")
                            0x0A -> urlContent.append(".net")
                            0x0B -> urlContent.append(".info")
                            0x0C -> urlContent.append(".biz")
                            0x0D -> urlContent.append(".gov")
                            in 32..126 -> urlContent.append(b.toChar())
                            else -> urlContent.append("?")
                        }
                    }
                    DecodedIotPayload(
                        type = "Eddystone-URL",
                        summary = urlContent.toString(),
                        metrics = mapOf("Broadcast URL" to urlContent.toString())
                    )
                } else null
            }
            0x20 -> {
                // Eddystone-TLM (Telemetry): Frame (1) + Version (1) + Battery (2) + Temp (2) + PDU (4) + Uptime (4)
                if (bytes.size >= 14) {
                    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
                    val batteryMv = bb.getShort(2).toInt() and 0xFFFF
                    val tempFixed = bb.getShort(4).toInt()
                    val tempC = (tempFixed shr 8) + ((tempFixed and 0xFF) / 256.0f)
                    val pduCount = bb.getInt(6).toLong() and 0xFFFFFFFFL
                    val uptimeDecisec = bb.getInt(10).toLong() and 0xFFFFFFFFL
                    val uptimeSec = uptimeDecisec / 10

                    DecodedIotPayload(
                        type = "Eddystone-TLM",
                        summary = "${String.format(java.util.Locale.US, "%.1f", tempC)}°C | ${batteryMv}mV | Uptime: ${uptimeSec}s",
                        metrics = mapOf(
                            "Temperature" to "${String.format(java.util.Locale.US, "%.1f", tempC)} °C",
                            "Battery" to "$batteryMv mV",
                            "PDU Count" to pduCount.toString(),
                            "Beacon Uptime" to "${uptimeSec}s"
                        )
                    )
                } else null
            }
            else -> null
        }
    }

    fun decodeRuuviTag(bytes: ByteArray): DecodedIotPayload? {
        if (bytes.isEmpty()) return null
        val format = bytes[0].toInt() and 0xFF

        return when (format) {
            0x05 -> {
                // Ruuvi Data Format 5 (RAWv2)
                if (bytes.size >= 16) {
                    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
                    val rawTemp = bb.getShort(1).toInt()
                    val tempC = rawTemp * 0.005f
                    val rawHum = bb.getShort(3).toInt() and 0xFFFF
                    val hum = rawHum * 0.0025f
                    val rawPress = bb.getShort(5).toInt() and 0xFFFF
                    val pressureHpa = (rawPress + 50000) / 100.0f
                    val powerInfo = bb.getShort(13).toInt() and 0xFFFF
                    val batteryMv = (powerInfo ushr 5) + 1600

                    DecodedIotPayload(
                        type = "RuuviTag RAWv2",
                        summary = "${String.format(java.util.Locale.US, "%.1f", tempC)}°C | ${String.format(java.util.Locale.US, "%.1f", hum)}% RH | ${String.format(java.util.Locale.US, "%.0f", pressureHpa)} hPa",
                        metrics = mapOf(
                            "Temperature" to "${String.format(java.util.Locale.US, "%.2f", tempC)} °C",
                            "Humidity" to "${String.format(java.util.Locale.US, "%.1f", hum)} %",
                            "Pressure" to "${String.format(java.util.Locale.US, "%.1f", pressureHpa)} hPa",
                            "Battery" to "$batteryMv mV"
                        )
                    )
                } else null
            }
            else -> DecodedIotPayload(type = "RuuviTag", summary = "Ruuvi Environmental Sensor (fmt $format)")
        }
    }

    fun decodeBTHome(bytes: ByteArray): DecodedIotPayload? {
        if (bytes.size < 3) return null
        val metrics = mutableMapOf<String, String>()

        var idx = 1
        while (idx < bytes.size) {
            val objectId = bytes[idx].toInt() and 0xFF
            idx++
            when (objectId) {
                0x01 -> { // Battery % (1 byte)
                    if (idx < bytes.size) {
                        metrics["Battery"] = "${bytes[idx].toInt() and 0xFF}%"
                        idx += 1
                    }
                }
                0x02 -> { // Temperature (2 bytes, 0.01 factor)
                    if (idx + 1 < bytes.size) {
                        val raw = (bytes[idx].toInt() and 0xFF) or ((bytes[idx + 1].toInt()) shl 8)
                        val temp = raw * 0.01f
                        metrics["Temperature"] = "${String.format(java.util.Locale.US, "%.1f", temp)} °C"
                        idx += 2
                    }
                }
                0x03 -> { // Humidity (2 bytes, 0.01 factor)
                    if (idx + 1 < bytes.size) {
                        val raw = (bytes[idx].toInt() and 0xFF) or ((bytes[idx + 1].toInt()) shl 8)
                        val hum = raw * 0.01f
                        metrics["Humidity"] = "${String.format(java.util.Locale.US, "%.1f", hum)}%"
                        idx += 2
                    }
                }
                0x04 -> { // Pressure (3 bytes, 0.01 factor)
                    if (idx + 2 < bytes.size) {
                        val raw = (bytes[idx].toInt() and 0xFF) or
                                ((bytes[idx + 1].toInt() and 0xFF) shl 8) or
                                ((bytes[idx + 2].toInt() and 0xFF) shl 16)
                        val hpa = raw * 0.01f
                        metrics["Pressure"] = "${String.format(java.util.Locale.US, "%.1f", hpa)} hPa"
                        idx += 3
                    }
                }
                else -> break
            }
        }

        val summary = metrics.entries.joinToString(" | ") { "${it.key}: ${it.value}" }.ifBlank { "BTHome v2 Sensor" }
        return DecodedIotPayload(
            type = "BTHome v2",
            summary = summary,
            metrics = metrics
        )
    }

    fun decodeEnvSensing(bytes: ByteArray): DecodedIotPayload? {
        if (bytes.size >= 2) {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val rawTemp = bb.short.toInt()
            val tempC = rawTemp / 100.0f
            return DecodedIotPayload(
                type = "GATT Environmental (0x181A)",
                summary = "Temperature: ${String.format(java.util.Locale.US, "%.1f", tempC)} °C",
                metrics = mapOf("Temperature" to "${String.format(java.util.Locale.US, "%.2f", tempC)} °C")
            )
        }
        return null
    }
}
