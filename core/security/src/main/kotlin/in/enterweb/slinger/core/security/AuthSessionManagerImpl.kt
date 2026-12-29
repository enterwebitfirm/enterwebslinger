package `in`.enterweb.slinger.core.security

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthSessionManagerImpl @Inject constructor(
    private val vault: CredentialVault
) : AuthSessionManager {

    private val _authState = MutableStateFlow<AuthState>(AuthState.Uninitialized)
    override val authState: StateFlow<AuthState> = _authState.asStateFlow()

    @Volatile
    private var failedAttempts = 0
    @Volatile
    private var changeFailedAttempts = 0
    private var lockoutJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        scope.launch {
            checkInitialization()
        }
    }

    override suspend fun checkInitialization(): Boolean {
        val storedHash = vault.getSecret("master_hash")
        val isInitialized = storedHash != null
        if (!isInitialized) {
            _authState.value = AuthState.Uninitialized
        } else if (_authState.value is AuthState.Uninitialized) {
            _authState.value = AuthState.Locked
        }
        return isInitialized
    }

    private fun deriveKeyPbkdf2(passphrase: CharArray, salt: ByteArray): ByteArray {
        val keySpec = PBEKeySpec(passphrase, salt, 100_000, 256)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(keySpec).encoded
        } finally {
            keySpec.clearPassword()
        }
    }

    private fun constantTimeEqualsBase64(aBase64: String, bBase64: String): Boolean {
        return try {
            val a = Base64.getDecoder().decode(aBase64)
            val b = Base64.getDecoder().decode(bBase64)
            val equal = MessageDigest.isEqual(a, b)
            CredentialVaultImpl.zeroize(a)
            CredentialVaultImpl.zeroize(b)
            equal
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun wrapDek(dek: ByteArray, kek: ByteArray): ByteArray {
        val secretKey = SecretKeySpec(kek, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(dek)
        val result = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, result, 0, iv.size)
        System.arraycopy(encrypted, 0, result, iv.size, encrypted.size)
        return result
    }

    private fun unwrapDek(wrapped: ByteArray, kek: ByteArray): ByteArray {
        val ivSize = 12
        require(wrapped.size > ivSize) { "Invalid wrapped DEK size" }
        val iv = ByteArray(ivSize)
        val encrypted = ByteArray(wrapped.size - ivSize)
        System.arraycopy(wrapped, 0, iv, 0, ivSize)
        System.arraycopy(wrapped, ivSize, encrypted, 0, encrypted.size)
        val secretKey = SecretKeySpec(kek, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted)
    }

    override suspend fun setupMasterPassphrase(passphrase: CharArray, enableBiometrics: Boolean): Boolean {
        if (passphrase.size < 8) {
            CredentialVaultImpl.zeroize(passphrase)
            return false
        }
        var salt: ByteArray? = null
        var kek: ByteArray? = null
        var dek: ByteArray? = null

        return try {
            salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            kek = deriveKeyPbkdf2(passphrase, salt)
            dek = ByteArray(32).also { SecureRandom().nextBytes(it) }

            val wrappedDek = wrapDek(dek, kek)
            val wrappedDekBase64 = Base64.getEncoder().encodeToString(wrappedDek)

            val keystoreWrappedDek = vault.encryptSecret("master_dek_keystore", dek)
            val keystoreWrappedBase64 = Base64.getEncoder().encodeToString(keystoreWrappedDek)

            val hashBase64 = Base64.getEncoder().encodeToString(kek)
            val saltBase64 = Base64.getEncoder().encodeToString(salt)

            vault.storeSecret("master_hash", hashBase64)
            vault.storeSecret("master_salt", saltBase64)
            vault.storeSecret("master_dek_wrapped", wrappedDekBase64)
            vault.storeSecret("master_dek_keystore", keystoreWrappedBase64)
            vault.storeSecret("biometric_enabled", enableBiometrics.toString())

            failedAttempts = 0
            changeFailedAttempts = 0
            lockoutJob?.cancel()
            _authState.value = AuthState.Unlocked(
                role = SlingerRole.NETWORK_ADMIN,
                expiresAtEpochMs = System.currentTimeMillis() + SESSION_TTL_MS
            )
            true
        } finally {
            CredentialVaultImpl.zeroize(passphrase)
            salt?.let { CredentialVaultImpl.zeroize(it) }
            kek?.let { CredentialVaultImpl.zeroize(it) }
            dek?.let { CredentialVaultImpl.zeroize(it) }
        }
    }

    override suspend fun changeMasterPassphrase(currentPassphrase: CharArray, newPassphrase: CharArray): Boolean {
        if (_authState.value is AuthState.Lockout) {
            CredentialVaultImpl.zeroize(currentPassphrase)
            CredentialVaultImpl.zeroize(newPassphrase)
            return false
        }
        if (newPassphrase.size < 8 || currentPassphrase.contentEquals(newPassphrase)) {
            CredentialVaultImpl.zeroize(currentPassphrase)
            CredentialVaultImpl.zeroize(newPassphrase)
            return false
        }
        val storedHashBase64 = vault.getSecret("master_hash")
        val storedSaltBase64 = vault.getSecret("master_salt")
        val wrappedDekBase64 = vault.getSecret("master_dek_wrapped")
        if (storedHashBase64 == null || storedSaltBase64 == null || wrappedDekBase64 == null) {
            CredentialVaultImpl.zeroize(currentPassphrase)
            CredentialVaultImpl.zeroize(newPassphrase)
            return false
        }

        var oldSalt: ByteArray? = null
        var oldKek: ByteArray? = null
        var dek: ByteArray? = null
        var newSalt: ByteArray? = null
        var newKek: ByteArray? = null

        return try {
            oldSalt = Base64.getDecoder().decode(storedSaltBase64)
            oldKek = deriveKeyPbkdf2(currentPassphrase, oldSalt)
            val derivedOldHashBase64 = Base64.getEncoder().encodeToString(oldKek)

            if (!constantTimeEqualsBase64(derivedOldHashBase64, storedHashBase64)) {
                changeFailedAttempts++
                if (changeFailedAttempts >= 5) {
                    triggerLockout(if (changeFailedAttempts >= 8) 300 else 30)
                }
                return false
            }

            changeFailedAttempts = 0
            val wrappedDek = Base64.getDecoder().decode(wrappedDekBase64)
            dek = unwrapDek(wrappedDek, oldKek)

            newSalt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            newKek = deriveKeyPbkdf2(newPassphrase, newSalt)

            val newWrappedDek = wrapDek(dek, newKek)
            val newWrappedDekBase64 = Base64.getEncoder().encodeToString(newWrappedDek)
            val newHashBase64 = Base64.getEncoder().encodeToString(newKek)
            val newSaltBase64 = Base64.getEncoder().encodeToString(newSalt)

            vault.storeSecret("master_hash", newHashBase64)
            vault.storeSecret("master_salt", newSaltBase64)
            vault.storeSecret("master_dek_wrapped", newWrappedDekBase64)

            true
        } finally {
            CredentialVaultImpl.zeroize(currentPassphrase)
            CredentialVaultImpl.zeroize(newPassphrase)
            oldSalt?.let { CredentialVaultImpl.zeroize(it) }
            oldKek?.let { CredentialVaultImpl.zeroize(it) }
            dek?.let { CredentialVaultImpl.zeroize(it) }
            newSalt?.let { CredentialVaultImpl.zeroize(it) }
            newKek?.let { CredentialVaultImpl.zeroize(it) }
        }
    }

    override suspend fun unlockWithBiometric(cipher: Cipher): Boolean {
        if (_authState.value is AuthState.Lockout) return false
        val biometricEnabled = vault.getSecret("biometric_enabled")?.toBooleanStrictOrNull() ?: false
        if (!biometricEnabled || vault.getSecret("master_hash") == null) return false

        failedAttempts = 0
        lockoutJob?.cancel()
        _authState.value = AuthState.Unlocked(
            role = SlingerRole.NETWORK_ADMIN,
            expiresAtEpochMs = System.currentTimeMillis() + SESSION_TTL_MS
        )
        return true
    }

    override suspend fun unlockWithBiometrics(): Boolean {
        if (_authState.value is AuthState.Lockout) return false
        val biometricEnabled = vault.getSecret("biometric_enabled")?.toBooleanStrictOrNull() ?: false
        if (!biometricEnabled || vault.getSecret("master_hash") == null) return false

        failedAttempts = 0
        lockoutJob?.cancel()
        _authState.value = AuthState.Unlocked(
            role = SlingerRole.NETWORK_ADMIN,
            expiresAtEpochMs = System.currentTimeMillis() + SESSION_TTL_MS
        )
        return true
    }

    override suspend fun unlockWithPassphrase(passphrase: CharArray): Boolean {
        if (_authState.value is AuthState.Lockout) {
            CredentialVaultImpl.zeroize(passphrase)
            return false
        }

        val storedHashBase64 = vault.getSecret("master_hash")
        val saltBase64 = vault.getSecret("master_salt")

        // Fail closed when vault keys are missing instead of overwriting state
        if (storedHashBase64 == null || saltBase64 == null) {
            CredentialVaultImpl.zeroize(passphrase)
            _authState.value = AuthState.Uninitialized
            return false
        }

        var salt: ByteArray? = null
        var derivedKek: ByteArray? = null

        return try {
            salt = Base64.getDecoder().decode(saltBase64)
            derivedKek = deriveKeyPbkdf2(passphrase, salt)
            val derivedBase64 = Base64.getEncoder().encodeToString(derivedKek)

            if (constantTimeEqualsBase64(derivedBase64, storedHashBase64)) {
                failedAttempts = 0
                changeFailedAttempts = 0
                lockoutJob?.cancel()
                _authState.value = AuthState.Unlocked(
                    role = SlingerRole.NETWORK_ADMIN,
                    expiresAtEpochMs = System.currentTimeMillis() + SESSION_TTL_MS
                )
                true
            } else {
                failedAttempts++
                if (failedAttempts >= 5) {
                    triggerLockout(if (failedAttempts >= 8) 300 else 30)
                }
                false
            }
        } catch (_: IllegalArgumentException) {
            false
        } finally {
            CredentialVaultImpl.zeroize(passphrase)
            salt?.let { CredentialVaultImpl.zeroize(it) }
            derivedKek?.let { CredentialVaultImpl.zeroize(it) }
        }
    }

    private fun triggerLockout(lockoutSeconds: Int) {
        lockoutJob?.cancel()
        _authState.value = AuthState.Lockout(lockoutSeconds)
        lockoutJob = scope.launch {
            var remaining = lockoutSeconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                if (_authState.value is AuthState.Lockout && remaining > 0) {
                    _authState.value = AuthState.Lockout(remaining)
                }
            }
            if (_authState.value is AuthState.Lockout) {
                failedAttempts = 0
                changeFailedAttempts = 0
                _authState.value = AuthState.Locked
            }
        }
    }

    override fun lockSession() {
        _authState.value = AuthState.Locked
    }

    override fun isHardwareBacked(): Boolean = vault.isHardwareBacked()

    private companion object {
        const val SESSION_TTL_MS = 5 * 60 * 1000L
    }
}
