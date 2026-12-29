package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "external_status_feeds")
data class ExternalStatusFeedEntity(
    @PrimaryKey val id: String,
    val providerType: String, // "STATUSGATOR", "INSTATUS", "UPTIMEROBOT", "UPTIME_KUMA"
    val name: String,
    val endpointUrl: String,
    val credentialVaultKey: String? = null,
    val lastStatus: String = "OPERATIONAL", // "OPERATIONAL", "DEGRADED", "OUTAGE", "UNKNOWN"
    val lastLatencyMs: Long = 0L,
    val lastCheckedEpochMs: Long = 0L,
    val activeIncidentsCount: Int = 0,
    val uptimeRatioPercent: Float = 100f
)

@Dao
interface ExternalStatusFeedDao {
    @Query("SELECT * FROM external_status_feeds ORDER BY name ASC")
    fun getAllFeeds(): Flow<List<ExternalStatusFeedEntity>>

    @Query("SELECT * FROM external_status_feeds")
    suspend fun getAllFeedsSync(): List<ExternalStatusFeedEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(feed: ExternalStatusFeedEntity)

    @Query("DELETE FROM external_status_feeds WHERE id = :id")
    suspend fun deleteById(id: String)
}
