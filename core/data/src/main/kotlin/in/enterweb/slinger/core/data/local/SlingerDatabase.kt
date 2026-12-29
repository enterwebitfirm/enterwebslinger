package `in`.enterweb.slinger.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        HostProfileEntity::class,
        RunbookEntity::class,
        VaultCredentialEntity::class,
        HostWatchTargetEntity::class,
        SpeedTestResultEntity::class,
        HostKeyFingerprintEntity::class,
        PinnedCertificateEntity::class,
        RoamingEventEntity::class,
        ExternalStatusFeedEntity::class,
        WorkspaceEntity::class,
        OfflineAssetEntity::class,
        VpnProfileEntity::class,
        AuditLogEntryEntity::class,
        IncidentCaseEntity::class,
        IncidentEvidenceEntity::class,
        FirewallDeviceEntity::class,
        OperateDeviceEntity::class,
        CommandSnippetEntity::class,
        DeviceConfigBackupEntity::class,
        AiChatThreadEntity::class,
        AiChatMessageEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class SlingerDatabase : RoomDatabase() {
    abstract fun hostProfileDao(): HostProfileDao
    abstract fun runbookDao(): RunbookDao
    abstract fun vaultCredentialDao(): VaultCredentialDao
    abstract fun hostWatchDao(): HostWatchDao
    abstract fun speedTestDao(): SpeedTestDao
    abstract fun hostKeyFingerprintDao(): HostKeyFingerprintDao
    abstract fun pinnedCertificateDao(): PinnedCertificateDao
    abstract fun roamingEventDao(): RoamingEventDao
    abstract fun externalStatusFeedDao(): ExternalStatusFeedDao
    abstract fun workspaceDao(): WorkspaceDao
    abstract fun offlineAssetDao(): OfflineAssetDao
    abstract fun vpnProfileDao(): VpnProfileDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun incidentCaseDao(): IncidentCaseDao
    abstract fun firewallDeviceDao(): FirewallDeviceDao
    abstract fun operateDeviceDao(): OperateDeviceDao
    abstract fun commandSnippetDao(): CommandSnippetDao
    abstract fun deviceConfigBackupDao(): DeviceConfigBackupDao
    abstract fun aiChatThreadDao(): AiChatThreadDao
    abstract fun aiChatMessageDao(): AiChatMessageDao
}
