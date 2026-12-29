package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "vault_credentials",
    indices = [Index(value = ["workspaceId"])]
)
data class VaultCredentialEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val username: String?,
    val targetHost: String?,
    val encryptedBlob: ByteArray,
    val createdAtEpochMs: Long,
    val lastUsedEpochMs: Long?,
    val workspaceId: String = "default_workspace",
    val isGlobal: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as VaultCredentialEntity
        return id == other.id
    }

    override fun hashCode(): Int {
        return id.hashCode()
    }
}

@Dao
interface VaultCredentialDao {
    @Query("SELECT * FROM vault_credentials ORDER BY createdAtEpochMs DESC")
    fun getAllCredentials(): Flow<List<VaultCredentialEntity>>

    @Query("SELECT * FROM vault_credentials WHERE type = :type ORDER BY createdAtEpochMs DESC")
    suspend fun getCredentialsByType(type: String): List<VaultCredentialEntity>

    @Query("SELECT * FROM vault_credentials WHERE (workspaceId = :workspaceId OR isGlobal = 1) ORDER BY createdAtEpochMs DESC")
    fun getCredentialsByWorkspace(workspaceId: String): Flow<List<VaultCredentialEntity>>

    @Query("SELECT * FROM vault_credentials WHERE (workspaceId = :workspaceId OR isGlobal = 1) ORDER BY createdAtEpochMs DESC")
    suspend fun getCredentialsListByWorkspace(workspaceId: String): List<VaultCredentialEntity>

    @Query("SELECT * FROM vault_credentials WHERE (workspaceId = :workspaceId OR isGlobal = 1) AND type = :type ORDER BY createdAtEpochMs DESC")
    suspend fun getCredentialsByWorkspaceAndType(workspaceId: String, type: String): List<VaultCredentialEntity>

    @Query("SELECT * FROM vault_credentials ORDER BY createdAtEpochMs DESC")
    suspend fun getAllCredentialsList(): List<VaultCredentialEntity>

    @Query("SELECT * FROM vault_credentials WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VaultCredentialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(credential: VaultCredentialEntity)

    @Query("DELETE FROM vault_credentials WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM vault_credentials WHERE workspaceId = :workspaceId AND isGlobal = 0")
    suspend fun deleteByWorkspace(workspaceId: String)

    @Query("SELECT COUNT(*) FROM vault_credentials WHERE (workspaceId = :workspaceId OR isGlobal = 1)")
    suspend fun countByWorkspace(workspaceId: String): Int
}
