package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(
    tableName = "ai_chat_threads",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["updatedAtEpochMs"])
    ]
)
data class AiChatThreadEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val workspaceId: String = "default_workspace",
    val title: String,
    val providerType: String = "GEMINI", // GEMINI, OPENAI_OLLAMA, ON_DEVICE
    val modelId: String = "gemini-3.8-flash",
    val pinnedIncidentCaseId: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ai_chat_messages",
    indices = [
        Index(value = ["threadId"]),
        Index(value = ["timestampEpochMs"])
    ]
)
data class AiChatMessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val threadId: String,
    val role: String, // user, model, tool, system
    val content: String,
    val reasoningContent: String? = null,
    val toolCallsJson: String? = null,
    val toolOutputsJson: String? = null,
    val imageAttachmentUri: String? = null,
    val isRedacted: Boolean = true,
    val timestampEpochMs: Long = System.currentTimeMillis()
)

@Dao
interface AiChatThreadDao {
    @Query("SELECT * FROM ai_chat_threads WHERE workspaceId = :workspaceId ORDER BY updatedAtEpochMs DESC")
    fun getThreadsForWorkspaceFlow(workspaceId: String): Flow<List<AiChatThreadEntity>>

    @Query("SELECT * FROM ai_chat_threads WHERE workspaceId = :workspaceId ORDER BY updatedAtEpochMs DESC")
    suspend fun getThreadsForWorkspace(workspaceId: String): List<AiChatThreadEntity>

    @Query("SELECT * FROM ai_chat_threads WHERE id = :threadId LIMIT 1")
    suspend fun getThreadById(threadId: String): AiChatThreadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateThread(thread: AiChatThreadEntity)

    @Query("DELETE FROM ai_chat_threads WHERE id = :threadId")
    suspend fun deleteThreadById(threadId: String)

    @Query("UPDATE ai_chat_threads SET title = :newTitle, updatedAtEpochMs = :updatedAt WHERE id = :threadId")
    suspend fun updateThreadTitle(threadId: String, newTitle: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE ai_chat_threads SET pinnedIncidentCaseId = :incidentCaseId, updatedAtEpochMs = :updatedAt WHERE id = :threadId")
    suspend fun pinIncidentCase(threadId: String, incidentCaseId: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM ai_chat_threads WHERE workspaceId = :workspaceId AND title LIKE '%' || :query || '%' ORDER BY updatedAtEpochMs DESC")
    suspend fun searchThreads(workspaceId: String, query: String): List<AiChatThreadEntity>
}

@Dao
interface AiChatMessageDao {
    @Query("SELECT * FROM ai_chat_messages WHERE threadId = :threadId ORDER BY timestampEpochMs ASC")
    fun getMessagesForThreadFlow(threadId: String): Flow<List<AiChatMessageEntity>>

    @Query("SELECT * FROM ai_chat_messages WHERE threadId = :threadId ORDER BY timestampEpochMs ASC")
    suspend fun getMessagesForThread(threadId: String): List<AiChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AiChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<AiChatMessageEntity>)

    @Query("DELETE FROM ai_chat_messages WHERE threadId = :threadId")
    suspend fun deleteMessagesForThread(threadId: String)

    @Query("DELETE FROM ai_chat_messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)
}
