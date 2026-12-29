package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "offline_assets")
data class OfflineAssetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val status: String, // INSTALLED, UPDATING, OUTDATED, NOT_INSTALLED, ERROR
    val version: String,
    val recordCount: Long,
    val diskSizeMb: Float,
    val checksumSha256: String,
    val sourceUrl: String,
    val lastUpdatedEpochMs: Long,
    val errorMessage: String? = null
)

@Dao
interface OfflineAssetDao {

    @Query("SELECT * FROM offline_assets ORDER BY name ASC")
    fun getAllAssets(): Flow<List<OfflineAssetEntity>>

    @Query("SELECT * FROM offline_assets ORDER BY name ASC")
    suspend fun getAssetsList(): List<OfflineAssetEntity>

    @Query("SELECT * FROM offline_assets WHERE id = :id LIMIT 1")
    suspend fun getAssetById(id: String): OfflineAssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(asset: OfflineAssetEntity)

    @Query("UPDATE offline_assets SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, errorMessage: String? = null)

    @Query("DELETE FROM offline_assets WHERE id = :id")
    suspend fun deleteById(id: String)
}
