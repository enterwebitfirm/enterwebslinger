package `in`.enterweb.slinger.core.data.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import `in`.enterweb.slinger.core.data.export.SafReportExporter
import `in`.enterweb.slinger.core.data.export.SafReportExporterImpl
import `in`.enterweb.slinger.core.data.local.AuditLogDao
import `in`.enterweb.slinger.core.data.local.ExternalStatusFeedDao
import `in`.enterweb.slinger.core.data.local.HostKeyFingerprintDao
import `in`.enterweb.slinger.core.data.local.HostProfileDao
import `in`.enterweb.slinger.core.data.local.HostWatchDao
import `in`.enterweb.slinger.core.data.local.IncidentCaseDao
import `in`.enterweb.slinger.core.data.local.OfflineAssetDao
import `in`.enterweb.slinger.core.data.local.PinnedCertificateDao
import `in`.enterweb.slinger.core.data.local.RoamingEventDao
import `in`.enterweb.slinger.core.data.local.RunbookDao
import `in`.enterweb.slinger.core.data.local.SlingerDatabase
import `in`.enterweb.slinger.core.data.local.SpeedTestDao
import `in`.enterweb.slinger.core.data.local.VaultCredentialDao
import `in`.enterweb.slinger.core.data.local.VaultStorageAdapterImpl
import `in`.enterweb.slinger.core.data.local.VpnProfileDao
import `in`.enterweb.slinger.core.data.local.WorkspaceDao
import `in`.enterweb.slinger.core.security.VaultStorageAdapter
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindSafReportExporter(impl: SafReportExporterImpl): SafReportExporter

    @Binds
    @Singleton
    abstract fun bindVaultStorageAdapter(impl: VaultStorageAdapterImpl): VaultStorageAdapter

    companion object {
        @Provides
        @Singleton
        fun provideSlingerDatabase(@ApplicationContext context: Context): SlingerDatabase {
            return Room.databaseBuilder(
                context,
                SlingerDatabase::class.java,
                "slinger_db"
            )
                .fallbackToDestructiveMigration()
                .build()
        }

        @Provides
        fun provideHostProfileDao(database: SlingerDatabase): HostProfileDao = database.hostProfileDao()

        @Provides
        fun provideRunbookDao(database: SlingerDatabase): RunbookDao = database.runbookDao()

        @Provides
        fun provideVaultCredentialDao(database: SlingerDatabase): VaultCredentialDao = database.vaultCredentialDao()

        @Provides
        fun provideHostWatchDao(database: SlingerDatabase): HostWatchDao = database.hostWatchDao()

        @Provides
        fun provideSpeedTestDao(database: SlingerDatabase): SpeedTestDao = database.speedTestDao()

        @Provides
        fun provideHostKeyFingerprintDao(database: SlingerDatabase): HostKeyFingerprintDao = database.hostKeyFingerprintDao()

        @Provides
        fun providePinnedCertificateDao(database: SlingerDatabase): PinnedCertificateDao = database.pinnedCertificateDao()

        @Provides
        fun provideRoamingEventDao(database: SlingerDatabase): RoamingEventDao = database.roamingEventDao()

        @Provides
        fun provideExternalStatusFeedDao(database: SlingerDatabase): ExternalStatusFeedDao = database.externalStatusFeedDao()

        @Provides
        fun provideAuditLogDao(database: SlingerDatabase): AuditLogDao = database.auditLogDao()

        @Provides
        fun provideIncidentCaseDao(database: SlingerDatabase): IncidentCaseDao = database.incidentCaseDao()

        @Provides
        fun provideWorkspaceDao(database: SlingerDatabase): WorkspaceDao = database.workspaceDao()

        @Provides
        fun provideOfflineAssetDao(database: SlingerDatabase): OfflineAssetDao = database.offlineAssetDao()

        @Provides
        fun provideVpnProfileDao(database: SlingerDatabase): VpnProfileDao = database.vpnProfileDao()

        @Provides
        fun provideFirewallDeviceDao(database: SlingerDatabase): `in`.enterweb.slinger.core.data.local.FirewallDeviceDao = database.firewallDeviceDao()

        @Provides
        fun provideOperateDeviceDao(database: SlingerDatabase): `in`.enterweb.slinger.core.data.local.OperateDeviceDao = database.operateDeviceDao()

        @Provides
        fun provideCommandSnippetDao(database: SlingerDatabase): `in`.enterweb.slinger.core.data.local.CommandSnippetDao = database.commandSnippetDao()

        @Provides
        fun provideDeviceConfigBackupDao(database: SlingerDatabase): `in`.enterweb.slinger.core.data.local.DeviceConfigBackupDao = database.deviceConfigBackupDao()

        @Provides
        fun provideAiChatThreadDao(database: SlingerDatabase): `in`.enterweb.slinger.core.data.local.AiChatThreadDao = database.aiChatThreadDao()

        @Provides
        fun provideAiChatMessageDao(database: SlingerDatabase): `in`.enterweb.slinger.core.data.local.AiChatMessageDao = database.aiChatMessageDao()

        @Provides
        @Singleton
        fun provideOuiDatabaseRepository(@ApplicationContext context: Context): `in`.enterweb.slinger.core.data.repository.OuiDatabaseRepository =
            `in`.enterweb.slinger.core.data.repository.OuiDatabaseRepository(context)
    }
}
