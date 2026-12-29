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
    tableName = "runbooks",
    indices = [Index(value = ["workspaceId"])]
)
data class RunbookEntity(
    @PrimaryKey val runbookId: String,
    val title: String,
    val description: String,
    val stepsJson: String,
    val createdAtEpochMs: Long,
    val workspaceId: String = "default_workspace"
)

@Dao
interface RunbookDao {
    @Query("SELECT * FROM runbooks ORDER BY createdAtEpochMs DESC")
    fun getAllRunbooks(): Flow<List<RunbookEntity>>

    @Query("SELECT * FROM runbooks ORDER BY createdAtEpochMs DESC")
    suspend fun getRunbooksList(): List<RunbookEntity>

    @Query("SELECT * FROM runbooks WHERE workspaceId = :workspaceId ORDER BY createdAtEpochMs DESC")
    fun getRunbooksByWorkspace(workspaceId: String): Flow<List<RunbookEntity>>

    @Query("SELECT * FROM runbooks WHERE workspaceId = :workspaceId ORDER BY createdAtEpochMs DESC")
    suspend fun getRunbooksListByWorkspace(workspaceId: String): List<RunbookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(runbook: RunbookEntity)

    @Query("DELETE FROM runbooks WHERE runbookId = :runbookId")
    suspend fun deleteById(runbookId: String)

    @Query("DELETE FROM runbooks WHERE workspaceId = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    @Query("SELECT COUNT(*) FROM runbooks WHERE workspaceId = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
