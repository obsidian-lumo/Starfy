package com.example.model

import androidx.compose.runtime.Immutable
import com.example.ui.theme.AppThemeColor
import com.example.ui.theme.CornerStyle
import com.example.ui.theme.SpeedUnit
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING
}

enum class ServerCategory(val title: String) {
    ALL("✦ Все"),
    FAST("⚡ Быстрые"),
    GAMING("🎮 Для игр"),
    LTE("📶 LTE"),
    EUROPE("🇪🇺 Европа"),
    USA("🇺🇸 США")
}

enum class DpiBypassMode(
    val title: String,
    val subtitle: String
) {
    OFF(
        "Выкл",
        "Прямой TLS-handshake без фрагментации пакетов"
    ),
    BALANCED(
        "Сбалансированный (Рекомендуется)",
        "Безопасная tlshello-фрагментация для TLS/WS/XHTTP без вмешательства в Reality и Telegram"
    ),
    LTE_AGGRESSIVE(
        "LTE / ТСПУ (Усиленный)",
        "Усиленная tlshello-нарезка для TLS и CDN-транспортов против ТСПУ мобильных операторов"
    ),
    ULTRA(
        "Ультра (Фрагментация + UDP Noise)",
        "Фрагментация на всех TCP-каналах (включая Reality) + шумовые UDP-пакеты"
    )
}

enum class LteMtuMode(
    val title: String,
    val mtu: Int?
) {
    AUTO("Авто (1280 LTE / 1360 Wi-Fi)", null),
    LTE_SAFE("1280 • LTE / 5G (Макс. совместимость)", 1280),
    STANDARD("1360 • Сбалансированный", 1360),
    HIGH("1420 • Высокая пропускная", 1420)
}

@Immutable
data class VpnServer(
    val id: String,
    val name: String,
    val countryCode: String,
    val flag: String,
    val protocol: String,
    val network: String,
    val security: String,
    val address: String,
    val port: Int,
    val category: ServerCategory = ServerCategory.ALL,
    val trafficMultiplier: String = "x1",
    val pingMs: Int? = null,
    val isTestingPing: Boolean = false,
    val isSeparator: Boolean = false,
    val rawConfig: String? = null
)

@Immutable
data class SubscriptionInfo(
    val id: String = "default",
    val url: String = "",
    val title: String = "Нет активной подписки",
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireTimestamp: Long = 0L,
    val refillTimestamp: Long = 0L,
    val announcement: String = "",
    val supportUrl: String = "",
    val websiteUrl: String = "",
    val lastUpdated: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val isConfigured: Boolean get() = url.isNotBlank()
    val usedBytes: Long get() = uploadBytes + downloadBytes
    val remainingBytes: Long get() = (totalBytes - usedBytes).coerceAtLeast(0L)
    val usageRatio: Float get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Immutable
data class VpnTrafficStats(
    val durationSeconds: Long = 0L,
    val downloadSpeedBps: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val sessionDownloadedBytes: Long = 0L,
    val sessionUploadedBytes: Long = 0L,
    val currentIp: String = ""
)

@Immutable
data class AppSettings(
    val bypassRussianDomains: Boolean = true,
    val bypassRussianIps: Boolean = true,
    val bypassRussianApps: Boolean = true,
    val dpiBypassMode: DpiBypassMode = DpiBypassMode.BALANCED,
    val lteMtuMode: LteMtuMode = LteMtuMode.AUTO,
    val blockQuic: Boolean = true,
    val blockAds: Boolean = false,
    val ipv6Enabled: Boolean = false,
    val killSwitch: Boolean = false,
    val autoConnect: Boolean = false,
    val dnsProvider: String = "Cloudflare DoH (1.1.1.1)",
    val protocolMode: String = "Авто (Рекомендуется)",
    val notificationsEnabled: Boolean = true,
    val themeColor: AppThemeColor = AppThemeColor.MONOCHROME_WHITE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledMode: Boolean = false,
    val dynamicColor: Boolean = false,
    val cornerStyle: CornerStyle = CornerStyle.ROUNDED,
    val uiStyle: UiStyle = UiStyle.STANDARD,
    val speedUnit: SpeedUnit = SpeedUnit.BYTES,
    val hapticFeedback: Boolean = true,
    val showLiveGraph: Boolean = true,
    val starfieldEnabled: Boolean = true
)
