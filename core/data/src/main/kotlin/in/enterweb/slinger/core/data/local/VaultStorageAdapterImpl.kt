package `in`.enterweb.slinger.core.data.local

import `in`.enterweb.slinger.core.security.CredentialType
import `in`.enterweb.slinger.core.security.VaultCredential
import `in`.enterweb.slinger.core.security.VaultStorageAdapter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VaultStorageAdapterImpl @Inject constructor(
    private val dao: VaultCredentialDao
) : VaultStorageAdapter {

    override suspend fun putBlob(
        id: String,
        type: String,
        title: String,
        username: String?,
        targetHost: String?,
        encryptedBlob: ByteArray,
        createdAtEpochMs: Long,
        lastUsedEpochMs: Long?,
        workspaceId: String,
        isGlobal: Boolean
    ) {
        val entity = VaultCredentialEntity(
            id = id,
            type = type,
            title = title,
            username = username,
            targetHost = targetHost,
            encryptedBlob = encryptedBlob,
            createdAtEpochMs = createdAtEpochMs,
            lastUsedEpochMs = lastUsedEpochMs,
            workspaceId = workspaceId,
            isGlobal = isGlobal
        )
        dao.insertOrUpdate(entity)
    }

    override suspend fun getBlob(id: String): ByteArray? {
        return dao.getById(id)?.encryptedBlob
    }

    override suspend fun listCredentials(type: String?, workspaceId: String?): List<VaultCredential> {
        val entities = when {
            workspaceId != null && type != null -> dao.getCredentialsByWorkspaceAndType(workspaceId, type)
            workspaceId != null -> dao.getCredentialsListByWorkspace(workspaceId)
            type != null -> dao.getCredentialsByType(type)
            else -> dao.getAllCredentialsList()
        }
        return entities.map { entity ->
            val credType = try {
                CredentialType.valueOf(entity.type)
            } catch (_: Exception) {
                CredentialType.PASSWORD
            }
            VaultCredential(
                id = entity.id,
                type = credType,
                title = entity.title,
                username = entity.username,
                targetHost = entity.targetHost,
                createdAtEpochMs = entity.createdAtEpochMs,
                lastUsedEpochMs = entity.lastUsedEpochMs,
                workspaceId = entity.workspaceId,
                isGlobal = entity.isGlobal
            )
        }
    }

    override suspend fun deleteBlob(id: String) {
        dao.deleteById(id)
    }
}
