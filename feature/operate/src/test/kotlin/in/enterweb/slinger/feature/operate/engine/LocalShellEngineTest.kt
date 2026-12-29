/*
 * Copyright (C) 2026 Enterweb & The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.sessions.registry.ActiveSession
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

import java.util.concurrent.CopyOnWriteArrayList

class LocalShellEngineTest {

    private val registeredSessions = CopyOnWriteArrayList<ActiveSession>()
    private val registrationHistory = CopyOnWriteArrayList<ActiveSession>()
    private val unregistrationHistory = CopyOnWriteArrayList<String>()

    private val fakeRegistry = object : ActiveSessionRegistry {
        private val _flow = MutableStateFlow<List<ActiveSession>>(emptyList())
        override val activeSessions: StateFlow<List<ActiveSession>> = _flow

        override fun registerSession(session: ActiveSession) {
            registeredSessions.add(session)
            registrationHistory.add(session)
            _flow.value = registeredSessions
        }

        override fun unregisterSession(sessionId: String) {
            registeredSessions.removeIf { it.sessionId == sessionId }
            unregistrationHistory.add(sessionId)
            _flow.value = registeredSessions
        }

        override fun getSession(sessionId: String): ActiveSession? {
            return registeredSessions.find { it.sessionId == sessionId }
        }
    }

    @Test
    fun testOpenAndCloseLocalShell() = runBlocking {
        val engine = LocalShellEngine(fakeRegistry)
        val session = engine.openLocalShell()

        assertNotNull(session)
        assertTrue("Session should have been registered", registrationHistory.isNotEmpty())
        val firstSession = registrationHistory.first()
        assertTrue(firstSession.sessionType is SessionType.LocalShell)

        val sessionId = firstSession.sessionId
        engine.closeSession(sessionId)
        assertTrue("Session should have been unregistered", unregistrationHistory.contains(sessionId))
    }
}
