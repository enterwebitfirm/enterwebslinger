package `in`.enterweb.slinger.feature.aiops

import `in`.enterweb.slinger.core.data.local.IncidentCaseDao
import `in`.enterweb.slinger.core.data.local.IncidentCaseEntity
import `in`.enterweb.slinger.core.data.local.IncidentEvidenceEntity
import `in`.enterweb.slinger.core.data.repository.IncidentCaseRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IncidentCaseAndCliCheatSheetsTest {

    private class FakeIncidentCaseDao : IncidentCaseDao {
        private val cases = mutableMapOf<String, IncidentCaseEntity>()
        private val evidence = mutableListOf<IncidentEvidenceEntity>()

        override fun getAllCasesFlow(): Flow<List<IncidentCaseEntity>> = emptyFlow()

        override suspend fun getAllCases(): List<IncidentCaseEntity> = cases.values.toList()

        override suspend fun getCaseById(caseId: String): IncidentCaseEntity? = cases[caseId]

        override suspend fun insertOrUpdateCase(caseEntity: IncidentCaseEntity) {
            cases[caseEntity.id] = caseEntity
        }

        override suspend fun deleteCaseById(caseId: String) {
            cases.remove(caseId)
        }

        override fun getEvidenceForCaseFlow(caseId: String): Flow<List<IncidentEvidenceEntity>> = emptyFlow()

        override suspend fun getEvidenceForCase(caseId: String): List<IncidentEvidenceEntity> =
            evidence.filter { it.caseId == caseId }

        override suspend fun insertEvidence(evidenceEntity: IncidentEvidenceEntity) {
            evidence.add(evidenceEntity)
        }
    }

    @Test
    fun testIncidentCaseCreationAndPostMortem() = runBlocking {
        val fakeDao = FakeIncidentCaseDao()
        val repo = IncidentCaseRepository(fakeDao)

        val caseEntity = repo.createCase(
            title = "BGP Peering Flap on Core Router 1",
            severity = "P1",
            summaryNotes = "BGP neighbor 10.0.0.1 experienced 5 flap events in 10 minutes."
        )

        assertNotNull(caseEntity.id)
        assertEquals("P1", caseEntity.severity)
        assertEquals("OPEN", caseEntity.status)

        val ev = repo.pinEvidenceToCase(
            caseId = caseEntity.id,
            sourceTool = "Multi-Protocol Ping & WinMTR",
            title = "WinMTR Packet Loss Trace",
            structuredJsonOrText = "Host: 10.0.0.1, Loss: 25%, Avg Latency: 42ms"
        )

        assertNotNull(ev.id)

        val postMortem = repo.generatePostMortem(caseEntity.id)
        assertTrue(postMortem.contains("INCIDENT POST-MORTEM REPORT"))
        assertTrue(postMortem.contains("BGP Peering Flap on Core Router 1"))
        assertTrue(postMortem.contains("WinMTR Packet Loss Trace"))
    }
}
