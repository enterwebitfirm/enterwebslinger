package `in`.enterweb.slinger.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "audit_log_entries")
data class AuditLogEntryEntity(
    @PrimaryKey(autoGenerate = true) val sequenceId: Long = 0,
    val workspaceId: String = "default",
    val timestamp: Long,
    val category: String, // WRITE_GATE, SSH_SESSION, SERIAL_SESSION, BATCH_RUN, VAULT_EVENT, BACKUP_EVENT
    val actor: String,
    val target: String,
    val actionSummary: String,
    val diffOrPayload: String,
    val outcome: String, // APPROVED, REJECTED, SUCCESS, FAILURE, CANCELLED
    val prevHash: String,
    val entryHash: String,
    val signature: String
)
