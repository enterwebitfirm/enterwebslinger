package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.feature.aiops.engine.SyslogDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OnDeviceLlmSyslogTest {

    private lateinit var syslogDecoder: SyslogDecoder

    @Before
    fun setUp() {
        syslogDecoder = SyslogDecoder()
    }

    @Test
    fun testRfc5424SyslogDecoding() {
        val rawLog = "<134>1 2026-11-24T18:00:00Z core-sw01.corp.lan kernel 1234 ID47 - %LINK-3-UPDOWN: Interface GigabitEthernet0/1, changed state to down"
        val decoded = syslogDecoder.decode(rawLog)

        assertEquals("local0", decoded.facility)
        assertEquals("Informational", decoded.severity) // 134 % 8 = 6 -> Informational
        assertEquals("core-sw01.corp.lan", decoded.hostname)
        assertEquals("kernel", decoded.appName)
        assertTrue(decoded.identifiedRootCause.contains("Layer 1 / Layer 2 fault"))
        assertTrue(decoded.suggestedRemediation.contains("patch cable"))
    }

    @Test
    fun testOspfAdjacencyFailureSyslog() {
        val rawLog = "<133>Nov 24 18:12:00 rtr-border-01 ospf[451]: %OSPF-5-ADJCHANGE: Process 1, Nbr 10.0.10.2 on GigabitEthernet0/0 from FULL to DOWN, Neighbor Down: Dead timer expired"
        val decoded = syslogDecoder.decode(rawLog)

        assertTrue(decoded.message.contains("OSPF-5-ADJCHANGE"))
        assertTrue(decoded.identifiedRootCause.contains("OSPF Adjacency collapse"))
        assertTrue(decoded.suggestedRemediation.contains("MTU"))
    }

    @Test
    fun testLinuxOomKillerSyslog() {
        val rawLog = "<27>Nov 24 18:20:00 srv-app-02 kernel: Out of memory: Kill process 8912 (java) score 750 or sacrifice child"
        val decoded = syslogDecoder.decode(rawLog)

        assertTrue(decoded.identifiedRootCause.contains("OOM killer"))
        assertTrue(decoded.suggestedRemediation.contains("ps aux --sort=-%mem"))
    }
}
