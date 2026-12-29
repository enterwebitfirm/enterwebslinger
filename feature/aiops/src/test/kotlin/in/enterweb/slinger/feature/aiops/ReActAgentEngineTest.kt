import `in`.enterweb.slinger.core.security.PiiRedactionProxyImpl
import `in`.enterweb.slinger.core.security.WriteGateControllerImpl
import `in`.enterweb.slinger.feature.aiops.engine.DiagnosticToolRegistry
import `in`.enterweb.slinger.feature.aiops.engine.OnDeviceEngineStatus
import `in`.enterweb.slinger.feature.aiops.engine.OnDeviceLlmEngine
import `in`.enterweb.slinger.feature.aiops.engine.ReActAgentEngine
import `in`.enterweb.slinger.feature.aiops.engine.SyslogDecoder
import `in`.enterweb.slinger.feature.aiops.engine.WriteGatePolicyInterceptor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class ReActAgentEngineTest {

    private lateinit var reActEngine: ReActAgentEngine
    private lateinit var writeGateController: WriteGateControllerImpl

    @Before
    fun setUp() {
        val piiProxy = PiiRedactionProxyImpl()
        val diagnosticTools = DiagnosticToolRegistry()
        writeGateController = WriteGateControllerImpl()
        val writeGateInterceptor = WriteGatePolicyInterceptor(writeGateController)

        val fakeOnDeviceEngine = object : OnDeviceLlmEngine(
            context = object : android.content.ContextWrapper(null) {
                override fun getFilesDir(): File = File(System.getProperty("java.io.tmpdir") ?: ".")
            },
            syslogDecoder = SyslogDecoder()
        ) {
            override fun checkStatus(): OnDeviceEngineStatus = OnDeviceEngineStatus(
                isNanoAvailable = false,
                isLiteRtAvailable = false,
                activeEngineName = "Test Engine",
                modelPath = null,
                statusMessage = "Test Mode Active"
            )
        }

        reActEngine = ReActAgentEngine(
            piiRedactionProxy = piiProxy,
            diagnosticTools = diagnosticTools,
            writeGateInterceptor = writeGateInterceptor,
            onDeviceLlmEngine = fakeOnDeviceEngine
        )
    }

    @Test
    fun testDiagnosticLoopWithPiiRedaction() = runBlocking {
        val prompt = "Diagnose reachability to private gateway 10.0.10.1 and DNS cloudflare.com with MAC 00:1A:2B:3C:4D:5E"
        val result = reActEngine.executeDiagnosticLoop(prompt)

        assertFalse(result.isWriteGateEngaged)
        assertTrue(result.redactedPrompt.contains("[LAN_IP_1]"))
        assertTrue(result.redactedPrompt.contains("[MAC_1]"))
        assertEquals("10.0.10.1", result.replacementsMap["[LAN_IP_1]"])
        assertEquals("00:1A:2B:3C:4D:5E", result.replacementsMap["[MAC_1]"])
        assertTrue(result.steps.isNotEmpty())
        assertTrue(result.finalVerdict.startsWith("VERDICT:"))
    }

    @Test
    fun testWriteGateSuspensionOnStateMutatingCommand() = runBlocking {
        val stateMutatingPrompt = "Reboot switch-01 and reset password for administrator"
        val result = reActEngine.executeDiagnosticLoop(stateMutatingPrompt)

        assertTrue(result.isWriteGateEngaged)
        assertTrue(result.finalVerdict.contains("WRITE-GATE HALT"))
        assertTrue(result.steps.first().observation.contains("SUSPENDED"))
    }

    @Test
    fun testMaxIterationGuardEnforced() = runBlocking {
        val complexPrompt = "Perform comprehensive multi-tier systemic diagnosis across all adapters and protocols"
        val result = reActEngine.executeDiagnosticLoop(complexPrompt)

        assertTrue(result.steps.size <= ReActAgentEngine.MAX_REACT_ITERATIONS)
        assertTrue(result.steps.isNotEmpty())
    }
}
