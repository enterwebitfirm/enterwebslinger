package `in`.enterweb.slinger.core.security

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthSessionManagerTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var authSessionManager: AuthSessionManagerImpl
    private lateinit var stubVault: CredentialVault
    private val memorySecrets = mutableMapOf<String, String>()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        memorySecrets.clear()
        stubVault = object : CredentialVault {
            override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray = plaintext
            override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray = ciphertext
            override suspend fun storeSecret(alias: String, secret: String) {
                memorySecrets[alias] = secret
            }
            override suspend fun getSecret(alias: String): String? = memorySecrets[alias]
            override suspend fun deleteSecret(alias: String) {
                memorySecrets.remove(alias)
            }
            override suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray) {}
            override suspend fun getCredentialPayload(id: String): ByteArray? = null
            override suspend fun listCredentials(type: CredentialType?, workspaceId: String?): List<VaultCredential> = emptyList()
            override suspend fun deleteCredential(id: String) {}
            override fun isHardwareBacked(): Boolean = true
        }

        authSessionManager = AuthSessionManagerImpl(stubVault)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialUninitializedState() = runTest {
        val isInitialized = authSessionManager.checkInitialization()
        assertFalse(isInitialized)
        assertEquals(AuthState.Uninitialized, authSessionManager.authState.value)
    }

    @Test
    fun testSetupMasterPassphrase() = runTest {
        val passphrase = "MasterKey2026!".toCharArray()
        val success = authSessionManager.setupMasterPassphrase(passphrase, enableBiometrics = true)

        assertTrue(success)
        assertTrue(authSessionManager.authState.value is AuthState.Unlocked)
        assertTrue(memorySecrets.containsKey("master_hash"))
        assertTrue(memorySecrets.containsKey("master_salt"))
        assertTrue(memorySecrets.containsKey("master_dek_wrapped"))
        assertTrue(memorySecrets.containsKey("master_dek_keystore"))
    }

    @Test
    fun testChangeMasterPassphraseReWrapsDek() = runTest {
        // 1. Setup initial master passphrase
        val oldPass = "InitialPass123!".toCharArray()
        val initSuccess = authSessionManager.setupMasterPassphrase(oldPass, enableBiometrics = true)
        assertTrue(initSuccess)

        val originalWrappedDek = memorySecrets["master_dek_wrapped"]
        val originalSalt = memorySecrets["master_salt"]

        // 2. Change master passphrase with invalid current passphrase should fail
        val wrongCurrent = "WrongPass123!".toCharArray()
        val newPass = "NewStrongPass456#".toCharArray()
        val failedChange = authSessionManager.changeMasterPassphrase(wrongCurrent, newPass)
        assertFalse(failedChange)

        // 3. Change master passphrase with correct current passphrase should succeed
        val validCurrent = "InitialPass123!".toCharArray()
        val validNew = "NewStrongPass456#".toCharArray()
        val changeSuccess = authSessionManager.changeMasterPassphrase(validCurrent, validNew)
        assertTrue(changeSuccess)

        // Verify salt and wrapped DEK changed
        val newSalt = memorySecrets["master_salt"]
        val newWrappedDek = memorySecrets["master_dek_wrapped"]
        org.junit.Assert.assertNotEquals(originalSalt, newSalt)
        org.junit.Assert.assertNotEquals(originalWrappedDek, newWrappedDek)

        // 4. Verify unlocking with new passphrase works
        authSessionManager.lockSession()
        assertEquals(AuthState.Locked, authSessionManager.authState.value)

        val unlockSuccess = authSessionManager.unlockWithPassphrase("NewStrongPass456#".toCharArray())
        assertTrue(unlockSuccess)
        assertTrue(authSessionManager.authState.value is AuthState.Unlocked)

        // 5. Verify unlocking with old passphrase fails
        authSessionManager.lockSession()
        val oldUnlock = authSessionManager.unlockWithPassphrase("InitialPass123!".toCharArray())
        assertFalse(oldUnlock)
    }

    @Test
    fun testLockSession() = runTest {
        authSessionManager.setupMasterPassphrase("enterweb123!".toCharArray())
        authSessionManager.lockSession()

        assertEquals(AuthState.Locked, authSessionManager.authState.value)
    }
}
