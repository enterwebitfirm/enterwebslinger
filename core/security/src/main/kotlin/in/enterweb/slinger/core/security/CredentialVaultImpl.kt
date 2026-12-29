package `in`.enterweb.slinger.core.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CredentialVaultImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : CredentialVault {

    var storageAdapter: VaultStorageAdapter? = null

    private val keyStoreProvider = "AndroidKeyStore"
    private val transformation = "AES/GCM/NoPadding"
    private val gcmTagLength = 128
    private val prefsName = "slinger_secure_vault_prefs"

    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }

    private val keyStore: KeyStore by lazy {
        KeyStore.getInstance(keyStoreProvider).apply { load(null) }
    }

    private fun getOrCreateSecretKey(keyAlias: String): SecretKey {
        if (keyStore.containsAlias(keyAlias)) {
            val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
            if (entry != null) return entry.secretKey
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, keyStoreProvider)
        try {
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setIsStrongBoxBacked(true)
                .build()

            keyGenerator.init(spec)
            return keyGenerator.generateKey()
        } catch (e: StrongBoxUnavailableException) {
            val fallbackSpec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setIsStrongBoxBacked(false)
                .build()

            keyGenerator.init(fallbackSpec)
            return keyGenerator.generateKey()
        }
    }

    override suspend fun encryptSecret(keyAlias: String, plaintext: ByteArray): ByteArray {
        val secretKey = getOrCreateSecretKey(keyAlias)
        val cipher = Cipher.getInstance(transformation)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encryptedData = cipher.doFinal(plaintext)

        // Prepend IV (12 bytes for GCM) to ciphertext
        val result = ByteArray(iv.size + encryptedData.size)
        System.arraycopy(iv, 0, result, 0, iv.size)
        System.arraycopy(encryptedData, 0, result, iv.size, encryptedData.size)
        return result
    }

    override suspend fun decryptSecret(keyAlias: String, ciphertext: ByteArray): ByteArray {
        val secretKey = getOrCreateSecretKey(keyAlias)
        val cipher = Cipher.getInstance(transformation)

        val ivSize = 12 // Standard AES-GCM IV size
        require(ciphertext.size > ivSize) { "Invalid ciphertext format" }

        val iv = ByteArray(ivSize)
        val encryptedData = ByteArray(ciphertext.size - ivSize)

        System.arraycopy(ciphertext, 0, iv, 0, ivSize)
        System.arraycopy(ciphertext, ivSize, encryptedData, 0, encryptedData.size)

        val spec = GCMParameterSpec(gcmTagLength, iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
        return cipher.doFinal(encryptedData)
    }

    override suspend fun storeSecret(alias: String, secret: String) {
        val bytes = secret.toByteArray(Charsets.UTF_8)
        val encrypted = encryptSecret(alias, bytes)
        val encoded = Base64.getEncoder().encodeToString(encrypted)
        prefs.edit { putString(alias, encoded) }
        zeroize(bytes)
    }

    override suspend fun getSecret(alias: String): String? {
        val encoded = prefs.getString(alias, null) ?: return null
        val encrypted = Base64.getDecoder().decode(encoded)
        val decrypted = decryptSecret(alias, encrypted)
        val secret = String(decrypted, Charsets.UTF_8)
        zeroize(decrypted)
        return secret
    }

    override suspend fun deleteSecret(alias: String) {
        prefs.edit { remove(alias) }
        if (keyStore.containsAlias(alias)) {
            keyStore.deleteEntry(alias)
        }
    }

    override suspend fun saveCredential(credential: VaultCredential, secretPayload: ByteArray) {
        val encrypted = encryptSecret("vault_cred_${credential.id}", secretPayload)
        val adapter = storageAdapter
        if (adapter != null) {
            adapter.putBlob(
                id = credential.id,
                type = credential.type.name,
                title = credential.title,
                username = credential.username,
                targetHost = credential.targetHost,
                encryptedBlob = encrypted,
                createdAtEpochMs = credential.createdAtEpochMs,
                lastUsedEpochMs = credential.lastUsedEpochMs,
                workspaceId = credential.workspaceId,
                isGlobal = credential.isGlobal
            )
        } else {
            val encoded = Base64.getEncoder().encodeToString(encrypted)
            prefs.edit {
                putString("vault_blob_${credential.id}", encoded)
                putString(
                    "vault_meta_${credential.id}",
                    "${credential.type.name}|${credential.title}|${credential.username ?: ""}|${credential.targetHost ?: ""}|${credential.workspaceId}|${credential.isGlobal}"
                )
            }
        }
        zeroize(secretPayload)
    }

    override suspend fun getCredentialPayload(id: String): ByteArray? {
        val adapter = storageAdapter
        val encryptedBlob = if (adapter != null) {
            adapter.getBlob(id)
        } else {
            val encoded = prefs.getString("vault_blob_$id", null) ?: return null
            Base64.getDecoder().decode(encoded)
        } ?: return null

        return decryptSecret("vault_cred_$id", encryptedBlob)
    }

    override suspend fun listCredentials(type: CredentialType?, workspaceId: String?): List<VaultCredential> {
        val adapter = storageAdapter
        if (adapter != null) {
            return adapter.listCredentials(type?.name, workspaceId)
        }
        val results = mutableListOf<VaultCredential>()
        prefs.all.keys.filter { it.startsWith("vault_meta_") }.forEach { key ->
            val id = key.removePrefix("vault_meta_")
            val meta = prefs.getString(key, "")?.split("|")
            if (meta != null && meta.size >= 4) {
                val credType = try {
                    CredentialType.valueOf(meta[0])
                } catch (_: Exception) {
                    CredentialType.PASSWORD
                }
                val credWorkspaceId = if (meta.size >= 5) meta[4] else "default_workspace"
                val isGlobal = if (meta.size >= 6) meta[5].toBoolean() else false

                val matchesWorkspace = workspaceId == null || isGlobal || credWorkspaceId == workspaceId
                val matchesType = type == null || type == credType

                if (matchesType && matchesWorkspace) {
                    results.add(
                        VaultCredential(
                            id = id,
                            type = credType,
                            title = meta[1],
                            username = meta[2].ifEmpty { null },
                            targetHost = meta[3].ifEmpty { null },
                            workspaceId = credWorkspaceId,
                            isGlobal = isGlobal
                        )
                    )
                }
            }
        }
        return results
    }

    override suspend fun deleteCredential(id: String) {
        val adapter = storageAdapter
        if (adapter != null) {
            adapter.deleteBlob(id)
        } else {
            prefs.edit {
                remove("vault_blob_$id")
                remove("vault_meta_$id")
            }
        }
        deleteSecret("vault_cred_$id")
    }

    override fun isHardwareBacked(): Boolean {
        return try {
            val key = getOrCreateSecretKey("hw_test_key")
            val factory = SecretKeyFactory.getInstance(key.algorithm, keyStoreProvider)
            val keyInfo = factory.getKeySpec(
                key,
                android.security.keystore.KeyInfo::class.java
            ) as android.security.keystore.KeyInfo
            val securityLevel = keyInfo.securityLevel
            val isHwBacked = securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX ||
                securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT
            keyStore.deleteEntry("hw_test_key")
            isHwBacked
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        fun zeroize(bytes: ByteArray) {
            bytes.fill(0)
        }
        fun zeroize(chars: CharArray) {
            chars.fill('0')
        }
    }
}
