package `in`.enterweb.slinger.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "workspaces")
data class WorkspaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val clientCode: String,
    val subnetHint: String? = null,
    val colorHex: Long = 0xFF00E5FF,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isDefault: Boolean = false
) {
    companion object {
        const val DEFAULT_WORKSPACE_ID = "default_workspace"

        fun createDefault(): WorkspaceEntity = WorkspaceEntity(
            id = DEFAULT_WORKSPACE_ID,
            name = "Personal / Default Lab",
            clientCode = "DEFAULT",
            subnetHint = "192.168.1.0/24",
            colorHex = 0xFF00E5FF,
            notes = "Default isolated lab workspace",
            createdAt = 0L,
            isDefault = true
        )
    }
}
