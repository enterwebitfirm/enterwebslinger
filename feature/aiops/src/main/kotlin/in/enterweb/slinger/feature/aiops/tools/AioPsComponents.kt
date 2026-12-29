package `in`.enterweb.slinger.feature.aiops.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun QuickPill(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalSlingerGlassColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.surfaceGlassElevated)
            .border(1.dp, colors.borderHairline, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = colors.accentCyan,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
