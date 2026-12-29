package `in`.enterweb.slinger.feature.operate.engine

import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupDao
import `in`.enterweb.slinger.core.data.local.DeviceConfigBackupEntity
import `in`.enterweb.slinger.core.data.repository.AuditLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class BackupDiffComparison(
    val deviceName: String,
    val goldenBackup: DeviceConfigBackupEntity?,
    val currentBackup: DeviceConfigBackupEntity,
    val diffResult: ConfigDiffResult
)

@Singleton
class ConfigBackupEngine @Inject constructor(
    private val deviceConfigBackupDao: DeviceConfigBackupDao,
    private val terminalEngine: TerminalEngine,
    private val batchAutomationEngine: BatchAutomationEngine,
    private val auditLogRepository: AuditLogRepository
) {

    fun getBackupsForDevice(workspaceId: String, deviceId: String): Flow<List<DeviceConfigBackupEntity>> =
        deviceConfigBackupDao.getBackupsByDevice(workspaceId, deviceId)

    suspend fun captureDeviceConfigViaSsh(
        workspaceId: String = "default_workspace",
        deviceId: String,
        deviceName: String,
        vendor: String,
        host: String,
        port: Int = 22,
        user: String = "admin",
        password: String? = null,
        command: String = "show running-config"
    ): DeviceConfigBackupEntity = withContext(Dispatchers.IO) {
        val configOutput = terminalEngine.executeSshCommand(
            host = host,
            port = port,
            username = user,
            password = password,
            command = command
        )

        val checksum = sha256Hex(configOutput)
        val backupId = "bak-${UUID.randomUUID().toString().take(8)}"

        val existingGolden = deviceConfigBackupDao.getGoldenBackupForDevice(workspaceId, deviceId)
        val isFirst = existingGolden == null

        val entity = DeviceConfigBackupEntity(
            id = backupId,
            workspaceId = workspaceId,
            deviceId = deviceId,
            deviceName = deviceName,
            vendor = vendor,
            configContent = configOutput,
            checksumSha256 = checksum,
            isGolden = isFirst,
            capturedAtEpochMs = System.currentTimeMillis()
        )

        deviceConfigBackupDao.insertOrUpdate(entity)

        auditLogRepository.recordEvent(
            category = "CONFIG_BACKUP",
            target = "$deviceName ($host)",
            actionSummary = "Captured Running Config Backup",
            diffOrPayload = "SHA256: $checksum Lines: ${configOutput.lines().size}",
            outcome = "SUCCESS"
        )

        entity
    }

    suspend fun compareWithGolden(
        workspaceId: String,
        deviceId: String,
        currentBackupId: String
    ): BackupDiffComparison? = withContext(Dispatchers.IO) {
        val golden = deviceConfigBackupDao.getGoldenBackupForDevice(workspaceId, deviceId)
        val current = deviceConfigBackupDao.getLatestBackupForDevice(workspaceId, deviceId) ?: return@withContext null

        val goldenContent = golden?.configContent ?: ""
        val diff = batchAutomationEngine.computeMyersDiff(goldenContent, current.configContent)

        BackupDiffComparison(
            deviceName = current.deviceName,
            goldenBackup = golden,
            currentBackup = current,
            diffResult = diff
        )
    }

    suspend fun setBackupAsGolden(workspaceId: String, deviceId: String, backupId: String) = withContext(Dispatchers.IO) {
        deviceConfigBackupDao.clearGoldenForDevice(workspaceId, deviceId)
        deviceConfigBackupDao.setAsGolden(backupId)

        auditLogRepository.recordEvent(
            category = "CONFIG_BACKUP",
            target = deviceId,
            actionSummary = "Marked Backup as Golden Snapshot",
            diffOrPayload = "Backup ID: $backupId",
            outcome = "SUCCESS"
        )
    }

    suspend fun deleteBackup(backupId: String) = withContext(Dispatchers.IO) {
        deviceConfigBackupDao.deleteById(backupId)
    }

    private fun sha256Hex(text: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
