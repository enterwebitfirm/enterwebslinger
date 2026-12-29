package `in`.enterweb.slinger.core.network

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CompanionAgentClientTest {

    private lateinit var client: CompanionAgentClientImpl

    @Before
    fun setUp() {
        client = CompanionAgentClientImpl()
    }

    @Test
    fun testEndpointAndFingerprintConfiguration() {
        client.configureEndpoint("192.168.1.50", 9443, "AA:BB:CC:DD:EE:FF")

        val (host, port) = client.getTargetEndpoint()
        assertEquals("192.168.1.50", host)
        assertEquals(9443, port)
        assertEquals("AABBCCDDEEFF", client.getPinnedFingerprint())
    }

    @Test
    fun testExecuteTaskStreamingOutput() = runBlocking {
        val task = CompanionTask.Arping("10.0.10.1", count = 3)
        val outputs = client.executeTask(task).toList()

        assertTrue(outputs.isNotEmpty())
        assertTrue(outputs.any { it.line.contains("Initiating TLS handshake") })
        val lastOutput = outputs.last()
        assertTrue(lastOutput.isFinished)
    }

    @Test
    fun testExecuteAllTaskVariants() = runBlocking {
        val tasks = listOf(
            CompanionTask.Dhcp67Stage("eth0", "10.0.10.0/24"),
            CompanionTask.Tftp69Stage("/var/tftp"),
            CompanionTask.PromiscuousTcpdump("tcp port 80"),
            CompanionTask.RawNmapScan("10.0.10.254", "-sS -O"),
            CompanionTask.PassiveCdpLldp("eth0"),
            CompanionTask.AnsiblePlaybook("audit.yml", "hosts.ini")
        )

        for (t in tasks) {
            val list = client.executeTask(t).toList()
            assertTrue("Task ${t.javaClass.simpleName} produced output", list.isNotEmpty())
            assertTrue("Task ${t.javaClass.simpleName} completed", list.last().isFinished)
        }
    }
}
