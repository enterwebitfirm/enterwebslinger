package `in`.enterweb.slinger.core.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "speed_test_results",
    indices = [Index(value = ["workspaceId"])]
)
data class SpeedTestResultEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestampEpochMs: Long,
    val downloadMbps: Float,
    val uploadMbps: Float,
    val unloadedLatencyMs: Int,
    val downloadLoadedLatencyMs: Int,
    val uploadLoadedLatencyMs: Int,
    val deltaMs: Int,
    val grade: String,
    val publicIp: String?,
    val ispName: String?,
    val asn: String?,
    val location: String?,
    val networkInterface: String,
    val jitterMs: Float,
    val packetLossPercent: Float,
    val workspaceId: String = "default_workspace"
)
