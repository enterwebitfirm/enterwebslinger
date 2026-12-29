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
    tableName = "host_watch_targets",
    indices = [Index(value = ["workspaceId"])]
)
data class HostWatchTargetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val target: String,
    val protocol: String,
    val port: Int = 80,
    val uptimePercent: Float = 100f,
    val totalChecks: Int = 0,
    val successfulChecks: Int = 0,
    val lastLatencyMs: Long = 0,
    val isUp: Boolean = true,
    val lastCheckedEpochMs: Long = 0,
    val workspaceId: String = "default_workspace"
)

@Dao
interface HostWatchDao {
    @Query("SELECT * FROM host_watch_targets ORDER BY name ASC")
    fun getAllTargets(): Flow<List<HostWatchTargetEntity>>

    @Query("SELECT * FROM host_watch_targets")
    suspend fun getAllTargetsSync(): List<HostWatchTargetEntity>

    @Query("SELECT * FROM host_watch_targets WHERE workspaceId = :workspaceId ORDER BY name ASC")
    fun getTargetsByWorkspace(workspaceId: String): Flow<List<HostWatchTargetEntity>>

    @Query("SELECT * FROM host_watch_targets WHERE workspaceId = :workspaceId")
    suspend fun getTargetsByWorkspaceSync(workspaceId: String): List<HostWatchTargetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(target: HostWatchTargetEntity)

    @Query("DELETE FROM host_watch_targets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM host_watch_targets WHERE workspaceId = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    @Query("SELECT COUNT(*) FROM host_watch_targets WHERE workspaceId = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
