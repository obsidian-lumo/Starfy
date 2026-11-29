package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.model.ConnectionState
import com.example.model.SubscriptionInfo
import com.example.model.VpnServer
import com.example.service.StarfyVpnService
import com.example.vpn.SubscriptionLinkParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

data class SubscriptionFetchResult(
    val info: SubscriptionInfo,
    val servers: List<VpnServer>,
    val isSuccess: Boolean
)

class SubscriptionRepository(private val context: Context? = null) {

    private val dohLookupClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private val resilientDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val isLiteralIp = hostname.matches(Regex("""^\d{1,3}(\.\d{1,3}){3}$""")) || hostname.contains(":")
            if (isLiteralIp) {
                return Dns.SYSTEM.lookup(hostname)
            }

            val systemIps = try {
                Dns.SYSTEM.lookup(hostname).filterNot { addr ->
                    addr.isAnyLocalAddress || addr.isLoopbackAddress
                }
            } catch (_: UnknownHostException) {
                emptyList()
            } catch (_: Exception) {
                emptyList()
            }

            if (systemIps.isNotEmpty()) {
                return systemIps
            }

            // Fallback to direct IP DoH (Cloudflare & Google) when ISP DNS is blocked or poisoned
            val dohIps = queryDohDirect("https://1.1.1.1/dns-query?name=$hostname&type=A")
                .ifEmpty { queryDohDirect("https://8.8.8.8/resolve?name=$hostname&type=A") }

            if (dohIps.isNotEmpty()) {
                return dohIps
            }
            return Dns.SYSTEM.lookup(hostname)
        }

        private fun queryDohDirect(url: String): List<InetAddress> {
            return try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                dohLookupClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return emptyList()
                    val body = resp.body?.string() ?: return emptyList()
                    val answers = JSONObject(body).optJSONArray("Answer") ?: return emptyList()
                    val ips = mutableListOf<InetAddress>()
                    for (i in 0 until answers.length()) {
                        val ans = answers.optJSONObject(i) ?: continue
                        if (ans.optInt("type") == 1) {
                            val data = ans.optString("data").trim()
                            if (data.isNotBlank() && data != "0.0.0.0" && data != "127.0.0.1") {
                                runCatching { InetAddress.getByName(data) }.getOrNull()?.let { ips.add(it) }
                            }
                        }
                    }
                    ips
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    private val directClient = OkHttpClient.Builder()
        .dns(resilientDns)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(14, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val vpnTunnelProxyClient = OkHttpClient.Builder()
        .proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 10809)))
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(14, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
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

    private val fallbackStaticServers: List<VpnServer> = emptyList()

    suspend fun fetchSubscription(
        urlOrLinks: String,
        subscriptionId: String = "default"
    ): SubscriptionFetchResult = withContext(Dispatchers.IO) {
        val trimmed = urlOrLinks.trim()

        if (SubscriptionLinkParser.isEncryptedHappPayload(trimmed)) {
            return@withContext SubscriptionFetchResult(
                info = SubscriptionInfo(
                    id = subscriptionId,
                    url = trimmed,
                    title = "Зашифрованная подписка",
                    errorMessage = "Ссылка happ://crypt зашифрована ключом приложения Happ. Используйте обычную https:// подписку или vless:// ключи."
                ),
                servers = emptyList(),
                isSuccess = false
            )
        }

        // Direct import of VLESS / VMess / Trojan / Shadowsocks / Hysteria 2 / WireGuard / JSON links
        if (SubscriptionLinkParser.isDirectServerLinks(trimmed)) {
            val parsedDirect = SubscriptionLinkParser.parsePayload(trimmed)
            if (parsedDirect.isEmpty()) {
                return@withContext SubscriptionFetchResult(
                    info = SubscriptionInfo(
                        id = subscriptionId,
                        url = trimmed,
                        title = "Ошибка импорта",
                        errorMessage = "Не удалось распознать ни одного рабочего ключа/конфига."
                    ),
                    servers = emptyList(),
                    isSuccess = false
                )
            }
            val info = SubscriptionInfo(
                id = subscriptionId,
                url = trimmed,
                title = "Starfy • Ключи (${parsedDirect.size})",
                announcement = "Подключены стандарты: VLESS Reality, XHTTP, Hysteria 2, VMess, Trojan, Shadowsocks и WireGuard.\n\n🛡️ Активен обход ТСПУ/DPI и маршрутизация РФ для LTE.",
                lastUpdated = System.currentTimeMillis()
            )
            return@withContext SubscriptionFetchResult(info = info, servers = parsedDirect, isSuccess = true)
        }

        val isVpnConnected = StarfyVpnService.connectionState.value == ConnectionState.CONNECTED
        val clientsToTry = if (isVpnConnected) {
            // Try through active VPN first (bypasses ISP ТСПУ blocks), then fallback direct (for RU-only panels)
            listOf(vpnTunnelProxyClient to "proxy", directClient to "direct")
        } else {
            listOf(directClient to "direct")
        }

        val userAgents = listOf(
            "v2rayNG/1.9.16",
            "HiddifyNext/2.5.7",
            "Happ/2.5.0",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        )

        var lastError: String? = null
        var sawEncryptedHapp = false
        var sawHtmlChallenge = false

        for ((httpClient, pathLabel) in clientsToTry) {
            for (ua in userAgents) {
                try {
                    val request = Request.Builder()
                        .url(trimmed)
                        .header("User-Agent", ua)
                        .header("Accept", "*/*")
                        .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
                        .build()

                    httpClient.newCall(request).execute().use { response ->
                        val code = response.code
                        if (!response.isSuccessful) {
                            lastError = when (code) {
                                403 -> "Доступ запрещён / WAF защита (HTTP 403)"
                                404 -> "Подписка не найдена (HTTP 404)"
                                in 500..599 -> "Ошибка сервера подписки (HTTP $code)"
                                else -> "Ошибка загрузки: HTTP $code"
                            }
                            if (code == 404) {
                                // Still try next client path in case direct vs VPN differs, break UA loop
                                return@use
                            }
                            return@use
                        }

                        val bodyString = response.body?.string().orEmpty()
                        if (bodyString.isBlank()) {
                            lastError = "Сервер вернул пустую подписку"
                            return@use
                        }

                        if (SubscriptionLinkParser.isEncryptedHappPayload(bodyString)) {
                            sawEncryptedHapp = true
                            lastError = "Сервер вернул зашифрованный формат Happ (happ://crypt)"
                            return@use
                        }

                        if (SubscriptionLinkParser.isHtmlResponse(bodyString)) {
                            sawHtmlChallenge = true
                            lastError = "Сервер вернул HTML-страницу защиты вместо подписки"
                            return@use
                        }

                        val servers = parseServersJson(bodyString)
                        if (servers.isEmpty()) {
                            lastError = "Подписка загружена, но серверы не распознаны"
                            return@use
                        }

                        val headers = response.headers
                        val bodyMeta = SubscriptionLinkParser.extractBodyMetadata(bodyString)

                        var title = "Starfy ✦"
                        val rawTitle = headers["profile-title"] ?: bodyMeta.title
                        if (!rawTitle.isNullOrBlank()) {
                            title = decodeHeaderValue(rawTitle).ifBlank { title }
                        } else {
                            // Try friendly domain fallback if server sent no profile-title
                            runCatching {
                                java.net.URI(trimmed).host?.removePrefix("www.")
                            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { host ->
                                title = host
                            }
                        }

                        var uploadBytes = 0L
                        var downloadBytes = 0L
                        var totalBytes = 0L
                        var expireTimestamp = 0L

                        val rawUserInfo = headers["subscription-userinfo"] ?: bodyMeta.userInfo
                        rawUserInfo?.split(";")?.forEach { part ->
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

                        var announcement = ""
                        val rawAnnounce = headers["announce"] ?: bodyMeta.announcement
                        if (!rawAnnounce.isNullOrBlank()) {
                            announcement = decodeHeaderValue(rawAnnounce)
                        }

                        val supportUrl = (headers["support-url"] ?: bodyMeta.supportUrl)?.trim().orEmpty()
                        val webUrl = (headers["profile-web-page-url"] ?: bodyMeta.websiteUrl)?.trim().orEmpty()
                        val refillDate = headers["subscription-refill-date"]?.toLongOrNull() ?: 0L

                        val subInfo = SubscriptionInfo(
                            id = subscriptionId,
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
                            lastUpdated = System.currentTimeMillis(),
                            isLoading = false,
                            errorMessage = null
                        )

                        return@withContext SubscriptionFetchResult(
                            info = subInfo,
                            servers = servers,
                            isSuccess = true
                        )
                    }
                } catch (e: Exception) {
                    Log.w("SubscriptionRepo", "[$pathLabel][$ua] fetch error: ${e.message}")
                    lastError = mapNetworkError(e)
                    // Connection refused/reset/timeout: break UA loop for this transport path if proxy failed
                    if (pathLabel == "proxy" && e is java.net.ConnectException) {
                        break
                    }
                }
            }
        }

        val finalError = when {
            sawEncryptedHapp -> "Панель выдаёт зашифрованный формат Happ (happ://crypt), который привязан только к ключу Happ. Нужна обычная v2rayNG/JSON-подписка."
            sawHtmlChallenge -> "Сайт подписки включил проверку Cloudflare/WAF вместо выдачи ключей."
            !lastError.isNullOrBlank() -> lastError!!
            else -> "Не удалось загрузить подписку"
        }

        val errorSub = SubscriptionInfo(
            id = subscriptionId,
            url = trimmed,
            title = "Ошибка обновления",
            isLoading = false,
            errorMessage = finalError
        )
        return@withContext SubscriptionFetchResult(
            info = errorSub,
            servers = emptyList(),
            isSuccess = false
        )
    }

    private fun mapNetworkError(e: Exception): String {
        val msg = e.message.orEmpty().lowercase()
        return when {
            e is java.net.SocketTimeoutException || msg.contains("timeout") ->
                "Таймаут подключения к серверу подписки"
            e is UnknownHostException || msg.contains("unable to resolve host") ->
                "Не удалось найти адрес сервера подписки (DNS)"
            e is javax.net.ssl.SSLException || msg.contains("ssl") || msg.contains("handshake") ->
                "Ошибка TLS/SSL при подключении (возможно, блокировка ТСПУ)"
            msg.contains("connection reset") || msg.contains("eof") ->
                "Соединение сброшено сервером или DPI"
            else -> e.localizedMessage ?: "Сетевая ошибка при обновлении"
        }
    }

    private fun decodeHeaderValue(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("base64:", ignoreCase = true)) {
            return try {
                val clean = trimmed.substring(7).trim()
                val decodedBytes = Base64.decode(clean, Base64.DEFAULT)
                String(decodedBytes, Charsets.UTF_8)
            } catch (_: Exception) {
                trimmed
            }
        }
        return if (trimmed.contains("%")) {
            try {
                URLDecoder.decode(trimmed, "UTF-8")
            } catch (_: Exception) {
                trimmed
            }
        } else {
            trimmed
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
