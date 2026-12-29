package `in`.enterweb.slinger.tiles

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dagger.hilt.android.AndroidEntryPoint
import `in`.enterweb.slinger.MainActivity
import `in`.enterweb.slinger.core.network.vpn.VpnStateTracker
import `in`.enterweb.slinger.core.sessions.registry.ActiveSessionRegistry
import `in`.enterweb.slinger.core.sessions.registry.SessionType
import `in`.enterweb.slinger.services.SlingerVpnService
import javax.inject.Inject

@AndroidEntryPoint
class SlingerVpnTileService : TileService() {

    @Inject
    lateinit var activeSessionRegistry: ActiveSessionRegistry

    @Inject
    lateinit var vpnStateTracker: VpnStateTracker

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val isConnected = vpnStateTracker.state.value.isConnected ||
            activeSessionRegistry.activeSessions.value.any { it.sessionType is SessionType.VpnTunnel }

        if (isConnected) {
            val disconnectIntent = Intent(this, SlingerVpnService::class.java).apply {
                action = SlingerVpnService.ACTION_DISCONNECT
            }
            startService(disconnectIntent)
        } else {
            val appIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = android.app.PendingIntent.getActivity(
                this,
                0,
                appIntent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        }
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val isConnected = vpnStateTracker.state.value.isConnected ||
            activeSessionRegistry.activeSessions.value.any { it.sessionType is SessionType.VpnTunnel }

        tile.state = if (isConnected) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Slinger VPN"
        tile.subtitle = if (isConnected) {
            val name = vpnStateTracker.state.value.profileName.ifBlank { "Active" }
            name
        } else {
            "Disconnected"
        }
        tile.updateTile()
    }
}
