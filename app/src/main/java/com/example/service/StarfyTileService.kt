package com.example.service

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.VpnQuickStore
import com.example.model.ConnectionState
import com.example.model.VpnServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Android Control Panel / Quick Settings Tile ("панель управления") allowing one-tap
 * turning on and off of Starfy VPN with a minimalist monochrome star icon.
 */
class StarfyTileService : TileService() {

    private var listeningJob: Job? = null
    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onTileAdded() {
        super.onTileAdded()
        renderTileState(
            state = StarfyVpnService.connectionState.value,
            activeServer = StarfyVpnService.currentConnectedServer.value
        )
    }

    override fun onStartListening() {
        super.onStartListening()
        listeningJob?.cancel()
        listeningJob = tileScope.launch {
            combine(
                StarfyVpnService.connectionState,
                StarfyVpnService.currentConnectedServer
            ) { state, activeServer ->
                state to activeServer
            }.collect { (state, activeServer) ->
                renderTileState(state, activeServer)
            }
        }
    }

    override fun onStopListening() {
        listeningJob?.cancel()
        listeningJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val currentState = StarfyVpnService.connectionState.value

        when (currentState) {
            ConnectionState.CONNECTED,
            ConnectionState.CONNECTING -> {
                StarfyVpnService.stopVpn(applicationContext)
                renderTileState(ConnectionState.DISCONNECTING, StarfyVpnService.currentConnectedServer.value)
            }

            ConnectionState.DISCONNECTED -> {
                val targetServer = VpnQuickStore.resolveQuickConnectServer(applicationContext)
                val needsPermission = VpnService.prepare(applicationContext) != null

                if (targetServer != null && !needsPermission) {
                    StarfyVpnService.startVpn(applicationContext, targetServer)
                    renderTileState(ConnectionState.CONNECTING, targetServer)
                } else {
                    if (isLocked) {
                        unlockAndRun { openAppForQuickToggle() }
                    } else {
                        openAppForQuickToggle()
                    }
                }
            }

            ConnectionState.DISCONNECTING -> Unit
        }
    }

    override fun onDestroy() {
        listeningJob?.cancel()
        super.onDestroy()
    }

    private fun openAppForQuickToggle() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_QUICK_TOGGLE
            putExtra(MainActivity.EXTRA_QUICK_TOGGLE, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                2001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    private fun renderTileState(state: ConnectionState, activeServer: VpnServer?) {
        val tile = qsTile ?: return
        val savedServer = activeServer ?: VpnQuickStore.resolveQuickConnectServer(applicationContext)

        tile.icon = Icon.createWithResource(this, R.drawable.ic_qs_starfy)

        when (state) {
            ConnectionState.CONNECTED -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.label = getString(R.string.qs_tile_label)
                    tile.subtitle = savedServer?.name ?: getString(R.string.qs_tile_subtitle_on)
                } else {
                    tile.label = getString(R.string.qs_tile_label_active)
                }
                tile.contentDescription = getString(R.string.qs_tile_content_desc_active)
            }

            ConnectionState.CONNECTING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.qs_tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_subtitle_connecting)
                }
                tile.contentDescription = getString(R.string.qs_tile_content_desc_active)
            }

            ConnectionState.DISCONNECTING -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.qs_tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_subtitle_disconnecting)
                }
                tile.contentDescription = getString(R.string.qs_tile_content_desc_inactive)
            }

            ConnectionState.DISCONNECTED -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.qs_tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = savedServer?.name ?: getString(R.string.qs_tile_subtitle_off)
                }
                tile.contentDescription = getString(R.string.qs_tile_content_desc_inactive)
            }
        }

        tile.updateTile()
    }

    enum class AddTileOutcome {
        ADDED,
        ALREADY_ADDED,
        NEEDS_MANUAL_ADD,
        DISMISSED
    }

    companion object {
        fun requestSync(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, StarfyTileService::class.java)
                )
            } catch (_: Throwable) {
                // Safe no-op in unit test or unsupported OEM environments
            }
        }

        fun requestAddTileToControlPanel(
            context: Context,
            onOutcome: (AddTileOutcome) -> Unit
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val statusBarManager = context.getSystemService(StatusBarManager::class.java)
                if (statusBarManager == null) {
                    onOutcome(AddTileOutcome.NEEDS_MANUAL_ADD)
                    return
                }
                try {
                    statusBarManager.requestAddTileService(
                        ComponentName(context, StarfyTileService::class.java),
                        context.getString(R.string.qs_tile_label),
                        Icon.createWithResource(context, R.drawable.ic_qs_starfy),
                        ContextCompat.getMainExecutor(context)
                    ) { resultCode ->
                        val outcome = when (resultCode) {
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> AddTileOutcome.ADDED
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> AddTileOutcome.ALREADY_ADDED
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> AddTileOutcome.DISMISSED
                            else -> AddTileOutcome.NEEDS_MANUAL_ADD
                        }
                        onOutcome(outcome)
                    }
                } catch (_: Throwable) {
                    onOutcome(AddTileOutcome.NEEDS_MANUAL_ADD)
                }
            } else {
                onOutcome(AddTileOutcome.NEEDS_MANUAL_ADD)
            }
        }
    }
}
