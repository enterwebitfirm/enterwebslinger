package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.CompatibleTool
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntityActionSheet(
    entity: NetworkEntity,
    compatibleTools: List<CompatibleTool>,
    onSelectTool: (CompatibleTool) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSlingerGlassColors.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceGlassElevated,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "CONTEXTUAL TOOL CHAINING",
                color = colors.accentCyan,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "TARGET: ",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = entity.rawValue,
                    color = colors.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "COMPATIBLE NOC TOOLS (${compatibleTools.size})",
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn {
                items(compatibleTools) { tool ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .background(colors.surfaceGlass, RoundedCornerShape(8.dp))
                            .border(1.dp, colors.borderHairline, RoundedCornerShape(8.dp))
                            .clickable {
                                onSelectTool(tool)
                                onDismiss()
                            }
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "[${tool.hub}]",
                                        color = colors.accentCyan,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(end = 6.dp),
                                    )
                                    Text(
                                        text = tool.title,
                                        color = colors.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tool.description,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = colors.accentCyan,
                            )
                        }
                    }
                }
            }
        }
    }
}
