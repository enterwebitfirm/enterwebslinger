package `in`.enterweb.slinger.feature.pulse

import org.junit.Assert.assertEquals
import org.junit.Test

class MdnsParserTest {

    private fun mapCategory(serviceType: String): String {
        val lower = serviceType.lowercase()
        return when {
            lower.contains("matter") || lower.contains("meshcop") || lower.contains("thread") -> "Matter & Thread"
            lower.contains("ipp") || lower.contains("printer") -> "Printers (IPP)"
            lower.contains("smb") || lower.contains("ssh") || lower.contains("sftp") -> "File/SSH"
            lower.contains("http") || lower.contains("airplay") || lower.contains("googlecast") || lower.contains("rtsp") -> "Web/Media"
            else -> "Custom"
        }
    }

    @Test
    fun testCategoryMapping() {
        assertEquals("Matter & Thread", mapCategory("_matter._tcp"))
        assertEquals("Matter & Thread", mapCategory("_meshcop._udp"))
        assertEquals("Printers (IPP)", mapCategory("_ipp._tcp"))
        assertEquals("File/SSH", mapCategory("_ssh._tcp"))
        assertEquals("Web/Media", mapCategory("_googlecast._tcp"))
        assertEquals("Custom", mapCategory("_custom._udp"))
    }
}
