package `in`.enterweb.slinger.core.designsystem.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class UniversalExportFormat(val mimeType: String, val extension: String) {
    PDF("application/pdf", "pdf"),
    MARKDOWN("text/markdown", "md"),
    HTML("text/html", "html"),
    CSV("text/csv", "csv"),
    JSON("application/json", "json"),
    LDIF("text/plain", "ldif"),
    PCAP("application/vnd.tcpdump.pcap", "pcap")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalReportExporterSheet(
    defaultFileName: String = "diagnostics",
    initialTitle: String = "Diagnostic Incident Report",
    reportTitle: String = initialTitle,
    reportContent: String = "",
    onExportFormatSelected: (UniversalExportFormat) -> Unit = {},
    onDocumentCreated: ((Uri, UniversalExportFormat) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    var titleState by remember { mutableStateOf(if (reportTitle != initialTitle) reportTitle else initialTitle) }
    var pendingFormat by remember { mutableStateOf<UniversalExportFormat?>(null) }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(pendingFormat?.mimeType ?: "*/*")
    ) { uri: Uri? ->
        val format = pendingFormat
        if (uri != null && format != null) {
            onDocumentCreated?.invoke(uri, format)
        }
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = colors.accentCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "UNIVERSAL REPORT EXPORTER",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = titleState,
                onValueChange = { titleState = it },
                label = { Text("Report Title") },
                leadingIcon = {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = null,
                        tint = colors.accentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentCyan,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )

            Spacer(modifier = Modifier.height(8.dp))
            val timestamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            val cleanName = titleState.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { defaultFileName }
            Text(
                text = "File: enterweb-slinger-$cleanName-$timestamp.<ext>",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "SELECT EXPORT FORMAT (SAF):",
                color = colors.accentCyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(UniversalExportFormat.entries.toTypedArray()) { format ->
                    val filename = "enterweb-slinger-$cleanName-$timestamp.${format.extension}"
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                            .clickable {
                                pendingFormat = format
                                onExportFormatSelected(format)
                                createDocLauncher.launch(filename)
                            }
                            .padding(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = colors.accentCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${format.name} (.${format.extension.uppercase()})",
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                    Text(
                                        text = format.mimeType,
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            NocStatusBadge(
                                status = NocStatus.HEALTHY,
                                label = ".${format.extension.uppercase()}"
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun ReportExportSheet(
    defaultFileName: String = "diagnostics",
    initialTitle: String = "Diagnostic Incident Report",
    onExportFormatSelected: (UniversalExportFormat) -> Unit = {},
    onDocumentCreated: ((Uri, UniversalExportFormat) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    UniversalReportExporterSheet(
        defaultFileName = defaultFileName,
        initialTitle = initialTitle,
        onExportFormatSelected = onExportFormatSelected,
        onDocumentCreated = onDocumentCreated,
        onDismiss = onDismiss
    )
}
