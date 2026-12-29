package `in`.enterweb.slinger.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "incident_cases")
data class IncidentCaseEntity(
    @PrimaryKey val id: String,
    val workspaceId: String = "default",
    val title: String,
    val severity: String, // P1, P2, P3, P4
    val status: String, // OPEN, MITIGATED, RESOLVED
    val summaryNotes: String,
    val createdAt: Long,
    val updatedAt: Long
)
