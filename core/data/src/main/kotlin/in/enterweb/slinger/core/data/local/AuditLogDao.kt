package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditLogDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: AuditLogEntryEntity): Long

    @Query("SELECT * FROM audit_log_entries ORDER BY sequenceId ASC")
    fun getAllAuditEntriesFlow(): Flow<List<AuditLogEntryEntity>>

    @Query("SELECT * FROM audit_log_entries ORDER BY sequenceId ASC")
    suspend fun getAllAuditEntries(): List<AuditLogEntryEntity>

    @Query("SELECT * FROM audit_log_entries WHERE workspaceId = :workspaceId ORDER BY sequenceId ASC")
    suspend fun getAuditEntriesByWorkspace(workspaceId: String): List<AuditLogEntryEntity>

    @Query("SELECT * FROM audit_log_entries ORDER BY sequenceId DESC LIMIT 1")
    suspend fun getLatestEntry(): AuditLogEntryEntity?

    @Query("SELECT COUNT(*) FROM audit_log_entries")
    suspend fun getEntryCount(): Long
}
