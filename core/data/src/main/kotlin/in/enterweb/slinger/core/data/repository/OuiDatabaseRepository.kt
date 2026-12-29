package `in`.enterweb.slinger.core.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Singleton

data class MacVendorInfo(
    val macAddress: String,
    val normalizedMac: String,
    val ouiPrefix: String,
    val vendorName: String,
    val isMulticast: Boolean,
    val isLocallyAdministered: Boolean,
    val derivedEui64Ipv6: String,
    val isOnlineResolved: Boolean = false,
    val ieeeBlockType: String = "MA-L (24-bit OUI)",
    val firstOctetBinary: String = "00000000",
    val bit0IgText: String = "0 - Unicast (Individual address)",
    val bit1UlText: String = "0 - Globally Unique (IEEE OUI Enforced)",
    val isOsRandomized: Boolean = false,
    val randomizationDetail: String? = null,
    val colonFormat: String = "",
    val hyphenFormat: String = "",
    val ciscoFormat: String = "",
    val bareUpperFormat: String = "",
    val bareLowerFormat: String = "",
    val eui64InterfaceId: String = "",
    val eui64BitFlipStep: String = "",
    val solicitedNodeMulticast: String = "",
    val ethernetMulticastMapping: String = "",
    val specialPurposeTag: String? = null,
    val specialPurposeDescription: String? = null
)

private val DEFAULT_SEED_OUIS = mapOf(
    "00000C" to "Cisco Systems",
    "000142" to "Cisco Systems",
    "000143" to "Cisco Systems",
    "001E13" to "Cisco Systems",
    "001E14" to "Cisco Systems",
    "00260B" to "Cisco Systems",
    "0418D6" to "Ubiquiti Networks",
    "24A43C" to "Ubiquiti Networks",
    "B4FBE4" to "Ubiquiti Networks",
    "0017F2" to "Apple",
    "703A0E" to "Apple",
    "B827EB" to "Raspberry Pi Foundation",
    "DCA632" to "Raspberry Pi Foundation",
    "000C42" to "MikroTik",
    "488F5A" to "MikroTik",
    "001132" to "Synology",
    "00089B" to "QNAP Systems",
    "18FE34" to "Espressif Inc.",
    "00095B" to "Netgear",
    "002586" to "TP-Link Technologies",
    "00121E" to "Juniper Networks",
    "00090F" to "Fortinet Inc.",
    "001C73" to "Arista Networks",
    "4419B6" to "Hikvision",
    "000F7D" to "Dahua Technology",
    "00408C" to "Axis Communications",
    "0007AB" to "Samsung Electronics",
    "001500" to "Intel Corporation"
)

@Singleton
class OuiDatabaseRepository(
    private val context: Context? = null
) {

    // In-memory 6-hex-character OUI hash map (e.g., "00000C" -> "Cisco Systems")
    private val ouiMap: Map<String, String> by lazy {
        loadOuiDatabase()
    }

    private fun loadOuiDatabase(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        map.putAll(DEFAULT_SEED_OUIS)

        val ctx = context ?: return map
        try {
            ctx.assets.open("oui_database.tsv").use { inputStream ->
                BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line!!.trim()
                        if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                        val parts = trimmed.split("\t")
                        if (parts.size >= 2) {
                            val prefix = parts[0].trim().uppercase(Locale.US).replace(":", "").replace("-", "")
                            val vendor = parts[1].trim()
                            if (prefix.isNotEmpty() && vendor.isNotEmpty()) {
                                map[prefix] = vendor
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Asset load fallback
        }
        return map
    }

    /**
     * Resolves the manufacturer/vendor for a given MAC address (synchronous offline lookup).
     */
    fun resolveVendor(rawMac: String?): String? {
        if (rawMac.isNullOrBlank()) return null
        val clean = rawMac.uppercase(Locale.US).replace(":", "").replace("-", "").replace(".", "")
        if (clean.length < 6) return null

        val firstByte = clean.take(2).toIntOrNull(16) ?: 0
        val isLocallyAdministered = (firstByte and 0x02) == 0x02

        val oui = clean.take(6)
        val knownVendor = ouiMap[oui]
        if (knownVendor != null) return knownVendor

        return if (isLocallyAdministered) {
            "Randomized / Locally Administered"
        } else {
            "Unknown Vendor"
        }
    }

    /**
     * Synchronous offline MAC decomposition with full IEEE & Layer-2 Intelligence.
     */
    fun decodeMac(rawMac: String): MacVendorInfo {
        val clean = rawMac.uppercase(Locale.US).replace(":", "").replace("-", "").replace(".", "")
        val padded = clean.padEnd(12, '0').take(12)

        val octets = try {
            padded.chunked(2).map { it.toInt(16) }
        } catch (_: Exception) {
            List(6) { 0 }
        }

        val firstByte = octets[0]
        val isMulticast = (firstByte and 0x01) == 0x01
        val isLocallyAdministered = (firstByte and 0x02) == 0x02

        // Binary breakdown
        val firstOctetBinary = firstByte.toString(2).padStart(8, '0')
        val bit0IgText = if (isMulticast) "1 - Multicast / Broadcast (Group address)" else "0 - Unicast (Individual address)"
        val bit1UlText = if (isLocallyAdministered) "1 - Locally Administered / Private" else "0 - Globally Unique (IEEE OUI Enforced)"

        // OS Privacy MAC Detection (second nibble 2, 6, A, or E)
        val secondNibble = firstByte and 0x0F
        val isOsRandomized = isLocallyAdministered && (secondNibble == 0x02 || secondNibble == 0x06 || secondNibble == 0x0A || secondNibble == 0x0E)
        val secondNibbleChar = firstByte.toString(16).takeLast(1).uppercase(Locale.US)
        val randomizationDetail = if (isOsRandomized) {
            "Android / iOS / Windows Privacy MAC (x$secondNibbleChar nibble matches OS randomization standard)"
        } else if (isLocallyAdministered) {
            "Locally Administered Unicast MAC (Custom/Private L2 frame)"
        } else null

        // OUI and block classification
        val oui = padded.take(6)
        val formattedOui = "${oui.substring(0, 2)}:${oui.substring(2, 4)}:${oui.substring(4, 6)}"

        val ieeeBlockType = when {
            isLocallyAdministered -> "Locally Administered Address (LAA / Private)"
            oui.startsWith("70B3D5") -> "MA-S (36-bit OUI Block)"
            oui == "0050C2" -> "IAB (Individual Address Block)"
            oui == "00005E" -> "CID (Company ID - IANA Multicast/VRRP)"
            else -> "MA-L (24-bit OUI Block)"
        }

        // Special Purpose / Well-Known MAC detection
        val (specialTag, specialDesc) = detectSpecialPurposeMac(padded)

        // Vendor resolution
        val knownVendor = ouiMap[oui]
        val vendor = when {
            specialTag != null -> specialTag
            knownVendor != null -> knownVendor
            isLocallyAdministered -> "Randomized / Locally Administered (Privacy MAC)"
            else -> "Unknown Vendor (IEEE Unregistered / Private OUI)"
        }

        // Format conversions
        val colonFormat = padded.chunked(2).joinToString(":")
        val hyphenFormat = padded.chunked(2).joinToString("-")
        val ciscoFormat = padded.lowercase(Locale.US).chunked(4).joinToString(".")
        val bareUpperFormat = padded
        val bareLowerFormat = padded.lowercase(Locale.US)

        // EUI-64 & IPv6 Link-Local
        val modifiedB0 = firstByte xor 0x02
        val h1 = String.format(Locale.US, "%02x%02x", modifiedB0, octets[1])
        val h2 = String.format(Locale.US, "%02xff", octets[2])
        val h3 = String.format(Locale.US, "fe%02x", octets[3])
        val h4 = String.format(Locale.US, "%02x%02x", octets[4], octets[5])
        val derivedEui64 = "fe80::$h1:$h2:$h3:$h4"
        val eui64InterfaceId = "$h1:$h2:$h3:$h4"
        val eui64Step = "Bit 1 flip: 0x${firstByte.toString(16).padStart(2, '0').uppercase(Locale.US)} -> 0x${modifiedB0.toString(16).padStart(2, '0').uppercase(Locale.US)}; insert 0xFF:0xFE at octets 3-4"

        // IPv6 Solicited-Node Multicast & Ethernet Multicast mapping
        val solicitedNode = String.format(Locale.US, "ff02::1:ff%02x:%02x%02x", octets[3], octets[4], octets[5])
        val ethMulticast = String.format(Locale.US, "33:33:ff:%02x:%02x:%02x", octets[3], octets[4], octets[5])

        return MacVendorInfo(
            macAddress = rawMac.trim(),
            normalizedMac = colonFormat,
            ouiPrefix = formattedOui,
            vendorName = vendor,
            isMulticast = isMulticast,
            isLocallyAdministered = isLocallyAdministered,
            derivedEui64Ipv6 = derivedEui64,
            isOnlineResolved = false,
            ieeeBlockType = ieeeBlockType,
            firstOctetBinary = firstOctetBinary,
            bit0IgText = bit0IgText,
            bit1UlText = bit1UlText,
            isOsRandomized = isOsRandomized,
            randomizationDetail = randomizationDetail,
            colonFormat = colonFormat,
            hyphenFormat = hyphenFormat,
            ciscoFormat = ciscoFormat,
            bareUpperFormat = bareUpperFormat,
            bareLowerFormat = bareLowerFormat,
            eui64InterfaceId = eui64InterfaceId,
            eui64BitFlipStep = eui64Step,
            solicitedNodeMulticast = solicitedNode,
            ethernetMulticastMapping = ethMulticast,
            specialPurposeTag = specialTag,
            specialPurposeDescription = specialDesc
        )
    }

    private fun detectSpecialPurposeMac(clean12Hex: String): Pair<String?, String?> {
        val upper = clean12Hex.uppercase(Locale.US)
        return when {
            upper == "FFFFFFFFFFFF" -> Pair("Ethernet Broadcast", "Layer-2 all-nodes broadcast destination frame")
            upper.startsWith("00005E0001") -> {
                val vrid = upper.takeLast(2).toIntOrNull(16) ?: 0
                Pair("VRRP IPv4 Virtual Router (VRID $vrid)", "Virtual Router Redundancy Protocol (RFC 5798)")
            }
            upper.startsWith("00005E0002") -> {
                val vrid = upper.takeLast(2).toIntOrNull(16) ?: 0
                Pair("VRRP IPv6 Virtual Router (VRID $vrid)", "Virtual Router Redundancy Protocol for IPv6 (RFC 5798)")
            }
            upper.startsWith("00000C07AC") -> {
                val group = upper.takeLast(2).toIntOrNull(16) ?: 0
                Pair("Cisco HSRP v1 Gateway (Group $group)", "Cisco Hot Standby Router Protocol version 1 (RFC 2281)")
            }
            upper.startsWith("00000C9FF") -> {
                val group = upper.takeLast(3).toIntOrNull(16) ?: 0
                Pair("Cisco HSRP v2 Gateway (Group $group)", "Cisco Hot Standby Router Protocol version 2")
            }
            upper.startsWith("0007B4") -> Pair("Cisco GLBP Virtual Gateway", "Gateway Load Balancing Protocol")
            upper.startsWith("0180C2000000") -> Pair("STP / RSTP / MSTP Bridge Multicast", "IEEE 802.1D Spanning Tree Protocol BPDU destination")
            upper.startsWith("0180C200000E") -> Pair("LLDP Multicast Agent", "IEEE 802.1AB Link Layer Discovery Protocol")
            upper.startsWith("01000CCCCCCC") -> Pair("Cisco CDP / VTP / PAgP / UDLD Multicast", "Cisco proprietary L2 control plane broadcast")
            upper.startsWith("01000CCCCCCD") -> Pair("Cisco PVST+ / RPVST+ BPDU", "Per-VLAN Spanning Tree Plus multicast")
            upper.startsWith("01005E") -> Pair("IPv4 Multicast Destination", "IANA RFC 1112 Ethernet multicast mapping (01:00:5e:xx:xx:xx)")
            upper.startsWith("3333") -> Pair("IPv6 Multicast Destination", "RFC 2464 Ethernet multicast mapping for IPv6 (33:33:xx:xx:xx:xx)")
            upper.startsWith("000569") || upper.startsWith("000C29") || upper.startsWith("005056") ->
                Pair("VMware Virtual NIC", "VMware ESXi, Workstation, or Fusion virtual network adapter")
            upper.startsWith("00155D") -> Pair("Microsoft Hyper-V Virtual NIC", "Hyper-V synthetic or emulated virtual adapter")
            upper.startsWith("525400") -> Pair("KVM / QEMU / Proxmox Virtual NIC", "Default virtio-net MAC prefix for Linux KVM / QEMU")
            upper.startsWith("080027") -> Pair("Oracle VirtualBox Virtual NIC", "VirtualBox guest network adapter")
            upper.startsWith("0242AC") -> Pair("Docker Bridge Container vNIC", "Docker default bridge container virtual interface (172.17.0.0/16)")
            upper.startsWith("00163E") -> Pair("Xen Virtual NIC", "XenSource virtual machine adapter")
            else -> Pair(null, null)
        }
    }

    /**
     * Asynchronous MAC decoding with optional online lookup fallback.
     */
    suspend fun decodeMacAsync(rawMac: String, allowOnlineFallback: Boolean = false): MacVendorInfo = withContext(Dispatchers.IO) {
        val offlineInfo = decodeMac(rawMac)
        if (!allowOnlineFallback || !offlineInfo.vendorName.startsWith("Unknown Vendor")) {
            return@withContext offlineInfo
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL("https://api.macvendors.com/${offlineInfo.ouiPrefix}")
            conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 2000
            conn.readTimeout = 2000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "EnterwebSlinger/1.0")

            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }.trim()
                if (body.isNotEmpty() && !body.contains("Not Found", ignoreCase = true)) {
                    return@withContext offlineInfo.copy(
                        vendorName = body,
                        isOnlineResolved = true
                    )
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Keep offline info on timeout or network error
        } finally {
            conn?.disconnect()
        }

        offlineInfo
    }

    /**
     * Computes the standard EUI-64 derived IPv6 Link-Local address (RFC 4291).
     * Inverts the Universal/Local bit (bit 1 of 1st octet) and inserts FF:FE.
     */
    fun calculateEui64(clean12Hex: String): String {
        if (clean12Hex.length < 12) return "fe80::"
        try {
            val octets = clean12Hex.chunked(2).map { it.toInt(16) }
            val modifiedB0 = octets[0] xor 0x02

            val h1 = String.format(Locale.US, "%02x%02x", modifiedB0, octets[1])
            val h2 = String.format(Locale.US, "%02xff", octets[2])
            val h3 = String.format(Locale.US, "fe%02x", octets[3])
            val h4 = String.format(Locale.US, "%02x%02x", octets[4], octets[5])

            return "fe80::$h1:$h2:$h3:$h4"
        } catch (_: Exception) {
            return "fe80::"
        }
    }
}
