package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

enum class NocStatus {
    ACTIVE,
    HEALTHY,
    WARNING,
    CRITICAL,
    NEUTRAL,
}

@Composable
fun NocStatusBadge(
    status: NocStatus,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSlingerGlassColors.current
    val accentColor = when (status) {
        NocStatus.ACTIVE -> colors.accentCyan
        NocStatus.HEALTHY -> colors.accentEmerald
        NocStatus.WARNING -> colors.accentAmber
        NocStatus.CRITICAL -> colors.accentRed
        NocStatus.NEUTRAL -> colors.textSecondary
    }

    Box(
        modifier = modifier
            .background(accentColor.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
            .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            text = label.uppercase(),
            color = accentColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}
