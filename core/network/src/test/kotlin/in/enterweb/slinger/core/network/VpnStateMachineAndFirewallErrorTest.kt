package `in`.enterweb.slinger.core.network

import `in`.enterweb.slinger.core.network.firewall.adapter.FirewallHttpHelper
import `in`.enterweb.slinger.core.network.firewall.model.FirewallVendor
import `in`.enterweb.slinger.core.network.vpn.VpnConnectionState
import `in`.enterweb.slinger.core.network.vpn.VpnStateMachine
import `in`.enterweb.slinger.core.network.vpn.VpnStateTracker
import `in`.enterweb.slinger.core.security.errors.SlingerError
import `in`.enterweb.slinger.core.security.errors.SlingerHttpException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnStateMachineAndFirewallErrorTest {

    @Test
    fun vpnStateMachine_enforcesValidLifecycleAndRejectsIllegalJump() {
        assertTrue(VpnStateMachine.canTransition(VpnConnectionState.DISCONNECTED, VpnConnectionState.CONNECTING))
        assertTrue(VpnStateMachine.canTransition(VpnConnectionState.CONNECTING, VpnConnectionState.CONNECTED))
        assertTrue(VpnStateMachine.canTransition(VpnConnectionState.CONNECTED, VpnConnectionState.RECONNECTING))
        assertTrue(VpnStateMachine.canTransition(VpnConnectionState.RECONNECTING, VpnConnectionState.DISCONNECTING))
        assertTrue(VpnStateMachine.canTransition(VpnConnectionState.DISCONNECTING, VpnConnectionState.DISCONNECTED))
        assertTrue(VpnStateMachine.canTransition(VpnConnectionState.CONNECTING, VpnConnectionState.ERROR))
        assertTrue(VpnStateMachine.canTransition(VpnConnectionState.ERROR, VpnConnectionState.DISCONNECTED))

        // Illegal direct jumps
        assertFalse(VpnStateMachine.canTransition(VpnConnectionState.DISCONNECTED, VpnConnectionState.CONNECTED))
        assertFalse(VpnStateMachine.canTransition(VpnConnectionState.DISCONNECTED, VpnConnectionState.DISCONNECTING))
    }

    @Test
    fun vpnStateTracker_recoversFromFailedHandshakeAndRedactsLogs() {
        val tracker = VpnStateTracker()

        assertFalse(tracker.transitionTo(VpnConnectionState.CONNECTED, profileName = "Direct"))
        assertEquals(VpnConnectionState.DISCONNECTED, tracker.state.value.connectionState)
        assertFalse(tracker.state.value.isConnected)

        assertTrue(tracker.transitionTo(VpnConnectionState.CONNECTING, profileName = "HQ-WG", protocol = "WIREGUARD"))
        assertEquals(VpnConnectionState.CONNECTING, tracker.state.value.connectionState)

        val err = SlingerError.NetworkTimeout(technicalCause = "Handshake timed out", protocol = "WIREGUARD")
        assertTrue(tracker.transitionTo(VpnConnectionState.ERROR, statusMessage = err.userMessage, error = err))
        assertEquals(VpnConnectionState.ERROR, tracker.state.value.connectionState)
        assertEquals(err, tracker.state.value.lastError)
        assertFalse(tracker.state.value.isConnected)

        assertTrue(tracker.transitionTo(VpnConnectionState.DISCONNECTED, statusMessage = "Recovered"))
        assertNull(tracker.state.value.lastError)

        tracker.appendLog("WireGuard PrivateKey = SuperPrivateKeyBase64Value== peer 203.0.113.5:51820")
        val latest = tracker.logLines.value.last()
        assertFalse(latest.contains("SuperPrivateKeyBase64Value=="))
        assertTrue(latest.contains("203.0.113.5:51820"))
    }

    @Test
    fun vpnStateTracker_logsPermissionDenialAtWarnSeverity() {
        val tracker = VpnStateTracker()
        val msg = "[VPN System] VPN permission denied/cancelled by user"
        tracker.appendLog(msg)

        val logEntry = `in`.enterweb.slinger.core.security.logging.SlingerLogger.entriesFlow.value
            .lastOrNull { it.message.contains("VPN permission denied/cancelled by user") }
        assertTrue(logEntry != null)
        assertEquals(`in`.enterweb.slinger.core.security.logging.LogSeverity.WARN, logEntry?.severity)
        assertEquals("DEFEND", logEntry?.hub)
    }

    @Test
    fun firewallHttpHelper_distinguishesHttp401_403_429_500() {
        val codes = listOf(401, 403, 429, 502)
        for (code in codes) {
            val resp = buildMockResponse(code, if (code == 429) "30" else null)
            val thrown = try {
                FirewallHttpHelper.validateResponse(resp, FirewallVendor.FORTINET_FORTIOS, "10.1.1.1", "fetchHealth")
                null
            } catch (e: SlingerHttpException) {
                e
            }
            assertEquals(code, thrown?.statusCode)
            if (code == 429) {
                assertEquals(30L, thrown?.retryAfterSeconds)
            }
        }
    }

    @Test
    fun firewallHttpHelper_handlesMalformedJsonWithoutThrowing() {
        assertNull(FirewallHttpHelper.parseJsonObjectSafely("{partial json", FirewallVendor.OPNSENSE, "test"))
        assertNull(FirewallHttpHelper.parseJsonArrayOrFirstSafely("[{broken", FirewallVendor.MIKROTIK, "test"))
        assertNull(FirewallHttpHelper.parseJsonObjectSafely("   ", FirewallVendor.SOPHOS_SFOS, "test"))
    }

    private fun buildMockResponse(code: Int, retryAfter: String? = null): Response {
        val builder = Response.Builder()
            .request(Request.Builder().url("https://10.1.1.1/api").build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("Status $code")
            .body("{\"error\":\"boom\"}".toResponseBody("application/json".toMediaType()))
        if (retryAfter != null) {
            builder.header("Retry-After", retryAfter)
        }
        return builder.build()
    }
}
