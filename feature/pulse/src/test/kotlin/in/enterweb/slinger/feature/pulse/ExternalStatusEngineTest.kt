package `in`.enterweb.slinger.feature.pulse

import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedDao
import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedEntity
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.feature.pulse.engine.ExternalStatusEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ExternalStatusEngineTest {

    private lateinit var engine: ExternalStatusEngine

    private val fakeDao = object : ExternalStatusFeedDao {
        val feeds = mutableListOf<ExternalStatusFeedEntity>()
        override fun getAllFeeds(): Flow<List<ExternalStatusFeedEntity>> = emptyFlow()
        override suspend fun getAllFeedsSync(): List<ExternalStatusFeedEntity> = feeds
        override suspend fun insertOrUpdate(feed: ExternalStatusFeedEntity) { feeds.add(feed) }
        override suspend fun deleteById(id: String) { feeds.removeAll { it.id == id } }
    }

    private val fakeVault = object : CredentialVault {
        override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray = plaintext
        override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray = ciphertext
        override suspend fun storeSecret(alias: String, secret: String) {}
        override suspend fun getSecret(alias: String): String? = null
        override suspend fun deleteSecret(alias: String) {}
        override suspend fun saveCredential(credential: `in`.enterweb.slinger.core.security.VaultCredential, secretPayload: ByteArray) {}
        override suspend fun getCredentialPayload(id: String): ByteArray? = null
        override suspend fun listCredentials(type: `in`.enterweb.slinger.core.security.CredentialType?, workspaceId: String?): List<`in`.enterweb.slinger.core.security.VaultCredential> = emptyList()
        override suspend fun deleteCredential(id: String) {}
        override fun isHardwareBacked(): Boolean = false
    }

    @Before
    fun setUp() {
        engine = ExternalStatusEngine(fakeDao, fakeVault)
    }

    @Test
    fun testStatusGatorJsonParsing() {
        val operationalJson = """{"status": "UP", "monitors": []}"""
        val degradedJson = """{"status": "WARN", "monitors": [{"name": "Auth API", "status": "warn"}]}"""
        val outageJson = """{"status": "DOWN", "monitors": [{"name": "Core Gateway", "status": "down"}]}"""

        val method = ExternalStatusEngine::class.java.getDeclaredMethod("parseStatusGatorStatus", String::class.java)
        method.isAccessible = true

        assertEquals("OPERATIONAL", method.invoke(engine, operationalJson))
        assertEquals("DEGRADED", method.invoke(engine, degradedJson))
        assertEquals("OUTAGE", method.invoke(engine, outageJson))
    }

    @Test
    fun testInstatusJsonParsing() {
        val upJson = """{"page": {"status": "UP"}}"""
        val degradedJson = """{"page": {"status": "DEGRADED"}}"""
        val outageJson = """{"page": {"status": "MAJOR_OUTAGE"}}"""

        val method = ExternalStatusEngine::class.java.getDeclaredMethod("parseInstatusStatus", String::class.java)
        method.isAccessible = true

        assertEquals("OPERATIONAL", method.invoke(engine, upJson))
        assertEquals("DEGRADED", method.invoke(engine, degradedJson))
        assertEquals("OUTAGE", method.invoke(engine, outageJson))
    }

    @Test
    fun testUptimeRobotJsonParsing() {
        val allUpJson = """{"stat": "ok", "monitors": [{"friendly_name": "API", "status": 2}, {"friendly_name": "DB", "status": 2}]}"""
        val downJson = """{"stat": "ok", "monitors": [{"friendly_name": "API", "status": 2}, {"friendly_name": "DB", "status": 9}]}"""

        val method = ExternalStatusEngine::class.java.getDeclaredMethod("parseUptimeRobotStatus", String::class.java)
        method.isAccessible = true

        assertEquals("OPERATIONAL", method.invoke(engine, allUpJson))
        assertEquals("OUTAGE", method.invoke(engine, downJson))
    }

    @Test
    fun testUptimeKumaJsonParsing() {
        val upJson = """{"heartbeatList": {"1": [{"status": 1, "time": "2026-11-25"}]}}"""
        val downJson = """{"heartbeatList": {"1": [{"status": 0, "time": "2026-11-25"}]}}"""

        val method = ExternalStatusEngine::class.java.getDeclaredMethod("parseUptimeKumaStatus", String::class.java)
        method.isAccessible = true

        assertEquals("OPERATIONAL", method.invoke(engine, upJson))
        assertEquals("OUTAGE", method.invoke(engine, downJson))
    }
}
