package `in`.enterweb.slinger.core.security

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LifecycleAutoLocker @Inject constructor(
    private val authSessionManager: AuthSessionManager
) : DefaultLifecycleObserver {

    private val scope = CoroutineScope(Dispatchers.Main)
    private var lockJob: Job? = null
    var backgroundTimeoutMs: Long = 60_000L // Default 1 minute

    override fun onStop(owner: LifecycleOwner) {
        lockJob?.cancel()
        lockJob = scope.launch {
            delay(backgroundTimeoutMs)
            authSessionManager.lockSession()
        }
    }

    override fun onStart(owner: LifecycleOwner) {
        lockJob?.cancel()
        lockJob = null
    }
}
