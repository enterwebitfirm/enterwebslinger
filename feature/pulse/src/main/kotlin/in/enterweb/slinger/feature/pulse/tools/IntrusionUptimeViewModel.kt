package `in`.enterweb.slinger.feature.pulse.tools

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedDao
import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedEntity
import `in`.enterweb.slinger.core.data.local.HostWatchDao
import `in`.enterweb.slinger.core.data.local.HostWatchTargetEntity
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.feature.pulse.engine.ExternalStatusEngine
import `in`.enterweb.slinger.feature.pulse.engine.HostWatcherEngine
import `in`.enterweb.slinger.feature.pulse.worker.LanIntrusionWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

enum class IntrusionUptimeTab {
    HOST_WATCHER,
    EXTERNAL_STATUS_FEEDS
}

data class IntrusionUptimeUiState(
    val targets: List<HostWatchTargetEntity> = emptyList(),
    val feeds: List<ExternalStatusFeedEntity> = emptyList(),
    val selectedTab: IntrusionUptimeTab = IntrusionUptimeTab.HOST_WATCHER,
    val isPolling: Boolean = false,
    val isPeriodicWorkerScheduled: Boolean = true,
    val lastSweepStatus: String = "Monitoring active baseline"
)

@HiltViewModel
class IntrusionUptimeViewModel @Inject constructor(
    application: Application,
    private val hostWatchDao: HostWatchDao,
    private val hostWatcherEngine: HostWatcherEngine,
    private val externalStatusFeedDao: ExternalStatusFeedDao,
    private val externalStatusEngine: ExternalStatusEngine,
    private val credentialVault: CredentialVault
) : AndroidViewModel(application) {

    private val workManager = WorkManager.getInstance(application)

    private val _uiState = MutableStateFlow(IntrusionUptimeUiState())
    val uiState: StateFlow<IntrusionUptimeUiState> = _uiState.asStateFlow()

    init {
        loadTargets()
        loadFeeds()
        schedulePeriodicIntrusionScan()
    }

    fun setSelectedTab(tab: IntrusionUptimeTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    private fun loadTargets() {
        viewModelScope.launch {
            hostWatchDao.getAllTargets().collect { targetList ->
                if (targetList.isEmpty()) {
                    seedDefaultTargets()
                } else {
                    _uiState.update { it.copy(targets = targetList) }
                }
            }
        }
    }

    private fun loadFeeds() {
        viewModelScope.launch {
            externalStatusFeedDao.getAllFeeds().collect { feedList ->
                _uiState.update { it.copy(feeds = feedList) }
            }
        }
    }

    private suspend fun seedDefaultTargets() {
        val defaultTargets = listOf(
            HostWatchTargetEntity(
                id = "1.1.1.1:53",
                name = "Cloudflare Public DNS",
                target = "1.1.1.1",
                protocol = "TCP",
                port = 53
            ),
            HostWatchTargetEntity(
                id = "8.8.8.8:53",
                name = "Google Public DNS",
                target = "8.8.8.8",
                protocol = "TCP",
                port = 53
            )
        )
        defaultTargets.forEach { hostWatchDao.insertOrUpdate(it) }
    }

    fun pollAllNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isPolling = true) }
            if (_uiState.value.selectedTab == IntrusionUptimeTab.HOST_WATCHER) {
                hostWatcherEngine.pollAllTargets()
            } else {
                externalStatusEngine.pollAllFeeds()
            }
            _uiState.update { it.copy(isPolling = false, lastSweepStatus = "Sweep completed at ${System.currentTimeMillis()}") }
        }
    }

    fun addTarget(name: String, target: String, protocol: String, port: Int) {
        viewModelScope.launch {
            val entity = HostWatchTargetEntity(
                id = "$target:$protocol:$port",
                name = name.trim().ifEmpty { target },
                target = target.trim(),
                protocol = protocol,
                port = port
            )
            hostWatchDao.insertOrUpdate(entity)
            hostWatcherEngine.probeTarget(entity)
        }
    }

    fun deleteTarget(id: String) {
        viewModelScope.launch {
            hostWatchDao.deleteById(id)
        }
    }

    fun addExternalFeed(name: String, providerType: String, endpointUrl: String, apiKey: String?) {
        viewModelScope.launch {
            var vaultKey: String? = null
            if (!apiKey.isNullOrBlank()) {
                vaultKey = "feed_key_${System.currentTimeMillis()}"
                credentialVault.storeSecret(vaultKey, apiKey.trim())
            }

            val feed = ExternalStatusFeedEntity(
                id = "feed_${providerType}_${System.currentTimeMillis()}",
                providerType = providerType,
                name = name.trim().ifEmpty { providerType },
                endpointUrl = endpointUrl.trim(),
                credentialVaultKey = vaultKey
            )
            externalStatusFeedDao.insertOrUpdate(feed)
            externalStatusEngine.pollFeed(feed)
        }
    }

    fun deleteExternalFeed(id: String) {
        viewModelScope.launch {
            val feed = _uiState.value.feeds.firstOrNull { it.id == id }
            feed?.credentialVaultKey?.let { vaultKey ->
                credentialVault.deleteSecret(vaultKey)
            }
            externalStatusFeedDao.deleteById(id)
        }
    }

    fun schedulePeriodicIntrusionScan(intervalHours: Long = 1) {
        val request = PeriodicWorkRequestBuilder<LanIntrusionWorker>(intervalHours, TimeUnit.HOURS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            "lan_intrusion_periodic_worker",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        _uiState.update { it.copy(isPeriodicWorkerScheduled = true) }
    }
}
