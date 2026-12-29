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
    tableName = "operate_devices",
    indices = [Index(value = ["workspaceId"])]
)
data class OperateDeviceEntity(
    @PrimaryKey val id: String,
    val workspaceId: String = "default_workspace",
    val name: String,
    val hostOrIp: String,
    val vendor: String = "Generic",
    val osType: String = "Linux",
    val deviceType: String = "SERVER", // SERVER, SWITCH, ROUTER, FIREWALL, DATABASE, BMC, WORKSTATION
    val portOverridesJson: String = "{}",
    val credentialId: String? = null,
    val enabledProtocolsJson: String = "[\"SSH\"]",
    val tagsJson: String = "[]",
    val notes: String = "",
    val lastSeenEpochMs: Long = 0L
)

@Dao
interface OperateDeviceDao {
    @Query("SELECT * FROM operate_devices WHERE workspaceId = :workspaceId ORDER BY name ASC")
    fun getDevicesByWorkspace(workspaceId: String): Flow<List<OperateDeviceEntity>>

    @Query("SELECT * FROM operate_devices WHERE workspaceId = :workspaceId ORDER BY name ASC")
    suspend fun getDevicesListByWorkspace(workspaceId: String): List<OperateDeviceEntity>

    @Query("SELECT * FROM operate_devices WHERE id = :id LIMIT 1")
    suspend fun getDeviceById(id: String): OperateDeviceEntity?

    @Query("SELECT * FROM operate_devices WHERE workspaceId = :workspaceId AND (name LIKE '%' || :query || '%' OR hostOrIp LIKE '%' || :query || '%') ORDER BY name ASC")
    fun searchDevicesByWorkspace(workspaceId: String, query: String): Flow<List<OperateDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(device: OperateDeviceEntity)

    @Query("DELETE FROM operate_devices WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM operate_devices WHERE workspaceId = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    @Query("SELECT COUNT(*) FROM operate_devices WHERE workspaceId = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
