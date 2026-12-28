package com.rafiullah.rafinet.core.vpn

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.rafiullah.rafinet.core.model.VpnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@RequiresApi(Build.VERSION_CODES.N)
class RafiNetTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onStartListening() {
        super.onStartListening()
        updateTileState(RafiNetVpnService.vpnStatusFlow.value.state)
        scope.launch {
            RafiNetVpnService.vpnStatusFlow.collect { status ->
                updateTileState(status.state)
            }
        }
    }

    override fun onClick() {
        super.onClick()
        val current = RafiNetVpnService.vpnStatusFlow.value.state
        if (current == VpnState.CONNECTED || current == VpnState.CONNECTING || current == VpnState.RECONNECTING) {
            RafiNetVpnService.stop(this)
        } else {
            RafiNetVpnService.start(this)
        }
    }

    private fun updateTileState(state: VpnState) {
        val tile = qsTile ?: return
        when (state) {
            VpnState.CONNECTED -> {
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = "Connected"
            }
            VpnState.CONNECTING -> {
                tile.state = Tile.STATE_UNAVAILABLE
                tile.subtitle = "Connecting..."
            }
            VpnState.RECONNECTING, VpnState.KILL_SWITCH_ACTIVE -> {
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = "Kill Switch"
            }
            VpnState.DISCONNECTED, VpnState.FAILED -> {
                tile.state = Tile.STATE_INACTIVE
                tile.subtitle = "Disconnected"
            }
        }
        tile.updateTile()
    }

    override fun onStopListening() {
        super.onStopListening()
        scope.cancel()
    }
}
