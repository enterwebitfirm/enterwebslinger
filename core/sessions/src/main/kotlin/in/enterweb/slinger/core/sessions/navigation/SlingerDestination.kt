@file:OptIn(kotlinx.serialization.InternalSerializationApi::class)

package `in`.enterweb.slinger.core.sessions.navigation

import kotlinx.serialization.Serializable

sealed interface SlingerDestination {
    @Serializable
    data object AuthGate : SlingerDestination

    @Serializable
    data object Pulse : SlingerDestination

    @Serializable
    data object Probe : SlingerDestination

    @Serializable
    data object Operate : SlingerDestination

    @Serializable
    data object TermuxLinux : SlingerDestination

    @Serializable
    data object Defend : SlingerDestination

    @Serializable
    data object AIOps : SlingerDestination

    @Serializable
    data object SettingsHub : SlingerDestination

    @Serializable
    data object WorkspaceManagerDest : SlingerDestination

    @Serializable
    data object BackupRestoreDest : SlingerDestination

    @Serializable
    data object OfflineAssetsDest : SlingerDestination

    @Serializable
    data object NetworkRoutingDest : SlingerDestination

    @Serializable
    data class EntityDetail(val entityType: String, val entityValue: String) : SlingerDestination
}
