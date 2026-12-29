package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.core.sessions.model.NetworkEntity
import `in`.enterweb.slinger.feature.aiops.engine.MultimodalVisionVoiceEngine
import `in`.enterweb.slinger.feature.aiops.engine.OcrCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MultimodalOcrParserTest {

    private lateinit var engine: MultimodalVisionVoiceEngine

    @Before
    fun setUp() {
        engine = MultimodalVisionVoiceEngine()
    }

    @Test
    fun testWindowsBsodParser() {
        val bsodText = """
            A problem has been detected and Windows has been shut down to prevent damage to your computer.
            STOP CODE: SYSTEM_SERVICE_EXCEPTION (0x0000003B)
            What failed: nvlddmkm.sys
            Technical information:
            *** STOP: 0x0000003B (0x00000000C0000005, 0xFFFFF8012A34B120, 0xFFFFD00021A56890, 0x0000000000000000)
        """.trimIndent()

        val report = engine.parseOcrText(bsodText)

        assertEquals(OcrCategory.WINDOWS_BSOD, report.category)
        assertTrue(report.headline.contains("Blue Screen of Death"))
        assertEquals("SYSTEM_SERVICE_EXCEPTION", report.primaryCodeOrId)
        assertEquals("nvlddmkm.sys", report.technicalDetails["Offending Driver"])
        assertTrue(report.recommendedActions.any { it.contains("WinDbg") })
    }

    @Test
    fun testLinuxKernelPanicParser() {
        val panicText = """
            Kernel panic - not syncing: Fatal exception in interrupt
            Linux version 5.15.0-89-generic (buildd@lcy02-amd64-046)
            CPU: 3 PID: 0 Comm: swapper/3 Tainted: P           OE     5.15.0-89-generic
            Hardware name: Supermicro SYS-5019P-MT/X11SPM-TPF, BIOS 3.4 03/09/2021
            RIP: 0010:e1000e_poll+0x140/0x290 [e1000e]
            Call Trace:
             <IRQ>
             __napi_poll+0x33/0x180
             net_rx_action+0x126/0x280
        """.trimIndent()

        val report = engine.parseOcrText(panicText)

        assertEquals(OcrCategory.LINUX_KERNEL_PANIC, report.category)
        assertTrue(report.technicalDetails["Kernel Version"]?.contains("5.15") == true)
        assertTrue(report.technicalDetails["Tainted Flags"]?.contains("P") == true)
        assertTrue(report.recommendedActions.isNotEmpty())
    }

    @Test
    fun testSwitchPortLedsParser() {
        val ledText = "Switch Port 14 LED Amber Solid link negotiated at 10/100 speed"
        val report = engine.parseOcrText(ledText)

        assertEquals(OcrCategory.SWITCH_PORT_LEDS, report.category)
        assertEquals("Amber", report.technicalDetails["LED Color"])
        assertEquals("Solid", report.technicalDetails["Blink Pattern"])
        assertTrue(report.technicalDetails["Negotiated Speed"]?.contains("10/100") == true)
    }

    @Test
    fun testSfpTransceiverStickerParser() {
        val sfpText = "CISCO SFP-10G-SR 10GBASE-SR 850nm 300m DOM Optical Transceiver SN: FNS1824009A"
        val report = engine.parseOcrText(sfpText)

        assertEquals(OcrCategory.SFP_DOM_TRANSCEIVER, report.category)
        assertEquals("SFP-10G-SR", report.primaryCodeOrId)
        assertEquals("850 nm", report.technicalDetails["Nominal Wavelength"])
        assertEquals("300 m", report.technicalDetails["Max Distance"])
        assertTrue(report.technicalDetails["TX Optical Power Budget"]?.contains("-7.3 dBm") == true)
        assertEquals("probe_optical_fiber", report.opticalToolkitTarget)
    }

    @Test
    fun testRackAssetMacLabelParser() {
        val stickerText = """
            Switch Host: SW-DIST-RACK04
            MAC: 00:1A:2B:3C:4D:5E
            IP: 10.0.10.254
            S/N: FOC22340098
        """.trimIndent()

        val report = engine.parseOcrText(stickerText)

        assertEquals(OcrCategory.RACK_ASSET_MAC_LABEL, report.category)
        assertTrue(report.extractedEntities.any { it is NetworkEntity.MacAddress && it.rawValue == "00:1A:2B:3C:4D:5E" })
        assertTrue(report.extractedEntities.any { it is NetworkEntity.Ipv4 && it.rawValue == "10.0.10.254" })
        assertEquals("00:1A:2B:3C:4D:5E", report.primaryCodeOrId)
    }

    @Test
    fun testFloorplanWallExtractionParser() {
        val blueprintText = "Floorplan Level 2 Data Center. Scale 1:100. Core walls: Reinforced Concrete. Partitions: Glass."
        val report = engine.parseOcrText(blueprintText)

        assertEquals(OcrCategory.FLOORPLAN_WALL_EXTRACTION, report.category)
        assertTrue(report.technicalDetails["Architectural Scale"]?.contains("1:100") == true)
        assertTrue(report.technicalDetails["Detected Wall Materials"]?.contains("Concrete") == true)
        assertTrue(report.technicalDetails["Estimated RF Attenuation (5GHz)"]?.contains("12 dB") == true)
    }
}
