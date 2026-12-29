package `in`.enterweb.slinger.feature.pulse

import `in`.enterweb.slinger.feature.pulse.engine.ScannedHost
import `in`.enterweb.slinger.feature.pulse.engine.TopologyEngine
import `in`.enterweb.slinger.feature.pulse.engine.TopologyLayoutMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TopologyEngineTest {

    private lateinit var topologyEngine: TopologyEngine

    @Before
    fun setUp() {
        topologyEngine = TopologyEngine()
    }

    @Test
    fun testGenerateHierarchicalGraph() {
        val hosts = listOf(
            ScannedHost(ip = "192.168.1.1", openPorts = listOf(80, 443), protocols = listOf("HTTP"), latencyMs = 2, isGateway = true),
            ScannedHost(ip = "192.168.1.20", openPorts = listOf(22), protocols = listOf("SSH"), latencyMs = 4),
            ScannedHost(ip = "192.168.1.50", openPorts = emptyList(), protocols = listOf("ICMP"), latencyMs = 8)
        )

        val graph = topologyEngine.generateGraph(
            hosts = hosts,
            gatewayIp = "192.168.1.1",
            localIp = "192.168.1.50",
            layoutMode = TopologyLayoutMode.HIERARCHICAL
        )

        // Tier 0 WAN + Core Gateway + 2 other hosts = 4 nodes
        assertEquals(4, graph.nodes.size)
        // Links: WAN -> GW, GW -> H1, GW -> H2 = 3 links
        assertEquals(3, graph.links.size)

        val wanNode = graph.nodes.firstOrNull { it.isWanNode }
        assertNotNull(wanNode)

        val gwNode = graph.nodes.firstOrNull { it.isGateway }
        assertNotNull(gwNode)
        assertEquals("192.168.1.1", gwNode?.ip)
    }

    @Test
    fun testGenerateForceDirectedGraph() {
        val hosts = listOf(
            ScannedHost(ip = "10.0.0.1", openPorts = listOf(53), protocols = listOf("DNS"), latencyMs = 1, isGateway = true),
            ScannedHost(ip = "10.0.0.100", openPorts = emptyList(), protocols = listOf("ICMP"), latencyMs = 5)
        )

        val graph = topologyEngine.generateGraph(
            hosts = hosts,
            gatewayIp = "10.0.0.1",
            localIp = "10.0.0.100",
            layoutMode = TopologyLayoutMode.FORCE_DIRECTED
        )

        // This Device + Connected AP + 1 peer host = 3 nodes
        assertEquals(3, graph.nodes.size)
        // Links: This Device -> AP, AP -> Peer = 2 links
        assertEquals(2, graph.links.size)
        assertTrue(graph.nodes.any { it.isThisDevice })
        assertTrue(graph.nodes.any { it.isApNode })
    }
}
