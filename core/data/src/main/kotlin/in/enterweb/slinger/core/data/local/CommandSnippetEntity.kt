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
    tableName = "command_snippets",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["category"])
    ]
)
data class CommandSnippetEntity(
    @PrimaryKey val id: String,
    val workspaceId: String = "default_workspace",
    val title: String,
    val category: String, // Cisco, FortiGate, Linux, Windows, SQL, Redis, General
    val commandTemplate: String,
    val description: String = "",
    val variablesJson: String = "[]",
    val isPreset: Boolean = false,
    val createdAtEpochMs: Long = 0L
)

@Dao
interface CommandSnippetDao {
    @Query("SELECT * FROM command_snippets WHERE workspaceId = :workspaceId OR isPreset = 1 ORDER BY category ASC, title ASC")
    fun getSnippetsByWorkspace(workspaceId: String): Flow<List<CommandSnippetEntity>>

    @Query("SELECT * FROM command_snippets WHERE (workspaceId = :workspaceId OR isPreset = 1) AND category = :category ORDER BY title ASC")
    fun getSnippetsByCategory(workspaceId: String, category: String): Flow<List<CommandSnippetEntity>>

    @Query("SELECT * FROM command_snippets WHERE (workspaceId = :workspaceId OR isPreset = 1) AND (title LIKE '%' || :query || '%' OR commandTemplate LIKE '%' || :query || '%') ORDER BY title ASC")
    fun searchSnippets(workspaceId: String, query: String): Flow<List<CommandSnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(snippet: CommandSnippetEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(snippets: List<CommandSnippetEntity>)

    @Query("DELETE FROM command_snippets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM command_snippets WHERE workspaceId = :workspaceId AND isPreset = 0")
    suspend fun deleteByWorkspace(workspaceId: String)
}
