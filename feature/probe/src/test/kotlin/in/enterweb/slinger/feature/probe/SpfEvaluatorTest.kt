package `in`.enterweb.slinger.feature.probe

import `in`.enterweb.slinger.feature.probe.engine.DnsEngine
import `in`.enterweb.slinger.feature.probe.engine.EmailDeliverabilityEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SpfEvaluatorTest {

    private lateinit var emailDeliverabilityEngine: EmailDeliverabilityEngine

    @Before
    fun setUp() {
        emailDeliverabilityEngine = EmailDeliverabilityEngine(DnsEngine())
    }

    @Test
    fun testSpfLookupCount() {
        val spfRecord = "v=spf1 include:_spf.google.com include:mailgun.org a mx ~all"
        val result = emailDeliverabilityEngine.auditSpf(spfRecord)

        assertEquals(4, result.lookupCount)
        assertTrue(result.isValidDepth)
    }

    @Test
    fun testSpfExceeding10Lookups() {
        val spfRecord = "v=spf1 include:a.com include:b.com include:c.com include:d.com include:e.com include:f.com include:g.com include:h.com include:i.com include:j.com include:k.com -all"
        val result = emailDeliverabilityEngine.auditSpf(spfRecord)

        assertEquals(11, result.lookupCount)
        org.junit.Assert.assertFalse(result.isValidDepth)
    }
}
