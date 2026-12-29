package `in`.enterweb.slinger.core.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SpeedTestDao {

    @Query("SELECT * FROM speed_test_results ORDER BY timestampEpochMs DESC LIMIT 50")
    fun getRecentSpeedTests(): Flow<List<SpeedTestResultEntity>>

    @Query("SELECT * FROM speed_test_results WHERE workspaceId = :workspaceId ORDER BY timestampEpochMs DESC LIMIT 50")
    fun getRecentSpeedTestsByWorkspace(workspaceId: String): Flow<List<SpeedTestResultEntity>>

    @Query("SELECT * FROM speed_test_results WHERE workspaceId = :workspaceId ORDER BY timestampEpochMs DESC LIMIT 1")
    suspend fun getLatestSpeedTestForWorkspace(workspaceId: String): SpeedTestResultEntity?

    @Query("SELECT * FROM speed_test_results ORDER BY timestampEpochMs DESC LIMIT 1")
    suspend fun getLatestSpeedTest(): SpeedTestResultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSpeedTest(result: SpeedTestResultEntity): Long

    @Query("DELETE FROM speed_test_results WHERE workspaceId = :workspaceId")
    suspend fun clearHistoryByWorkspace(workspaceId: String)

    @Query("DELETE FROM speed_test_results")
    suspend fun clearAllHistory()

    @Query("SELECT COUNT(*) FROM speed_test_results WHERE workspaceId = :workspaceId")
    suspend fun countByWorkspace(workspaceId: String): Int
}
