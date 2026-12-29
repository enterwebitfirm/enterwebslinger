package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.core.security.WriteGateControllerImpl
import `in`.enterweb.slinger.feature.aiops.engine.WriteGatePolicyInterceptor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VoiceCommandParserTest {

    private lateinit var interceptor: WriteGatePolicyInterceptor

    @Before
    fun setUp() {
        val controller = WriteGateControllerImpl()
        interceptor = WriteGatePolicyInterceptor(controller)
    }

    @Test
    fun testReadOnlyDiagnosticCommandsAllowed() {
        assertFalse(interceptor.isStateMutating("ping 10.0.10.1"))
        assertFalse(interceptor.isStateMutating("check dns cloudflare.com"))
        assertFalse(interceptor.isStateMutating("sweep local subnet"))
        assertFalse(interceptor.isStateMutating("show network interfaces"))
        assertFalse(interceptor.isStateMutating("system rack health status"))
    }

    @Test
    fun testStateMutatingVoiceCommandsIntercepted() {
        assertTrue(interceptor.isStateMutating("reboot core switch 01"))
        assertTrue(interceptor.isStateMutating("reset password for user administrator"))
        assertTrue(interceptor.isStateMutating("shutdown interface GigabitEthernet0/1"))
        assertTrue(interceptor.isStateMutating("send radius coa disconnect-message"))
        assertTrue(interceptor.isStateMutating("execute ansible-playbook site.yml"))
    }
}
