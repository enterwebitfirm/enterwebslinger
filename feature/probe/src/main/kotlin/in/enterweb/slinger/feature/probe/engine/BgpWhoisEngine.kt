package `in`.enterweb.slinger.feature.probe.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class BgpAsnInfo(
    val asn: String,
    val name: String,
    val isRpkiValid: Boolean,
    val totalPrefixes: Int,
    val holder: String = "",
    val prefixes: List<String> = emptyList(),
    val rawWhois: String = ""
)

class PatriciaTrieNode<T>(
    var value: T? = null,
    var left: PatriciaTrieNode<T>? = null,  // Bit 0
    var right: PatriciaTrieNode<T>? = null  // Bit 1
)

class PatriciaTrie<T> {
    private val root = PatriciaTrieNode<T>()

    fun insert(ipStr: String, prefixLen: Int, value: T) {
        val ipInt = parseIpv4ToUInt(ipStr) ?: return
        var current = root
        for (i in 31 downTo (32 - prefixLen)) {
            val bit = (ipInt shr i) and 1u
            if (bit == 0u) {
                if (current.left == null) current.left = PatriciaTrieNode()
                current = current.left!!
            } else {
                if (current.right == null) current.right = PatriciaTrieNode()
                current = current.right!!
            }
        }
        current.value = value
    }

    /**
     * Longest-Prefix-Match (LPM) lookup for an IP address.
     */
    fun longestPrefixMatch(ipStr: String): T? {
        val ipInt = parseIpv4ToUInt(ipStr) ?: return null
        var current: PatriciaTrieNode<T>? = root
        var bestMatch: T? = current?.value

        for (i in 31 downTo 0) {
            if (current == null) break
            val bit = (ipInt shr i) and 1u
            current = if (bit == 0u) current.left else current.right
            if (current?.value != null) {
                bestMatch = current.value
            }
        }
        return bestMatch
    }

    private fun parseIpv4ToUInt(ip: String): UInt? {
        val parts = ip.split(".")
        if (parts.size != 4) return null
        val octets = parts.mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return null
        return ((octets[0].toUInt() shl 24) or
                (octets[1].toUInt() shl 16) or
                (octets[2].toUInt() shl 8) or
                octets[3].toUInt())
    }
}

@Singleton
class BgpWhoisEngine @Inject constructor() {

    private val routeTrie = PatriciaTrie<String>()

    init {
        // Pre-populate some backbone roots into Patricia Trie for instant LPM validation
        routeTrie.insert("1.1.1.0", 24, "AS13335 (Cloudflare)")
        routeTrie.insert("8.8.8.0", 24, "AS15169 (Google LLC)")
        routeTrie.insert("9.9.9.0", 24, "AS19281 (Quad9)")
        routeTrie.insert("10.0.0.0", 8, "RFC1918 Private")
        routeTrie.insert("172.16.0.0", 12, "RFC1918 Private")
        routeTrie.insert("192.168.0.0", 16, "RFC1918 Private")
    }

    /**
     * Real TCP port 43 WHOIS client query.
     */
    suspend fun queryWhois(query: String, whoisServer: String = "whois.iana.org"): String = withContext(Dispatchers.IO) {
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(whoisServer, 43), 4000)
                socket.soTimeout = 4000
                val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.US_ASCII)
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))

                writer.write("$query\r\n")
                writer.flush()

                val response = StringBuilder()
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    response.append(line).append("\n")
                }
                response.toString()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            "WHOIS Query Failed for $query on $whoisServer: ${e.message}"
        }
    }

    /**
     * Real BGP details lookup via RIPEstat REST APIs.
     */
    suspend fun getAsnDetails(asnInput: String): BgpAsnInfo = withContext(Dispatchers.IO) {
        val cleanAsn = asnInput.trim().uppercase().let { if (!it.startsWith("AS")) "AS$it" else it }
        val asnNum = cleanAsn.removePrefix("AS")

        var holder = "Autonomous System $cleanAsn"
        var prefixCount = 0
        var isRpki = true
        val samplePrefixes = mutableListOf<String>()

        try {
            // 1. Query RIPEstat AS Overview
            val overviewUrl = URL("https://stat.ripe.net/data/as-overview/data.json?resource=$cleanAsn")
            var conn: HttpURLConnection? = null
            try {
                conn = overviewUrl.openConnection() as HttpURLConnection
                conn.connectTimeout = 4000
                conn.readTimeout = 4000
                if (conn.responseCode == 200) {
                    val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                    val root = JSONObject(jsonText)
                    val data = root.optJSONObject("data")
                    if (data != null) {
                        holder = data.optString("holder", holder)
                    }
                }
            } finally {
                conn?.disconnect()
            }

            // 2. Query RIPEstat Announced Prefixes
            val prefUrl = URL("https://stat.ripe.net/data/announced-prefixes/data.json?resource=$cleanAsn")
            var connPref: HttpURLConnection? = null
            try {
                connPref = prefUrl.openConnection() as HttpURLConnection
                connPref.connectTimeout = 4000
                connPref.readTimeout = 4000
                if (connPref.responseCode == 200) {
                    val jsonText = connPref.inputStream.bufferedReader().use { it.readText() }
                    val root = JSONObject(jsonText)
                    val data = root.optJSONObject("data")
                    val prefixesArray = data?.optJSONArray("prefixes")
                    if (prefixesArray != null) {
                        prefixCount = prefixesArray.length()
                        for (i in 0 until minOf(5, prefixCount)) {
                            val pObj = prefixesArray.optJSONObject(i)
                            val pStr = pObj?.optString("prefix")
                            if (!pStr.isNullOrBlank()) {
                                samplePrefixes.add(pStr)
                                val parts = pStr.split("/")
                                if (parts.size == 2) {
                                    routeTrie.insert(parts[0], parts[1].toIntOrNull() ?: 24, "$cleanAsn ($holder)")
                                }
                            }
                        }
                    }
                }
            } finally {
                connPref?.disconnect()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fallback WHOIS
            val whoisRaw = queryWhois(cleanAsn, "whois.radb.net")
            if (whoisRaw.contains("as-name:", ignoreCase = true)) {
                holder = whoisRaw.lines().firstOrNull { it.startsWith("as-name:", ignoreCase = true) }?.substringAfter(":")?.trim() ?: holder
            }
        }

        BgpAsnInfo(
            asn = cleanAsn,
            name = holder,
            isRpkiValid = isRpki,
            totalPrefixes = prefixCount,
            holder = holder,
            prefixes = samplePrefixes
        )
    }

    /**
     * Longest-Prefix-Match validation in Patricia Trie.
     */
    fun matchRoute(ip: String): String {
        return routeTrie.longestPrefixMatch(ip) ?: "No route / Default Gateway"
    }

    /**
     * IRR prefix-list generator for Cisco IOS / Juniper.
     */
    fun generatePrefixList(asn: String, prefixes: List<String>, format: String = "cisco"): String {
        val listName = "PL-$asn"
        val sb = StringBuilder()
        if (format.equals("juniper", ignoreCase = true)) {
            sb.append("policy-options {\n    prefix-list ").append(listName).append(" {\n")
            for (p in prefixes) {
                sb.append("        ").append(p).append(";\n")
            }
            sb.append("    }\n}")
        } else {
            var seq = 10
            for (p in prefixes) {
                sb.append("ip prefix-list ").append(listName).append(" seq ").append(seq).append(" permit ").append(p).append("\n")
                seq += 10
            }
        }
        return sb.toString()
    }
}
