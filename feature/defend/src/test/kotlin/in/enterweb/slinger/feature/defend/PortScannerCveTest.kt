package `in`.enterweb.slinger.feature.defend

import `in`.enterweb.slinger.feature.defend.engine.PortScannerEngine
import `in`.enterweb.slinger.feature.defend.engine.ScanProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PortScannerCveTest {

    private lateinit var engine: PortScannerEngine

    @Before
    fun setup() {
        engine = PortScannerEngine()
    }

    @Test
    fun matchCvesForBanner_matchesOpenSshVulnerability() {
        val banner = "SSH-2.0-OpenSSH_8.9p1 Ubuntu-3ubuntu0.1"
        val matches = engine.matchCvesForBanner(banner)

        assertTrue(matches.isNotEmpty())
        val cve = matches.first()
        assertEquals("CVE-2023-38408", cve.cveId)
        assertEquals(9.8, cve.cvssScore, 0.01)
        assertEquals("CRITICAL", cve.severity)
    }

    @Test
    fun matchCvesForBanner_matchesApacheRce() {
        val banner = "Apache/2.4.49 (Unix) OpenSSL/1.1.1l"
        val matches = engine.matchCvesForBanner(banner)

        assertTrue(matches.any { it.cveId == "CVE-2021-42013" })
    }

    @Test
    fun matchCvesForBanner_returnsEmptyForUnknown() {
        val banner = "CustomServer/9.9.9"
        val matches = engine.matchCvesForBanner(banner)
        assertTrue(matches.isEmpty())
    }

    @Test
    fun scanProfiles_haveExpectedPortCoverage() {
        assertTrue("Common Enterprise profile must include LDAP (389) and Kerberos (88)",
            ScanProfile.COMMON_ENTERPRISE.ports.containsAll(listOf(88, 389, 636, 1812, 1813)))

        assertTrue("Web/DB/Infra profile must include DB & Kubernetes ports",
            ScanProfile.WEB_DB_INFRA.ports.containsAll(listOf(3306, 5432, 6379, 6443, 27017)))

        assertFalse("Custom profile has empty static ports list", ScanProfile.CUSTOM.ports.isNotEmpty())
    }
}
