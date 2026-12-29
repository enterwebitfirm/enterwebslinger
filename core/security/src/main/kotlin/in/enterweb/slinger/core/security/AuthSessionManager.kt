package `in`.enterweb.slinger.core.security

import kotlinx.coroutines.flow.StateFlow
import javax.crypto.Cipher

enum class SlingerRole {
    READ_ONLY_AUDITOR,
    FIELD_OPERATOR,
    NETWORK_ADMIN
}

sealed interface AuthState {
    data object Uninitialized : AuthState
    data object Locked : AuthState
    data class Unlocked(val role: SlingerRole, val expiresAtEpochMs: Long) : AuthState
    data class Lockout(val remainingSeconds: Int) : AuthState
}

interface AuthSessionManager {
    val authState: StateFlow<AuthState>
    suspend fun checkInitialization(): Boolean
    suspend fun setupMasterPassphrase(passphrase: CharArray, enableBiometrics: Boolean = true): Boolean
    suspend fun changeMasterPassphrase(currentPassphrase: CharArray, newPassphrase: CharArray): Boolean
    suspend fun unlockWithBiometric(cipher: Cipher): Boolean
    suspend fun unlockWithBiometrics(): Boolean
    suspend fun unlockWithPassphrase(passphrase: CharArray): Boolean
    fun lockSession()
    fun isHardwareBacked(): Boolean
}
