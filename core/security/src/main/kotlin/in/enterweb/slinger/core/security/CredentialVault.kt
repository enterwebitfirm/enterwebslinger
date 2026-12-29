package `in`.enterweb.slinger.core.security

enum class CredentialType {
    SSH_KEY,
    PASSWORD,
    PKCS12_CERT,
    AD_CREDENTIAL,
    API_TOKEN
}

data class VaultCredential(
    val id: String,
    val type: CredentialType,
    val title: String,
    val username: String? = null,
    val targetHost: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val lastUsedEpochMs: Long? = null,
    val workspaceId: String = "default_workspace",
    val isGlobal: Boolean = false
)

interface VaultStorageAdapter {
    suspend fun putBlob(
        id: String,
        type: String,
        title: String,
        username: String?,
        targetHost: String?,
        encryptedBlob: ByteArray,
        createdAtEpochMs: Long,
        lastUsedEpochMs: Long?,
        workspaceId: String = "default_workspace",
        isGlobal: Boolean = false
    )
    suspend fun getBlob(id: String): ByteArray?
    suspend fun listCredentials(type: String? = null, workspaceId: String? = null): List<VaultCredential>
    suspend fun deleteBlob(id: String)
}

interface CredentialVault {
    suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray
    suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray
    suspend fun storeSecret(alias: String, secret: String)
    suspend fun getSecret(alias: String): String?
    suspend fun deleteSecret(alias: String)
    suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray)
    suspend fun getCredentialPayload(id: String): ByteArray?
    suspend fun listCredentials(type: CredentialType? = null, workspaceId: String? = null): List<VaultCredential>
    suspend fun deleteCredential(id: String)
    fun isHardwareBacked(): Boolean
}
