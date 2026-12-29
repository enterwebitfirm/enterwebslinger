package `in`.enterweb.slinger.widgets

import android.content.Context
import android.net.ConnectivityManager
import androidx.datastore.preferences.core.Preferences
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress

class SlingerGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SlingerGlanceWidget()
}

class SlingerHealthWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SlingerHealthWidget()
}

typealias SlingerHealthWidget = SlingerGlanceWidget

class SlingerGlanceWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val gatewayIp = prefs[GatewayWatcherWorker.KEY_GATEWAY_IP] ?: "No Gateway"
            val latencyMs = prefs[GatewayWatcherWorker.KEY_LATENCY_MS] ?: -1
            val subnetHosts = prefs[GatewayWatcherWorker.KEY_SUBNET_HOSTS] ?: 0

            GatewayWatcherWidgetContent(
                gatewayIp = gatewayIp,
                latencyMs = latencyMs,
                subnetHosts = subnetHosts
            )
        }
    }
}

class RefreshHealthWidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        withContext(Dispatchers.IO) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val activeNetwork = cm?.activeNetwork
            val linkProps = cm?.getLinkProperties(activeNetwork)

            val defaultGateway = linkProps?.routes?.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress
                ?: linkProps?.routes?.firstOrNull { it.gateway != null }?.gateway?.hostAddress

            val start = System.currentTimeMillis()
            val reachable = if (defaultGateway != null) {
                try {
                    InetAddress.getByName(defaultGateway).isReachable(1500)
                } catch (_: Exception) {
                    false
                }
            } else {
                false
            }
            val latency = if (reachable) (System.currentTimeMillis() - start).toInt().coerceAtLeast(1) else -1

            updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[GatewayWatcherWorker.KEY_GATEWAY_IP] = defaultGateway ?: "No Gateway"
                    this[GatewayWatcherWorker.KEY_LATENCY_MS] = latency
                    this[GatewayWatcherWorker.KEY_SUBNET_HOSTS] = if (reachable) 1 else 0
                }
            }
            SlingerGlanceWidget().update(context, glanceId)
        }
    }
}
