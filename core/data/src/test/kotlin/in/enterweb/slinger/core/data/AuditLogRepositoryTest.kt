package `in`.enterweb.slinger.core.data

import `in`.enterweb.slinger.core.data.local.AuditLogDao
import `in`.enterweb.slinger.core.data.local.AuditLogEntryEntity
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditLogRepositoryTest {

    private class FakeAuditLogDao : AuditLogDao {
        private val list = mutableListOf<AuditLogEntryEntity>()

        override suspend fun insertEntry(entry: AuditLogEntryEntity): Long {
            list.add(entry)
            return entry.sequenceId
        }

        override fun getAllAuditEntriesFlow(): Flow<List<AuditLogEntryEntity>> = emptyFlow()

        override suspend fun getAllAuditEntries(): List<AuditLogEntryEntity> = list.toList()

        override suspend fun getAuditEntriesByWorkspace(workspaceId: String): List<AuditLogEntryEntity> =
            list.filter { it.workspaceId == workspaceId }

        override suspend fun getLatestEntry(): AuditLogEntryEntity? = list.lastOrNull()

        override suspend fun getEntryCount(): Long = list.size.toLong()

        fun tamperEntry(index: Int, newPayload: String) {
            if (index in list.indices) {
                list[index] = list[index].copy(diffOrPayload = newPayload)
            }
        }
    }

    @Test
    fun testAuditLogHashChainIntegrity() = runBlocking {
        val fakeDao = FakeAuditLogDao()
        val repo = AuditLogRepository(fakeDao)

        val entry1 = repo.recordEvent(
            category = "WRITE_GATE",
            target = "Cisco-Core-SW1",
            actionSummary = "Interface GigabitEthernet0/1 shutdown",
            diffOrPayload = "- interface GigabitEthernet0/1\n+ shutdown",
            outcome = "APPROVED"
        )

        val entry2 = repo.recordEvent(
            category = "SSH_SESSION",
            target = "10.0.0.1",
            actionSummary = "Terminal session closed",
            diffOrPayload = "show ip route\nshow version",
            outcome = "SUCCESS"
        )

        assertEquals(1L, entry1.sequenceId)
        assertEquals(2L, entry2.sequenceId)
        assertEquals(entry1.entryHash, entry2.prevHash)

        val result = repo.verifyChainIntegrity()
        assertTrue(result.isValid)
        assertEquals(2L, result.totalEntriesCount)
        assertEquals(2L, result.verifiedCount)
        assertNull(result.tamperedSequenceId)
    }

    @Test
    fun testAuditLogTamperDetection() = runBlocking {
        val fakeDao = FakeAuditLogDao()
        val repo = AuditLogRepository(fakeDao)

        repo.recordEvent(
            category = "WRITE_GATE",
            target = "Cisco-Core-SW1",
            actionSummary = "Interface shutdown",
            diffOrPayload = "diff-1",
            outcome = "APPROVED"
        )

        repo.recordEvent(
            category = "VAULT_EVENT",
            target = "CredentialVault",
            actionSummary = "Secret extracted",
            diffOrPayload = "diff-2",
            outcome = "SUCCESS"
        )

        // Tamper with payload of entry 0
        fakeDao.tamperEntry(0, "tampered-unauthorized-diff")

        val result = repo.verifyChainIntegrity()
        assertFalse(result.isValid)
        assertEquals(1L, result.tamperedSequenceId)
    }
}
