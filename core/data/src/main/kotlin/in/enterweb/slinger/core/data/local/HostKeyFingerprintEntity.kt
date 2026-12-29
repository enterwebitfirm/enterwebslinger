package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "host_key_fingerprints")
data class HostKeyFingerprintEntity(
    @PrimaryKey val hostPort: String,
    val fingerprint: String,
    val keyAlgorithm: String,
    val firstSeenEpochMs: Long,
    val lastSeenEpochMs: Long,
    val isTrusted: Boolean = true
)

@Dao
interface HostKeyFingerprintDao {
    @Query("SELECT * FROM host_key_fingerprints WHERE hostPort = :hostPort LIMIT 1")
    suspend fun getByHostPort(hostPort: String): HostKeyFingerprintEntity?

    @Query("SELECT * FROM host_key_fingerprints ORDER BY lastSeenEpochMs DESC")
    fun getAllFingerprints(): Flow<List<HostKeyFingerprintEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(fingerprint: HostKeyFingerprintEntity)

    @Query("DELETE FROM host_key_fingerprints WHERE hostPort = :hostPort")
    suspend fun deleteByHostPort(hostPort: String)
}
