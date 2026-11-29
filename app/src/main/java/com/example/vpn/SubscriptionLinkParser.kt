package com.example.vpn

import com.example.model.ServerCategory
import com.example.model.VpnServer
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.util.Base64

data class BodySubscriptionMetadata(
    val title: String? = null,
    val userInfo: String? = null,
    val announcement: String? = null,
    val supportUrl: String? = null,
    val websiteUrl: String? = null
)

private data class FlexibleUri(
    val scheme: String,
    val userInfo: String?,
    val host: String,
    val port: Int?,
    val path: String,
    val rawQuery: String?,
    val rawFragment: String?
)

/**
 * Multi-standard VPN subscription & link parser compatible with Happ, v2rayNG, Hiddify, Remnawave, Marzban:
 * - Xray / V2Ray JSON arrays, single configs, and wrapper objects
 * - Sing-box JSON configs (`outbounds` with `"type"`)
 * - Clash / Mihomo YAML `proxies:` configs
 * - Base64-encoded subscription feeds (even when preceded by `#profile-title` / `#subscription-userinfo` comments)
 * - VLESS (TCP / HTTP / WS / XHTTP / gRPC / HTTPUpgrade / mKCP + Reality / TLS / XTLS-Vision)
 * - VMess (V2RayN JSON Base64 & URI)
 * - Trojan (TLS / Reality / WS / gRPC / XHTTP)
 * - Shadowsocks & SS-2022 (SIP002 & legacy Base64)
 * - Hysteria 2 (hy2://, hysteria2://, hysteria:// with Salamander obfs & mport)
 * - WireGuard (wireguard://, wg:// native Xray outbound)
 * - SOCKS5 (socks://, socks5://)
 */
object SubscriptionLinkParser {

    private val SUPPORTED_URI_PREFIXES = listOf(
        "vless://",
        "vmess://",
        "trojan://",
        "ss://",
        "hy2://",
        "hysteria2://",
        "hysteria://",
        "wireguard://",
        "wg://",
        "socks://",
        "socks5://"
    )

    fun isEncryptedHappPayload(rawPayload: String): Boolean {
        val cleaned = stripBomAndInvisible(rawPayload).trim().lowercase()
        return cleaned.startsWith("happ://crypt")
    }

    fun isHtmlResponse(rawPayload: String): Boolean {
        val head = stripBomAndInvisible(rawPayload).trim().take(600).lowercase()
        if (head.isBlank()) return false
        val looksHtml = head.startsWith("<!doctype html") ||
            head.startsWith("<html") ||
            (head.contains("<html") && head.contains("<body")) ||
            head.contains("just a moment...") ||
            head.contains("attention required! | cloudflare")
        return looksHtml && !head.contains("vless://") && !head.contains("vmess://") && !head.contains("trojan://")
    }

    fun extractBodyMetadata(rawPayload: String): BodySubscriptionMetadata {
        var title: String? = null
        var userInfo: String? = null
        var announcement: String? = null
        var supportUrl: String? = null
        var websiteUrl: String? = null

        stripBomAndInvisible(rawPayload).lineSequence().take(40).forEach { rawLine ->
            val line = rawLine.trim()
            if (!line.startsWith("#")) return@forEach
            val body = line.removePrefix("#").trim()
            val colonIdx = body.indexOf(':')
            if (colonIdx <= 0) return@forEach
            val key = body.substring(0, colonIdx).trim().lowercase()
            val value = body.substring(colonIdx + 1).trim()
            if (value.isBlank()) return@forEach
            when (key) {
                "profile-title" -> if (title == null) title = value
                "subscription-userinfo" -> if (userInfo == null) userInfo = value
                "announce" -> if (announcement == null) announcement = value
                "support-url" -> if (supportUrl == null) supportUrl = value
                "profile-web-page-url" -> if (websiteUrl == null) websiteUrl = value
            }
        }

        return BodySubscriptionMetadata(
            title = title,
            userInfo = userInfo,
            announcement = announcement,
            supportUrl = supportUrl,
            websiteUrl = websiteUrl
        )
    }

    fun isDirectServerLinks(input: String): Boolean {
        val trimmed = stripBomAndInvisible(input).trim().lowercase()
        return SUPPORTED_URI_PREFIXES.any { trimmed.startsWith(it) } ||
            trimmed.startsWith("[") ||
            trimmed.startsWith("{")
    }

    /**
     * Splits user input into one or more subscription entries:
     * - Multiple HTTP/HTTPS URLs (or `sub://base64`) become separate subscriptions.
     * - Multiple direct node keys (`vless://`, `hy2://`, etc.) are grouped into a single direct-import subscription.
     * - Mixed inputs keep each HTTP(S) URL separate plus one bundled direct-import entry.
     * - JSON payloads remain intact as a single entry.
     */
    fun splitSubscriptionInputs(rawInput: String): List<String> {
        val trimmed = stripBomAndInvisible(rawInput).trim()
        if (trimmed.isBlank()) return emptyList()
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            return listOf(trimmed)
        }

        val httpUrls = linkedSetOf<String>()
        val directKeys = linkedSetOf<String>()
        val fallbackLines = linkedSetOf<String>()

        val tokens = trimmed
            .split(Regex("""[\r\n,;]+"""))
            .flatMap { line -> line.trim().split(Regex("""\s+""")) }
            .map { it.trim().trim('"', '\'', '`') }
            .filter { it.isNotBlank() }

        for (token in tokens) {
            val resolvedToken = resolveSubScheme(token)
            val lower = resolvedToken.lowercase()
            when {
                lower.startsWith("https://") || lower.startsWith("http://") -> httpUrls.add(resolvedToken)
                SUPPORTED_URI_PREFIXES.any { lower.startsWith(it) } -> directKeys.add(resolvedToken)
                !resolvedToken.startsWith("#") && !resolvedToken.startsWith("//") -> fallbackLines.add(resolvedToken)
            }
        }

        val result = mutableListOf<String>()
        result.addAll(httpUrls)
        if (directKeys.isNotEmpty()) {
            result.add(directKeys.joinToString("\n"))
        }
        if (result.isEmpty() && fallbackLines.isNotEmpty()) {
            result.add(trimmed)
        }
        return result
    }

    private fun resolveSubScheme(token: String): String {
        if (!token.lowercase().startsWith("sub://")) return token
        val encoded = token.substring(6).substringBefore("#").trim()
        val decoded = decodeBase64Safe(encoded)?.trim()
        return if (!decoded.isNullOrBlank() && (decoded.startsWith("http://") || decoded.startsWith("https://"))) {
            decoded
        } else {
            token
        }
    }

    fun parsePayload(rawPayload: String, depth: Int = 0): List<VpnServer> {
        if (depth > 3) return emptyList()
        var trimmed = stripBomAndInvisible(rawPayload).trim()
        if (trimmed.isBlank()) return emptyList()
        if (isEncryptedHappPayload(trimmed) || isHtmlResponse(trimmed)) return emptyList()

        // Extract content inside <pre>...</pre> if a mirror wrapped raw subscription in <pre>
        if (trimmed.contains("<pre", ignoreCase = true) && trimmed.contains("</pre>", ignoreCase = true)) {
            val inner = Regex("<pre[^>]*>(.*?)</pre>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(trimmed)?.groupValues?.getOrNull(1)?.trim()
            if (!inner.isNullOrBlank()) trimmed = inner
        }

        // 1. JSON array or single JSON object (Xray or Sing-box)
        if (trimmed.startsWith("[")) {
            return parseJsonArrayPayload(trimmed)
        }
        if (trimmed.startsWith("{")) {
            return parseJsonObjectPayload(trimmed)
        }

        // 2. Direct plaintext URI lines
        val directLines = splitUriLines(trimmed)
        if (directLines.any { line -> SUPPORTED_URI_PREFIXES.any { line.lowercase().startsWith(it) } }) {
            return parseUriLines(directLines)
        }

        // 3. Clash / Mihomo YAML `proxies:`
        if (looksLikeClashYaml(trimmed)) {
            val clashServers = parseClashYaml(trimmed)
            if (clashServers.isNotEmpty()) return clashServers
        }

        // 4. Base64-encoded subscription body (ignoring `#profile-title:` / `//` header comment lines)
        val base64Candidate = directLines.joinToString("")
            .removePrefix("base64:")
            .trim()
        if (base64Candidate.isNotBlank()) {
            val decoded = decodeBase64Safe(base64Candidate)
            if (!decoded.isNullOrBlank() && decoded != trimmed) {
                val parsedDecoded = parsePayload(decoded, depth + 1)
                if (parsedDecoded.isNotEmpty()) return parsedDecoded
            }
        }

        return emptyList()
    }

    private fun stripBomAndInvisible(text: String): String {
        return text
            .replace("\uFEFF", "")
            .replace("\u200B", "")
            .replace("\u200C", "")
            .replace("\u200D", "")
    }

    private fun splitUriLines(text: String): List<String> {
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("//") }
            .toList()
    }

    private fun parseUriLines(lines: List<String>): List<VpnServer> {
        val servers = mutableListOf<VpnServer>()
        lines.forEachIndexed { index, line ->
            parseSingleUri(line, index)?.let { servers.add(it) }
        }
        return servers
    }

    fun parseSingleUri(uriStr: String, index: Int = 0): VpnServer? {
        val clean = stripBomAndInvisible(uriStr).trim()
        val lower = clean.lowercase()
        return try {
            when {
                lower.startsWith("vless://") -> parseVlessUri(clean, index)
                lower.startsWith("vmess://") -> parseVmessUri(clean, index)
                lower.startsWith("trojan://") -> parseTrojanUri(clean, index)
                lower.startsWith("ss://") -> parseShadowsocksUri(clean, index)
                lower.startsWith("hy2://") || lower.startsWith("hysteria2://") || lower.startsWith("hysteria://") ->
                    parseHysteria2Uri(clean, index)
                lower.startsWith("wireguard://") || lower.startsWith("wg://") ->
                    parseWireGuardUri(clean, index)
                lower.startsWith("socks://") || lower.startsWith("socks5://") ->
                    parseSocksUri(clean, index)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parseXrayJsonArray(jsonStr: String): List<VpnServer> = parseJsonArrayPayload(jsonStr)

    private fun parseJsonArrayPayload(jsonStr: String): List<VpnServer> {
        val result = mutableListOf<VpnServer>()
        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                if (isSingBoxOutboundObject(item)) {
                    parseSingBoxOutbound(item, result.size)?.let { result.add(it) }
                } else if (item.has("outbounds") && isSingBoxConfig(item)) {
                    result.addAll(parseSingBoxConfig(item, result.size))
                } else {
                    parseXrayJsonObject(item, result.size)?.let { result.add(it) }
                }
            }
        } catch (_: Exception) {
            // Invalid JSON array
        }
        return result
    }

    private fun parseJsonObjectPayload(jsonStr: String): List<VpnServer> {
        return try {
            val obj = JSONObject(jsonStr)
            when {
                isSingBoxConfig(obj) -> parseSingBoxConfig(obj, 0)
                isSingBoxOutboundObject(obj) -> listOfNotNull(parseSingBoxOutbound(obj, 0))
                obj.optJSONArray("servers") != null -> parseJsonArrayPayload(obj.getJSONArray("servers").toString())
                obj.optJSONArray("configs") != null -> parseJsonArrayPayload(obj.getJSONArray("configs").toString())
                obj.optJSONArray("data") != null -> parseJsonArrayPayload(obj.getJSONArray("data").toString())
                else -> listOfNotNull(parseXrayJsonObject(obj, 0))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun isSingBoxConfig(obj: JSONObject): Boolean {
        val outbounds = obj.optJSONArray("outbounds") ?: return false
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            if (ob.has("type") && !ob.has("protocol")) return true
        }
        return false
    }

    private fun isSingBoxOutboundObject(obj: JSONObject): Boolean {
        if (!obj.has("type") || obj.has("protocol")) return false
        val t = obj.optString("type").lowercase()
        return t in setOf("vless", "vmess", "trojan", "shadowsocks", "hysteria2", "hysteria", "wireguard", "socks")
    }

    private fun parseSingBoxConfig(root: JSONObject, startIndex: Int): List<VpnServer> {
        val outbounds = root.optJSONArray("outbounds") ?: return emptyList()
        val result = mutableListOf<VpnServer>()
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            parseSingBoxOutbound(ob, startIndex + result.size)?.let { result.add(it) }
        }
        return result
    }

    private fun parseSingBoxOutbound(ob: JSONObject, index: Int): VpnServer? {
        val type = ob.optString("type").lowercase()
        if (type in setOf("", "direct", "block", "dns", "selector", "urltest")) return null

        val remarks = ob.optString("tag").ifBlank { "${type.uppercase()} #${index + 1}" }
        val host = ob.optString("server").ifBlank {
            ob.optJSONArray("peers")?.optJSONObject(0)?.optString("server").orEmpty()
        }
        if (host.isBlank()) return null
        val port = ob.optInt("server_port", 0).takeIf { it > 0 }
            ?: ob.optJSONArray("peers")?.optJSONObject(0)?.optInt("server_port", 443)
            ?: 443

        val tlsObj = ob.optJSONObject("tls")
        val tlsEnabled = tlsObj?.optBoolean("enabled", false) == true
        val realityObj = tlsObj?.optJSONObject("reality")
        val isReality = realityObj?.optBoolean("enabled", false) == true
        val utlsFp = tlsObj?.optJSONObject("utls")?.optString("fingerprint").orEmpty()
        val sni = tlsObj?.optString("server_name").orEmpty().ifBlank { host }
        val insecure = tlsObj?.optBoolean("insecure", false) == true
        val alpnList = mutableListOf<String>()
        tlsObj?.optJSONArray("alpn")?.let { arr ->
            for (k in 0 until arr.length()) {
                arr.optString(k).takeIf { it.isNotBlank() }?.let { alpnList.add(it) }
            }
        }

        val transportObj = ob.optJSONObject("transport")
        val transportType = normalizeNetwork(transportObj?.optString("type", "tcp") ?: "tcp")
        val security = when {
            isReality -> "reality"
            tlsEnabled || type in setOf("trojan", "hysteria", "hysteria2") -> "tls"
            else -> "none"
        }

        val params = mutableMapOf<String, String>()
        if (sni.isNotBlank()) params["sni"] = sni
        if (utlsFp.isNotBlank()) params["fp"] = utlsFp
        if (insecure) params["allowInsecure"] = "1"
        if (alpnList.isNotEmpty()) params["alpn"] = alpnList.joinToString(",")
        if (isReality && realityObj != null) {
            params["pbk"] = realityObj.optString("public_key")
            params["sid"] = realityObj.optString("short_id")
        }
        if (transportObj != null) {
            transportObj.optString("path").takeIf { it.isNotBlank() }?.let { params["path"] = it }
            val wsHeaders = transportObj.optJSONObject("headers")
            val hostHeader = wsHeaders?.optString("Host").orEmpty()
                .ifBlank { transportObj.optString("host") }
                .ifBlank { transportObj.optJSONArray("host")?.optString(0).orEmpty() }
            if (hostHeader.isNotBlank()) params["host"] = hostHeader
            transportObj.optString("service_name").takeIf { it.isNotBlank() }?.let { params["serviceName"] = it }
            transportObj.optString("mode").takeIf { it.isNotBlank() }?.let { params["mode"] = it }
        }

        return when (type) {
            "vless" -> {
                val uuid = ob.optString("uuid").ifBlank { return null }
                val flow = ob.optString("flow")
                val stream = buildStreamSettings(transportType, security, params, host)
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "vless")
                    put("settings", JSONObject().apply {
                        put("vnext", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("users", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("id", uuid)
                                        put("encryption", "none")
                                        if (flow.isNotBlank()) put("flow", flow)
                                    })
                                })
                            })
                        })
                    })
                    put("streamSettings", stream)
                }
                buildServerFromOutbound(index, remarks, "VLESS", transportType, security, host, port, outbound)
            }
            "vmess" -> {
                val uuid = ob.optString("uuid").ifBlank { return null }
                val aid = ob.optInt("alter_id", 0)
                val scy = ob.optString("security", "auto").ifBlank { "auto" }
                val stream = buildStreamSettings(transportType, security, params, host)
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "vmess")
                    put("settings", JSONObject().apply {
                        put("vnext", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("users", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("id", uuid)
                                        put("alterId", aid)
                                        put("security", scy)
                                    })
                                })
                            })
                        })
                    })
                    put("streamSettings", stream)
                }
                buildServerFromOutbound(index, remarks, "VMess", transportType, security, host, port, outbound)
            }
            "trojan" -> {
                val password = ob.optString("password").ifBlank { return null }
                val stream = buildStreamSettings(transportType, security, params, host)
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "trojan")
                    put("settings", JSONObject().apply {
                        put("servers", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("password", password)
                            })
                        })
                    })
                    put("streamSettings", stream)
                }
                buildServerFromOutbound(index, remarks, "Trojan", transportType, security, host, port, outbound)
            }
            "shadowsocks" -> {
                val method = ob.optString("method").ifBlank { return null }
                val password = ob.optString("password")
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "shadowsocks")
                    put("settings", JSONObject().apply {
                        put("servers", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("method", method)
                                put("password", password)
                                put("uot", true)
                            })
                        })
                    })
                    put("streamSettings", JSONObject().apply {
                        put("network", "tcp")
                        put("security", "none")
                    })
                }
                val secLabel = if (method.startsWith("2022-")) "ss2022" else "aead"
                buildServerFromOutbound(index, remarks, "Shadowsocks", "tcp", secLabel, host, port, outbound)
            }
            "hysteria2", "hysteria" -> {
                val password = ob.optString("password")
                val obfsObj = ob.optJSONObject("obfs")
                val obfsType = obfsObj?.optString("type").orEmpty()
                val obfsPass = obfsObj?.optString("password").orEmpty()
                buildHysteria2Server(
                    index = index,
                    remarks = remarks,
                    host = host,
                    port = port,
                    auth = password,
                    sni = sni,
                    fp = utlsFp.ifBlank { "firefox" },
                    alpn = alpnList.ifEmpty { listOf("h3") },
                    insecure = insecure,
                    obfsType = obfsType,
                    obfsPassword = obfsPass
                )
            }
            "wireguard" -> {
                val privateKey = ob.optString("private_key").ifBlank { return null }
                val publicKey = ob.optString("peer_public_key").ifBlank {
                    ob.optJSONArray("peers")?.optJSONObject(0)?.optString("public_key").orEmpty()
                }
                if (publicKey.isBlank()) return null
                val addrs = mutableListOf<String>()
                ob.optJSONArray("local_address")?.let { arr ->
                    for (k in 0 until arr.length()) arr.optString(k).takeIf { it.isNotBlank() }?.let { addrs.add(it) }
                }
                val mtu = ob.optInt("mtu", 1280)
                buildWireGuardServer(
                    index = index,
                    remarks = remarks,
                    host = host,
                    port = port,
                    secretKey = privateKey,
                    publicKey = publicKey,
                    localAddresses = addrs.ifEmpty { listOf("10.0.0.2/32") },
                    mtu = mtu,
                    reserved = emptyList()
                )
            }
            "socks" -> {
                val user = ob.optString("username")
                val pass = ob.optString("password")
                buildSocksServer(index, remarks, host, port, user, pass)
            }
            else -> null
        }
    }

    private fun parseXrayJsonObject(item: JSONObject, index: Int): VpnServer? {
        val remarks = item.optString("remarks", "Сервер #${index + 1}").trim()
        if (remarks.endsWith("👇")) return null

        var proto = ""
        var network = "tcp"
        var security = "tls"
        var address = ""
        var port = 443

        val outbounds = item.optJSONArray("outbounds") ?: return null
        for (j in 0 until outbounds.length()) {
            val outbound = outbounds.optJSONObject(j) ?: continue
            val obProto = outbound.optString("protocol").lowercase()
            if (obProto in setOf("", "freedom", "blackhole", "loopback", "dns")) continue
            val tag = outbound.optString("tag")
            if (tag == "proxy" || address.isBlank() || obProto in setOf("vless", "vmess", "trojan", "shadowsocks", "hysteria", "wireguard")) {
                proto = normalizeProtocolDisplay(obProto)
                val settings = outbound.optJSONObject("settings")
                val vnext = settings?.optJSONArray("vnext")
                val servers = settings?.optJSONArray("servers")
                val peers = settings?.optJSONArray("peers")

                when {
                    vnext != null && vnext.length() > 0 -> {
                        val first = vnext.getJSONObject(0)
                        address = first.optString("address", address)
                        port = first.optInt("port", 443)
                    }
                    servers != null && servers.length() > 0 -> {
                        val first = servers.getJSONObject(0)
                        address = first.optString("address", address)
                        port = first.optInt("port", 443)
                    }
                    peers != null && peers.length() > 0 -> {
                        val ep = peers.getJSONObject(0).optString("endpoint", "")
                        if (ep.contains(":")) {
                            address = ep.substringBeforeLast(":").trim('[', ']')
                            port = ep.substringAfterLast(":").toIntOrNull() ?: 51820
                        }
                        network = "wireguard"
                        security = "noise"
                    }
                    settings?.has("address") == true -> {
                        address = settings.optString("address", address)
                        port = settings.optInt("port", 443)
                    }
                }

                val stream = outbound.optJSONObject("streamSettings")
                if (stream != null) {
                    network = stream.optString("network", network)
                    security = stream.optString("security", if (proto == "Shadowsocks") "aead" else "tls")
                }
                if (tag == "proxy" && address.isNotBlank()) break
                if (address.isNotBlank() && j == 0) break
            }
        }

        if (address.isBlank() || proto.isBlank()) return null

        val (flag, countryCode, cleanName) = extractCountryAndName(remarks)
        val category = determineCategory(cleanName, remarks, proto, countryCode)
        val multiplier = extractMultiplier(remarks)

        return VpnServer(
            id = "srv_cfg_${index}_${address.hashCode()}",
            name = cleanName,
            countryCode = countryCode,
            flag = flag,
            protocol = proto,
            network = network,
            security = security,
            address = address,
            port = port,
            category = category,
            trafficMultiplier = multiplier,
            pingMs = null,
            rawConfig = item.toString()
        )
    }

    private fun looksLikeClashYaml(text: String): Boolean {
        return Regex("""(?m)^\s*proxies\s*:\s*$""").containsMatchIn(text) ||
            (text.contains("proxies:") && (text.contains("type:") || text.contains("\"type\"")))
    }

    private fun parseClashYaml(yaml: String): List<VpnServer> {
        val result = mutableListOf<VpnServer>()
        val lines = yaml.lines()
        var inProxies = false
        val currentMap = mutableMapOf<String, String>()
        var subSection = ""

        fun flushCurrent() {
            if (currentMap.isNotEmpty()) {
                buildServerFromClashMap(currentMap, result.size)?.let { result.add(it) }
                currentMap.clear()
                subSection = ""
            }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isBlank() || trimmed.startsWith("#")) continue
            val indent = rawLine.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)

            if (!inProxies) {
                if (trimmed == "proxies:" || trimmed.startsWith("proxies:")) {
                    inProxies = true
                }
                continue
            }

            // Left proxies block when top-level key appears
            if (indent == 0 && !trimmed.startsWith("-")) {
                flushCurrent()
                inProxies = false
                continue
            }

            if (trimmed.startsWith("-")) {
                val afterDash = trimmed.removePrefix("-").trim()
                if (afterDash.startsWith("{") && afterDash.endsWith("}")) {
                    flushCurrent()
                    try {
                        val json = JSONObject(afterDash)
                        val flowMap = mutableMapOf<String, String>()
                        json.keys().forEach { k ->
                            val v = json.opt(k)
                            if (v is JSONObject) {
                                v.keys().forEach { sk -> flowMap["$k.$sk"] = v.optString(sk) }
                            } else if (v is JSONArray) {
                                flowMap[k] = (0 until v.length()).joinToString(",") { idx -> v.optString(idx) }
                            } else if (v != null) {
                                flowMap[k] = v.toString()
                            }
                        }
                        buildServerFromClashMap(flowMap, result.size)?.let { result.add(it) }
                    } catch (_: Exception) {
                        // Ignore malformed inline YAML flow object
                    }
                    continue
                } else {
                    flushCurrent()
                    subSection = ""
                    parseYamlKvInto(afterDash, "", currentMap)
                    continue
                }
            }

            if (trimmed.contains(":")) {
                val colon = trimmed.indexOf(':')
                val key = trimmed.substring(0, colon).trim()
                val value = trimmed.substring(colon + 1).trim()
                if (value.isEmpty() && indent >= 2) {
                    subSection = key
                } else {
                    val prefix = if (indent >= 6 && subSection.isNotBlank()) "$subSection." else ""
                    if (indent <= 4) subSection = ""
                    parseYamlKvInto(trimmed, prefix, currentMap)
                }
            }
        }
        flushCurrent()
        return result
    }

    private fun parseYamlKvInto(kvLine: String, prefix: String, out: MutableMap<String, String>) {
        val colon = kvLine.indexOf(':')
        if (colon <= 0) return
        val key = kvLine.substring(0, colon).trim().trim('"', '\'')
        var value = kvLine.substring(colon + 1).trim()
        // Strip inline comment only when unquoted
        if (!value.startsWith("\"") && !value.startsWith("'")) {
            val hashComment = value.indexOf(" #")
            if (hashComment > 0) value = value.substring(0, hashComment).trim()
        }
        value = value.trim('"', '\'', '[', ']')
        if (key.isNotBlank() && value.isNotBlank()) {
            out["$prefix$key"] = value
        }
    }

    private fun buildServerFromClashMap(map: Map<String, String>, index: Int): VpnServer? {
        val type = (map["type"] ?: return null).lowercase()
        val host = map["server"]?.takeIf { it.isNotBlank() } ?: return null
        val port = map["port"]?.toIntOrNull() ?: 443
        val remarks = map["name"]?.takeIf { it.isNotBlank() } ?: "${type.uppercase()} $host"

        val network = normalizeNetwork(map["network"] ?: "tcp")
        val tlsEnabled = map["tls"].equals("true", ignoreCase = true)
        val pbk = map["reality-opts.public-key"] ?: ""
        val sid = map["reality-opts.short-id"] ?: ""
        val isReality = pbk.isNotBlank()
        val security = when {
            isReality -> "reality"
            tlsEnabled || type in setOf("trojan", "hysteria2", "hysteria") -> "tls"
            else -> "none"
        }

        val params = mutableMapOf<String, String>()
        (map["servername"] ?: map["sni"])?.takeIf { it.isNotBlank() }?.let { params["sni"] = it }
        map["client-fingerprint"]?.takeIf { it.isNotBlank() }?.let { params["fp"] = it }
        map["skip-cert-verify"]?.let { if (it.equals("true", true)) params["allowInsecure"] = "1" }
        map["alpn"]?.takeIf { it.isNotBlank() }?.let { params["alpn"] = it }
        if (isReality) {
            params["pbk"] = pbk
            if (sid.isNotBlank()) params["sid"] = sid
        }
        (map["ws-opts.path"] ?: map["h2-opts.path"])?.takeIf { it.isNotBlank() }?.let { params["path"] = it }
        (map["ws-opts.headers.Host"] ?: map["ws-opts.headers.host"] ?: map["h2-opts.host"])
            ?.takeIf { it.isNotBlank() }?.let { params["host"] = it }
        map["grpc-opts.grpc-service-name"]?.takeIf { it.isNotBlank() }?.let { params["serviceName"] = it }

        return when (type) {
            "vless" -> {
                val uuid = map["uuid"]?.takeIf { it.isNotBlank() } ?: return null
                val flow = map["flow"].orEmpty()
                val stream = buildStreamSettings(network, security, params, host)
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "vless")
                    put("settings", JSONObject().apply {
                        put("vnext", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("users", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("id", uuid)
                                        put("encryption", "none")
                                        if (flow.isNotBlank()) put("flow", flow)
                                    })
                                })
                            })
                        })
                    })
                    put("streamSettings", stream)
                }
                buildServerFromOutbound(index, remarks, "VLESS", network, security, host, port, outbound)
            }
            "vmess" -> {
                val uuid = map["uuid"]?.takeIf { it.isNotBlank() } ?: return null
                val aid = map["alterId"]?.toIntOrNull() ?: 0
                val scy = map["cipher"] ?: "auto"
                val stream = buildStreamSettings(network, security, params, host)
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "vmess")
                    put("settings", JSONObject().apply {
                        put("vnext", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("users", JSONArray().apply {
                                    put(JSONObject().apply {
                                        put("id", uuid)
                                        put("alterId", aid)
                                        put("security", scy)
                                    })
                                })
                            })
                        })
                    })
                    put("streamSettings", stream)
                }
                buildServerFromOutbound(index, remarks, "VMess", network, security, host, port, outbound)
            }
            "trojan" -> {
                val password = map["password"]?.takeIf { it.isNotBlank() } ?: return null
                val stream = buildStreamSettings(network, security, params, host)
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "trojan")
                    put("settings", JSONObject().apply {
                        put("servers", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("password", password)
                            })
                        })
                    })
                    put("streamSettings", stream)
                }
                buildServerFromOutbound(index, remarks, "Trojan", network, security, host, port, outbound)
            }
            "ss" -> {
                val method = map["cipher"]?.takeIf { it.isNotBlank() } ?: return null
                val password = map["password"].orEmpty()
                val outbound = JSONObject().apply {
                    put("tag", "proxy")
                    put("protocol", "shadowsocks")
                    put("settings", JSONObject().apply {
                        put("servers", JSONArray().apply {
                            put(JSONObject().apply {
                                put("address", host)
                                put("port", port)
                                put("method", method)
                                put("password", password)
                                put("uot", true)
                            })
                        })
                    })
                    put("streamSettings", JSONObject().apply {
                        put("network", "tcp")
                        put("security", "none")
                    })
                }
                val secLabel = if (method.startsWith("2022-")) "ss2022" else "aead"
                buildServerFromOutbound(index, remarks, "Shadowsocks", "tcp", secLabel, host, port, outbound)
            }
            "hysteria2", "hysteria" -> {
                val auth = map["password"] ?: map["auth-str"] ?: ""
                val sni = (map["sni"] ?: map["servername"] ?: host).ifBlank { host }
                val insecure = map["skip-cert-verify"].equals("true", true)
                val alpn = map["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
                    ?.ifEmpty { listOf("h3") } ?: listOf("h3")
                buildHysteria2Server(
                    index = index,
                    remarks = remarks,
                    host = host,
                    port = port,
                    auth = auth,
                    sni = sni,
                    fp = map["client-fingerprint"] ?: "firefox",
                    alpn = alpn,
                    insecure = insecure,
                    obfsType = map["obfs"].orEmpty(),
                    obfsPassword = map["obfs-password"].orEmpty()
                )
            }
            "wireguard" -> {
                val secretKey = map["private-key"]?.takeIf { it.isNotBlank() } ?: return null
                val publicKey = map["public-key"]?.takeIf { it.isNotBlank() } ?: return null
                val addrs = listOfNotNull(map["ip"]?.takeIf { it.isNotBlank() }?.let { if (it.contains("/")) it else "$it/32" })
                    .ifEmpty { listOf("10.0.0.2/32") }
                val mtu = map["mtu"]?.toIntOrNull() ?: 1280
                buildWireGuardServer(index, remarks, host, port, secretKey, publicKey, addrs, mtu, emptyList())
            }
            "socks5" -> {
                buildSocksServer(index, remarks, host, port, map["username"].orEmpty(), map["password"].orEmpty())
            }
            else -> null
        }
    }

    private fun parseFlexibleUri(raw: String): FlexibleUri? {
        val trimmed = raw.trim()
        val schemeIdx = trimmed.indexOf("://")
        if (schemeIdx <= 0) return null
        val scheme = trimmed.substring(0, schemeIdx).lowercase()
        val rest = trimmed.substring(schemeIdx + 3)

        val hashIdx = rest.indexOf('#')
        val beforeHash = if (hashIdx >= 0) rest.substring(0, hashIdx) else rest
        val rawFragment = if (hashIdx >= 0) rest.substring(hashIdx + 1) else null

        val queryIdx = beforeHash.indexOf('?')
        val authorityAndPath = if (queryIdx >= 0) beforeHash.substring(0, queryIdx) else beforeHash
        val rawQuery = if (queryIdx >= 0) beforeHash.substring(queryIdx + 1) else null

        val slashIdx = authorityAndPath.indexOf('/')
        val authority = if (slashIdx >= 0) authorityAndPath.substring(0, slashIdx) else authorityAndPath
        val path = if (slashIdx >= 0) authorityAndPath.substring(slashIdx) else ""

        val atIdx = authority.lastIndexOf('@')
        val userInfo = if (atIdx >= 0) authority.substring(0, atIdx) else null
        val hostPortRaw = if (atIdx >= 0) authority.substring(atIdx + 1) else authority
        if (hostPortRaw.isBlank()) return null

        val host: String
        val port: Int?
        if (hostPortRaw.startsWith("[")) {
            val closeBracket = hostPortRaw.indexOf(']')
            if (closeBracket <= 1) return null
            host = hostPortRaw.substring(1, closeBracket)
            val afterBracket = hostPortRaw.substring(closeBracket + 1)
            port = if (afterBracket.startsWith(":")) {
                parsePrimaryPort(afterBracket.substring(1))
            } else null
        } else {
            val lastColon = hostPortRaw.lastIndexOf(':')
            if (lastColon > 0 && hostPortRaw.indexOf(':') == lastColon) {
                host = hostPortRaw.substring(0, lastColon)
                port = parsePrimaryPort(hostPortRaw.substring(lastColon + 1))
            } else {
                host = hostPortRaw
                port = null
            }
        }

        if (host.isBlank()) return null
        return FlexibleUri(
            scheme = scheme,
            userInfo = userInfo,
            host = host,
            port = port,
            path = path,
            rawQuery = rawQuery,
            rawFragment = rawFragment
        )
    }

    private fun parsePrimaryPort(portPart: String): Int? {
        val cleaned = portPart.trim().substringBefore(',').substringBefore('-').substringBefore('/')
        return cleaned.toIntOrNull()?.takeIf { it in 1..65535 }
    }

    private fun parseVlessUri(raw: String, index: Int): VpnServer? {
        val uri = parseFlexibleUri(raw) ?: return null
        val uuid = decodeUrl(uri.userInfo ?: return null)
        if (uuid.isBlank()) return null
        val host = uri.host
        val port = uri.port ?: 443
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "VLESS $host" }

        val network = normalizeNetwork(params["type"] ?: "tcp")
        val security = params["security"]?.lowercase()?.ifBlank { "none" } ?: "none"
        val flow = params["flow"] ?: ""

        val stream = buildStreamSettings(network, security, params, host)
        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vless")
            put("settings", JSONObject().apply {
                put("vnext", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", host)
                        put("port", port)
                        put("users", JSONArray().apply {
                            put(JSONObject().apply {
                                put("id", uuid)
                                put("encryption", params["encryption"]?.ifBlank { "none" } ?: "none")
                                if (flow.isNotBlank()) put("flow", flow)
                            })
                        })
                    })
                })
            })
            put("streamSettings", stream)
        }

        return buildServerFromOutbound(
            index = index,
            remarks = remarks,
            proto = "VLESS",
            network = network,
            security = security,
            address = host,
            port = port,
            outbound = outbound
        )
    }

    private fun parseVmessUri(raw: String, index: Int): VpnServer? {
        val payload = raw.substringAfter("://").trim()
        // Support both V2RayN Base64 JSON and vmess://uuid@host:port?...#remarks URI format
        if (payload.contains("@")) {
            val uri = parseFlexibleUri(raw) ?: return null
            val uuid = decodeUrl(uri.userInfo ?: return null)
            val host = uri.host
            val port = uri.port ?: 443
            val params = parseQueryParams(uri.rawQuery)
            val remarks = decodeFragment(uri.rawFragment).ifBlank { "VMess $host" }
            val net = normalizeNetwork(params["type"] ?: "tcp")
            val tls = params["security"]?.lowercase()?.ifBlank { "none" } ?: "none"
            val stream = buildStreamSettings(net, tls, params, host)
            val outbound = JSONObject().apply {
                put("tag", "proxy")
                put("protocol", "vmess")
                put("settings", JSONObject().apply {
                    put("vnext", JSONArray().apply {
                        put(JSONObject().apply {
                            put("address", host)
                            put("port", port)
                            put("users", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("id", uuid)
                                    put("alterId", params["aid"]?.toIntOrNull() ?: 0)
                                    put("security", params["encryption"] ?: "auto")
                                })
                            })
                        })
                    })
                })
                put("streamSettings", stream)
            }
            return buildServerFromOutbound(index, remarks, "VMess", net, tls, host, port, outbound)
        }

        val decoded = decodeBase64Safe(payload) ?: return null
        val json = JSONObject(decoded)

        val host = json.optString("add").ifBlank { return null }
        val port = json.opt("port")?.toString()?.toIntOrNull() ?: 443
        val uuid = json.optString("id").ifBlank { return null }
        val aid = json.opt("aid")?.toString()?.toIntOrNull() ?: 0
        val remarks = json.optString("ps", "VMess $host").ifBlank { "VMess $host" }
        val net = normalizeNetwork(json.optString("net", "tcp"))
        val tls = json.optString("tls", "").lowercase().ifBlank { "none" }
        val sni = json.optString("sni").ifBlank { json.optString("host") }
        val path = json.optString("path", "/")
        val wsHost = json.optString("host", host)
        val headerType = json.optString("type", "")

        val params = buildMap<String, String> {
            if (sni.isNotBlank()) put("sni", sni)
            if (wsHost.isNotBlank()) put("host", wsHost)
            if (path.isNotBlank()) put("path", path)
            if (headerType.isNotBlank()) put("headerType", headerType)
            json.optString("fp").takeIf { it.isNotBlank() }?.let { put("fp", it) }
            json.optString("alpn").takeIf { it.isNotBlank() }?.let { put("alpn", it) }
            if (net == "grpc" && path.isNotBlank()) put("serviceName", path)
        }

        val stream = buildStreamSettings(net, tls, params, host)
        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vmess")
            put("settings", JSONObject().apply {
                put("vnext", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", host)
                        put("port", port)
                        put("users", JSONArray().apply {
                            put(JSONObject().apply {
                                put("id", uuid)
                                put("alterId", aid)
                                put("security", json.optString("scy", "auto").ifBlank { "auto" })
                            })
                        })
                    })
                })
            })
            put("streamSettings", stream)
        }

        return buildServerFromOutbound(
            index = index,
            remarks = remarks,
            proto = "VMess",
            network = net,
            security = tls,
            address = host,
            port = port,
            outbound = outbound
        )
    }

    private fun parseTrojanUri(raw: String, index: Int): VpnServer? {
        val uri = parseFlexibleUri(raw) ?: return null
        val password = decodeUrl(uri.userInfo ?: return null)
        val host = uri.host
        val port = uri.port ?: 443
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "Trojan $host" }
        val network = normalizeNetwork(params["type"] ?: "tcp")
        val security = params["security"]?.lowercase()?.ifBlank { "tls" } ?: "tls"

        val stream = buildStreamSettings(network, security, params, host)
        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "trojan")
            put("settings", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", host)
                        put("port", port)
                        put("password", password)
                    })
                })
            })
            put("streamSettings", stream)
        }

        return buildServerFromOutbound(
            index = index,
            remarks = remarks,
            proto = "Trojan",
            network = network,
            security = security,
            address = host,
            port = port,
            outbound = outbound
        )
    }

    private fun parseShadowsocksUri(raw: String, index: Int): VpnServer? {
        val withoutScheme = raw.substringAfter("://")
        val fragmentPart = if (withoutScheme.contains("#")) withoutScheme.substringAfter("#") else ""
        val beforeFragment = withoutScheme.substringBefore("#")
        val mainPart = beforeFragment.substringBefore("?").trimEnd('/')
        val remarks = decodeUrl(fragmentPart).ifBlank { "Shadowsocks #${index + 1}" }

        val method: String
        val password: String
        val host: String
        val port: Int

        if (mainPart.contains("@")) {
            val userInfoRaw = mainPart.substringBefore("@")
            val hostPortRaw = mainPart.substringAfter("@")
            val decodedUser = if (userInfoRaw.contains(":")) {
                decodeUrl(userInfoRaw)
            } else {
                decodeBase64Safe(userInfoRaw) ?: decodeUrl(userInfoRaw)
            }
            if (!decodedUser.contains(":")) return null
            method = decodedUser.substringBefore(":")
            password = decodedUser.substringAfter(":")
            val parsedHostPort = parseHostPort(hostPortRaw, 8388) ?: return null
            host = parsedHostPort.first
            port = parsedHostPort.second
        } else {
            val decoded = decodeBase64Safe(mainPart) ?: return null
            if (!decoded.contains("@")) return null
            val creds = decoded.substringBeforeLast("@")
            val hostPortRaw = decoded.substringAfterLast("@")
            if (!creds.contains(":")) return null
            method = creds.substringBefore(":")
            password = creds.substringAfter(":")
            val parsedHostPort = parseHostPort(hostPortRaw, 8388) ?: return null
            host = parsedHostPort.first
            port = parsedHostPort.second
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "shadowsocks")
            put("settings", JSONObject().apply {
                put("servers", JSONArray().apply {
                    put(JSONObject().apply {
                        put("address", host)
                        put("port", port)
                        put("method", method)
                        put("password", password)
                        put("uot", true)
                    })
                })
            })
            put("streamSettings", JSONObject().apply {
                put("network", "tcp")
                put("security", "none")
            })
        }

        val secLabel = if (method.startsWith("2022-")) "ss2022" else "aead"
        return buildServerFromOutbound(
            index = index,
            remarks = remarks,
            proto = "Shadowsocks",
            network = "tcp",
            security = secLabel,
            address = host,
            port = port,
            outbound = outbound
        )
    }

    private fun parseHysteria2Uri(raw: String, index: Int): VpnServer? {
        val uri = parseFlexibleUri(raw) ?: return null
        val auth = decodeUrl(uri.userInfo ?: "")
        val host = uri.host
        val port = uri.port ?: 443
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "Hysteria 2 $host" }
        val sni = (params["sni"] ?: params["peer"] ?: host).ifBlank { host }
        val insecure = params["insecure"] == "1" ||
            params["insecure"].equals("true", true) ||
            params["allowInsecure"] == "1" ||
            params["allowInsecure"].equals("true", true)
        val alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
            ?.ifEmpty { listOf("h3") } ?: listOf("h3")

        return buildHysteria2Server(
            index = index,
            remarks = remarks,
            host = host,
            port = port,
            auth = auth,
            sni = sni,
            fp = params["fp"] ?: "firefox",
            alpn = alpn,
            insecure = insecure,
            obfsType = params["obfs"].orEmpty(),
            obfsPassword = params["obfs-password"].orEmpty()
        )
    }

    private fun buildHysteria2Server(
        index: Int,
        remarks: String,
        host: String,
        port: Int,
        auth: String,
        sni: String,
        fp: String,
        alpn: List<String>,
        insecure: Boolean,
        obfsType: String,
        obfsPassword: String
    ): VpnServer {
        val tlsSettings = JSONObject().apply {
            put("serverName", sni)
            put("fingerprint", fp)
            put("alpn", JSONArray(alpn))
            if (insecure) put("allowInsecure", true)
        }

        val hysteriaSettings = JSONObject().apply {
            put("version", 2)
            if (auth.isNotBlank()) put("auth", auth)
        }

        val finalmask = JSONObject().apply {
            put("quicParams", JSONObject().apply {
                put("keepAlivePeriod", 10)
            })
            if (obfsType.equals("salamander", ignoreCase = true) && obfsPassword.isNotBlank()) {
                put("udp", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "salamander")
                        put("settings", JSONObject().apply {
                            put("password", obfsPassword)
                        })
                    })
                })
            }
        }

        val streamSettings = JSONObject().apply {
            put("network", "hysteria")
            put("hysteriaSettings", hysteriaSettings)
            put("security", "tls")
            put("tlsSettings", tlsSettings)
            put("finalmask", finalmask)
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "hysteria")
            put("settings", JSONObject().apply {
                put("address", host)
                put("port", port)
                put("version", 2)
            })
            put("streamSettings", streamSettings)
        }

        return buildServerFromOutbound(
            index = index,
            remarks = remarks,
            proto = "Hysteria 2",
            network = "hysteria",
            security = "tls",
            address = host,
            port = port,
            outbound = outbound
        )
    }

    private fun parseWireGuardUri(raw: String, index: Int): VpnServer? {
        val uri = parseFlexibleUri(raw) ?: return null
        val secretKey = decodeUrl(uri.userInfo ?: return null)
        val host = uri.host
        val port = uri.port ?: 51820
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "WireGuard $host" }

        val publicKey = params["publickey"] ?: params["pbk"] ?: return null
        val localAddresses = (params["address"] ?: "10.0.0.2/32")
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val mtu = params["mtu"]?.toIntOrNull() ?: 1280
        val reserved = params["reserved"]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            .orEmpty()

        return buildWireGuardServer(index, remarks, host, port, secretKey, publicKey, localAddresses, mtu, reserved)
    }

    private fun buildWireGuardServer(
        index: Int,
        remarks: String,
        host: String,
        port: Int,
        secretKey: String,
        publicKey: String,
        localAddresses: List<String>,
        mtu: Int,
        reserved: List<Int>
    ): VpnServer {
        val endpointHost = if (host.contains(":") && !host.startsWith("[")) "[$host]" else host
        val peerObj = JSONObject().apply {
            put("publicKey", publicKey)
            put("endpoint", "$endpointHost:$port")
            put("keepAlive", 25)
            put("allowedIPs", JSONArray().apply {
                put("0.0.0.0/0")
                put("::/0")
            })
        }

        val wgSettings = JSONObject().apply {
            put("secretKey", secretKey)
            put("address", JSONArray(localAddresses))
            put("peers", JSONArray().apply { put(peerObj) })
            put("mtu", mtu)
            if (reserved.isNotEmpty()) put("reserved", JSONArray(reserved))
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "wireguard")
            put("settings", wgSettings)
        }

        return buildServerFromOutbound(
            index = index,
            remarks = remarks,
            proto = "WireGuard",
            network = "wireguard",
            security = "noise",
            address = host,
            port = port,
            outbound = outbound
        )
    }

    private fun parseSocksUri(raw: String, index: Int): VpnServer? {
        val uri = parseFlexibleUri(raw) ?: return null
        val host = uri.host
        val port = uri.port ?: 1080
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "SOCKS5 $host" }
        val userInfoRaw = uri.userInfo.orEmpty()
        val decodedUserInfo = if (userInfoRaw.isNotBlank() && !userInfoRaw.contains(":")) {
            decodeBase64Safe(userInfoRaw) ?: decodeUrl(userInfoRaw)
        } else {
            decodeUrl(userInfoRaw)
        }

        val user = if (decodedUserInfo.contains(":")) decodedUserInfo.substringBefore(":") else ""
        val pass = if (decodedUserInfo.contains(":")) decodedUserInfo.substringAfter(":") else ""
        return buildSocksServer(index, remarks, host, port, user, pass)
    }

    private fun buildSocksServer(
        index: Int,
        remarks: String,
        host: String,
        port: Int,
        user: String,
        pass: String
    ): VpnServer {
        val serverObj = JSONObject().apply {
            put("address", host)
            put("port", port)
            if (user.isNotBlank() || pass.isNotBlank()) {
                put("users", JSONArray().apply {
                    put(JSONObject().apply {
                        put("user", user)
                        put("pass", pass)
                    })
                })
            }
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("servers", JSONArray().apply { put(serverObj) })
            })
        }

        return buildServerFromOutbound(
            index = index,
            remarks = remarks,
            proto = "SOCKS5",
            network = "tcp",
            security = "none",
            address = host,
            port = port,
            outbound = outbound
        )
    }

    private fun buildStreamSettings(
        network: String,
        security: String,
        params: Map<String, String>,
        defaultHost: String
    ): JSONObject {
        val sni = params["sni"]?.takeIf { it.isNotBlank() }
            ?: params["peer"]?.takeIf { it.isNotBlank() }
            ?: params["host"]?.takeIf { it.isNotBlank() }
            ?: defaultHost
        val fp = params["fp"]?.takeIf { it.isNotBlank() } ?: "chrome"
        val path = params["path"]?.takeIf { it.isNotBlank() } ?: "/"
        val hostHeader = params["host"]?.takeIf { it.isNotBlank() } ?: sni

        return JSONObject().apply {
            put("network", network)
            put("security", security)

            when (network) {
                "tcp" -> {
                    val headerType = params["headerType"] ?: params["header"] ?: "none"
                    if (headerType.equals("http", ignoreCase = true)) {
                        put("tcpSettings", JSONObject().apply {
                            put("header", JSONObject().apply {
                                put("type", "http")
                                put("request", JSONObject().apply {
                                    put("path", JSONArray().apply { put(path) })
                                    put("headers", JSONObject().apply {
                                        put("Host", JSONArray().apply { put(hostHeader) })
                                    })
                                })
                            })
                        })
                    }
                }
                "ws" -> put("wsSettings", JSONObject().apply {
                    put("path", path)
                    put("headers", JSONObject().apply {
                        put("Host", hostHeader)
                    })
                })
                "xhttp", "splithttp" -> put("xhttpSettings", JSONObject().apply {
                    put("mode", params["mode"]?.ifBlank { "auto" } ?: "auto")
                    put("host", hostHeader)
                    put("path", path)
                    params["extra"]?.takeIf { it.isNotBlank() }?.let { extraRaw ->
                        try {
                            put("extra", JSONObject(extraRaw))
                        } catch (_: Exception) {
                            // Ignore malformed extra JSON
                        }
                    }
                })
                "httpupgrade" -> put("httpupgradeSettings", JSONObject().apply {
                    put("host", hostHeader)
                    put("path", path)
                })
                "grpc" -> put("grpcSettings", JSONObject().apply {
                    put("serviceName", params["serviceName"] ?: params["sn"] ?: path.trimStart('/'))
                    put("multiMode", (params["mode"] ?: "").equals("multi", ignoreCase = true))
                })
                "kcp" -> put("kcpSettings", JSONObject().apply {
                    put("mtu", 1280)
                    put("tti", 20)
                    put("congestion", true)
                    if (!params["seed"].isNullOrBlank()) put("seed", params["seed"])
                })
            }

            when (security) {
                "reality" -> put("realitySettings", JSONObject().apply {
                    put("serverName", sni)
                    put("publicKey", params["pbk"] ?: "")
                    put("shortId", params["sid"] ?: "")
                    put("spiderX", params["spx"]?.ifBlank { "/" } ?: "/")
                    put("fingerprint", fp)
                    params["pqv"]?.takeIf { it.isNotBlank() }?.let { put("mldsa65Verify", it) }
                })
                "tls" -> put("tlsSettings", JSONObject().apply {
                    put("serverName", sni)
                    put("fingerprint", fp)
                    val alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
                    if (!alpn.isNullOrEmpty()) {
                        put("alpn", JSONArray(alpn))
                    }
                    val allowInsecure = params["allowInsecure"] == "1" ||
                        params["allowInsecure"].equals("true", ignoreCase = true) ||
                        params["insecure"] == "1" ||
                        params["insecure"].equals("true", ignoreCase = true)
                    if (allowInsecure) {
                        put("allowInsecure", true)
                    }
                })
            }
        }
    }

    private fun buildServerFromOutbound(
        index: Int,
        remarks: String,
        proto: String,
        network: String,
        security: String,
        address: String,
        port: Int,
        outbound: JSONObject
    ): VpnServer {
        val rootConfig = JSONObject().apply {
            put("remarks", remarks)
            put("log", JSONObject().apply { put("loglevel", "warning") })
            put("outbounds", JSONArray().apply {
                put(outbound)
                put(JSONObject().apply {
                    put("tag", "direct")
                    put("protocol", "freedom")
                })
                put(JSONObject().apply {
                    put("tag", "block")
                    put("protocol", "blackhole")
                })
            })
        }

        val (flag, countryCode, cleanName) = extractCountryAndName(remarks)
        val category = determineCategory(cleanName, remarks, proto, countryCode)
        val multiplier = extractMultiplier(remarks)

        return VpnServer(
            id = "srv_uri_${index}_${address.hashCode()}",
            name = cleanName,
            countryCode = countryCode,
            flag = flag,
            protocol = proto,
            network = network,
            security = security,
            address = address,
            port = port,
            category = category,
            trafficMultiplier = multiplier,
            pingMs = null,
            rawConfig = rootConfig.toString()
        )
    }

    private fun normalizeNetwork(net: String): String {
        return when (val low = net.trim().lowercase()) {
            "raw", "" -> "tcp"
            "websocket" -> "ws"
            "splithttp" -> "xhttp"
            else -> low
        }
    }

    private fun normalizeProtocolDisplay(obProto: String): String {
        return when (obProto.lowercase()) {
            "hysteria", "hysteria2" -> "Hysteria 2"
            "shadowsocks" -> "Shadowsocks"
            "wireguard" -> "WireGuard"
            "trojan" -> "Trojan"
            "vmess" -> "VMess"
            "vless" -> "VLESS"
            "socks", "socks5" -> "SOCKS5"
            else -> obProto.uppercase()
        }
    }

    private fun parseHostPort(hostPortRaw: String, defaultPort: Int): Pair<String, Int>? {
        val clean = hostPortRaw.trim()
        if (clean.isBlank()) return null
        return if (clean.startsWith("[")) {
            val host = clean.substringAfter("[").substringBefore("]")
            val port = parsePrimaryPort(clean.substringAfter("]:", "")) ?: defaultPort
            host to port
        } else if (clean.contains(":")) {
            val host = clean.substringBeforeLast(":")
            val port = parsePrimaryPort(clean.substringAfterLast(":")) ?: defaultPort
            host to port
        } else {
            clean to defaultPort
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        rawQuery.split("&").forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = decodeUrl(pair.substring(0, eq))
                val value = decodeUrl(pair.substring(eq + 1))
                map[key] = value
            }
        }
        return map
    }

    private fun decodeFragment(rawFragment: String?): String {
        return if (rawFragment.isNullOrBlank()) "" else decodeUrl(rawFragment).trim()
    }

    private fun decodeUrl(value: String): String {
        return try {
            URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
        } catch (_: Exception) {
            value
        }
    }

    private fun decodeBase64Safe(input: String): String? {
        val cleaned = input.trim().replace(Regex("\\s+"), "")
        if (cleaned.isBlank()) return null
        val normalizedUrlSafe = cleaned.replace('-', '+').replace('_', '/')
        val padded = when (normalizedUrlSafe.length % 4) {
            1 -> return null
            2 -> "$normalizedUrlSafe=="
            3 -> "$normalizedUrlSafe="
            else -> normalizedUrlSafe
        }
        return try {
            val bytes = Base64.getDecoder().decode(padded)
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun extractCountryAndName(remarks: String): Triple<String, String, String> {
        var flag = "✦"
        var code = "EU"

        val flagMappings = listOf(
            "🇦🇹" to "AT",
            "🇩🇪" to "DE",
            "🇳🇱" to "NL",
            "🇵🇱" to "PL",
            "🇱🇹" to "LT",
            "🇺🇸" to "US",
            "🇸🇪" to "SE",
            "🇪🇪" to "EE",
            "🇪🇺" to "EU",
            "🇬🇧" to "GB",
            "🇫🇷" to "FR",
            "🇨🇭" to "CH",
            "🇹🇷" to "TR",
            "🇯🇵" to "JP",
            "🇫🇮" to "FI",
            "🇸🇬" to "SG",
            "🇰🇿" to "KZ",
            "🇷🇺" to "RU",
            "🇱🇻" to "LV",
            "🇨🇦" to "CA",
            "🇭🇰" to "HK",
            "🇺🇦" to "UA",
            "🇳🇴" to "NO"
        )

        for ((f, c) in flagMappings) {
            if (remarks.contains(f)) {
                flag = f
                code = c
                break
            }
        }

        val name = if (flag != "✦") remarks.replace(flag, "").trim() else remarks.trim()
        return Triple(flag, code, name.ifBlank { remarks })
    }

    fun determineCategory(
        name: String,
        remarks: String,
        protocol: String = "",
        countryCode: String = "EU"
    ): ServerCategory {
        val lower = "$name $remarks $protocol".lowercase()
        return when {
            lower.contains("игр") || lower.contains("gaming") -> ServerCategory.GAMING
            lower.contains("lte") || lower.contains("мобильн") || lower.contains("xhttp") -> ServerCategory.LTE
            lower.contains("авто") || lower.contains("быстр") || lower.contains("⚡") -> ServerCategory.FAST
            lower.contains("сша") || lower.contains("нью-йорк") || countryCode == "US" -> ServerCategory.USA
            else -> ServerCategory.EUROPE
        }
    }

    private fun extractMultiplier(remarks: String): String {
        val regex = Regex("x\\d+")
        return regex.find(remarks)?.value ?: "x1"
    }
}
