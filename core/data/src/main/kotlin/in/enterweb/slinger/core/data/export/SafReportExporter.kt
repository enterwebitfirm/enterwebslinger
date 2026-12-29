package `in`.enterweb.slinger.core.data.export

import android.net.Uri

enum class ExportFormat(val mimeType: String, val extension: String) {
    PDF("application/pdf", "pdf"),
    MARKDOWN("text/markdown", "md"),
    HTML("text/html", "html"),
    CSV("text/csv", "csv"),
    JSON("application/json", "json"),
    LDIF("text/plain", "ldif"),
    PCAP("application/vnd.tcpdump.pcap", "pcap")
}

interface SafReportExporter {
    suspend fun exportReport(
        destinationUri: Uri,
        format: ExportFormat,
        title: String,
        content: String
    ): Boolean
}
