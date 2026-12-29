package `in`.enterweb.slinger.feature.pulse

import android.net.wifi.ScanResult
import `in`.enterweb.slinger.feature.pulse.engine.ScannedAccessPoint
import `in`.enterweb.slinger.feature.pulse.engine.WifiAnalyzerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiAnalyzerEngineTest {

    @Test
    fun testFrequencyToChannel24Ghz() {
        val (ch1, band1) = WifiAnalyzerEngine.frequencyToChannel(2412)
        assertEquals(1, ch1)
        assertEquals("2.4 GHz", band1)

        val (ch6, band6) = WifiAnalyzerEngine.frequencyToChannel(2437)
        assertEquals(6, ch6)
        assertEquals("2.4 GHz", band6)

        val (ch11, band11) = WifiAnalyzerEngine.frequencyToChannel(2462)
        assertEquals(11, ch11)
        assertEquals("2.4 GHz", band11)

        val (ch14, band14) = WifiAnalyzerEngine.frequencyToChannel(2484)
        assertEquals(14, ch14)
        assertEquals("2.4 GHz", band14)
    }

    @Test
    fun testFrequencyToChannel5Ghz() {
        val (ch36, band36) = WifiAnalyzerEngine.frequencyToChannel(5180)
        assertEquals(36, ch36)
        assertEquals("5 GHz", band36)

        val (ch149, band149) = WifiAnalyzerEngine.frequencyToChannel(5745)
        assertEquals(149, ch149)
        assertEquals("5 GHz", band149)
    }

    @Test
    fun testFrequencyToChannel6Ghz() {
        val (ch1, band6) = WifiAnalyzerEngine.frequencyToChannel(5955)
        assertEquals(1, ch1)
        assertEquals("6 GHz", band6)
    }

    @Test
    fun testChannelWidthParsing() {
        assertEquals(20, WifiAnalyzerEngine.parseChannelWidth(ScanResult.CHANNEL_WIDTH_20MHZ))
        assertEquals(40, WifiAnalyzerEngine.parseChannelWidth(ScanResult.CHANNEL_WIDTH_40MHZ))
        assertEquals(80, WifiAnalyzerEngine.parseChannelWidth(ScanResult.CHANNEL_WIDTH_80MHZ))
        assertEquals(160, WifiAnalyzerEngine.parseChannelWidth(ScanResult.CHANNEL_WIDTH_160MHZ))
        assertEquals(320, WifiAnalyzerEngine.parseChannelWidth(ScanResult.CHANNEL_WIDTH_320MHZ))
    }

    @Test
    fun testWifiStandardParsing() {
        assertEquals("Wi-Fi 7 (802.11be)", WifiAnalyzerEngine.parseWifiStandard(ScanResult.WIFI_STANDARD_11BE, 5500))
        assertEquals("Wi-Fi 6E (802.11ax)", WifiAnalyzerEngine.parseWifiStandard(ScanResult.WIFI_STANDARD_11AX, 6100))
        assertEquals("Wi-Fi 6 (802.11ax)", WifiAnalyzerEngine.parseWifiStandard(ScanResult.WIFI_STANDARD_11AX, 5200))
        assertEquals("Wi-Fi 5 (802.11ac)", WifiAnalyzerEngine.parseWifiStandard(ScanResult.WIFI_STANDARD_11AC, 5180))
        assertEquals("Wi-Fi 4 (802.11n)", WifiAnalyzerEngine.parseWifiStandard(ScanResult.WIFI_STANDARD_11N, 2412))
    }

    @Test
    fun testSecurityParsing() {
        assertEquals("WPA3-Personal", WifiAnalyzerEngine.parseSecurity("[RSN-SAE-CCMP]"))
        assertEquals("WPA3/WPA2-Personal", WifiAnalyzerEngine.parseSecurity("[RSN-SAE+PSK-CCMP]"))
        assertEquals("WPA2-PSK", WifiAnalyzerEngine.parseSecurity("[RSN-PSK-CCMP]"))
        assertEquals("Enhanced Open (OWE)", WifiAnalyzerEngine.parseSecurity("[RSN-OWE-CCMP]"))
        assertEquals("Enterprise (802.1X)", WifiAnalyzerEngine.parseSecurity("[RSN-EAP-CCMP]"))
        assertEquals("Open", WifiAnalyzerEngine.parseSecurity("[ESS]"))
    }

    @Test
    fun testOptimalChannelRecommendation() {
        // Congested on Ch 1 and 6, clean on Ch 11
        val aps = listOf(
            ScannedAccessPoint("AP1", "00:11:22:33:44:01", "Cisco", 2412, 1, "2.4 GHz", -45, "WPA2"),
            ScannedAccessPoint("AP2", "00:11:22:33:44:02", "Aruba", 2412, 1, "2.4 GHz", -50, "WPA2"),
            ScannedAccessPoint("AP3", "00:11:22:33:44:03", "Ubiquiti", 2437, 6, "2.4 GHz", -55, "WPA2")
        )

        val (optimal, scores) = WifiAnalyzerEngine.recommendOptimalChannel("2.4 GHz", aps)
        assertEquals(11, optimal)
        assertTrue(scores[1]!! > scores[11]!!)
        assertTrue(scores[6]!! > scores[11]!!)
    }

    @Test
    fun testLiveRoamingEventModel() {
        val event = `in`.enterweb.slinger.feature.pulse.engine.LiveRoamingEvent(
            timestamp = "14:22:05",
            fromBssid = "00:11:22:33:44:01",
            toBssid = "00:11:22:33:44:02",
            fromSsid = "EnterpriseNet",
            toSsid = "EnterpriseNet",
            fromChannel = "Ch 1 (2.4 GHz)",
            toChannel = "Ch 36 (5 GHz)",
            rssiDelta = "+15 dBm (-62 dBm)",
            linkSpeedChange = "144M -> 866M",
            handoffDurationMs = 180L,
            isUpgrade = true,
            eventType = "INTER_AP_ROAM",
            details = "Inter-AP handoff (2.4 GHz -> 5 GHz) with 180ms transition"
        )

        assertEquals("INTER_AP_ROAM", event.eventType)
        assertTrue(event.isUpgrade)
        assertEquals(180L, event.handoffDurationMs)
        assertEquals("EnterpriseNet", event.toSsid)
    }
}
