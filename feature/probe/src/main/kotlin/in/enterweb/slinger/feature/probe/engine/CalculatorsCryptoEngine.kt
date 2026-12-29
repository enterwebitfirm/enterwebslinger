package `in`.enterweb.slinger.feature.probe.engine

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder
import org.json.JSONObject
import java.io.InputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.log10
import kotlin.math.pow

data class SubnetCalculation(
    val inputIp: String,
    val prefixLength: Int,
    val networkAddress: String,
    val broadcastAddress: String,
    val netmask: String,
    val wildcard: String,
    val firstUsableHost: String,
    val lastUsableHost: String,
    val totalUsableHosts: Long,
    val cidr: String,
    val ipClass: String,
    val isPrivate: Boolean,
    val usableHosts: Long = totalUsableHosts
)

data class TunnelMssResult(
    val tunnelType: String,
    val mtu: Int,
    val overheadBytes: Int,
    val tcpMssIpv4: Int,
    val tcpMssIpv6: Int
)

data class MacAnalysisResult(
    val macAddress: String,
    val vendorOui: String,
    val isLocallyAdministered: Boolean, // Randomized MAC flag
    val isMulticast: Boolean
)

data class OpticalBudgetResult(
    val linkLengthKm: Double,
    val fiberAttenuationDb: Double,
    val totalSpliceLossDb: Double,
    val totalConnectorLossDb: Double,
    val safetyMarginDb: Double,
    val totalLossDb: Double,
    val rxPowerDbm: Double,
    val rxPowerMw: Double
)

data class DomValidationResult(
    val parameter: String,
    val currentValue: Double,
    val unit: String,
    val status: String,
    val thresholdWarningHigh: Double,
    val thresholdWarningLow: Double
)

data class SorTraceEvent(
    val eventNumber: Int,
    val distanceKm: Double,
    val eventLossDb: Double,
    val reflectanceDb: Double,
    val eventType: String
)

data class SorTraceResult(
    val wavelengthNm: Int,
    val pulseWidthNs: Int,
    val fiberLengthKm: Double,
    val totalLossDb: Double,
    val events: List<SorTraceEvent>,
    val tracePoints: List<Float>
)

data class GeneratedCertResult(
    val certPem: String,
    val privateKeyPem: String,
    val subjectDn: String,
    val serialNumber: String
)

data class GeneratedCsrResult(
    val csrPem: String,
    val privateKeyPem: String,
    val subjectDn: String
)

data class DecodedJwtResult(
    val headerJson: String,
    val payloadJson: String,
    val issuer: String?,
    val subject: String?,
    val expiration: String?,
    val isExpired: Boolean
)

@Singleton
class CalculatorsCryptoEngine @Inject constructor() {

    // --- PRB-14: IP, Tunnel & MAC Calculators ---

    fun calculateSubnet(ip: String, prefixLength: Int): SubnetCalculation? {
        val octets = ip.split(".")
        if (octets.size != 4) return null
        val parsed = octets.mapNotNull { it.toIntOrNull() }
        if (parsed.size != 4 || parsed.any { it !in 0..255 }) return null
        if (prefixLength !in 0..32) return null

        val ipInt = ipToUInt(parsed)
        val maskInt = prefixToMask(prefixLength)
        val networkInt = ipInt and maskInt
        val wildcardInt = maskInt.inv()
        val broadcastInt = networkInt or wildcardInt

        val firstUsable: UInt
        val lastUsable: UInt
        val totalUsable: Long

        when {
            prefixLength == 32 -> {
                firstUsable = networkInt
                lastUsable = networkInt
                totalUsable = 1L
            }
            prefixLength == 31 -> {
                firstUsable = networkInt
                lastUsable = broadcastInt
                totalUsable = 2L
            }
            else -> {
                firstUsable = networkInt + 1u
                lastUsable = broadcastInt - 1u
                totalUsable = (broadcastInt - networkInt - 1u).toLong()
            }
        }

        val firstOctet = parsed[0]
        val ipClass = when {
            firstOctet in 1..126 -> "Class A"
            firstOctet == 127 -> "Loopback"
            firstOctet in 128..191 -> "Class B"
            firstOctet in 192..223 -> "Class C"
            firstOctet in 224..239 -> "Class D (Multicast)"
            else -> "Class E (Reserved)"
        }

        val isPrivate = (firstOctet == 10) ||
                (firstOctet == 172 && parsed[1] in 16..31) ||
                (firstOctet == 192 && parsed[1] == 168)

        return SubnetCalculation(
            inputIp = ip,
            prefixLength = prefixLength,
            networkAddress = uintToIp(networkInt),
            broadcastAddress = uintToIp(broadcastInt),
            netmask = uintToIp(maskInt),
            wildcard = uintToIp(wildcardInt),
            firstUsableHost = uintToIp(firstUsable),
            lastUsableHost = uintToIp(lastUsable),
            totalUsableHosts = totalUsable,
            cidr = "${uintToIp(networkInt)}/$prefixLength",
            ipClass = ipClass,
            isPrivate = isPrivate,
            usableHosts = totalUsable
        )
    }

    fun calculateTunnelMss(tunnelType: String, baseMtu: Int = 1500): TunnelMssResult {
        val overhead = when (tunnelType.uppercase()) {
            "GRE" -> 24
            "VXLAN" -> 50
            "WIREGUARD" -> 80 // (MTU 1420 on standard 1500 Ethernet)
            "IPSEC_TUNNEL" -> 56
            "PPPOE" -> 8
            else -> 0
        }
        val effectiveMtu = baseMtu - overhead
        return TunnelMssResult(
            tunnelType = tunnelType,
            mtu = effectiveMtu,
            overheadBytes = overhead,
            tcpMssIpv4 = (effectiveMtu - 40).coerceAtLeast(536),
            tcpMssIpv6 = (effectiveMtu - 60).coerceAtLeast(516)
        )
    }

    fun analyzeMac(macStr: String): MacAnalysisResult {
        val clean = macStr.replace(":", "").replace("-", "").replace(".", "").uppercase()
        val firstByte = clean.take(2).toIntOrNull(16) ?: 0
        val isMulticast = (firstByte and 0x01) == 0x01
        val isLocallyAdministered = (firstByte and 0x02) == 0x02

        val oui = clean.take(6)
        val vendor = when (oui) {
            "005056", "000C29", "001C14" -> "VMware, Inc."
            "DCA632", "B827EB", "E45F01" -> "Raspberry Pi Trading"
            "001A2B", "00000C", "F8C001" -> "Cisco Systems"
            "F44D30", "B4FBE4", "788A20" -> "Ubiquiti Inc."
            "00155D" -> "Microsoft Hyper-V"
            else -> if (isLocallyAdministered) "Randomized / Locally Administered" else "IEEE Registered OUI ($oui)"
        }

        return MacAnalysisResult(
            macAddress = macStr,
            vendorOui = vendor,
            isLocallyAdministered = isLocallyAdministered,
            isMulticast = isMulticast
        )
    }

    // --- PRB-15: Optical Fiber & OTDR .sor Toolkit ---

    fun calculateOpticalLinkBudget(
        lengthKm: Double,
        wavelengthNm: Int = 1310,
        txPowerDbm: Double = 0.0,
        splices: Int = 4,
        connectors: Int = 2,
        safetyMarginDb: Double = 3.0
    ): OpticalBudgetResult {
        val attenuationPerKm = if (wavelengthNm == 1550) 0.22 else 0.35 // dB/km standard single-mode
        val fiberLoss = lengthKm * attenuationPerKm
        val spliceLoss = splices * 0.1 // 0.1 dB per fusion splice
        val connectorLoss = connectors * 0.5 // 0.5 dB per connector pair
        val totalLoss = fiberLoss + spliceLoss + connectorLoss + safetyMarginDb
        val rxPower = txPowerDbm - totalLoss
        val rxMw = 10.0.pow(rxPower / 10.0)

        return OpticalBudgetResult(
            linkLengthKm = lengthKm,
            fiberAttenuationDb = fiberLoss,
            totalSpliceLossDb = spliceLoss,
            totalConnectorLossDb = connectorLoss,
            safetyMarginDb = safetyMarginDb,
            totalLossDb = totalLoss,
            rxPowerDbm = rxPower,
            rxPowerMw = rxMw
        )
    }

    fun parseSorTrace(inputStream: InputStream): SorTraceResult {
        val bytes = inputStream.readBytes()
        if (bytes.size < 64) {
            throw IllegalArgumentException("Invalid SOR file: expected at least 64 bytes, got ${bytes.size}")
        }

        // Verify Telcordia SR-4731 'Map\0' header block
        val header = String(bytes, 0, 4, Charsets.US_ASCII)
        if (header != "Map\u0000") {
            throw IllegalArgumentException("Invalid SOR file: missing Telcordia SR-4731 'Map' block header")
        }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        val mapRevision = buf.short.toInt() and 0xFFFF
        val mapSize = buf.int
        val blockCount = buf.short.toInt() and 0xFFFF
        if (mapRevision == 0 || mapSize <= 0 || blockCount <= 0) {
            throw IllegalArgumentException("Corrupt SOR map directory")
        }

        val blockOffsets = LinkedHashMap<String, Pair<Int, Int>>()
        var cursor = mapSize.coerceAtMost(bytes.size)
        repeat(blockCount) {
            if (buf.remaining() < 8) return@repeat
            val nameStart = buf.position()
            var nameEnd = nameStart
            while (nameEnd < bytes.size && bytes[nameEnd] != 0.toByte() && nameEnd - nameStart < 32) {
                nameEnd++
            }
            val blockName = String(bytes, nameStart, nameEnd - nameStart, Charsets.US_ASCII)
            buf.position((nameEnd + 1).coerceAtMost(bytes.size))
            if (buf.remaining() < 6) return@repeat
            buf.short // block revision
            val bSize = buf.int
            if (bSize > 0 && cursor + bSize <= bytes.size) {
                blockOffsets[blockName] = Pair(cursor, bSize)
                cursor += bSize
            }
        }

        var wavelength = 1310
        var pulseWidth = 50
        var sampleSpacingUnits = 100 // 100 * 1e-10 s -> ~1 m
        var numDataPoints = 0
        val events = mutableListOf<SorTraceEvent>()
        val tracePoints = mutableListOf<Float>()

        blockOffsets["FxdParams"]?.let { (offset, size) ->
            if (size >= 24 && offset + size <= bytes.size) {
                val fb = ByteBuffer.wrap(bytes, offset, size).order(ByteOrder.LITTLE_ENDIAN)
                val fxdHeader = if (String(bytes, offset, 9, Charsets.US_ASCII) == "FxdParams") 10 else 0
                if (size - fxdHeader >= 20) {
                    fb.position(offset + fxdHeader + 4) // skip timestamp
                    fb.short // distance units
                    val wl = (fb.short.toInt() and 0xFFFF) / 10
                    if (wl in 800..1700) wavelength = wl
                    fb.int // acquisition offset
                    fb.int // acquisition offset dist
                    val pwCount = fb.short.toInt() and 0xFFFF
                    if (pwCount > 0 && fb.remaining() >= 2) {
                        val pw = fb.short.toInt() and 0xFFFF
                        if (pw > 0) pulseWidth = pw
                    }
                    if (fb.remaining() >= 4) {
                        val spacing = fb.int
                        if (spacing > 0) sampleSpacingUnits = spacing
                    }
                    if (fb.remaining() >= 4) {
                        val pts = fb.int
                        if (pts > 0) numDataPoints = pts
                    }
                }
            }
        }

        blockOffsets["DataPts"]?.let { (offset, size) ->
            val dpHeader = if (size >= 8 && String(bytes, offset, 7, Charsets.US_ASCII) == "DataPts") 8 else 0
            if (size - dpHeader >= 12) {
                val db = ByteBuffer.wrap(bytes, offset + dpHeader, size - dpHeader).order(ByteOrder.LITTLE_ENDIAN)
                val count = db.int.coerceAtMost((db.remaining() / 2).coerceAtLeast(0))
                db.short // num scaling factors
                db.int // count in sub-block
                val scale = (db.short.toInt() and 0xFFFF).let { if (it > 0) it / 1000.0f else 1.0f }
                val actualCount = if (numDataPoints > 0) minOf(count, numDataPoints) else count
                for (i in 0 until minOf(actualCount, db.remaining() / 2)) {
                    val raw = db.short.toInt() and 0xFFFF
                    // SR-4731 stores attenuation in -0.001 dB * scale relative to 0 dBm baseline
                    val dbm = -(raw * scale) / 1000f
                    tracePoints.add(dbm)
                }
            }
        }

        blockOffsets["KeyEvents"]?.let { (offset, size) ->
            val keHeader = if (size >= 10 && String(bytes, offset, 9, Charsets.US_ASCII) == "KeyEvents") 10 else 0
            if (size - keHeader >= 2) {
                val kb = ByteBuffer.wrap(bytes, offset + keHeader, size - keHeader).order(ByteOrder.LITTLE_ENDIAN)
                val evCount = kb.short.toInt() and 0xFFFF
                for (i in 0 until evCount) {
                    if (kb.remaining() < 22) break
                    val evNum = kb.short.toInt() and 0xFFFF
                    val propTime = kb.int // in 100ps
                    kb.short // slope
                    val spliceLoss = kb.short / 1000.0
                    val reflLoss = kb.int / 1000.0
                    val codeBytes = ByteArray(6)
                    kb.get(codeBytes)
                    val evCode = String(codeBytes, Charsets.US_ASCII).trim('\u0000')
                    // Skip remaining fixed fields (end of prev, start of curr, end of curr, start of next, peak) + null-terminated comment
                    if (kb.remaining() >= 21) {
                        kb.position(kb.position() + 20)
                        while (kb.hasRemaining() && kb.get() != 0.toByte()) {
                            // advance past null-terminated comment
                        }
                    }
                    // Group index n ~ 1.468 -> v ~ 0.2042 km per microsecond -> 100ps = 2.042e-5 km
                    val distKm = propTime * 2.042e-5
                    val evType = when {
                        evCode.startsWith("1") -> "Reflective Event ($evCode)"
                        evCode.startsWith("0") -> "Non-Reflective Splice ($evCode)"
                        else -> "OTDR Event ($evCode)"
                    }
                    events.add(SorTraceEvent(evNum, distKm, spliceLoss, reflLoss, evType))
                }
            }
        }

        // Group index c/n with n=1.468 -> distance per sample from sampleSpacingUnits (100ps)
        val lengthKm = if (events.isNotEmpty()) {
            events.maxOf { it.distanceKm }
        } else if (tracePoints.isNotEmpty()) {
            tracePoints.size * (sampleSpacingUnits / 10000.0) * 2.042e-5
        } else 0.0

        val totalLoss = if (tracePoints.size >= 2) {
            (tracePoints.first() - tracePoints.last()).toDouble().coerceAtLeast(0.0)
        } else {
            events.sumOf { it.eventLossDb }
        }

        return SorTraceResult(
            wavelengthNm = wavelength,
            pulseWidthNs = pulseWidth,
            fiberLengthKm = lengthKm,
            totalLossDb = totalLoss,
            events = events,
            tracePoints = tracePoints
        )
    }

    // --- PRB-16: PKI, Crypto & Data Utilities ---

    suspend fun generateSelfSignedCertificate(commonName: String, validityDays: Int = 365): GeneratedCertResult = withContext(Dispatchers.IO) {
        val keyGen = KeyPairGenerator.getInstance("RSA")
        keyGen.initialize(2048, SecureRandom())
        val keyPair = keyGen.generateKeyPair()

        val issuer = X500Name("CN=$commonName, O=Enterweb Slinger NOC, C=IN")
        val serial = BigInteger.valueOf(System.currentTimeMillis())
        val notBefore = Date()
        val notAfter = Date(System.currentTimeMillis() + (validityDays.toLong() * 24 * 3600 * 1000L))

        val certBuilder = JcaX509v3CertificateBuilder(issuer, serial, notBefore, notAfter, issuer, keyPair.public)
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val certHolder = certBuilder.build(signer)
        val cert: X509Certificate = JcaX509CertificateConverter().getCertificate(certHolder)

        val certPem = "-----BEGIN CERTIFICATE-----\n" +
                Base64.encodeToString(cert.encoded, Base64.DEFAULT) +
                "-----END CERTIFICATE-----"

        val keyPem = "-----BEGIN RSA PRIVATE KEY-----\n" +
                Base64.encodeToString(keyPair.private.encoded, Base64.DEFAULT) +
                "-----END RSA PRIVATE KEY-----"

        GeneratedCertResult(
            certPem = certPem,
            privateKeyPem = keyPem,
            subjectDn = issuer.toString(),
            serialNumber = serial.toString(16)
        )
    }

    suspend fun generateCsr(commonName: String, org: String = "Enterweb"): GeneratedCsrResult = withContext(Dispatchers.IO) {
        val keyGen = KeyPairGenerator.getInstance("RSA")
        keyGen.initialize(2048, SecureRandom())
        val keyPair = keyGen.generateKeyPair()

        val subject = X500Name("CN=$commonName, O=$org, C=IN")
        val csrBuilder = JcaPKCS10CertificationRequestBuilder(subject, keyPair.public)
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val csr = csrBuilder.build(signer)

        val csrPem = "-----BEGIN CERTIFICATE REQUEST-----\n" +
                Base64.encodeToString(csr.encoded, Base64.DEFAULT) +
                "-----END CERTIFICATE REQUEST-----"

        val keyPem = "-----BEGIN RSA PRIVATE KEY-----\n" +
                Base64.encodeToString(keyPair.private.encoded, Base64.DEFAULT) +
                "-----END RSA PRIVATE KEY-----"

        GeneratedCsrResult(
            csrPem = csrPem,
            privateKeyPem = keyPem,
            subjectDn = subject.toString()
        )
    }

    fun generateTotp(secretBase32: String, timeStepSec: Long = 30L): String {
        return try {
            val keyBytes = decodeBase32(secretBase32)
            val timeStep = System.currentTimeMillis() / 1000L / timeStepSec

            val data = ByteArray(8)
            var v = timeStep
            for (i in 7 downTo 0) {
                data[i] = (v and 0xFF).toByte()
                v = v shr 8
            }

            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
            val hash = mac.doFinal(data)

            val offset = hash[hash.size - 1].toInt() and 0x0F
            val truncatedHash = ((hash[offset].toInt() and 0x7F) shl 24) or
                    ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                    ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                    (hash[offset + 3].toInt() and 0xFF)

            val otp = truncatedHash % 1000000
            String.format("%06d", otp)
        } catch (_: Exception) {
            "000000"
        }
    }

    fun decodeJwt(jwtToken: String): DecodedJwtResult {
        val parts = jwtToken.trim().split(".")
        if (parts.size < 2) {
            return DecodedJwtResult("Invalid JWT", "Invalid JWT", null, null, null, true)
        }

        val header = try {
            String(Base64.decode(parts[0], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            return DecodedJwtResult("Invalid Base64URL header", "Invalid JWT", null, null, null, true)
        }
        val payload = try {
            String(Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            return DecodedJwtResult(header, "Invalid Base64URL payload", null, null, null, true)
        }

        var iss: String? = null
        var sub: String? = null
        var exp: String? = null
        var expired = false

        try {
            val json = JSONObject(payload)
            iss = json.optString("iss")
            sub = json.optString("sub")
            val expTimestamp = json.optLong("exp", 0L)
            if (expTimestamp > 0) {
                val expDate = Date(expTimestamp * 1000L)
                exp = expDate.toString()
                expired = expDate.before(Date())
            }
        } catch (_: Exception) {}

        return DecodedJwtResult(
            headerJson = header,
            payloadJson = payload,
            issuer = iss,
            subject = sub,
            expiration = exp,
            isExpired = expired
        )
    }

    private fun decodeBase32(base32: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val clean = base32.trim().replace(" ", "").replace("-", "").uppercase()
        var buffer = 0
        var bitsLeft = 0
        val out = mutableListOf<Byte>()

        for (c in clean) {
            val idx = alphabet.indexOf(c)
            if (idx < 0) continue
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                out.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return out.toByteArray()
    }

    private fun ipToUInt(octets: List<Int>): UInt {
        return ((octets[0].toUInt() shl 24) or
                (octets[1].toUInt() shl 16) or
                (octets[2].toUInt() shl 8) or
                octets[3].toUInt())
    }

    private fun prefixToMask(prefix: Int): UInt {
        return if (prefix == 0) 0u else (0xFFFFFFFFu shl (32 - prefix))
    }

    private fun uintToIp(value: UInt): String {
        return "${(value shr 24) and 0xFFu}.${(value shr 16) and 0xFFu}.${(value shr 8) and 0xFFu}.${value and 0xFFu}"
    }
}
