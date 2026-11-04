package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.data.VpnQuickStore
import com.example.model.ConnectionState
import com.example.service.StarfyVpnService

/**
 * Lightweight zero-UI trampoline activity invoked by the "Вкл / Выкл VPN" launcher/home-screen
 * shortcut so users can turn Starfy VPN on and off in a single tap without opening the full app.
 */
class VpnQuickToggleActivity : ComponentActivity() {

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val server = VpnQuickStore.resolveQuickConnectServer(applicationContext)
            if (server != null) {
                StarfyVpnService.startVpn(applicationContext, server)
                Toast.makeText(
                    applicationContext,
                    getString(R.string.quick_toggle_connecting_toast, server.name),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            Toast.makeText(
                applicationContext,
                getString(R.string.vpn_permission_required_toast),
                Toast.LENGTH_SHORT
            ).show()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        when (StarfyVpnService.connectionState.value) {
            ConnectionState.CONNECTED,
            ConnectionState.CONNECTING -> {
                StarfyVpnService.stopVpn(applicationContext)
                Toast.makeText(
                    applicationContext,
                    getString(R.string.quick_toggle_disconnected_toast),
                    Toast.LENGTH_SHORT
                ).show()
                finish()
            }

            ConnectionState.DISCONNECTED -> {
                val server = VpnQuickStore.resolveQuickConnectServer(applicationContext)
                if (server == null) {
                    val openMain = Intent(this, MainActivity::class.java).apply {
                        action = MainActivity.ACTION_QUICK_TOGGLE
                        putExtra(MainActivity.EXTRA_QUICK_TOGGLE, true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    startActivity(openMain)
                    finish()
                } else {
                    val prepareIntent = VpnService.prepare(this)
                    if (prepareIntent != null) {
                        vpnPermissionLauncher.launch(prepareIntent)
                    } else {
                        StarfyVpnService.startVpn(applicationContext, server)
                        Toast.makeText(
                            applicationContext,
                            getString(R.string.quick_toggle_connecting_toast, server.name),
                            Toast.LENGTH_SHORT
                        ).show()
                        finish()
                    }
                }
            }

            ConnectionState.DISCONNECTING -> {
                finish()
            }
        }
    }

    companion object {
        private const val PINNED_SHORTCUT_ID = "starfy_vpn_pinned_toggle"
        const val ACTION_QUICK_TOGGLE_SHORTCUT = "com.example.starfy.ACTION_QUICK_TOGGLE_SHORTCUT"

        fun requestPinToggleShortcut(context: Context): Boolean {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                return false
            }
            val toggleIntent = Intent(context, VpnQuickToggleActivity::class.java).apply {
                action = ACTION_QUICK_TOGGLE_SHORTCUT
            }
            val shortcutInfo = ShortcutInfoCompat.Builder(context, PINNED_SHORTCUT_ID)
                .setShortLabel(context.getString(R.string.shortcut_toggle_short_label))
                .setLongLabel(context.getString(R.string.shortcut_toggle_long_label))
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_vpn_toggle))
                .setIntent(toggleIntent)
                .build()

            return ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
        }
    }
}
