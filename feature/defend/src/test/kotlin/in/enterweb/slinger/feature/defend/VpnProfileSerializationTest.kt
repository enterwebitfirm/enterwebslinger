package `in`.enterweb.slinger.feature.defend

import `in`.enterweb.slinger.core.data.local.VpnProfileEntity
import `in`.enterweb.slinger.feature.defend.engine.UnifiedVpnProfile
import `in`.enterweb.slinger.feature.defend.engine.VpnProtocolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnProfileSerializationTest {

    @Test
    fun testUnifiedVpnProfileDataModel() {
        val profile = UnifiedVpnProfile(
            profileName = "Enterprise WireGuard",
            protocol = VpnProtocolType.WIREGUARD,
            remoteHost = "vpn.corp.com",
            remotePort = 51820,
            configJson = "{\"interfaceAddress\":\"10.0.0.2/32\"}",
            secretPayload = "secretKey123==",
            splitTunnelMode = "BYPASS",
            splitTunnelPackages = listOf("com.google.android.youtube", "com.netflix.mediaclient"),
            customDns = "1.1.1.1, 8.8.8.8",
            customMtu = 1420
        )

        assertEquals("Enterprise WireGuard", profile.profileName)
        assertEquals(VpnProtocolType.WIREGUARD, profile.protocol)
        assertEquals("vpn.corp.com", profile.remoteHost)
        assertEquals(51820, profile.remotePort)
        assertEquals(2, profile.splitTunnelPackages.size)
        assertTrue(profile.splitTunnelPackages.contains("com.google.android.youtube"))
    }

    @Test
    fun testVpnProfileEntityRoomMapping() {
        val packagesJson = "[\"com.slack\", \"com.teams\"]"

        val entity = VpnProfileEntity(
            id = "vpn_test_123",
            workspaceId = "ws_corp_01",
            profileName = "HQ FortiGate SSL VPN",
            protocol = "SSL_VPN",
            remoteHost = "sslvpn.corp.com",
            remotePort = 443,
            configJson = "{}",
            secretVaultAlias = "vpn_secret_vpn_test_123",
            splitTunnelMode = "BYPASS",
            splitTunnelPackagesJson = packagesJson,
            customDns = "1.1.1.1",
            customMtu = 1400,
            lanBypass = true,
            autoReconnect = true
        )

        assertEquals("vpn_test_123", entity.id)
        assertEquals("ws_corp_01", entity.workspaceId)
        assertEquals("HQ FortiGate SSL VPN", entity.profileName)
        assertEquals("SSL_VPN", entity.protocol)
        assertEquals(443, entity.remotePort)
        assertTrue(entity.splitTunnelPackagesJson.contains("com.slack"))
    }
}
