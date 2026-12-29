package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface IncidentCaseDao {

    @Query("SELECT * FROM incident_cases ORDER BY updatedAt DESC")
    fun getAllCasesFlow(): Flow<List<IncidentCaseEntity>>

    @Query("SELECT * FROM incident_cases ORDER BY updatedAt DESC")
    suspend fun getAllCases(): List<IncidentCaseEntity>

    @Query("SELECT * FROM incident_cases WHERE id = :caseId")
    suspend fun getCaseById(caseId: String): IncidentCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateCase(caseEntity: IncidentCaseEntity)

    @Query("DELETE FROM incident_cases WHERE id = :caseId")
    suspend fun deleteCaseById(caseId: String)

    @Query("SELECT * FROM incident_evidence WHERE caseId = :caseId ORDER BY capturedAt ASC")
    fun getEvidenceForCaseFlow(caseId: String): Flow<List<IncidentEvidenceEntity>>

    @Query("SELECT * FROM incident_evidence WHERE caseId = :caseId ORDER BY capturedAt ASC")
    suspend fun getEvidenceForCase(caseId: String): List<IncidentEvidenceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvidence(evidence: IncidentEvidenceEntity)
}
