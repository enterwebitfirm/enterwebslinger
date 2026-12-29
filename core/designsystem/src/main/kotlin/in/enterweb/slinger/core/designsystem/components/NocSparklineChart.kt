package `in`.enterweb.slinger.core.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import `in`.enterweb.slinger.core.designsystem.theme.LocalSlingerGlassColors

@Composable
fun NocSparklineChart(
    dataPoints: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: Color = Color.Unspecified,
) {
    if (dataPoints.isEmpty()) return

    val colors = LocalSlingerGlassColors.current
    val effectiveColor = if (lineColor != Color.Unspecified) lineColor else colors.accentCyan

    val strokePath = remember { Path() }
    val fillPath = remember { Path() }

    Canvas(modifier = modifier.fillMaxWidth().height(60.dp)) {
        val width = size.width
        val height = size.height
        val maxVal = (dataPoints.maxOrNull() ?: 1f).coerceAtLeast(1f)
        val minVal = (dataPoints.minOrNull() ?: 0f).coerceAtMost(maxVal - 1f)
        val range = (maxVal - minVal).coerceAtLeast(1f)

        strokePath.reset()
        fillPath.reset()

        val stepX = width / (dataPoints.size - 1).coerceAtLeast(1)

        dataPoints.forEachIndexed { index, value ->
            val x = index * stepX
            val y = height - ((value - minVal) / range) * (height - 8f) - 4f
            if (index == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, height)
                fillPath.lineTo(x, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            if (index == dataPoints.size - 1) {
                fillPath.lineTo(x, height)
                fillPath.close()
            }
        }

        // Draw soft translucent area gradient underneath
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    effectiveColor.copy(alpha = 0.25f),
                    effectiveColor.copy(alpha = 0.02f),
                )
            )
        )

        // Draw crisp line
        drawPath(
            path = strokePath,
            color = effectiveColor,
            style = Stroke(width = 2.dp.toPx())
        )
    }
}
