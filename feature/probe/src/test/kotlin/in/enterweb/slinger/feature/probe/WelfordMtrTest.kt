package `in`.enterweb.slinger.feature.probe

import `in`.enterweb.slinger.feature.probe.engine.MtrHopStats
import `in`.enterweb.slinger.feature.probe.engine.PingMtrEngine
import `in`.enterweb.slinger.feature.probe.engine.WelfordAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WelfordMtrTest {

    private lateinit var pingMtrEngine: PingMtrEngine

    @Before
    fun setUp() {
        pingMtrEngine = PingMtrEngine()
    }

    @Test
    fun testWelfordStatsWithLoss() {
        val samples = listOf(10f, 20f, 30f, -1f) // 1 lost packet
        val stats = pingMtrEngine.calculateWelfordStats(1, "10.0.10.1", samples)

        assertEquals(4, stats.sent)
        assertEquals(3, stats.received)
        assertEquals(25.0f, stats.lossPercent, 0.01f)
        assertEquals(20.0f, stats.avgMs, 0.01f)
        assertEquals(10.0f, stats.minMs, 0.01f)
        assertEquals(30.0f, stats.maxMs, 0.01f)
        assertEquals(30.0f, stats.lastMs, 0.01f)
    }

    @Test
    fun testWelfordAccumulatorJitter() {
        val acc = WelfordAccumulator()
        acc.update(10.0)
        acc.update(20.0) // delta = 10
        acc.update(15.0) // delta = 5

        assertEquals(3, acc.count)
        assertEquals(15.0, acc.mean, 0.01)
        assertTrue(acc.jitter > 0.0)
        assertTrue(acc.stdDev() > 0.0)
    }

    @Test
    fun testLossPropagationAnalysisRateLimiting() {
        // Intermediate hop 2 has 40% loss, but hops 3 and 4 (dest) have 0% loss -> Rate-limited (benign)
        val hops = listOf(
            MtrHopStats(1, "192.168.1.1", "gw.local", 10, 10, 0f, 1f, 2f, 3f, 0.5f),
            MtrHopStats(2, "10.0.0.1", "isp-hop1", 10, 6, 40f, 5f, 8f, 12f, 2f),
            MtrHopStats(3, "72.14.215.1", "backbone", 10, 10, 0f, 10f, 12f, 15f, 1f),
            MtrHopStats(4, "8.8.8.8", "dns.google", 10, 10, 0f, 11f, 13f, 16f, 1f, isDestination = true)
        )

        val analyzed = pingMtrEngine.analyzeLossPropagation(hops, destinationHop = 4)
        assertTrue(analyzed[1].isRateLimited)
        assertFalse(analyzed[1].isDownstreamLoss)
    }

    @Test
    fun testLossPropagationAnalysisTrueDownstreamLoss() {
        // Hop 2 has 30% loss, and destination also has 30% loss -> True downstream loss
        val hops = listOf(
            MtrHopStats(1, "192.168.1.1", "gw.local", 10, 10, 0f, 1f, 2f, 3f, 0.5f),
            MtrHopStats(2, "10.0.0.1", "isp-hop1", 10, 7, 30f, 5f, 8f, 12f, 2f),
            MtrHopStats(3, "8.8.8.8", "dns.google", 10, 7, 30f, 11f, 13f, 16f, 1f, isDestination = true)
        )

        val analyzed = pingMtrEngine.analyzeLossPropagation(hops, destinationHop = 3)
        assertFalse(analyzed[1].isRateLimited)
        assertTrue(analyzed[1].isDownstreamLoss)
        assertTrue(analyzed[2].isDownstreamLoss)
    }

    @Test
    fun testPingRegexParsing() {
        val destOutput = "64 bytes from 8.8.8.8: icmp_seq=1 ttl=118 time=14.2 ms"
        val match = PingMtrEngine.PING_LINE_REGEX.find(destOutput)
        assertNotNull(match)
        assertEquals("8.8.8.8", match!!.groupValues[2])
        assertEquals("1", match.groupValues[3])
        assertEquals("118", match.groupValues[4])
        assertEquals("14.2", match.groupValues[5])

        val timeExceededToybox = "From 172.16.0.1: icmp_seq=1 Time to live exceeded"
        val matchExceeded = PingMtrEngine.TOYBOX_TIME_EXCEEDED_REGEX.find(timeExceededToybox)
        assertNotNull(matchExceeded)
        assertEquals("172.16.0.1", matchExceeded!!.groupValues[1])
    }
}
