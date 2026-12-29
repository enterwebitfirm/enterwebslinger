package `in`.enterweb.slinger.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.data.runbook.RunbookExecutor
import `in`.enterweb.slinger.core.data.runbook.RunbookReport
import `in`.enterweb.slinger.core.data.runbook.RunbookStepResult
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import kotlinx.coroutines.launch

data class RunbookStep(
    val stepIndex: Int,
    val toolName: String,
    val description: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunbookBuilderSheet(
    runbookExecutor: RunbookExecutor,
    runbookTitle: String = "BRANCH OUTAGE AUTOMATED TRIAGE",
    onExportReport: (RunbookReport) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current
    var steps by remember {
        mutableStateOf(
            listOf(
                RunbookStep(1, "LAN Subnet Scanner", "Sweep local subnet for host availability"),
                RunbookStep(2, "Default Gateway Verification", "Ping & HTTP check active default gateway"),
                RunbookStep(3, "Continuous WinMTR Path Trace", "Trace route to 8.8.8.8 to pinpoint ISP loss"),
                RunbookStep(4, "Core DNSsec Resolution", "Resolve recursive DNS and verify DNSSEC anchors")
            )
        )
    }

    var isExecuting by remember { mutableStateOf(false) }
    var executionReport by remember { mutableStateOf<RunbookReport?>(null) }
    var stepProgress by remember { mutableStateOf<Map<Int, Pair<String, RunbookStepResult?>>>(emptyMap()) }
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(imageVector = Icons.Default.Psychology, contentDescription = null, tint = colors.accentCyan)
                Text(
                    text = "VISUAL RUNBOOK & MACRO ENGINE",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = runbookTitle,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (executionReport != null) {
                    NocStatusBadge(
                        status = if (executionReport?.overallStatus == "HEALTHY") NocStatus.HEALTHY else NocStatus.WARNING,
                        label = executionReport?.overallStatus ?: "DONE"
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn {
                itemsIndexed(steps) { index, step ->
                    val progressInfo = stepProgress[index]
                    val stepStatus = progressInfo?.first ?: if (executionReport != null) "PASSED" else "PENDING"
                    val stepResult = progressInfo?.second ?: executionReport?.stepResults?.getOrNull(index)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "STEP ${index + 1}: ",
                                    color = colors.accentCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = step.toolName, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(text = step.description, color = colors.textSecondary, fontSize = 11.sp)
                                }

                                // Step status indicator
                                when (stepStatus) {
                                    "RUNNING" -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(
                                                color = colors.accentCyan,
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("RUNNING", color = colors.accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                    "PASSED", "SUCCESS" -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.accentEmerald, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("PASSED", color = colors.accentEmerald, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                    "FAILED", "WARNING" -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Warning, contentDescription = null, tint = colors.accentAmber, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("FAILED", color = colors.accentAmber, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                    else -> {
                                        Text("PENDING", color = colors.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                    }
                                }

                                if (!isExecuting && executionReport == null) {
                                    if (index > 0) {
                                        IconButton(
                                            onClick = {
                                                val mutable = steps.toMutableList()
                                                val prev = mutable[index - 1]
                                                mutable[index - 1] = step
                                                mutable[index] = prev
                                                steps = mutable
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(imageVector = Icons.Default.ArrowUpward, contentDescription = "Move Up", tint = colors.textSecondary)
                                        }
                                    }
                                    if (index < steps.size - 1) {
                                        IconButton(
                                            onClick = {
                                                val mutable = steps.toMutableList()
                                                val next = mutable[index + 1]
                                                mutable[index + 1] = step
                                                mutable[index] = next
                                                steps = mutable
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(imageVector = Icons.Default.ArrowDownward, contentDescription = "Move Down", tint = colors.textSecondary)
                                        }
                                    }
                                }
                            }

                            if (stepResult != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (stepResult.status == "SUCCESS") Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (stepResult.status == "SUCCESS") colors.accentEmerald else colors.accentAmber,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = " ${stepResult.outputSummary}${stepResult.latencyMs?.let { " (${it}ms)" } ?: ""}",
                                        color = if (stepResult.status == "SUCCESS") colors.accentEmerald else colors.accentAmber,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isExecuting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = colors.accentCyan, modifier = Modifier.size(20.dp))
                    Text(
                        text = " EXECUTING DIAGNOSTIC DAG STEPS...",
                        color = colors.accentCyan,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            } else if (executionReport == null) {
                Button(
                    onClick = {
                        isExecuting = true
                        stepProgress = steps.indices.associateWith { "PENDING" to (null as RunbookStepResult?) }
                        scope.launch {
                            val report = runbookExecutor.executeRunbook(
                                title = runbookTitle,
                                steps = steps.map { Pair(it.toolName, it.description) },
                                onStepUpdate = { idx, running, result ->
                                    val currentMap = stepProgress.toMutableMap()
                                    if (running) {
                                        currentMap[idx] = "RUNNING" to null
                                    } else if (result != null) {
                                        val statusLabel = if (result.status == "SUCCESS") "PASSED" else "FAILED"
                                        currentMap[idx] = statusLabel to result
                                    }
                                    stepProgress = currentMap
                                }
                            )
                            executionReport = report
                            isExecuting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentEmerald,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "EXECUTE DIAGNOSTIC MACRO RUNBOOK", fontWeight = FontWeight.Bold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            executionReport = null
                            stepProgress = emptyMap()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = "Re-run", tint = colors.accentCyan)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("RE-RUN", color = colors.accentCyan, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            executionReport?.let { onExportReport(it) }
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentCyan,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier.weight(2f),
                    ) {
                        Icon(imageVector = Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "EXPORT REPORT", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
