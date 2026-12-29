package `in`.enterweb.slinger.core.data.repository

import `in`.enterweb.slinger.core.data.local.IncidentCaseDao
import `in`.enterweb.slinger.core.data.local.IncidentCaseEntity
import `in`.enterweb.slinger.core.data.local.IncidentEvidenceEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class IncidentCaseRepository @Inject constructor(
    private val incidentCaseDao: IncidentCaseDao
) {

    fun getAllCasesFlow(): Flow<List<IncidentCaseEntity>> = incidentCaseDao.getAllCasesFlow()

    suspend fun createCase(
        title: String,
        severity: String = "P2",
        summaryNotes: String = ""
    ): IncidentCaseEntity {
        val now = System.currentTimeMillis()
        val entity = IncidentCaseEntity(
            id = "case-${UUID.randomUUID().toString().take(8)}",
            workspaceId = "default",
            title = title,
            severity = severity,
            status = "OPEN",
            summaryNotes = summaryNotes,
            createdAt = now,
            updatedAt = now
        )
        incidentCaseDao.insertOrUpdateCase(entity)
        return entity
    }

    suspend fun updateCaseStatus(caseId: String, newStatus: String, notes: String? = null) {
        val existing = incidentCaseDao.getCaseById(caseId) ?: return
        val updated = existing.copy(
            status = newStatus,
            summaryNotes = notes ?: existing.summaryNotes,
            updatedAt = System.currentTimeMillis()
        )
        incidentCaseDao.insertOrUpdateCase(updated)
    }

    fun getEvidenceForCaseFlow(caseId: String): Flow<List<IncidentEvidenceEntity>> =
        incidentCaseDao.getEvidenceForCaseFlow(caseId)

    suspend fun pinEvidenceToCase(
        caseId: String,
        sourceTool: String,
        title: String,
        structuredJsonOrText: String,
        attachmentUri: String? = null
    ): IncidentEvidenceEntity {
        val evidence = IncidentEvidenceEntity(
            id = "ev-${UUID.randomUUID().toString().take(8)}",
            caseId = caseId,
            sourceTool = sourceTool,
            title = title,
            structuredJsonOrText = structuredJsonOrText,
            attachmentUri = attachmentUri,
            capturedAt = System.currentTimeMillis()
        )
        incidentCaseDao.insertEvidence(evidence)
        return evidence
    }

    suspend fun generatePostMortem(
        caseId: String,
        redactPii: Boolean = true
    ): String {
        val caseEntity = incidentCaseDao.getCaseById(caseId) ?: return "Incident Case not found: $caseId"
        val evidenceList = incidentCaseDao.getEvidenceForCase(caseId)

        val sb = StringBuilder()
        sb.append("# INCIDENT POST-MORTEM REPORT: ${caseEntity.title}\n")
        sb.append("Case ID: ${caseEntity.id}  |  Severity: ${caseEntity.severity}  |  Status: ${caseEntity.status}\n")
        sb.append("Created: ${java.util.Date(caseEntity.createdAt)}  |  Updated: ${java.util.Date(caseEntity.updatedAt)}\n\n")
        sb.append("## Executive Summary\n")
        sb.append("${caseEntity.summaryNotes.ifBlank { "No summary notes provided." }}\n\n")
        sb.append("## Pinned Diagnostic Evidence (${evidenceList.size} Snapshot(s))\n")

        for ((idx, ev) in evidenceList.withIndex()) {
            sb.append("### ${idx + 1}. [${ev.sourceTool}] ${ev.title}\n")
            sb.append("Captured: ${java.util.Date(ev.capturedAt)}\n")
            sb.append("```\n${ev.structuredJsonOrText}\n```\n\n")
        }

        sb.append("## Root Cause Analysis & Preventive Recommendations\n")
        sb.append("1. Verify hardware and link stability on affected network interfaces.\n")
        sb.append("2. Audit firewall policy changes around time of failure.\n")
        sb.append("3. Review automated alert thresholds in Pulse collector engine.\n")

        return sb.toString()
    }
}
