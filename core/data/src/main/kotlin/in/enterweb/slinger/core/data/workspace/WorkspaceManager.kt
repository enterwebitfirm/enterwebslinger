package `in`.enterweb.slinger.core.data.workspace

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostWatchDao
import `in`.enterweb.slinger.core.data.local.RunbookDao
import `in`.enterweb.slinger.core.data.local.SpeedTestDao
import `in`.enterweb.slinger.core.data.local.VaultCredentialDao
import `in`.enterweb.slinger.core.data.local.WorkspaceDao
import `in`.enterweb.slinger.core.data.local.WorkspaceEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class WorkspaceItemCounts(
    val hostsCount: Int = 0,
    val credentialsCount: Int = 0,
    val watchersCount: Int = 0,
    val runbooksCount: Int = 0,
    val speedTestsCount: Int = 0
)

@Singleton
class WorkspaceManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workspaceDao: WorkspaceDao,
    private val hostProfileDao: HostProfileDao,
    private val vaultCredentialDao: VaultCredentialDao,
    private val hostWatchDao: HostWatchDao,
    private val runbookDao: RunbookDao,
    private val speedTestDao: SpeedTestDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences("slinger_workspace_prefs", Context.MODE_PRIVATE)
    }

    private val _activeWorkspaceId = MutableStateFlow(
        prefs.getString(KEY_ACTIVE_WORKSPACE_ID, WorkspaceEntity.DEFAULT_WORKSPACE_ID)
            ?: WorkspaceEntity.DEFAULT_WORKSPACE_ID
    )
    val activeWorkspaceId: StateFlow<String> = _activeWorkspaceId.asStateFlow()

    val workspaces: StateFlow<List<WorkspaceEntity>> = workspaceDao.getAllWorkspaces()
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = listOf(WorkspaceEntity.createDefault())
        )

    val activeWorkspace: StateFlow<WorkspaceEntity> = combine(
        workspaces,
        _activeWorkspaceId
    ) { list, id ->
        list.firstOrNull { it.id == id }
            ?: list.firstOrNull { it.isDefault }
            ?: WorkspaceEntity.createDefault()
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = WorkspaceEntity.createDefault()
    )

    init {
        scope.launch {
            if (workspaceDao.getWorkspaceCount() == 0) {
                workspaceDao.insertOrUpdate(WorkspaceEntity.createDefault())
            }
        }
    }

    fun setActiveWorkspace(workspaceId: String) {
        prefs.edit { putString(KEY_ACTIVE_WORKSPACE_ID, workspaceId) }
        _activeWorkspaceId.value = workspaceId
    }

    suspend fun createWorkspace(
        name: String,
        clientCode: String,
        subnetHint: String? = null,
        colorHex: Long = 0xFF00E5FF,
        notes: String = ""
    ): WorkspaceEntity {
        val cleanName = name.trim()
        val cleanCode = clientCode.trim().uppercase()
        require(cleanName.isNotEmpty()) { "Workspace name must not be blank." }
        require(cleanCode.isNotEmpty()) { "Workspace client code must not be blank." }
        val workspace = WorkspaceEntity(
            id = "ws_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            name = cleanName,
            clientCode = cleanCode,
            subnetHint = subnetHint?.trim()?.ifEmpty { null },
            colorHex = colorHex,
            notes = notes.trim(),
            createdAt = System.currentTimeMillis(),
            isDefault = false
        )
        workspaceDao.insertOrUpdate(workspace)
        return workspace
    }

    suspend fun updateWorkspace(workspace: WorkspaceEntity) {
        workspaceDao.insertOrUpdate(workspace)
    }

    suspend fun deleteWorkspace(workspaceId: String): Boolean {
        if (workspaceId == WorkspaceEntity.DEFAULT_WORKSPACE_ID) {
            return false // Cannot delete default workspace
        }
        val target = workspaceDao.getWorkspaceById(workspaceId)
        if (target == null || target.isDefault) {
            return false
        }

        // Delete all tenant-scoped data
        hostProfileDao.deleteByWorkspace(workspaceId)
        vaultCredentialDao.deleteByWorkspace(workspaceId)
        hostWatchDao.deleteByWorkspace(workspaceId)
        runbookDao.deleteByWorkspace(workspaceId)
        speedTestDao.clearHistoryByWorkspace(workspaceId)

        // Delete workspace itself
        workspaceDao.deleteWorkspace(workspaceId)

        // Switch to default workspace if deleting active workspace
        if (_activeWorkspaceId.value == workspaceId) {
            setActiveWorkspace(WorkspaceEntity.DEFAULT_WORKSPACE_ID)
        }
        return true
    }

    suspend fun getItemCounts(workspaceId: String): WorkspaceItemCounts {
        return WorkspaceItemCounts(
            hostsCount = hostProfileDao.countByWorkspace(workspaceId),
            credentialsCount = vaultCredentialDao.countByWorkspace(workspaceId),
            watchersCount = hostWatchDao.countByWorkspace(workspaceId),
            runbooksCount = runbookDao.countByWorkspace(workspaceId),
            speedTestsCount = speedTestDao.countByWorkspace(workspaceId)
        )
    }

    companion object {
        private const val KEY_ACTIVE_WORKSPACE_ID = "key_active_workspace_id"
    }
}
