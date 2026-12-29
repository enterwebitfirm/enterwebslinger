package `in`.enterweb.slinger.core.sessions

import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistryImpl
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ActiveSessionRegistryTest {

    private lateinit var registry: ActiveSessionRegistryImpl

    @Before
    fun setUp() {
        registry = ActiveSessionRegistryImpl()
    }

    @Test
    fun testRegisterAndUnregisterSessions() = runTest {
        assertEquals(0, registry.activeSessions.value.size)

        val sshSession = ActiveSession(
            sessionId = "ssh_01",
            sessionType = SessionType.SshTerminal("10.0.10.1", 22),
            startedAtEpochMs = System.currentTimeMillis()
        )
        registry.registerSession(sshSession)
        assertEquals(1, registry.activeSessions.value.size)
        assertNotNull(registry.getSession("ssh_01"))

        val pcapSession = ActiveSession(
            sessionId = "pcap_01",
            sessionType = SessionType.PcapCapture("wlan0"),
            startedAtEpochMs = System.currentTimeMillis()
        )
        registry.registerSession(pcapSession)
        assertEquals(2, registry.activeSessions.value.size)

        registry.unregisterSession("ssh_01")
        assertEquals(1, registry.activeSessions.value.size)
        assertNull(registry.getSession("ssh_01"))
        assertNotNull(registry.getSession("pcap_01"))
    }

    @Test
    fun testKillSessionInvokesOnStop() = runTest {
        var stopped = false
        val vpnSession = ActiveSession(
            sessionId = "vpn_01",
            sessionType = SessionType.VpnTunnel("wg0"),
            startedAtEpochMs = System.currentTimeMillis(),
            onStop = { stopped = true }
        )

        registry.registerSession(vpnSession)
        assertEquals(1, registry.sessions.value.size)

        registry.killSession("vpn_01")
        org.junit.Assert.assertTrue(stopped)
        assertEquals(0, registry.sessions.value.size)
        assertNull(registry.getSession("vpn_01"))
    }
}
