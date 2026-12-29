package `in`.enterweb.slinger.core.data

import `in`.enterweb.slinger.core.data.export.ExportFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class SafReportExporterTest {

    @Test
    fun testExportFormatMimeTypesAndExtensions() {
        assertEquals("application/pdf", ExportFormat.PDF.mimeType)
        assertEquals("pdf", ExportFormat.PDF.extension)

        assertEquals("text/markdown", ExportFormat.MARKDOWN.mimeType)
        assertEquals("md", ExportFormat.MARKDOWN.extension)

        assertEquals("text/html", ExportFormat.HTML.mimeType)
        assertEquals("html", ExportFormat.HTML.extension)

        assertEquals("text/csv", ExportFormat.CSV.mimeType)
        assertEquals("csv", ExportFormat.CSV.extension)

        assertEquals("application/json", ExportFormat.JSON.mimeType)
        assertEquals("json", ExportFormat.JSON.extension)

        assertEquals("text/plain", ExportFormat.LDIF.mimeType)
        assertEquals("ldif", ExportFormat.LDIF.extension)

        assertEquals("application/vnd.tcpdump.pcap", ExportFormat.PCAP.mimeType)
        assertEquals("pcap", ExportFormat.PCAP.extension)
    }
}
