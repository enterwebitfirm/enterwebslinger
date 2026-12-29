package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "roaming_events")
data class RoamingEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampEpochMs: Long,
    val timestampFormatted: String,
    val eventType: String, // "INTER_AP_ROAM", "CHANNEL_PHY_SHIFT", "DISCONNECT_RECONNECT", "STICKY_CLIENT_WARNING"
    val fromBssid: String,
    val toBssid: String,
    val fromSsid: String?,
    val toSsid: String?,
    val fromChannel: String,
    val toChannel: String,
    val rssiDelta: String,
    val linkSpeedChange: String,
    val handoffDurationMs: Long,
    val isUpgrade: Boolean,
    val details: String? = null
)

@Dao
interface RoamingEventDao {
    @Query("SELECT * FROM roaming_events ORDER BY timestampEpochMs DESC LIMIT 200")
    fun getRecentRoamingEvents(): Flow<List<RoamingEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: RoamingEventEntity)

    @Query("DELETE FROM roaming_events")
    suspend fun clearAll()
}
