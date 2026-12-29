package `in`.enterweb.slinger.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.IconButton
import `in`.enterweb.slinger.core.designsystem.components.EntityChip
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors
import `in`.enterweb.slinger.core.sessions.model.BreadcrumbNode
import `in`.enterweb.slinger.core.sessions.model.NetworkEntity

@Composable
fun EntityBreadcrumbBar(
    breadcrumbs: List<BreadcrumbNode>,
    onEntityClick: (NetworkEntity) -> Unit,
    onClear: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (breadcrumbs.isEmpty()) return
    val colors = LocalSlingerGlassColors.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceGlass)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "INVESTIGATION TRAIL: ",
                color = colors.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(end = 6.dp),
            )

            breadcrumbs.forEachIndexed { index, node ->
                EntityChip(entity = node.entity, onClick = onEntityClick)

                if (index < breadcrumbs.size - 1) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(4.dp))
        IconButton(
            onClick = onClear,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Clear investigation trail",
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
