package `in`.enterweb.slinger.feature.aiops

import android.net.Uri
import `in`.enterweb.slinger.core.data.export.ExportFormat
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.feature.aiops.engine.DiagnosticToolRegistry
import `in`.enterweb.slinger.feature.aiops.engine.HealthAuditPostMortemEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HealthAuditPostMortemTest {

    private lateinit var diagnosticTools: DiagnosticToolRegistry
    private lateinit var postMortemEngine: HealthAuditPostMortemEngine

    private val fakeSafExporter = object : SafReportExporter {
        override suspend fun exportReport(
            destinationUri: Uri,
            format: ExportFormat,
            title: String,
            content: String
        ): Boolean = true
    }

    @Before
    fun setUp() {
        diagnosticTools = DiagnosticToolRegistry()
        postMortemEngine = HealthAuditPostMortemEngine(diagnosticTools, fakeSafExporter)
    }

    @Test
    fun testComprehensiveHealthAuditScoreComputation() = runBlocking {
        val report = postMortemEngine.runComprehensiveAudit("127.0.0.1")

        assertTrue(report.overallScore in 0..100)
        assertEquals(5, report.components.size)
        val totalWeight = report.components.sumOf { it.weightPercent }
        assertEquals(100, totalWeight)
        assertTrue(report.healthGrade.isNotEmpty())
    }

    @Test
    fun testUnmeasuredPillarHonestReporting() = runBlocking {
        val report = postMortemEngine.runComprehensiveAudit(
            gatewayIp = "127.0.0.1",
            runWifiProbe = false,
            runFirewallProbe = false
        )

        assertEquals(5, report.components.size)
        val unmeasured = report.components.filter { !it.isMeasured }
        assertEquals(2, unmeasured.size)
        assertTrue(unmeasured.all { it.telemetrySummary.contains("Not Yet Scanned") })
        // Normalized score is still calculated over measured weight
        assertTrue(report.overallScore in 0..100)
    }

    @Test
    fun testPostMortemIncidentReportGeneration() {
        val postMortem = postMortemEngine.generatePostMortem(
            title = "WAN Border Router OSPF Failure",
            affectedSystem = "RTR-BORDER-01",
            rootCause = "MTU mismatch on upstream transit circuit caused OSPF DBD exchange stalls.",
            downtimeMinutes = 35
        )

        assertTrue(postMortem.incidentId.startsWith("INC-"))
        assertEquals("WAN Border Router OSPF Failure", postMortem.title)
        assertEquals(35, postMortem.mttrMinutes)
        assertTrue(postMortem.markdownContent.contains("Executive Summary"))
        assertTrue(postMortem.markdownContent.contains("Technical Root-Cause Analysis"))
        assertTrue(postMortem.markdownContent.contains("Incident Timeline"))
        assertTrue(postMortem.markdownContent.contains("MTU mismatch"))
        assertTrue(postMortem.markdownContent.contains("Evidence Appendix"))
        assertTrue(postMortem.markdownContent.contains("Immediate Mitigations"))
        assertTrue(postMortem.markdownContent.contains("Long-Term Preventative Action Items"))
    }
}
