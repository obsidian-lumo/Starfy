package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.model.ConnectionState
import com.example.model.DpiBypassMode
import com.example.model.VpnServer
import com.example.model.VpnTrafficStats
import com.example.vpn.VpnBypassEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream

class StarfyVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private var serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var statsJob: Job? = null
    private var coreController: libv2ray.CoreController? = null

    companion object {
        const val ACTION_CONNECT = "com.example.starfy.CONNECT"
        const val ACTION_DISCONNECT = "com.example.starfy.DISCONNECT"
        const val EXTRA_SERVER_ID = "extra_server_id"
        const val EXTRA_SERVER_NAME = "extra_server_name"
        const val EXTRA_SERVER_ADDR = "extra_server_addr"
        const val EXTRA_SERVER_FLAG = "extra_server_flag"
        const val EXTRA_SERVER_PROTO = "extra_server_proto"

        var pendingServerConfig: String? = null

        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "starfy_vpn_channel"

        private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
        val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

        private val _currentConnectedServer = MutableStateFlow<VpnServer?>(null)
        val currentConnectedServer: StateFlow<VpnServer?> = _currentConnectedServer.asStateFlow()

        private val _trafficStats = MutableStateFlow(VpnTrafficStats())
        val trafficStats: StateFlow<VpnTrafficStats> = _trafficStats.asStateFlow()

        fun startVpn(context: Context, server: VpnServer) {
            pendingServerConfig = server.rawConfig
            val intent = Intent(context, StarfyVpnService::class.java).apply {
                action = ACTION_CONNECT
                putExtra(EXTRA_SERVER_ID, server.id)
                putExtra(EXTRA_SERVER_NAME, server.name)
                putExtra(EXTRA_SERVER_ADDR, server.address)
                putExtra(EXTRA_SERVER_FLAG, server.flag)
                putExtra(EXTRA_SERVER_PROTO, server.protocol)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopVpn(context: Context) {
            val intent = Intent(context, StarfyVpnService::class.java).apply {
                action = ACTION_DISCONNECT
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotification = buildNotification("Инициализация Starfy...")
        startForegroundWithType(initialNotification)

        when (intent?.action) {
            ACTION_CONNECT -> {
                val serverName = intent.getStringExtra(EXTRA_SERVER_NAME) ?: "Сервер Starfy"
                val serverAddr = intent.getStringExtra(EXTRA_SERVER_ADDR) ?: "185.242.19.9"
                val serverFlag = intent.getStringExtra(EXTRA_SERVER_FLAG) ?: "✦"
                val serverProto = intent.getStringExtra(EXTRA_SERVER_PROTO) ?: "VLESS"
                val serverId = intent.getStringExtra(EXTRA_SERVER_ID) ?: "srv_default"

                val server = VpnServer(
                    id = serverId,
                    name = serverName,
                    countryCode = "EU",
                    flag = serverFlag,
                    protocol = serverProto,
                    network = "tcp",
                    security = "reality",
                    address = serverAddr,
                    port = 443,
                    rawConfig = pendingServerConfig
                )

                val connectingNotification = buildNotification("Подключение к $serverFlag $serverName...")
                startForegroundWithType(connectingNotification)

                connectTunnel(server)
            }
            ACTION_DISCONNECT -> {
                disconnectTunnel()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                0
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun initCoreAssets(): Boolean {
        var hasGeoFiles = false
        try {
            try {
                android.system.Os.setenv("GOGC", "25", true)
                android.system.Os.setenv("GODEBUG", "madvdontneed=1", true)
            } catch (_: Throwable) {
                // ignore on older Android versions
            }

            val filesDir = applicationContext.filesDir
            val assetList = try {
                assets.list("")?.toSet() ?: emptySet()
            } catch (_: Exception) {
                emptySet()
            }

            val geoNames = listOf("geoip.dat", "geosite.dat")
            geoNames.forEach { filename ->
                val targetFile = File(filesDir, filename)
                if ((!targetFile.exists() || targetFile.length() == 0L) && filename in assetList) {
                    assets.open(filename).use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
            hasGeoFiles = geoNames.all { File(filesDir, it).let { f -> f.exists() && f.length() > 0L } }
            libv2ray.Libv2ray.initCoreEnv(filesDir.absolutePath, "")
        } catch (e: Exception) {
            Log.e("StarfyVpnService", "Asset copy error: ${e.message}")
            libv2ray.Libv2ray.initCoreEnv(applicationContext.filesDir.absolutePath, "")
        }
        return hasGeoFiles
    }

    private fun loadFallbackConfig(serverId: String): String {
        return try {
            assets.open("default_subscription.json").bufferedReader().use { reader ->
                val jsonStr = reader.readText()
                val array = JSONArray(jsonStr)
                var chosen = array.getJSONObject(0)
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    if (serverId.contains("$i") || item.optString("remarks").contains(serverId)) {
                        chosen = item
                        break
                    }
                }
                chosen.toString()
            }
        } catch (_: Exception) {
            "{}"
        }
    }

    private fun connectTunnel(server: VpnServer) {
        serviceScope.launch {
            _connectionState.value = ConnectionState.CONNECTING
            _currentConnectedServer.value = server
            StarfyTileService.requestSync(applicationContext)

            try {
                try {
                    coreController?.stopLoop()
                } catch (_: Exception) {
                }
                coreController = null
                try {
                    vpnInterface?.close()
                } catch (_: Exception) {
                }
                vpnInterface = null

                val hasGeoFiles = initCoreAssets()
                val settings = VpnBypassEngine.readSettings(applicationContext)
                val resolvedMtu = VpnBypassEngine.resolveMtu(applicationContext, settings)

                val builder = Builder()
                    .setSession("Starfy")
                    .setMtu(resolvedMtu)
                    .addAddress("26.26.26.1", 24)
                    .addRoute("0.0.0.0", 0)
                    // Always capture IPv6 inside TUN so dual-stack LTE/Wi-Fi cannot leak Telegram DC
                    // or browser IPv6 packets directly to throttled ISP networks outside the tunnel.
                    .addAddress("fd00::1", 126)
                    .addRoute("::", 0)
                    .addDnsServer("1.1.1.1")
                    .addDnsServer("8.8.8.8")

                if (settings.ipv6Enabled) {
                    builder.addDnsServer("2606:4700:4700::1111")
                }

                if (!settings.killSwitch) {
                    builder.allowBypass()
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    try {
                        builder.setMetered(false)
                    } catch (e: Exception) {
                        Log.w("StarfyVpnService", "Could not set metered status: ${e.message}")
                    }
                }

                try {
                    builder.addDisallowedApplication(packageName)
                } catch (e: Exception) {
                    Log.w("StarfyVpnService", "Could not add disallowed application: ${e.message}")
                }

                if (settings.bypassRussianApps) {
                    VpnBypassEngine.RUSSIAN_SPLIT_APP_PACKAGES.forEach { pkg ->
                        try {
                            builder.addDisallowedApplication(pkg)
                        } catch (_: Exception) {
                            // Package not installed on this device
                        }
                    }
                }

                vpnInterface = builder.establish()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                    try {
                        setUnderlyingNetworks(null)
                    } catch (e: Exception) {
                        Log.w("StarfyVpnService", "Could not set underlying networks: ${e.message}")
                    }
                }

                if (vpnInterface != null) {
                    val fd = vpnInterface!!.fd

                    var rawJson = server.rawConfig
                    if (rawJson.isNullOrBlank()) {
                        rawJson = loadFallbackConfig(server.id)
                    }

                    val finalConfig = VpnBypassEngine.buildTunConfig(
                        rawConfigStr = rawJson,
                        settings = settings,
                        resolvedMtu = resolvedMtu,
                        hasGeoFiles = hasGeoFiles
                    )

                    val callback = object : libv2ray.CoreCallbackHandler {
                        override fun onEmitStatus(p0: Long, p1: String?): Long {
                            Log.d("StarfyVpnService", "Xray status $p0: $p1")
                            return 0L
                        }
                        override fun shutdown(): Long = 0L
                        override fun startup(): Long = 0L
                    }

                    coreController = libv2ray.Libv2ray.newCoreController(callback)
                    coreController?.startLoop(finalConfig, fd)

                    _connectionState.value = ConnectionState.CONNECTED
                    StarfyTileService.requestSync(applicationContext)
                    startStatsMonitoring(server)

                    val bypassTag = if (settings.dpiBypassMode != DpiBypassMode.OFF) {
                        " • ТСПУ-обход"
                    } else ""
                    val connectedNotification = buildNotification(
                        "✦ Подключено: ${server.flag} ${server.name} (${server.protocol})$bypassTag • MTU $resolvedMtu"
                    )
                    startForegroundWithType(connectedNotification)
                } else {
                    Log.e("StarfyVpnService", "Failed to establish VPN interface")
                    disconnectTunnel()
                }
            } catch (e: Exception) {
                Log.e("StarfyVpnService", "Error starting VPN: ${e.message}", e)
                disconnectTunnel()
            }
        }
    }

    private fun startStatsMonitoring(server: VpnServer) {
        statsJob?.cancel()
        statsJob = serviceScope.launch {
            var seconds = 0L
            var totalDown = 0L
            var totalUp = 0L

            while (isActive && _connectionState.value == ConnectionState.CONNECTED) {
                delay(1000)
                seconds++

                var downSpeed = 0L
                var upSpeed = 0L

                try {
                    val statsStr = coreController?.queryAllOutboundTrafficStats() ?: ""
                    if (statsStr.isNotBlank()) {
                        val entries = statsStr.split(";")
                        for (entry in entries) {
                            val parts = entry.split(",")
                            if (parts.size >= 3) {
                                val tag = parts[0].trim().lowercase()
                                if (tag == "direct" || tag == "block" || tag == "dns-out") continue
                                val dir = parts[1].trim().lowercase()
                                val value = parts[2].trim().toLongOrNull() ?: 0L
                                if (dir.contains("down")) {
                                    downSpeed += value
                                } else if (dir.contains("up")) {
                                    upSpeed += value
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Safe fallback if core stopped
                }

                totalDown += downSpeed
                totalUp += upSpeed

                _trafficStats.value = VpnTrafficStats(
                    durationSeconds = seconds,
                    downloadSpeedBps = downSpeed,
                    uploadSpeedBps = upSpeed,
                    sessionDownloadedBytes = totalDown,
                    sessionUploadedBytes = totalUp,
                    currentIp = server.address
                )
            }
        }
    }

    private fun disconnectTunnel() {
        serviceScope.launch {
            _connectionState.value = ConnectionState.DISCONNECTING
            StarfyTileService.requestSync(applicationContext)
            statsJob?.cancel()

            try {
                coreController?.stopLoop()
            } catch (e: Exception) {
                Log.e("StarfyVpnService", "Error stopping Xray core: ${e.message}")
            }
            coreController = null

            try {
                vpnInterface?.close()
                vpnInterface = null
            } catch (e: Exception) {
                Log.e("StarfyVpnService", "Error closing vpn interface: ${e.message}")
            }

            _connectionState.value = ConnectionState.DISCONNECTED
            _currentConnectedServer.value = null
            _trafficStats.value = VpnTrafficStats()
            StarfyTileService.requestSync(applicationContext)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val disconnectIntent = Intent(this, StarfyVpnService::class.java).apply {
            action = ACTION_DISCONNECT
        }
        val pendingDisconnect = PendingIntent.getService(
            this,
            1,
            disconnectIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Starfy ✦")
            .setContentText(statusText)
            .setSmallIcon(R.drawable.ic_stat_starfy)
            .setContentIntent(pendingOpen)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Отключить", pendingDisconnect)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        serviceJob.cancel()
        disconnectTunnel()
        super.onDestroy()
    }
}
