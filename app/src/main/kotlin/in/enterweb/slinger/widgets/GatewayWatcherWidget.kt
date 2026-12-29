@file:Suppress("RestrictedApi")

package `in`.enterweb.slinger.widgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import `in`.enterweb.slinger.core.designsystem.theme.DaylightBaseStart
import `in`.enterweb.slinger.core.designsystem.theme.DaylightCriticalRed
import `in`.enterweb.slinger.core.designsystem.theme.DaylightHealthyEmerald
import `in`.enterweb.slinger.core.designsystem.theme.DaylightTelemetryCyan
import `in`.enterweb.slinger.core.designsystem.theme.DaylightTextPrimary
import `in`.enterweb.slinger.core.designsystem.theme.DaylightTextSecondary
import `in`.enterweb.slinger.core.designsystem.theme.NocBase
import `in`.enterweb.slinger.core.designsystem.theme.NocTextPrimary
import `in`.enterweb.slinger.core.designsystem.theme.NocTextSecondary
import `in`.enterweb.slinger.core.designsystem.theme.StatusCriticalRed
import `in`.enterweb.slinger.core.designsystem.theme.StatusHealthyEmerald
import `in`.enterweb.slinger.core.designsystem.theme.StatusTelemetryCyan

@Composable
fun GatewayWatcherWidgetContent(
    gatewayIp: String = "No Gateway",
    latencyMs: Int = -1,
    subnetHosts: Int = 0
) {
    val bgProvider = ColorProvider(day = DaylightBaseStart, night = NocBase)
    val accentCyan = ColorProvider(day = DaylightTelemetryCyan, night = StatusTelemetryCyan)
    val textPrimary = ColorProvider(day = DaylightTextPrimary, night = NocTextPrimary)
    val textSecondary = ColorProvider(day = DaylightTextSecondary, night = NocTextSecondary)
    val isReachable = latencyMs >= 0
    val statusColor = if (isReachable) {
        ColorProvider(day = DaylightHealthyEmerald, night = StatusHealthyEmerald)
    } else {
        ColorProvider(day = DaylightCriticalRed, night = StatusCriticalRed)
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(bgProvider)
            .clickable(actionRunCallback<RefreshHealthWidgetAction>())
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "SLINGER GATEWAY WATCHER",
            style = TextStyle(color = accentCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "GW: $gatewayIp",
                style = TextStyle(color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            )
            Text(
                text = if (isReachable) " (${latencyMs}ms)" else " (Unreachable)",
                style = TextStyle(color = statusColor, fontSize = 11.sp)
            )
        }
        Text(
            text = if (subnetHosts > 0) "Gateway Status: Online (tap to refresh)" else "Tap to probe gateway",
            style = TextStyle(color = textSecondary, fontSize = 10.sp)
        )
    }
}
