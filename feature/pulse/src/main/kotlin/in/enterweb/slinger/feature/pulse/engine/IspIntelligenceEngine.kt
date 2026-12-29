package `in`.enterweb.slinger.feature.pulse.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class IspIntelligence(
    val clientIp: String = "127.0.0.1",
    val publicIpv6: String? = null,
    val ispName: String = "Local ISP",
    val asn: String = "AS---",
    val organization: String = "Enterprise Gateway",
    val city: String = "Local",
    val region: String = "Region",
    val country: String = "LAN",
    val colo: String = "Edge PoP",
    val activeInterface: String = "Wi-Fi"
)

@Singleton
@SuppressLint("MissingPermission")
class IspIntelligenceEngine @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    suspend fun fetchIspIntelligence(): IspIntelligence = withContext(Dispatchers.IO) {
        val activeInterface = detectActiveInterface()

        var clientIp = "Unknown IP"
        var asn = "AS---"
        var org = "Unknown ASN"
        var city = "Unknown"
        var region = ""
        var country = "Unknown"
        var colo = "Cloudflare Edge"
        var ipv6: String? = null

        // 1. Query Cloudflare speed metadata
        var cfConn: HttpURLConnection? = null
        try {
            val url = URL("https://speed.cloudflare.com/meta")
            cfConn = url.openConnection() as HttpURLConnection
            cfConn.connectTimeout = 3000
            cfConn.readTimeout = 3000
            cfConn.setRequestProperty("User-Agent", "EnterwebSlinger/1.0")

            if (cfConn.responseCode == 200) {
                val jsonStr = cfConn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(jsonStr)

                clientIp = root.optString("clientIp", clientIp)
                org = root.optString("asOrganization", org)
                val asnNum = root.optInt("asn", 0)
                asn = if (asnNum > 0) "AS$asnNum" else asn
                city = root.optString("city", city)
                region = root.optString("region", region)
                country = root.optString("country", country)
                colo = root.optString("colo", colo)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline or fallback to ipify
            var ipifyConn: HttpURLConnection? = null
            try {
                val ipifyUrl = URL("https://api.ipify.org?format=json")
                ipifyConn = ipifyUrl.openConnection() as HttpURLConnection
                ipifyConn.connectTimeout = 2000
                ipifyConn.readTimeout = 2000
                if (ipifyConn.responseCode == 200) {
                    val jsonStr = ipifyConn.inputStream.bufferedReader().use { it.readText() }
                    clientIp = JSONObject(jsonStr).optString("ip", clientIp)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                ipifyConn?.disconnect()
            }
        } finally {
            cfConn?.disconnect()
        }

        // 2. Check for public IPv6 if clientIp is IPv4
        if (!clientIp.contains(":")) {
            var v6Conn: HttpURLConnection? = null
            try {
                val v6Url = URL("https://api64.ipify.org?format=json")
                v6Conn = v6Url.openConnection() as HttpURLConnection
                v6Conn.connectTimeout = 1500
                v6Conn.readTimeout = 1500
                if (v6Conn.responseCode == 200) {
                    val jsonStr = v6Conn.inputStream.bufferedReader().use { it.readText() }
                    val detected = JSONObject(jsonStr).optString("ip")
                    if (detected.contains(":")) {
                        ipv6 = detected
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                v6Conn?.disconnect()
            }
        } else {
            ipv6 = clientIp
        }

        IspIntelligence(
            clientIp = clientIp,
            publicIpv6 = ipv6,
            ispName = org,
            asn = asn,
            organization = org,
            city = city,
            region = region,
            country = country,
            colo = colo,
            activeInterface = activeInterface
        )
    }

    private fun detectActiveInterface(): String {
        val active = connectivityManager.activeNetwork ?: return "Disconnected"
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return "Unknown"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular (5G/LTE)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Other Interface"
        }
    }
}
