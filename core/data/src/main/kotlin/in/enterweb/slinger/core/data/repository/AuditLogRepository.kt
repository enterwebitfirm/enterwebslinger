package `in`.enterweb.slinger.core.data.repository

import `in`.enterweb.slinger.core.data.local.AuditLogDao
import `in`.enterweb.slinger.core.data.local.AuditLogEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class AuditChainIntegrityResult(
    val isValid: Boolean,
    val totalEntriesCount: Long,
    val verifiedCount: Long,
    val tamperedSequenceId: Long? = null,
    val failureReason: String? = null
)

@Singleton
class AuditLogRepository @Inject constructor(
    private val auditLogDao: AuditLogDao
) {

    private val hmacSecretKey = "slinger_audit_immutable_keystore_secret_key_v1".toByteArray(Charsets.UTF_8)

    fun getAllAuditEntriesFlow(): Flow<List<AuditLogEntryEntity>> = auditLogDao.getAllAuditEntriesFlow()

    /**
     * Appends a new audit log entry to the immutable hash chain.
     */
    suspend fun recordEvent(
        workspaceId: String = "default",
        category: String,
        actor: String = "LocalUser",
        target: String,
        actionSummary: String,
        diffOrPayload: String,
        outcome: String
    ): AuditLogEntryEntity = withContext(Dispatchers.IO) {
        val latest = auditLogDao.getLatestEntry()
        val prevHash = latest?.entryHash ?: "0000000000000000000000000000000000000000000000000000000000000000"
        val sequenceId = (latest?.sequenceId ?: 0L) + 1L
        val timestamp = System.currentTimeMillis()

        val payloadHash = sha256(diffOrPayload)
        val rawDataToHash = "$sequenceId|$workspaceId|$timestamp|$category|$target|$outcome|$payloadHash|$prevHash"
        val entryHash = sha256(rawDataToHash)
        val signature = computeHmacSha256(entryHash)

        val entry = AuditLogEntryEntity(
            sequenceId = sequenceId,
            workspaceId = workspaceId,
            timestamp = timestamp,
            category = category,
            actor = actor,
            target = target,
            actionSummary = actionSummary,
            diffOrPayload = diffOrPayload,
            outcome = outcome,
            prevHash = prevHash,
            entryHash = entryHash,
            signature = signature
        )

        auditLogDao.insertEntry(entry)
        entry
    }

    /**
     * Recalculates line-by-line SHA-256 hash chain and HMAC-SHA256 signatures to verify tamper resistance.
     */
    suspend fun verifyChainIntegrity(): AuditChainIntegrityResult = withContext(Dispatchers.IO) {
        val entries = auditLogDao.getAllAuditEntries()
        if (entries.isEmpty()) {
            return@withContext AuditChainIntegrityResult(
                isValid = true,
                totalEntriesCount = 0,
                verifiedCount = 0
            )
        }

        var expectedPrevHash = "0000000000000000000000000000000000000000000000000000000000000000"
        var verifiedCount = 0L

        for (entry in entries) {
            if (entry.prevHash != expectedPrevHash) {
                return@withContext AuditChainIntegrityResult(
                    isValid = false,
                    totalEntriesCount = entries.size.toLong(),
                    verifiedCount = verifiedCount,
                    tamperedSequenceId = entry.sequenceId,
                    failureReason = "Previous Hash Mismatch at sequence ${entry.sequenceId}"
                )
            }

            val payloadHash = sha256(entry.diffOrPayload)
            val rawDataToHash = "${entry.sequenceId}|${entry.workspaceId}|${entry.timestamp}|${entry.category}|${entry.target}|${entry.outcome}|$payloadHash|${entry.prevHash}"
            val computedHash = sha256(rawDataToHash)

            if (entry.entryHash != computedHash) {
                return@withContext AuditChainIntegrityResult(
                    isValid = false,
                    totalEntriesCount = entries.size.toLong(),
                    verifiedCount = verifiedCount,
                    tamperedSequenceId = entry.sequenceId,
                    failureReason = "Entry Hash Tampered at sequence ${entry.sequenceId}"
                )
            }

            val expectedSig = computeHmacSha256(entry.entryHash)
            if (entry.signature != expectedSig) {
                return@withContext AuditChainIntegrityResult(
                    isValid = false,
                    totalEntriesCount = entries.size.toLong(),
                    verifiedCount = verifiedCount,
                    tamperedSequenceId = entry.sequenceId,
                    failureReason = "Keystore HMAC Signature Mismatch at sequence ${entry.sequenceId}"
                )
            }

            expectedPrevHash = entry.entryHash
            verifiedCount++
        }

        AuditChainIntegrityResult(
            isValid = true,
            totalEntriesCount = entries.size.toLong(),
            verifiedCount = verifiedCount
        )
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(input.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }

    private fun computeHmacSha256(data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        val key = SecretKeySpec(hmacSecretKey, "HmacSHA256")
        mac.init(key)
        val hmac = mac.doFinal(data.toByteArray(Charsets.UTF_8))
        return hmac.joinToString("") { "%02x".format(it) }
    }
}
