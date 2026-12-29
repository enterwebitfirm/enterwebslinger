package `in`.enterweb.slinger.feature.pulse.engine

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.MloLink
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class MloLinkDetail(
    val linkId: Int,
    val band: String,
    val channel: Int,
    val linkState: String,
    val apMacAddress: String,
    val rssiDbm: Int?,
    val txSpeedMbps: Int?,
    val rxSpeedMbps: Int?
)

data class ActiveMloTelemetry(
    val isConnected: Boolean,
    val wifiStandard: String,
    val isWifi7Connected: Boolean,
    val apMldMacAddress: String?,
    val apMloLinkId: Int,
    val affiliatedLinks: List<MloLinkDetail>,
    val frequencyMhz: Int,
    val currentRssiDbm: Int,
    val linkSpeedMbps: Int
)

data class Wifi7ScannedAp(
    val ssid: String,
    val bssid: String,
    val apMldMacAddress: String?,
    val channelWidthMhz: Int,
    val is320MhzSupported: Boolean,
    val frequencyMhz: Int,
    val channel: Int,
    val band: String,
    val rssiDbm: Int,
    val security: String,
    val is4096QamCapable: Boolean
)

data class Wifi7HardwareStatus(
    val isHardwareWifi7Supported: Boolean,
    val is5GhzSupported: Boolean,
    val is6GhzSupported: Boolean,
    val is60GhzSupported: Boolean,
    val maxTxStreams: Int,
    val maxRxStreams: Int
)

@Singleton
@SuppressLint("MissingPermission")
class Wifi7MloEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    fun getHardwareStatus(): Wifi7HardwareStatus {
        val manager = wifiManager ?: return Wifi7HardwareStatus(
            isHardwareWifi7Supported = false,
            is5GhzSupported = false,
            is6GhzSupported = false,
            is60GhzSupported = false,
            maxTxStreams = 2,
            maxRxStreams = 2
        )

        val is11be = runCatching {
            manager.isWifiStandardSupported(ScanResult.WIFI_STANDARD_11BE)
        }.getOrDefault(false)

        val is5Ghz = runCatching { manager.is5GHzBandSupported }.getOrDefault(true)
        val is6Ghz = runCatching { manager.is6GHzBandSupported }.getOrDefault(false)
        val is60Ghz = runCatching { manager.is60GHzBandSupported }.getOrDefault(false)

        return Wifi7HardwareStatus(
            isHardwareWifi7Supported = is11be,
            is5GhzSupported = is5Ghz,
            is6GhzSupported = is6Ghz,
            is60GhzSupported = is60Ghz,
            maxTxStreams = if (is11be) 4 else 2,
            maxRxStreams = if (is11be) 4 else 2
        )
    }

    suspend fun getActiveMloTelemetry(): ActiveMloTelemetry = withContext(Dispatchers.IO) {
        val manager = wifiManager ?: return@withContext ActiveMloTelemetry(
            isConnected = false,
            wifiStandard = "Disconnected",
            isWifi7Connected = false,
            apMldMacAddress = null,
            apMloLinkId = -1,
            affiliatedLinks = emptyList(),
            frequencyMhz = 0,
            currentRssiDbm = -100,
            linkSpeedMbps = 0
        )

        @Suppress("DEPRECATION")
        val info: WifiInfo? = runCatching { manager.connectionInfo }.getOrNull()
        if (info == null || info.bssid == null || info.networkId == -1) {
            return@withContext ActiveMloTelemetry(
                isConnected = false,
                wifiStandard = "Disconnected",
                isWifi7Connected = false,
                apMldMacAddress = null,
                apMloLinkId = -1,
                affiliatedLinks = emptyList(),
                frequencyMhz = 0,
                currentRssiDbm = -100,
                linkSpeedMbps = 0
            )
        }

        val stdInt = info.wifiStandard
        val stdString = mapWifiStandard(stdInt)
        val isWifi7 = stdInt == ScanResult.WIFI_STANDARD_11BE

        val mldMac = runCatching { info.apMldMacAddress?.toString() }.getOrNull()
        val linkId = runCatching { info.apMloLinkId }.getOrDefault(-1)

        val links = mutableListOf<MloLinkDetail>()
        runCatching {
            val rawLinks: List<MloLink> = info.affiliatedMloLinks
            rawLinks.forEach { link ->
                val stateStr = when (link.state) {
                    MloLink.MLO_LINK_STATE_ACTIVE -> "ACTIVE"
                    MloLink.MLO_LINK_STATE_IDLE -> "IDLE"
                    MloLink.MLO_LINK_STATE_UNASSOCIATED -> "UNASSOCIATED"
                    else -> "UNKNOWN"
                }
                val bandStr = when (link.band) {
                    0 -> "2.4 GHz"
                    1 -> "5 GHz"
                    2 -> "6 GHz"
                    else -> "Band #${link.band}"
                }

                var rssi: Int? = null
                var txSpeed: Int? = null
                var rxSpeed: Int? = null

                if (Build.VERSION.SDK_INT >= 35) {
                    rssi = runCatching { link.rssi }.getOrNull()
                    txSpeed = runCatching { link.txLinkSpeedMbps }.getOrNull()
                    rxSpeed = runCatching { link.rxLinkSpeedMbps }.getOrNull()
                }

                links.add(
                    MloLinkDetail(
                        linkId = link.linkId,
                        band = bandStr,
                        channel = link.channel,
                        linkState = stateStr,
                        apMacAddress = link.apMacAddress?.toString() ?: "N/A",
                        rssiDbm = if (rssi != null && rssi != -127 && rssi != 0) rssi else null,
                        txSpeedMbps = if (txSpeed != null && txSpeed > 0) txSpeed else null,
                        rxSpeedMbps = if (rxSpeed != null && rxSpeed > 0) rxSpeed else null
                    )
                )
            }
        }

        ActiveMloTelemetry(
            isConnected = true,
            wifiStandard = stdString,
            isWifi7Connected = isWifi7,
            apMldMacAddress = mldMac,
            apMloLinkId = linkId,
            affiliatedLinks = links,
            frequencyMhz = info.frequency,
            currentRssiDbm = info.rssi,
            linkSpeedMbps = info.linkSpeed
        )
    }

    suspend fun getWifi7ScannedAps(): List<Wifi7ScannedAp> = withContext(Dispatchers.IO) {
        val manager = wifiManager ?: return@withContext emptyList()
        val results = runCatching { manager.scanResults }.getOrDefault(emptyList())

        results.mapNotNull { scan ->
            @Suppress("DEPRECATION")
            val ssidStr = if (scan.SSID.isNullOrBlank()) "<Hidden SSID>" else scan.SSID
            val is11be = scan.wifiStandard == ScanResult.WIFI_STANDARD_11BE
            val (ch, bandStr) = WifiAnalyzerEngine.frequencyToChannel(scan.frequency)

            val widthMhz = when (scan.channelWidth) {
                ScanResult.CHANNEL_WIDTH_20MHZ -> 20
                ScanResult.CHANNEL_WIDTH_40MHZ -> 40
                ScanResult.CHANNEL_WIDTH_80MHZ -> 80
                ScanResult.CHANNEL_WIDTH_160MHZ -> 160
                ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
                ScanResult.CHANNEL_WIDTH_320MHZ -> 320
                else -> 20
            }

            val is320 = widthMhz == 320
            val mldMac = runCatching { scan.apMldMacAddress?.toString() }.getOrNull()

            val is4096Qam = is11be || is320 || scan.capabilities.contains("EHT") || scan.capabilities.contains("11be")

            Wifi7ScannedAp(
                ssid = ssidStr,
                bssid = scan.BSSID,
                apMldMacAddress = mldMac,
                channelWidthMhz = widthMhz,
                is320MhzSupported = is320,
                frequencyMhz = scan.frequency,
                channel = ch,
                band = bandStr,
                rssiDbm = scan.level,
                security = scan.capabilities,
                is4096QamCapable = is4096Qam
            )
        }.sortedByDescending { it.rssiDbm }
    }

    private fun mapWifiStandard(std: Int): String {
        return when (std) {
            ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
            ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 / 6E (802.11ax)"
            ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
            ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
            ScanResult.WIFI_STANDARD_LEGACY -> "Legacy 802.11a/b/g"
            else -> "Wi-Fi Standard #$std"
        }
    }
}
