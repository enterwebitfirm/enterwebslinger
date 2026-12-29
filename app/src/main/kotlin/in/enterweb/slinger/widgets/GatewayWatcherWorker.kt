package `in`.enterweb.slinger.widgets

import android.content.Context
import android.net.ConnectivityManager
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress

class GatewayWatcherWorker(
    private val appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        val KEY_GATEWAY_IP = stringPreferencesKey("gateway_ip")
        val KEY_LATENCY_MS = intPreferencesKey("latency_ms")
        val KEY_SUBNET_HOSTS = intPreferencesKey("subnet_hosts")
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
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

            val manager = GlanceAppWidgetManager(appContext)
            val glanceIds = manager.getGlanceIds(SlingerGlanceWidget::class.java)

            glanceIds.forEach { glanceId ->
                updateAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[KEY_GATEWAY_IP] = defaultGateway ?: "No Gateway"
                        this[KEY_LATENCY_MS] = latency
                        this[KEY_SUBNET_HOSTS] = if (reachable) 1 else 0
                    }
                }
                SlingerGlanceWidget().update(appContext, glanceId)
            }

            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
