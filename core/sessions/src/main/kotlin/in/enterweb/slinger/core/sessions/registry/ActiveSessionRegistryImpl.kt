package `in`.enterweb.slinger.core.sessions.registry

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ActiveSessionRegistryImpl @Inject constructor() : ActiveSessionRegistry {

    private val sessionMap = ConcurrentHashMap<String, ActiveSession>()
    private val _activeSessions = MutableStateFlow<List<ActiveSession>>(emptyList())
    override val activeSessions: StateFlow<List<ActiveSession>> = _activeSessions.asStateFlow()
    override val sessions: StateFlow<List<ActiveSession>> = activeSessions

    override fun registerSession(session: ActiveSession) {
        sessionMap[session.sessionId] = session
        _activeSessions.value = sessionMap.values.toList()
    }

    override fun unregisterSession(sessionId: String) {
        sessionMap.remove(sessionId)
        _activeSessions.value = sessionMap.values.toList()
    }

    override fun getSession(sessionId: String): ActiveSession? {
        return sessionMap[sessionId]
    }

    override fun killSession(sessionId: String) {
        sessionMap[sessionId]?.onStop?.invoke()
        unregisterSession(sessionId)
    }
}
