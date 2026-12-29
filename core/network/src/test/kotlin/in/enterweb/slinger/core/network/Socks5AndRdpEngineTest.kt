package `in`.enterweb.slinger.core.network

import `in`.enterweb.slinger.core.network.rdp.RdpClientEngine
import `in`.enterweb.slinger.core.network.rdp.RdpSessionConfig
import `in`.enterweb.slinger.core.network.ssh.Socks5ProxyServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock

class Socks5AndRdpEngineTest {

    @Test
    fun testRdpSessionConfigDefaults() {
        val config = RdpSessionConfig(
            host = "10.0.0.50",
            port = 3389,
            username = "Administrator",
            password = "SecretPassword123"
        )
        assertEquals("10.0.0.50", config.host)
        assertEquals(3389, config.port)
        assertEquals("Administrator", config.username)
        assertEquals(1280, config.width)
        assertEquals(720, config.height)
        assertTrue(config.enableNla)
    }

    @Test
    fun testRdpEngineFrameUpdateFlow() = runTest {
        val rdpEngine = RdpClientEngine()
        val config = RdpSessionConfig(host = "127.0.0.1", port = 65534)
        val update = rdpEngine.connectRdpSession(config).first()

        assertNotNull(update)
        assertEquals(1280, update.width)
        assertEquals(720, update.height)
        assertTrue(update.sessionStatus.isNotEmpty())
    }

    @Test
    fun testSocks5ProxyServerInitialization() {
        val mockSshClient = mock(net.schmizz.sshj.SSHClient::class.java)
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
        val server = Socks5ProxyServer(0, mockSshClient, scope)

        assertEquals(0, server.activeConnections)
        server.close()
    }
}
