package `in`.enterweb.slinger.feature.aiops.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.data.local.IncidentCaseEntity
import `in`.enterweb.slinger.core.data.local.IncidentEvidenceEntity
import `in`.enterweb.slinger.core.data.repository.IncidentCaseRepository
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun IncidentCaseNotebookScreen(
    incidentRepository: IncidentCaseRepository,
    modifier: Modifier = Modifier,
    onNavigateToCopilotChat: ((query: String) -> Unit)? = null
) {
    val colors = LocalSlingerGlassColors.current
    val coroutineScope = rememberCoroutineScope()
    var cases by remember { mutableStateOf<List<IncidentCaseEntity>>(emptyList()) }
    var selectedCase by remember { mutableStateOf<IncidentCaseEntity?>(null) }
    var pinnedEvidence by remember { mutableStateOf<List<IncidentEvidenceEntity>>(emptyList()) }
    var newCaseTitle by remember { mutableStateOf("") }
    var generatedPostMortem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        incidentRepository.getAllCasesFlow().collect { list ->
            cases = list
            if (selectedCase == null && list.isNotEmpty()) {
                selectedCase = list.first()
            }
        }
    }

    LaunchedEffect(selectedCase?.id) {
        val id = selectedCase?.id
        if (id != null) {
            incidentRepository.getEvidenceForCaseFlow(id).collect { evList ->
                pinnedEvidence = evList
            }
        } else {
            pinnedEvidence = emptyList()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "INCIDENT CASE NOTEBOOK & POST-MORTEM GENERATOR",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Pin Diagnostic Evidence, Track Incidents & Troubleshoot in AIOps Chat",
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            NocStatusBadge(
                status = if (cases.any { it.status == "OPEN" }) NocStatus.WARNING else NocStatus.HEALTHY,
                label = "${cases.count { it.status == "OPEN" }} OPEN INCIDENTS"
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Create New Case Row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newCaseTitle,
                onValueChange = { newCaseTitle = it },
                label = { Text("New Incident Case Title", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.accentCyan,
                    unfocusedBorderColor = colors.borderHairline
                )
            )

            OutlinedButton(
                onClick = {
                    if (newCaseTitle.isNotBlank()) {
                        coroutineScope.launch(Dispatchers.IO) {
                            val c = incidentRepository.createCase(newCaseTitle)
                            selectedCase = c
                            newCaseTitle = ""
                        }
                    }
                },
                modifier = Modifier.align(Alignment.CenterVertically),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Case", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Cases & Evidence Viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (cases.isEmpty()) {
                    Text(
                        text = "No incident cases created yet. Create a case above and pin evidence from Ping, LAN Scan, or PCAP tools.",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                } else {
                    Text(
                        text = "Active Incident Cases",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(0.35f)) {
                        items(cases) { c ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    selectedCase = c
                                    generatedPostMortem = null
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(8.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(c.title, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text("ID: ${c.id}  |  Severity: ${c.severity}  |  Created: ${java.util.Date(c.createdAt)}", color = colors.textSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                    }
                                    NocStatusBadge(
                                        status = if (c.status == "OPEN") NocStatus.WARNING else NocStatus.HEALTHY,
                                        label = c.status
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    selectedCase?.let { activeCase ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Case Details: ${activeCase.title} (${pinnedEvidence.size} Pinned)",
                                color = colors.accentCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                // 1-Tap Troubleshoot in AIOps Chat
                                OutlinedButton(
                                    onClick = {
                                        val evidenceSummary = pinnedEvidence.joinToString("\n---\n") {
                                            "[${it.sourceTool}] ${it.title}\n${it.structuredJsonOrText}"
                                        }
                                        val prompt = "Troubleshoot Incident Case '${activeCase.title}' (ID: ${activeCase.id}).\n\nPinned Evidence:\n${if (evidenceSummary.isNotBlank()) evidenceSummary else "No pinned snapshots yet."}\n\nPlease perform automated root-cause analysis."
                                        onNavigateToCopilotChat?.invoke(prompt)
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Troubleshoot in AIOps Chat", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }

                                OutlinedButton(
                                    onClick = {
                                        coroutineScope.launch(Dispatchers.IO) {
                                            generatedPostMortem = incidentRepository.generatePostMortem(activeCase.id)
                                        }
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
                                ) {
                                    Icon(Icons.Default.Description, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("AIOps Post-Mortem", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(0.65f)
                                .background(colors.surfaceGlass, RoundedCornerShape(6.dp))
                                .padding(8.dp)
                        ) {
                            Column(modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                                if (generatedPostMortem != null) {
                                    Text(
                                        text = generatedPostMortem ?: "",
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                } else if (pinnedEvidence.isNotEmpty()) {
                                    Text(
                                        text = "PINNED EVIDENCE SNAPSHOTS:",
                                        color = colors.accentCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    pinnedEvidence.forEachIndexed { i, ev ->
                                        Text(
                                            text = "${i + 1}. [${ev.sourceTool}] ${ev.title}",
                                            color = colors.textPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = ev.structuredJsonOrText,
                                            color = colors.textSecondary,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(bottom = 6.dp)
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "No pinned evidence recorded for this case.\nUse the 'Troubleshoot in AIOps Chat' or 'AIOps Post-Mortem' buttons above.",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
