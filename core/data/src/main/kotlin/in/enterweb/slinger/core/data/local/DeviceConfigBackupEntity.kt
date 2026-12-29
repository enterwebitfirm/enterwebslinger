package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "device_config_backups",
    indices = [
        Index(value = ["workspaceId"]),
        Index(value = ["deviceId"])
    ]
)
data class DeviceConfigBackupEntity(
    @PrimaryKey val id: String,
    val workspaceId: String = "default_workspace",
    val deviceId: String,
    val deviceName: String,
    val vendor: String,
    val configContent: String,
    val checksumSha256: String,
    val isGolden: Boolean = false,
    val capturedAtEpochMs: Long = 0L,
    val gitCommitHash: String? = null
)

@Dao
interface DeviceConfigBackupDao {
    @Query("SELECT * FROM device_config_backups WHERE workspaceId = :workspaceId AND deviceId = :deviceId ORDER BY capturedAtEpochMs DESC")
    fun getBackupsByDevice(workspaceId: String, deviceId: String): Flow<List<DeviceConfigBackupEntity>>

    @Query("SELECT * FROM device_config_backups WHERE workspaceId = :workspaceId ORDER BY capturedAtEpochMs DESC")
    fun getBackupsByWorkspace(workspaceId: String): Flow<List<DeviceConfigBackupEntity>>

    @Query("SELECT * FROM device_config_backups WHERE workspaceId = :workspaceId AND deviceId = :deviceId AND isGolden = 1 LIMIT 1")
    suspend fun getGoldenBackupForDevice(workspaceId: String, deviceId: String): DeviceConfigBackupEntity?

    @Query("SELECT * FROM device_config_backups WHERE workspaceId = :workspaceId AND deviceId = :deviceId ORDER BY capturedAtEpochMs DESC LIMIT 1")
    suspend fun getLatestBackupForDevice(workspaceId: String, deviceId: String): DeviceConfigBackupEntity?

    @Query("UPDATE device_config_backups SET isGolden = 0 WHERE workspaceId = :workspaceId AND deviceId = :deviceId")
    suspend fun clearGoldenForDevice(workspaceId: String, deviceId: String)

    @Query("UPDATE device_config_backups SET isGolden = 1 WHERE id = :id")
    suspend fun setAsGolden(id: String)

    @Query("UPDATE device_config_backups SET gitCommitHash = :commitHash WHERE id = :id")
    suspend fun updateGitCommitHash(id: String, commitHash: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(backup: DeviceConfigBackupEntity)

    @Query("DELETE FROM device_config_backups WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM device_config_backups WHERE workspaceId = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)
}
