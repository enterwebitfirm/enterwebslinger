package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Entity(
    tableName = "firewall_devices",
    indices = [Index(value = ["workspaceId"])]
)
data class FirewallDeviceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val workspaceId: String = "default_workspace",
    val name: String,
    val vendor: String, // SOPHOS_SFOS, FORTINET_FORTIOS, PALO_ALTO_PANOS, CISCO_ASA, CISCO_FTD, CISCO_IOS_XE, OPNSENSE, PFSENSE, MIKROTIK, JUNIPER_SRX, GENERIC
    val host: String,
    val managementPort: Int = 443,
    val primaryProtocol: String = "NATIVE_API", // NATIVE_API, SNMP, SSH
    val fallbackProtocol: String = "SNMP", // SNMP, SSH, NONE
    val credentialVaultProfileId: String? = null,
    val pollingIntervalSeconds: Int = 30, // 10, 30, 60, 0 (Off)
    val pinnedCertFingerprint: String? = null,
    val lastSeenEpochMs: Long = 0L,
    val lastStatus: String = "UNKNOWN", // ONLINE, DEGRADED, UNREACHABLE, UNKNOWN
    val modelFirmware: String = "",
    val serialNumber: String = "",
    val uptimeSeconds: Long = 0L,
    val cpuPercent: Int = 0,
    val memoryPercent: Int = 0,
    val diskPercent: Int = 0,
    val activeSessions: Long = 0L,
    val temperatureCelsius: Double? = null,
    val haState: String = "STANDALONE" // PRIMARY_ACTIVE, STANDBY, STANDALONE, SYNC_DEGRADED
)

@Dao
interface FirewallDeviceDao {
    @Query("SELECT * FROM firewall_devices WHERE workspaceId = :workspaceId ORDER BY name ASC")
    fun getFirewallsForWorkspace(workspaceId: String): Flow<List<FirewallDeviceEntity>>

    @Query("SELECT * FROM firewall_devices WHERE workspaceId = :workspaceId ORDER BY name ASC")
    suspend fun getFirewallsListForWorkspace(workspaceId: String): List<FirewallDeviceEntity>

    @Query("SELECT * FROM firewall_devices ORDER BY name ASC")
    fun getAllFirewalls(): Flow<List<FirewallDeviceEntity>>

    @Query("SELECT * FROM firewall_devices WHERE id = :id LIMIT 1")
    suspend fun getFirewallById(id: String): FirewallDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(device: FirewallDeviceEntity)

    @Query("DELETE FROM firewall_devices WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM firewall_devices WHERE workspaceId = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    @Query("SELECT COUNT(*) FROM firewall_devices WHERE workspaceId = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
