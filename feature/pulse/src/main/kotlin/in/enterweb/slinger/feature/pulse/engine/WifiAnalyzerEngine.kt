package `in`.enterweb.slinger.feature.pulse.engine

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.pow

data class ScannedAccessPoint(
    val ssid: String,
    val bssid: String,
    val vendor: String?,
    val frequencyMhz: Int,
    val channel: Int,
    val band: String,
    val rssiDbm: Int,
    val security: String,
    val channelWidthMhz: Int = 20,
    val wifiStandard: String = "Wi-Fi 5",
    val centerFreq0: Int = 0,
    val centerFreq1: Int = 0
)

data class BandCongestionSummary(
    val band: String,
    val totalAps: Int,
    val recommendedChannel: Int,
    val congestionScorePercent: Int,
    val accessPoints: List<ScannedAccessPoint>,
    val channelInterferenceScores: Map<Int, Double> = emptyMap()
)

data class LiveRoamingEvent(
    val timestamp: String,
    val fromBssid: String,
    val toBssid: String,
    val fromSsid: String? = null,
    val toSsid: String? = null,
    val fromChannel: String,
    val toChannel: String,
    val rssiDelta: String,
    val linkSpeedChange: String,
    val handoffDurationMs: Long,
    val isUpgrade: Boolean,
    val eventType: String = "INTER_AP_ROAM", // "INTER_AP_ROAM", "CHANNEL_PHY_SHIFT", "DISCONNECT_RECONNECT", "STICKY_CLIENT_WARNING"
    val details: String? = null
)

@Singleton
@SuppressLint("MissingPermission")
class WifiAnalyzerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ouiVendorLookup: OuiVendorLookup
) {

    private val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var lastScanTriggerTime = 0L
    private val scanCooldownMs = 30_000L

    fun isLocationEnabled(): Boolean {
        return locationManager.isLocationEnabled
    }

    fun getScanCooldownRemainingSeconds(): Int {
        val elapsed = System.currentTimeMillis() - lastScanTriggerTime
        return if (elapsed < scanCooldownMs) {
            ((scanCooldownMs - elapsed) / 1000L).toInt()
        } else {
            0
        }
    }

    companion object {
        fun frequencyToChannel(freqMhz: Int): Pair<Int, String> {
            return when (freqMhz) {
                in 2412..2484 -> {
                    val ch = if (freqMhz == 2484) 14 else (freqMhz - 2407) / 5
                    Pair(ch, "2.4 GHz")
                }
                in 5170..5825 -> {
                    val ch = (freqMhz - 5000) / 5
                    Pair(ch, "5 GHz")
                }
                in 5925..7125 -> {
                    val ch = (freqMhz - 5950) / 5
                    Pair(ch, "6 GHz")
                }
                else -> Pair(0, "Unknown")
            }
        }

        fun channelToFrequency(channel: Int, band: String): Int {
            return when (band) {
                "2.4 GHz" -> if (channel == 14) 2484 else 2407 + (channel * 5)
                "5 GHz" -> 5000 + (channel * 5)
                "6 GHz" -> 5950 + (channel * 5)
                else -> 0
            }
        }

        fun parseChannelWidth(widthCode: Int): Int {
            return when (widthCode) {
                ScanResult.CHANNEL_WIDTH_20MHZ -> 20
                ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                ScanResult.CHANNEL_WIDTH_80MHZ -> 80
                ScanResult.CHANNEL_WIDTH_160MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
                ScanResult.CHANNEL_WIDTH_320MHZ -> 320
                else -> 20
            }
        }

        fun parseWifiStandard(standardCode: Int, freqMhz: Int): String {
            return when (standardCode) {
                ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
                ScanResult.WIFI_STANDARD_11AX -> if (freqMhz > 5925) "Wi-Fi 6E (802.11ax)" else "Wi-Fi 6 (802.11ax)"
                ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                ScanResult.WIFI_STANDARD_LEGACY -> "Legacy (802.11a/b/g)"
                else -> "Wi-Fi"
            }
        }

        fun parseSecurity(capabilities: String): String {
            return when {
                capabilities.contains("SAE") && (capabilities.contains("WPA2") || capabilities.contains("PSK")) -> "WPA3/WPA2-Personal"
                capabilities.contains("SAE") -> "WPA3-Personal"
                capabilities.contains("OWE") -> "Enhanced Open (OWE)"
                capabilities.contains("EAP") || capabilities.contains("802.1x") -> "Enterprise (802.1X)"
                capabilities.contains("WPA2") || capabilities.contains("PSK") -> "WPA2-PSK"
                capabilities.contains("WPA") -> "WPA-Personal"
                capabilities.contains("WEP") -> "WEP (Insecure)"
                else -> "Open"
            }
        }

        fun calculateInterferenceScore(channel: Int, bandAps: List<ScannedAccessPoint>, band: String): Double {
            var interference = 0.0
            val channelSpread = if (band == "2.4 GHz") 5 else 4

            for (ap in bandAps) {
                val dist = abs(ap.channel - channel)
                if (dist < channelSpread) {
                    val overlapWeight = (channelSpread - dist).toDouble() / channelSpread
                    val powerMilliwatts = 10.0.pow(ap.rssiDbm / 10.0)
                    val widthWeight = (ap.channelWidthMhz / 20.0).coerceAtLeast(1.0)
                    interference += overlapWeight * powerMilliwatts * widthWeight
                }
            }
            return interference
        }

        fun recommendOptimalChannel(band: String, bandAps: List<ScannedAccessPoint>): Pair<Int, Map<Int, Double>> {
            val candidateChannels = when (band) {
                "2.4 GHz" -> listOf(1, 6, 11)
                "5 GHz" -> listOf(36, 40, 44, 48, 149, 153, 157, 161)
                "6 GHz" -> listOf(1, 5, 9, 13, 17, 21, 25, 29, 33, 37, 41, 45, 49, 53, 57, 61, 65, 69, 73, 77, 81, 85, 89, 93, 97)
                else -> listOf(1)
            }

            val scores = candidateChannels.associateWith { ch ->
                calculateInterferenceScore(ch, bandAps, band)
            }

            val bestChannel = scores.minByOrNull { it.value }?.key ?: candidateChannels.first()
            return Pair(bestChannel, scores)
        }
    }

    suspend fun triggerScan(): Boolean = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now - lastScanTriggerTime >= scanCooldownMs) {
            lastScanTriggerTime = now
            try {
                @Suppress("DEPRECATION")
                wifiManager.startScan()
            } catch (_: SecurityException) {
                false
            }
        } else {
            false
        }
    }

    suspend fun getScanResults(): List<BandCongestionSummary> = withContext(Dispatchers.IO) {
        val rawResults: List<ScanResult> = try {
            wifiManager.scanResults ?: emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }

        val aps = rawResults.map { result ->
            val (ch, band) = frequencyToChannel(result.frequency)
            val ssid = if (result.SSID.isNullOrBlank()) "<Hidden SSID>" else result.SSID
            val security = parseSecurity(result.capabilities)
            val width = parseChannelWidth(result.channelWidth)
            val standard = parseWifiStandard(result.wifiStandard, result.frequency)
            val bssid = result.BSSID ?: "00:00:00:00:00:00"
            val vendor = ouiVendorLookup.resolveVendor(bssid)

            ScannedAccessPoint(
                ssid = ssid,
                bssid = bssid,
                vendor = vendor,
                frequencyMhz = result.frequency,
                channel = ch,
                band = band,
                rssiDbm = result.level,
                security = security,
                channelWidthMhz = width,
                wifiStandard = standard,
                centerFreq0 = result.centerFreq0,
                centerFreq1 = result.centerFreq1
            )
        }

        val bands = listOf("2.4 GHz", "5 GHz", "6 GHz")
        bands.map { b ->
            val bandAps = aps.filter { it.band == b }
            val count = bandAps.size

            val (optimalChannel, scores) = recommendOptimalChannel(b, bandAps)

            val baseCongestion = minOf(100, count * 12)
            val strongPenalty = if (bandAps.any { it.rssiDbm > -55 }) 25 else if (bandAps.any { it.rssiDbm > -65 }) 15 else 0
            val congestion = minOf(100, baseCongestion + strongPenalty)

            BandCongestionSummary(
                band = b,
                totalAps = count,
                recommendedChannel = optimalChannel,
                congestionScorePercent = congestion,
                accessPoints = bandAps.sortedByDescending { it.rssiDbm },
                channelInterferenceScores = scores
            )
        }
    }

    fun observeScanResultsAvailable(): Flow<Unit> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                    trySend(Unit)
                }
            }
        }

        val filter = IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }.flowOn(Dispatchers.IO)

    fun registerNetworkCallback(
        onWifiInfoChanged: (WifiInfo?) -> Unit
    ): ConnectivityManager.NetworkCallback {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback(
            FLAG_INCLUDE_LOCATION_INFO
        ) {
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val wifiInfo = networkCapabilities.transportInfo as? WifiInfo
                onWifiInfoChanged(wifiInfo)
            }

            override fun onLost(network: Network) {
                onWifiInfoChanged(null)
            }
        }

        try {
            connectivityManager.registerNetworkCallback(request, callback)
        } catch (_: SecurityException) {
        }

        return callback
    }

    fun registerRoamingNetworkCallback(
        onCapabilitiesChanged: (WifiInfo?) -> Unit,
        onLinkPropertiesChanged: (LinkProperties) -> Unit,
        onNetworkAvailable: (Network) -> Unit,
        onNetworkLost: (Network) -> Unit
    ): ConnectivityManager.NetworkCallback {
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        val callback = object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val wifiInfo = networkCapabilities.transportInfo as? WifiInfo
                onCapabilitiesChanged(wifiInfo)
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                onLinkPropertiesChanged(linkProperties)
            }

            override fun onAvailable(network: Network) {
                onNetworkAvailable(network)
            }

            override fun onLost(network: Network) {
                onNetworkLost(network)
            }
        }

        try {
            connectivityManager.registerNetworkCallback(request, callback)
        } catch (_: SecurityException) {
        }

        return callback
    }

    fun unregisterNetworkCallback(callback: ConnectivityManager.NetworkCallback) {
        try {
            connectivityManager.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
        }
    }

    fun getCurrentWifiInfo(): WifiInfo? {
        return try {
            @Suppress("DEPRECATION")
            wifiManager.connectionInfo
        } catch (_: SecurityException) {
            null
        }
    }
}
