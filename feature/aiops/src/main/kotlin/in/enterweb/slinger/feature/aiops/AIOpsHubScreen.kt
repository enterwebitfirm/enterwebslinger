package `in`.enterweb.slinger.feature.aiops

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.components.GlassCard
import `in`.enterweb.slinger.core.designsystem.components.NocStatus
import `in`.enterweb.slinger.core.designsystem.components.NocStatusBadge
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

data class AiOpsToolCard(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val toolId: String,
)

@Composable
fun AIOpsHubScreen(
    onToolSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSlingerGlassColors.current
    val tools = listOf(
        AiOpsToolCard("Autonomous ReAct Agent & Copilot", "Multi-tool diagnostic agent with Zero-Leakage PII Redaction", Icons.Default.Psychology, "aiops_copilot"),
        AiOpsToolCard("Multimodal OCR & Voice Rack Mode", "CameraX BSOD/LEDs/SFP scanner & hands-free voice HUD", Icons.Default.CameraAlt, "aiops_vision_voice"),
        AiOpsToolCard("Config Translator & Post-Mortem", "Cross-vendor CLI translator, blast-radius linter & PDF post-mortem", Icons.Default.Code, "aiops_translator"),
        AiOpsToolCard("Incident Case Notebook", "Pin diagnostic evidence, track P1–P4 incidents & export post-mortems", Icons.Default.Code, "aiops_notebook"),
        AiOpsToolCard("Offline Vendor CLI Cheat Sheets", "7 Platforms: Cisco, Junos, FortiOS, PAN-OS, RouterOS, Linux, PowerShell", Icons.Default.Terminal, "aiops_cheatsheets"),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "HUB 5: AIOPS (HYBRID EDGE + CLOUD AI ENGINEER)",
                    color = colors.accentCyan,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Autonomous ReAct Multi-Tool Agent & Zero-Leakage PII Proxy",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            NocStatusBadge(status = NocStatus.HEALTHY, label = "PII PROXY ACTIVE")
        }

        Spacer(modifier = Modifier.height(16.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(tools, key = { it.toolId }) { tool ->
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onToolSelected(tool.toolId) },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Icon(
                            imageVector = tool.icon,
                            contentDescription = null,
                            tint = colors.accentCyan,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        Text(
                            text = tool.title,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = tool.description,
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
