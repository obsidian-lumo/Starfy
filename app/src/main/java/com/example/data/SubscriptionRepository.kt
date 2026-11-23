package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.model.SubscriptionInfo
import com.example.model.VpnServer
import com.example.vpn.SubscriptionLinkParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

class SubscriptionRepository(private val context: Context? = null) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    // Bundled default servers parsed from default_subscription.json or fallback static list
    val defaultServers: List<VpnServer> by lazy {
        loadBundledServers() ?: fallbackStaticServers
    }

    private fun loadBundledServers(): List<VpnServer>? {
        return try {
            val jsonStr = context?.assets?.open("default_subscription.json")?.bufferedReader()?.use { it.readText() }
                ?: javaClass.classLoader?.getResourceAsStream("assets/default_subscription.json")?.bufferedReader()?.use { it.readText() }
            if (!jsonStr.isNullOrBlank()) {
                val parsed = parseServersJson(jsonStr)
                if (parsed.isNotEmpty()) parsed else null
            } else null
        } catch (e: Exception) {
            Log.w("SubscriptionRepo", "Could not load bundled servers: ${e.message}")
            null
        }
    }

    private val fallbackStaticServers: List<VpnServer> = listOf(
        VpnServer(
            id = "srv_auto_1",
            name = "Автоматический регион 🔄",
            countryCode = "EU",
            flag = "🇪🇺",
            protocol = "VLESS",
            network = "tcp",
            security = "reality",
            address = "lb16.m2ip-video.cloud",
            port = 443,
            category = com.example.model.ServerCategory.FAST,
            trafficMultiplier = "x1",
            pingMs = null
        ),
        VpnServer(
            id = "srv_at_vienna",
            name = "Вена ⚡",
            countryCode = "AT",
            flag = "🇦🇹",
            protocol = "VLESS",
            network = "tcp",
            security = "reality",
            address = "api2.mv-video.cloud",
            port = 443,
            category = com.example.model.ServerCategory.FAST,
            trafficMultiplier = "x1",
            pingMs = null
        ),
        VpnServer(
            id = "srv_de_frankfurt",
            name = "Франкфурт ⚡",
            countryCode = "DE",
            flag = "🇩🇪",
            protocol = "VLESS",
            network = "tcp",
            security = "reality",
            address = "updates.stream-online23.blog",
            port = 443,
            category = com.example.model.ServerCategory.FAST,
            trafficMultiplier = "x1",
            pingMs = null
        ),
        VpnServer(
            id = "srv_nl_amsterdam",
            name = "Амстердам ⚡",
            countryCode = "NL",
            flag = "🇳🇱",
            protocol = "VLESS",
            network = "tcp",
            security = "reality",
            address = "tracking.mv-video.cloud",
            port = 443,
            category = com.example.model.ServerCategory.FAST,
            trafficMultiplier = "x1",
            pingMs = null
        ),
        VpnServer(
            id = "srv_pl_warsaw",
            name = "Варшава ⚡",
            countryCode = "PL",
            flag = "🇵🇱",
            protocol = "VLESS",
            network = "tcp",
            security = "reality",
            address = "dns.m2ip-video.cloud",
            port = 443,
            category = com.example.model.ServerCategory.FAST,
            trafficMultiplier = "x1",
            pingMs = null
        ),
        VpnServer(
            id = "srv_lt_vilnius",
            name = "Вильнюс ⚡",
            countryCode = "LT",
            flag = "🇱🇹",
            protocol = "VLESS",
            network = "xhttp",
            security = "reality",
            address = "cluster.kemping-gorka18.ru",
            port = 443,
            category = com.example.model.ServerCategory.LTE,
            trafficMultiplier = "x1",
            pingMs = null
        ),
        VpnServer(
            id = "srv_us_ny",
            name = "Нью-Йорк",
            countryCode = "US",
            flag = "🇺🇸",
            protocol = "VLESS",
            network = "tcp",
            security = "reality",
            address = "88.216.183.191",
            port = 443,
            category = com.example.model.ServerCategory.USA,
            trafficMultiplier = "x1",
            pingMs = null
        )
    )

    suspend fun fetchSubscription(urlOrLinks: String): Pair<SubscriptionInfo, List<VpnServer>> = withContext(Dispatchers.IO) {
        val trimmed = urlOrLinks.trim()

        // Support direct import of VLESS / VMess / Trojan / Shadowsocks / Hysteria 2 / WireGuard / JSON links
        if (SubscriptionLinkParser.isDirectServerLinks(trimmed)) {
            val parsedDirect = SubscriptionLinkParser.parsePayload(trimmed)
            val servers = parsedDirect.ifEmpty { defaultServers }
            val info = SubscriptionInfo(
                url = trimmed,
                title = "Starfy • Прямой импорт (${servers.size})",
                uploadBytes = 0L,
                downloadBytes = 0L,
                totalBytes = 0L,
                expireTimestamp = 0L,
                refillTimestamp = 0L,
                announcement = "Подключены стандарты: VLESS Reality, XHTTP, Hysteria 2, VMess, Trojan, Shadowsocks и WireGuard.\n\n🛡️ Активен обход ТСПУ/DPI и маршрутизация РФ для LTE.",
                lastUpdated = System.currentTimeMillis()
            )
            return@withContext Pair(info, servers)
        }

        val request = Request.Builder()
            .url(trimmed)
            .header("User-Agent", "Starfy/2.0 v2rayNG/1.9.5")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw RuntimeException("Ошибка загрузки: HTTP ${response.code}")
                }

                val headers = response.headers
                var title = "Starfy ✦"
                headers["profile-title"]?.let { rawTitle ->
                    title = decodeHeaderBase64(rawTitle)
                }

                var uploadBytes = 0L
                var downloadBytes = 175383337052L
                var totalBytes = 322122547200L
                var expireTimestamp = 1813331185L

                headers["subscription-userinfo"]?.let { userInfo ->
                    userInfo.split(";").forEach { part ->
                        val kv = part.trim().split("=")
                        if (kv.size == 2) {
                            val key = kv[0].trim().lowercase()
                            val value = kv[1].trim().toLongOrNull() ?: 0L
                            when (key) {
                                "upload" -> uploadBytes = value
                                "download" -> downloadBytes = value
                                "total" -> totalBytes = value
                                "expire" -> expireTimestamp = value
                            }
                        }
                    }
                }

                var announcement = "Подключим Вас к миру\n\n🛡️ Для мобильной сети LTE включён анти-DPI обход ТСПУ и адаптивный MTU 1280\n\n🎮 Игровые сервера и 🏳️ обход белых списков РФ ниже 👇"
                headers["announce"]?.let { rawAnnounce ->
                    announcement = decodeHeaderBase64(rawAnnounce)
                }

                val supportUrl = headers["support-url"]?.trim().orEmpty()
                val webUrl = headers["profile-web-page-url"]?.trim().orEmpty()
                val refillDate = headers["subscription-refill-date"]?.toLongOrNull() ?: 1793491800L

                val bodyString = response.body?.string() ?: ""
                val servers = parseServersJson(bodyString).ifEmpty { defaultServers }

                val subInfo = SubscriptionInfo(
                    url = trimmed,
                    title = title,
                    uploadBytes = uploadBytes,
                    downloadBytes = downloadBytes,
                    totalBytes = totalBytes,
                    expireTimestamp = expireTimestamp,
                    refillTimestamp = refillDate,
                    announcement = announcement,
                    supportUrl = supportUrl,
                    websiteUrl = webUrl,
                    lastUpdated = System.currentTimeMillis()
                )

                return@withContext Pair(subInfo, servers)
            }
        } catch (e: Exception) {
            Log.e("SubscriptionRepo", "Failed to fetch subscription: ${e.message}", e)
            val fallbackSub = SubscriptionInfo(
                url = trimmed,
                errorMessage = e.localizedMessage ?: "Сетевая ошибка при обновлении"
            )
            return@withContext Pair(fallbackSub, defaultServers)
        }
    }

    private fun decodeHeaderBase64(value: String): String {
        return try {
            val clean = value.removePrefix("base64:").trim()
            val decodedBytes = Base64.decode(clean, Base64.DEFAULT)
            String(decodedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            value
        }
    }

    fun parseServersJson(payload: String): List<VpnServer> {
        return SubscriptionLinkParser.parsePayload(payload)
    }

    /**
     * Real TCP reachability & latency measurement. Returns -1 if server is blocked or timed out
     * on the current network (e.g. LTE carrier DPI block) instead of faking a green ping.
     */
    suspend fun measurePing(server: VpnServer): Int = withContext(Dispatchers.IO) {
        val host = server.address
        val port = if (server.port > 0) server.port else 443
        val startTime = System.currentTimeMillis()

        try {
            Socket().use { socket ->
                val socketAddress = InetSocketAddress(host, port)
                socket.connect(socketAddress, 1800)
                val latency = (System.currentTimeMillis() - startTime).toInt()
                return@withContext latency.coerceAtLeast(12)
            }
        } catch (_: Exception) {
            return@withContext -1
        }
    }
}
