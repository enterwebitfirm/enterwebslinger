package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "pinned_certificates")
data class PinnedCertificateEntity(
    @PrimaryKey val hostPort: String,
    val certSha256Fingerprint: String,
    val commonName: String,
    val issuer: String,
    val pinnedAtEpochMs: Long = System.currentTimeMillis()
)

@Dao
interface PinnedCertificateDao {
    @Query("SELECT * FROM pinned_certificates WHERE hostPort = :hostPort LIMIT 1")
    suspend fun getByHostPort(hostPort: String): PinnedCertificateEntity?

    @Query("SELECT * FROM pinned_certificates ORDER BY pinnedAtEpochMs DESC")
    fun getAllPinnedCerts(): Flow<List<PinnedCertificateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(cert: PinnedCertificateEntity)

    @Query("DELETE FROM pinned_certificates WHERE hostPort = :hostPort")
    suspend fun deleteByHostPort(hostPort: String)
}
