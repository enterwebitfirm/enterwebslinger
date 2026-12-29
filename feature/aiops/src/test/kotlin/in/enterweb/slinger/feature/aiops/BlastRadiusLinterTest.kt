package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.feature.aiops.engine.ConfigTranslatorEngine
import `in`.enterweb.slinger.feature.aiops.engine.NetworkVendor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BlastRadiusLinterTest {

    private lateinit var configTranslatorEngine: ConfigTranslatorEngine

    @Before
    fun setUp() {
        configTranslatorEngine = ConfigTranslatorEngine()
    }

    @Test
    fun testPermissiveRuleDetection() {
        val riskyConfig = "access-list 101 permit ip any any"
        val report = configTranslatorEngine.lintConfig(riskyConfig)

        assertEquals(85, report.riskScorePercent)
        assertTrue(report.issues.any { it.severity == "HIGH" })
        assertTrue(report.issues.any { it.description.contains("any any") })
    }

    @Test
    fun testShadowedRuleDetection() {
        val shadowedConfig = """
            access-list 101 permit ip any any
            access-list 101 permit tcp 10.0.10.0 0.0.0.255 host 10.0.10.5 eq 443
        """.trimIndent()
        val report = configTranslatorEngine.lintConfig(shadowedConfig)

        assertTrue(report.issues.any { it.severity == "CRITICAL" && it.description.contains("Shadowed") })
        assertTrue(report.riskScorePercent >= 70)
    }

    @Test
    fun testInsecureCleartextProtocols() {
        val insecureConfig = """
            line vty 0 4
             transport input telnet
            snmp-server community public RO
        """.trimIndent()
        val report = configTranslatorEngine.lintConfig(insecureConfig)

        assertTrue(report.issues.any { it.description.contains("Insecure cleartext management") })
    }

    @Test
    fun testSubnetIpCollisionDetection() {
        val collisionConfig = """
            interface GigabitEthernet0/1
             ip address 192.168.1.1 255.255.255.0
            interface GigabitEthernet0/2
             ip address 192.168.1.1 255.255.255.0
        """.trimIndent()
        val report = configTranslatorEngine.lintConfig(collisionConfig)

        assertTrue(report.issues.any { it.description.contains("collision") })
    }

    @Test
    fun testTimedRollbackGenerationAcrossVendors() {
        val ciscoRollback = configTranslatorEngine.generateRollbackScript(NetworkVendor.CISCO_IOS)
        assertTrue(ciscoRollback.contains("reload in 10"))

        val junosRollback = configTranslatorEngine.generateRollbackScript(NetworkVendor.JUNIPER_JUNOS)
        assertTrue(junosRollback.contains("commit confirmed 5"))

        val fortiosRollback = configTranslatorEngine.generateRollbackScript(NetworkVendor.FORTINET_FORTIOS)
        assertTrue(fortiosRollback.contains("execute rollback"))

        val mikrotikRollback = configTranslatorEngine.generateRollbackScript(NetworkVendor.MIKROTIK_ROUTEROS)
        assertTrue(mikrotikRollback.contains("/system safe-mode"))
    }
}
