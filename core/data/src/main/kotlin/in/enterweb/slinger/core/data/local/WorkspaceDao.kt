package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceDao {

    @Query("SELECT * FROM workspaces ORDER BY isDefault DESC, name ASC")
    fun getAllWorkspaces(): Flow<List<WorkspaceEntity>>

    @Query("SELECT * FROM workspaces ORDER BY isDefault DESC, name ASC")
    suspend fun getWorkspacesList(): List<WorkspaceEntity>

    @Query("SELECT * FROM workspaces WHERE id = :id LIMIT 1")
    suspend fun getWorkspaceById(id: String): WorkspaceEntity?

    @Query("SELECT * FROM workspaces WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultWorkspace(): WorkspaceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(workspace: WorkspaceEntity)

    @Query("DELETE FROM workspaces WHERE id = :id AND isDefault = 0")
    suspend fun deleteWorkspace(id: String)

    @Query("SELECT COUNT(*) FROM workspaces")
    suspend fun getWorkspaceCount(): Int

    @Query("UPDATE workspaces SET isDefault = (CASE WHEN id = :newDefaultId THEN 1 ELSE 0 END)")
    suspend fun setDefaultWorkspace(newDefaultId: String)
}
