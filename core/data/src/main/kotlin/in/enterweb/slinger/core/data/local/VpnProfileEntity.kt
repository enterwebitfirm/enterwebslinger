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
    tableName = "vpn_profiles",
    indices = [Index(value = ["workspaceId"])]
)
data class VpnProfileEntity(
    @PrimaryKey val id: String,
    val workspaceId: String = "default_workspace",
    val profileName: String,
    val protocol: String, // WIREGUARD, OPENVPN, SSL_VPN, IKEV2, L2TP_IPSEC, PPTP
    val remoteHost: String,
    val remotePort: Int,
    val configJson: String,
    val secretVaultAlias: String? = null,
    val splitTunnelMode: String = "BYPASS", // BYPASS or ROUTE_ONLY
    val splitTunnelPackagesJson: String = "[]",
    val customDns: String = "1.1.1.1, 8.8.8.8",
    val customMtu: Int = 1420,
    val lanBypass: Boolean = true,
    val autoReconnect: Boolean = true,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val lastUsedEpochMs: Long? = null
)

@Dao
interface VpnProfileDao {
    @Query("SELECT * FROM vpn_profiles WHERE workspaceId = :workspaceId ORDER BY lastUsedEpochMs DESC, createdAtEpochMs DESC")
    fun getProfilesForWorkspace(workspaceId: String): Flow<List<VpnProfileEntity>>

    @Query("SELECT * FROM vpn_profiles WHERE workspaceId = :workspaceId ORDER BY lastUsedEpochMs DESC, createdAtEpochMs DESC")
    suspend fun getProfilesListForWorkspace(workspaceId: String): List<VpnProfileEntity>

    @Query("SELECT * FROM vpn_profiles ORDER BY lastUsedEpochMs DESC, createdAtEpochMs DESC")
    fun getAllProfiles(): Flow<List<VpnProfileEntity>>

    @Query("SELECT * FROM vpn_profiles WHERE id = :id")
    suspend fun getProfileById(id: String): VpnProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(profile: VpnProfileEntity)

    @Query("DELETE FROM vpn_profiles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM vpn_profiles WHERE workspaceId = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)

    @Query("SELECT COUNT(*) FROM vpn_profiles WHERE workspaceId = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
