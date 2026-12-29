package `in`.enterweb.slinger.feature.operate.tools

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.hilt.navigation.compose.hiltViewModel
import `in`.enterweb.slinger.core.designsystem.components.LocalNetworkPermissionBanner
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.feature.operate.OperateViewModel
import `in`.enterweb.slinger.feature.operate.engine.BatchHostTarget
import `in`.enterweb.slinger.feature.operate.engine.DiffLineType

@Composable
fun BatchAutomationScreen(
    modifier: Modifier = Modifier,
    viewModel: OperateViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    var hostTargetsInput by remember { mutableStateOf("") }
    var variablesInput by remember { mutableStateOf("vlan_id=100, vlan_name=GUEST_WIFI, description=Field Guest Access") }
    var templateInput by remember {
        mutableStateOf(
            "vlan {{ vlan_id }}\n" +
                " name {{ vlan_name }}\n" +
                "{% if description %}\n" +
                " description {{ description }}\n" +
                "{% endif %}\n" +
                "state active"
        )
    }

    val colors = LocalSlingerGlassColors.current

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.checkPermissionOnResume()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceGlass.copy(alpha = 0.3f))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "OPR-03: CONCURRENT SSH BATCH AUTOMATION",
                    color = colors.accentCyan,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "Jinja2 variable templates, Myers diffs & Biometric Write-Gate confirmation",
                    color = colors.textSecondary,
                    fontSize = 11.sp
                )
            }
            NocStatusBadge(
                status = if (uiState.batchResults.isNotEmpty()) NocStatus.HEALTHY else NocStatus.NEUTRAL,
                label = uiState.lastOperationStatus
            )
        }

        LocalNetworkPermissionBanner(
            status = uiState.permissionStatus,
            onRequestPermission = {
                permissionLauncher.launch(viewModel.getRequiredPermissions().toTypedArray())
            },
            onCheckPermissionOnResume = { viewModel.checkPermissionOnResume() }
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = hostTargetsInput,
            onValueChange = { hostTargetsInput = it },
            label = { Text("Target Hosts (comma-separated)", fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accentCyan,
                unfocusedBorderColor = colors.borderHairline
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = variablesInput,
            onValueChange = { variablesInput = it },
            label = { Text("Template Variables (key=value, comma-separated)", fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth(),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accentCyan,
                unfocusedBorderColor = colors.borderHairline
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = templateInput,
            onValueChange = { templateInput = it },
            label = { Text("Jinja Command Template", fontSize = 10.sp) },
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedBorderColor = colors.accentCyan,
                unfocusedBorderColor = colors.borderHairline
            )
        )

        Spacer(modifier = Modifier.height(8.dp))

        val parsedVars = remember(variablesInput) {
            variablesInput.split(",").mapNotNull {
                val parts = it.split("=", limit = 2)
                if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
            }.toMap()
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    viewModel.previewBatchDiff(
                        original = "vlan 1\n name default\nstate active",
                        template = templateInput,
                        vars = parsedVars
                    )
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentCyan)
            ) {
                Icon(Icons.Default.Code, contentDescription = null)
                Text("Preview Myers Diff", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }

            OutlinedButton(
                onClick = {
                    val hosts = hostTargetsInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    val targets = hosts.map { BatchHostTarget(host = it) }
                    viewModel.executeBatchPush(
                        targets = targets,
                        template = templateInput,
                        vars = parsedVars
                    )
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentEmerald)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Text("Biometric Push", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(colors.surfaceGlassElevated, RoundedCornerShape(8.dp))
                .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                .padding(12.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                val diff = uiState.batchDiff
                if (diff != null) {
                    Text(
                        text = "--- MYERS CONFIG DIFF (+${diff.addedCount} / -${diff.removedCount}) ---",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    diff.lines.forEach { line ->
                        val color = when (line.type) {
                            DiffLineType.ADDED -> colors.accentEmerald
                            DiffLineType.REMOVED -> colors.accentRed
                            DiffLineType.UNCHANGED -> colors.textSecondary
                        }
                        val prefix = when (line.type) {
                            DiffLineType.ADDED -> "+ "
                            DiffLineType.REMOVED -> "- "
                            DiffLineType.UNCHANGED -> "  "
                        }
                        Text(
                            text = "$prefix${line.text}",
                            color = color,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                } else {
                    Text(
                        text = "[*] Enter host targets and template to preview Myers diff or trigger biometric batch push.",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                if (uiState.batchResults.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "--- BATCH FAN-OUT RESULTS (${uiState.batchResults.size} HOSTS) ---",
                        color = colors.accentCyan,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    uiState.batchResults.forEach { res ->
                        Text(
                            text = "${res.host.padEnd(16)} : " + if (res.isSuccess) "PUSHED SUCCESS" else "FAILED (${res.errorMessage})",
                            color = if (res.isSuccess) colors.accentEmerald else colors.accentRed,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
