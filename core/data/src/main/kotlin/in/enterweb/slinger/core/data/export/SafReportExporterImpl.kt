package `in`.enterweb.slinger.core.data.export

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SafReportExporterImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : SafReportExporter {

    private fun escapeHtml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    private fun sanitizeCsvCell(value: String): String {
        val trimmed = value.replace("\r", " ").replace("\n", " ")
        val neutralized = if (trimmed.isNotEmpty() && trimmed[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$trimmed"
        } else {
            trimmed
        }
        return "\"${neutralized.replace("\"", "\"\"")}\""
    }

    private fun sanitizeLdifSingleLine(value: String): String =
        value.replace("\r", " ").replace("\n", " ").trim()

    override suspend fun exportReport(
        destinationUri: Uri,
        format: ExportFormat,
        title: String,
        content: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val outputStream = context.contentResolver.openOutputStream(destinationUri) ?: return@withContext false
            outputStream.use { stream ->
                when (format) {
                    ExportFormat.PDF -> {
                        val pdfDoc = PdfDocument()
                        try {
                            val lines = content.lines()
                            val linesPerPage = 42
                            val totalPages = ((lines.size + linesPerPage - 1) / linesPerPage).coerceAtLeast(1)

                            val headerPaint = Paint().apply {
                                color = Color.rgb(17, 24, 34)
                            }
                            val titlePaint = Paint().apply {
                                color = Color.rgb(0, 229, 255)
                                textSize = 14f
                                isFakeBoldText = true
                            }
                            val textPaint = Paint().apply {
                                color = Color.rgb(30, 41, 59)
                                textSize = 10f
                                typeface = android.graphics.Typeface.MONOSPACE
                            }
                            val footerPaint = Paint().apply {
                                color = Color.rgb(100, 116, 139)
                                textSize = 9f
                                typeface = android.graphics.Typeface.MONOSPACE
                            }

                            for (pageIndex in 0 until totalPages) {
                                val pageInfo = PdfDocument.PageInfo.Builder(595, 842, pageIndex + 1).create()
                                val page = pdfDoc.startPage(pageInfo)
                                val canvas: Canvas = page.canvas

                                canvas.drawRect(0f, 0f, 595f, 50f, headerPaint)
                                canvas.drawText("ENTERWEB SLINGER — ${title.take(50)}", 24f, 32f, titlePaint)

                                var y = 80f
                                val startLine = pageIndex * linesPerPage
                                val endLine = (startLine + linesPerPage).coerceAtMost(lines.size)
                                for (lineIdx in startLine until endLine) {
                                    val line = lines[lineIdx]
                                    val safeLine = if (line.length > 88) line.take(85) + "..." else line
                                    canvas.drawText(safeLine, 24f, y, textPaint)
                                    y += 17f
                                }

                                canvas.drawText(
                                    "Page ${pageIndex + 1} of $totalPages | Enterweb Slinger NOC Platform",
                                    24f,
                                    822f,
                                    footerPaint
                                )
                                pdfDoc.finishPage(page)
                            }

                            pdfDoc.writeTo(stream)
                        } finally {
                            pdfDoc.close()
                        }
                    }
                    ExportFormat.MARKDOWN -> {
                        val mdText = buildString {
                            appendLine("# ENTERWEB SLINGER REPORT")
                            appendLine("## ${sanitizeLdifSingleLine(title)}")
                            appendLine()
                            appendLine("```")
                            appendLine(content)
                            appendLine("```")
                            appendLine()
                            appendLine("> Generated by Enterweb Slinger Android NOC Platform (API 34-37)")
                        }
                        stream.write(mdText.toByteArray(Charsets.UTF_8))
                    }
                    ExportFormat.HTML -> {
                        val safeTitle = escapeHtml(title)
                        val safeContent = escapeHtml(content)
                        val htmlText = buildString {
                            appendLine("<!DOCTYPE html><html><head><meta charset=\"UTF-8\">")
                            appendLine("<title>$safeTitle - Enterweb Slinger</title>")
                            appendLine("<style>")
                            appendLine("body { background: #0B0F14; color: #F8FAFC; font-family: monospace; padding: 24px; }")
                            appendLine("h1 { color: #00E5FF; font-size: 18px; border-bottom: 1px solid #273449; padding-bottom: 8px; }")
                            appendLine("pre { background: #111822; border: 1px solid #273449; padding: 16px; border-radius: 6px; overflow-x: auto; color: #94A3B8; }")
                            appendLine("</style></head><body>")
                            appendLine("<h1>$safeTitle</h1>")
                            appendLine("<pre>$safeContent</pre>")
                            appendLine("</body></html>")
                        }
                        stream.write(htmlText.toByteArray(Charsets.UTF_8))
                    }
                    ExportFormat.CSV -> {
                        val csvText = buildString {
                            appendLine("Timestamp,Title,Entry")
                            val epoch = System.currentTimeMillis()
                            val safeTitle = sanitizeCsvCell(title)
                            content.lines().forEach { line ->
                                if (line.isNotBlank()) {
                                    appendLine("$epoch,$safeTitle,${sanitizeCsvCell(line)}")
                                }
                            }
                        }
                        stream.write(csvText.toByteArray(Charsets.UTF_8))
                    }
                    ExportFormat.JSON -> {
                        val entries = JsonArray(
                            content.lines().filter { it.isNotBlank() }.map { JsonPrimitive(it) }
                        )
                        val jsonObj = buildJsonObject {
                            put("reportTitle", title)
                            put("generatedEpochMs", System.currentTimeMillis())
                            put("entries", entries)
                        }
                        stream.write(jsonObj.toString().toByteArray(Charsets.UTF_8))
                    }
                    ExportFormat.LDIF -> {
                        val safeTitle = sanitizeLdifSingleLine(title)
                        val safeDesc = sanitizeLdifSingleLine(content)
                        val ldifText = buildString {
                            appendLine("version: 1")
                            appendLine("dn: cn=$safeTitle,ou=reports,dc=enterweb,dc=in")
                            appendLine("objectClass: top")
                            appendLine("objectClass: slingerReport")
                            appendLine("cn: $safeTitle")
                            appendLine("description: $safeDesc")
                        }
                        stream.write(ldifText.toByteArray(Charsets.UTF_8))
                    }
                    ExportFormat.PCAP -> {
                        // Refuse to fabricate a fake Ethernet PCAP frame from plain text report content
                        return@withContext false
                    }
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}
