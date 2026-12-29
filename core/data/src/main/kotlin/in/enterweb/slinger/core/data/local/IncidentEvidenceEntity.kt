package `in`.enterweb.slinger.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "incident_evidence")
data class IncidentEvidenceEntity(
    @PrimaryKey val id: String,
    val caseId: String,
    val sourceTool: String,
    val title: String,
    val structuredJsonOrText: String,
    val attachmentUri: String? = null,
    val capturedAt: Long
)
