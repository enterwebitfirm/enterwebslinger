package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun NocHealthGauge(
    score: Int,
    modifier: Modifier = Modifier,
    label: String = "HEALTH SCORE",
) {
    val colors = LocalSlingerGlassColors.current
    val clampedScore = score.coerceIn(0, 100)
    val color = when {
        clampedScore >= 80 -> colors.accentEmerald
        clampedScore >= 50 -> colors.accentAmber
        else -> colors.accentRed
    }

    Box(
        modifier = modifier.size(120.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(120.dp)) {
            val strokeWidth = 10.dp.toPx()
            val sweepAngle = 240f
            val startAngle = 150f

            drawArc(
                color = colors.borderHairline,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            drawArc(
                color = color,
                startAngle = startAngle,
                sweepAngle = sweepAngle * (clampedScore / 100f),
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$clampedScore",
                color = color,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = label,
                color = colors.textSecondary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
