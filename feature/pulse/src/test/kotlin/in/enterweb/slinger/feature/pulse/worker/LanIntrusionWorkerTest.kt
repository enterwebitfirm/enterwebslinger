package `in`.enterweb.slinger.feature.pulse.worker

import android.content.ContextWrapper
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedDao
import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedEntity
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostProfileEntity
import `in`.enterweb.slinger.core.data.local.HostWatchDao
import `in`.enterweb.slinger.core.data.local.HostWatchTargetEntity
import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.CredentialVault
import `in`.enterweb.slinger.core.security.VaultCredential
import `in`.enterweb.slinger.feature.pulse.engine.ExternalStatusEngine
import `in`.enterweb.slinger.feature.pulse.engine.HostWatcherEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class LanIntrusionWorkerTest {

    private val fakeHostProfileDao = object : HostProfileDao {
        override fun getAllHostProfiles(): Flow<List<HostProfileEntity>> = emptyFlow()
        override suspend fun getHostProfiles(): List<HostProfileEntity> = emptyList()
        override fun getHostProfilesByWorkspace(workspaceId: String): Flow<List<HostProfileEntity>> = emptyFlow()
        override suspend fun getHostProfilesListByWorkspace(workspaceId: String): List<HostProfileEntity> = emptyList()
        override suspend fun insertOrUpdate(profile: HostProfileEntity) {}
        override suspend fun deleteByIp(ipAddress: String) {}
        override suspend fun deleteByIpAndWorkspace(ipAddress: String, workspaceId: String) {}
        override suspend fun deleteByWorkspace(workspaceId: String) {}
        override suspend fun countByWorkspace(workspaceId: String): Int = 0
    }

    private val fakeHostWatchDao = object : HostWatchDao {
        override fun getAllTargets(): Flow<List<HostWatchTargetEntity>> = emptyFlow()
        override suspend fun getAllTargetsSync(): List<HostWatchTargetEntity> = emptyList()
        override fun getTargetsByWorkspace(workspaceId: String): Flow<List<HostWatchTargetEntity>> = emptyFlow()
        override suspend fun getTargetsByWorkspaceSync(workspaceId: String): List<HostWatchTargetEntity> = emptyList()
        override suspend fun insertOrUpdate(target: HostWatchTargetEntity) {}
        override suspend fun deleteById(id: String) {}
        override suspend fun deleteByWorkspace(workspaceId: String) {}
        override suspend fun countByWorkspace(workspaceId: String): Int = 0
    }

    private val fakeCredentialVault = object : CredentialVault {
        override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray = plaintext
        override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray = ciphertext
        override suspend fun storeSecret(alias: String, secret: String) {}
        override suspend fun getSecret(alias: String): String? = null
        override suspend fun deleteSecret(alias: String) {}
        override suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray) {}
        override suspend fun getCredentialPayload(id: String): ByteArray? = null
        override suspend fun listCredentials(type: CredentialType?, workspaceId: String?): List<VaultCredential> = emptyList()
        override suspend fun deleteCredential(id: String) {}
        override fun isHardwareBacked(): Boolean = false
    }

    private val fakeExternalStatusFeedDao = object : ExternalStatusFeedDao {
        override fun getAllFeeds(): Flow<List<ExternalStatusFeedEntity>> = emptyFlow()
        override suspend fun getAllFeedsSync(): List<ExternalStatusFeedEntity> = emptyList()
        override suspend fun insertOrUpdate(feed: ExternalStatusFeedEntity) {}
        override suspend fun deleteById(id: String) {}
    }

    @Test
    fun lanIntrusionWorker_exposesExpectedAssistedConstructorAndFactoryContract() {
        val workerClass = LanIntrusionWorker::class.java
        assertTrue(
            "LanIntrusionWorker must extend ListenableWorker",
            ListenableWorker::class.java.isAssignableFrom(workerClass)
        )

        val ctor = workerClass.constructors.firstOrNull { it.parameterTypes.size == 5 }
        assertNotNull("LanIntrusionWorker must expose a 5-arg Hilt assisted constructor", ctor)

        val paramTypes = ctor!!.parameterTypes
        assertEquals(android.content.Context::class.java, paramTypes[0])
        assertEquals(WorkerParameters::class.java, paramTypes[1])

        // @HiltWorker, @AssistedInject, and @Assisted use CLASS retention, so verify the KSP-generated
        // AssistedFactory contract that HiltWorkerFactory dispatches to at runtime.
        val assistedFactoryClass = Class.forName(
            "in.enterweb.slinger.feature.pulse.worker.LanIntrusionWorker_AssistedFactory"
        )
        assertTrue(
            "LanIntrusionWorker_AssistedFactory must implement WorkerAssistedFactory",
            androidx.hilt.work.WorkerAssistedFactory::class.java.isAssignableFrom(assistedFactoryClass)
        )
    }

    @Test
    fun lanIntrusionWorker_factoryAndHiltModuleAreGeneratedAndUsable() {
        val hiltModuleClass = Class.forName(
            "in.enterweb.slinger.feature.pulse.worker.LanIntrusionWorker_HiltModule"
        )
        assertNotNull("KSP androidx-hilt-compiler must generate LanIntrusionWorker_HiltModule", hiltModuleClass)

        val hostWatcherEngine = HostWatcherEngine(fakeHostWatchDao)
        val externalStatusEngine = ExternalStatusEngine(fakeExternalStatusFeedDao, fakeCredentialVault)
        val factory = LanIntrusionWorker_Factory.create(
            { fakeHostProfileDao },
            { hostWatcherEngine },
            { externalStatusEngine }
        )

        val safeContext = object : ContextWrapper(null) {
            override fun getSystemService(name: String): Any? = null
        }

        val workerParamsClass = WorkerParameters::class.java
        val ctor = workerParamsClass.constructors.firstOrNull { it.parameterTypes.size >= 10 }
        assertNotNull("Expected WorkerParameters constructor for instantiation verification", ctor)
        val args = ctor!!.parameterTypes.map { type -> defaultValueFor(type) }.toTypedArray()
        val workerParams = ctor.newInstance(*args) as WorkerParameters

        val assistedFactoryProvider = LanIntrusionWorker_AssistedFactory_Impl.createFactoryProvider(factory)
        val worker = assistedFactoryProvider.get().create(safeContext, workerParams)
        assertNotNull("Hilt WorkerAssistedFactory must instantiate LanIntrusionWorker", worker)
        assertEquals(LanIntrusionWorker::class.java, worker.javaClass)
    }

    @Test
    fun lanIntrusionWorker_doWorkRethrowsCancellationException() {
        val cancellingFeedDao = object : ExternalStatusFeedDao {
            override fun getAllFeeds(): Flow<List<ExternalStatusFeedEntity>> = emptyFlow()
            override suspend fun getAllFeedsSync(): List<ExternalStatusFeedEntity> {
                throw kotlinx.coroutines.CancellationException("cancelled during poll")
            }
            override suspend fun insertOrUpdate(feed: ExternalStatusFeedEntity) {}
            override suspend fun deleteById(id: String) {}
        }
        val worker = createWorker(
            profileDao = fakeHostProfileDao,
            watchDao = fakeHostWatchDao,
            feedDao = cancellingFeedDao
        )

        var caughtCancellation = false
        try {
            kotlinx.coroutines.runBlocking {
                worker.doWork()
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            caughtCancellation = true
        }
        assertTrue("doWork() must rethrow CancellationException instead of returning retry()", caughtCancellation)
    }

    @Test
    fun lanIntrusionWorker_doWorkCompletesSuccessfullyWithEmptyFeedsAndTargets() {
        val worker = createWorker(
            profileDao = fakeHostProfileDao,
            watchDao = fakeHostWatchDao,
            feedDao = fakeExternalStatusFeedDao
        )
        val result = kotlinx.coroutines.runBlocking {
            worker.doWork()
        }
        assertEquals(ListenableWorker.Result.success(), result)
    }

    private fun createWorker(
        profileDao: HostProfileDao,
        watchDao: HostWatchDao,
        feedDao: ExternalStatusFeedDao
    ): LanIntrusionWorker {
        val hostWatcherEngine = HostWatcherEngine(watchDao)
        val externalStatusEngine = ExternalStatusEngine(feedDao, fakeCredentialVault)
        val factory = LanIntrusionWorker_Factory.create(
            { profileDao },
            { hostWatcherEngine },
            { externalStatusEngine }
        )
        val safeContext = object : ContextWrapper(null) {
            override fun getSystemService(name: String): Any? = null
        }
        val ctor = WorkerParameters::class.java.constructors.first { it.parameterTypes.size >= 10 }
        val args = ctor.parameterTypes.map { type -> defaultValueFor(type) }.toTypedArray()
        val workerParams = ctor.newInstance(*args) as WorkerParameters
        return LanIntrusionWorker_AssistedFactory_Impl.createFactoryProvider(factory).get().create(safeContext, workerParams)
    }

    private fun defaultValueFor(type: Class<*>): Any? {
        return when {
            type == java.util.UUID::class.java -> java.util.UUID.randomUUID()
            type == Int::class.javaPrimitiveType -> 0
            type == Long::class.javaPrimitiveType -> 0L
            type == Boolean::class.javaPrimitiveType -> false
            type == String::class.java -> ""
            type == java.util.concurrent.Executor::class.java -> java.util.concurrent.Executor { it.run() }
            type == kotlin.coroutines.CoroutineContext::class.java -> kotlin.coroutines.EmptyCoroutineContext
            type == androidx.work.Data::class.java -> androidx.work.Data.EMPTY
            type == Collection::class.java || type == List::class.java -> emptyList<String>()
            type.name == "androidx.work.WorkerParameters\$RuntimeExtras" -> type.getDeclaredConstructor().newInstance()
            type.isInterface -> Proxy.newProxyInstance(
                type.classLoader,
                arrayOf(type)
            ) { _, method, _ ->
                when (method.returnType) {
                    Boolean::class.javaPrimitiveType -> false
                    Int::class.javaPrimitiveType -> 0
                    Long::class.javaPrimitiveType -> 0L
                    else -> null
                }
            }
            else -> null
        }
    }
}
