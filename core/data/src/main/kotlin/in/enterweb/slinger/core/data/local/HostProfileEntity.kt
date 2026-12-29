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
    tableName = "host_profiles",
    indices = [Index(value = ["workspaceId"])]
)
data class HostProfileEntity(
    @PrimaryKey val ipAddress: String,
    val macAddress: String?,
    val nickname: String?,
    val vendor: String?,
    val lastSeenEpochMs: Long,
    val isFavorite: Boolean = false,
    val workspaceId: String = "default_workspace"
)

@Dao
interface HostProfileDao {
    @Query("SELECT * FROM host_profiles ORDER BY lastSeenEpochMs DESC")
    fun getAllHostProfiles(): Flow<List<HostProfileEntity>>

    @Query("SELECT * FROM host_profiles ORDER BY lastSeenEpochMs DESC")
    suspend fun getHostProfiles(): List<HostProfileEntity>

    @Query("SELECT * FROM host_profiles WHERE workspaceId = :workspaceId ORDER BY lastSeenEpochMs DESC")
    fun getHostProfilesByWorkspace(workspaceId: String): Flow<List<HostProfileEntity>>

    @Query("SELECT * FROM host_profiles WHERE workspaceId = :workspaceId ORDER BY lastSeenEpochMs DESC")
    suspend fun getHostProfilesListByWorkspace(workspaceId: String): List<HostProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(profile: HostProfileEntity)

    @Query("DELETE FROM host_profiles WHERE ipAddress = :ipAddress")
    suspend fun deleteByIp(ipAddress: String)

    @Query("DELETE FROM host_profiles WHERE ipAddress = :ipAddress AND workspaceId = :workspaceId")
    suspend fun deleteByIpAndWorkspace(ipAddress: String, workspaceId: String)

    @Query("DELETE FROM host_profiles WHERE workspaceId = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    @Query("SELECT COUNT(*) FROM host_profiles WHERE workspaceId = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
