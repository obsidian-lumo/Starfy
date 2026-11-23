package com.example.vpn

import com.example.model.ServerCategory
import com.example.model.VpnServer
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Base64

/**
 * Multi-standard VPN subscription & link parser supporting:
 * - Xray / V2Ray JSON arrays and single JSON objects
 * - Base64-encoded subscription feeds
 * - VLESS (TCP / WS / XHTTP / gRPC / HTTPUpgrade / mKCP + Reality / TLS / XTLS-Vision)
 * - VMess (V2RayN JSON Base64 & URI)
 * - Trojan (TLS / Reality / WS / gRPC / XHTTP)
 * - Shadowsocks & SS-2022 (SIP002 & legacy Base64)
 * - Hysteria 2 (hy2://, hysteria2://, hysteria:// with Salamander obfs)
 * - WireGuard (wireguard://, wg:// native Xray outbound)
 * - SOCKS5 / HTTP proxy links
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
        "socks://"
    )

    fun isDirectServerLinks(input: String): Boolean {
        val trimmed = input.trim().lowercase()
        return SUPPORTED_URI_PREFIXES.any { trimmed.startsWith(it) } ||
            trimmed.startsWith("[") ||
            trimmed.startsWith("{")
    }

    fun parsePayload(rawPayload: String): List<VpnServer> {
        val trimmed = rawPayload.trim()
        if (trimmed.isBlank()) return emptyList()

        // 1. JSON array or single JSON object
        if (trimmed.startsWith("[")) {
            return parseXrayJsonArray(trimmed)
        }
        if (trimmed.startsWith("{")) {
            val single = parseXrayJsonObject(JSONObject(trimmed), 0)
            return if (single != null) listOf(single) else emptyList()
        }

        // 2. Direct plaintext URI lines
        val directLines = splitUriLines(trimmed)
        if (directLines.any { line -> SUPPORTED_URI_PREFIXES.any { line.lowercase().startsWith(it) } }) {
            return parseUriLines(directLines)
        }

        // 3. Base64-encoded subscription body
        val decoded = decodeBase64Safe(trimmed)
        if (!decoded.isNullOrBlank()) {
            val decTrimmed = decoded.trim()
            if (decTrimmed.startsWith("[")) return parseXrayJsonArray(decTrimmed)
            if (decTrimmed.startsWith("{")) {
                val single = parseXrayJsonObject(JSONObject(decTrimmed), 0)
                return if (single != null) listOf(single) else emptyList()
            }
            val decodedLines = splitUriLines(decTrimmed)
            if (decodedLines.isNotEmpty()) {
                return parseUriLines(decodedLines)
            }
        }

        return emptyList()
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
        val clean = uriStr.trim()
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
                lower.startsWith("socks://") -> parseSocksUri(clean, index)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun parseXrayJsonArray(jsonStr: String): List<VpnServer> {
        val result = mutableListOf<VpnServer>()
        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                parseXrayJsonObject(item, i)?.let { result.add(it) }
            }
        } catch (_: Exception) {
            // Invalid JSON array
        }
        return result
    }

    private fun parseXrayJsonObject(item: JSONObject, index: Int): VpnServer? {
        val remarks = item.optString("remarks", "Сервер #${index + 1}").trim()
        if (remarks.endsWith("👇")) return null

        var proto = "VLESS"
        var network = "tcp"
        var security = "reality"
        var address = "185.242.19.9"
        var port = 443

        val outbounds = item.optJSONArray("outbounds")
        if (outbounds != null) {
            for (j in 0 until outbounds.length()) {
                val outbound = outbounds.getJSONObject(j)
                val obProto = outbound.optString("protocol").lowercase()
                if (obProto in setOf("freedom", "blackhole", "loopback", "dns")) continue
                val tag = outbound.optString("tag")
                if (tag == "proxy" || j == 0 || obProto in setOf("vless", "vmess", "trojan", "shadowsocks", "hysteria", "wireguard")) {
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
                    if (tag == "proxy") break
                }
            }
        }

        val (flag, countryCode, cleanName) = extractCountryAndName(remarks)
        val category = determineCategory(cleanName, remarks, proto, countryCode)
        val multiplier = extractMultiplier(remarks)

        return VpnServer(
            id = "srv_cfg_$index",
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

    private fun parseVlessUri(raw: String, index: Int): VpnServer? {
        val uri = URI(raw)
        val uuid = uri.userInfo ?: return null
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "VLESS $host" }

        val network = normalizeNetwork(params["type"] ?: "tcp")
        val security = params["security"]?.lowercase() ?: "none"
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
                                put("encryption", params["encryption"] ?: "none")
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

        val params = buildMap<String, String> {
            if (sni.isNotBlank()) put("sni", sni)
            if (wsHost.isNotBlank()) put("host", wsHost)
            if (path.isNotBlank()) put("path", path)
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
        val uri = URI(raw)
        val password = decodeUrl(uri.userInfo ?: return null)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "Trojan $host" }
        val network = normalizeNetwork(params["type"] ?: "tcp")
        val security = params["security"]?.lowercase() ?: "tls"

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
        val mainPart = withoutScheme.substringBefore("#").substringBefore("?")
        val remarks = decodeUrl(fragmentPart).ifBlank { "Shadowsocks #${index + 1}" }

        val method: String
        val password: String
        val host: String
        val port: Int

        if (mainPart.contains("@")) {
            // SIP002: userinfo@host:port
            val userInfoRaw = mainPart.substringBefore("@")
            val hostPortRaw = mainPart.substringAfter("@")
            val decodedUser = decodeBase64Safe(userInfoRaw) ?: decodeUrl(userInfoRaw)
            if (!decodedUser.contains(":")) return null
            method = decodedUser.substringBefore(":")
            password = decodedUser.substringAfter(":")
            val parsedHostPort = parseHostPort(hostPortRaw, 8388) ?: return null
            host = parsedHostPort.first
            port = parsedHostPort.second
        } else {
            // Legacy: base64(method:password@host:port)
            val decoded = decodeBase64Safe(mainPart) ?: return null
            val creds = decoded.substringBeforeLast("@")
            val hostPortRaw = decoded.substringAfterLast("@")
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
        val normalizedRaw = raw.replaceFirst(Regex("^(hy2|hysteria2|hysteria)://", RegexOption.IGNORE_CASE), "https://")
        val uri = URI(normalizedRaw)
        val auth = decodeUrl(uri.userInfo ?: "")
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val params = parseQueryParams(uri.rawQuery)
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "Hysteria 2 $host" }
        val sni = params["sni"] ?: host
        val insecure = params["insecure"] == "1" || params["insecure"].equals("true", true)

        val tlsSettings = JSONObject().apply {
            put("serverName", sni)
            put("fingerprint", params["fp"] ?: "firefox")
            put("alpn", JSONArray().apply { put("h3") })
            if (insecure) put("allowInsecure", true)
        }

        val hysteriaSettings = JSONObject().apply {
            put("version", 2)
            if (auth.isNotBlank()) put("auth", auth)
        }

        val streamSettings = JSONObject().apply {
            put("network", "hysteria")
            put("hysteriaSettings", hysteriaSettings)
            put("security", "tls")
            put("tlsSettings", tlsSettings)
            put("finalmask", JSONObject().apply {
                put("quicParams", JSONObject().apply {
                    put("keepAlivePeriod", 10)
                })
            })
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
        val normalizedRaw = raw.replaceFirst(Regex("^(wireguard|wg)://", RegexOption.IGNORE_CASE), "https://")
        val uri = URI(normalizedRaw)
        val secretKey = decodeUrl(uri.userInfo ?: return null)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 51820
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

        val peerObj = JSONObject().apply {
            put("publicKey", publicKey)
            put("endpoint", "$host:$port")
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
        val uri = URI(raw)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 1080
        val remarks = decodeFragment(uri.rawFragment).ifBlank { "SOCKS5 $host" }
        val userInfo = uri.userInfo

        val serverObj = JSONObject().apply {
            put("address", host)
            put("port", port)
            if (!userInfo.isNullOrBlank() && userInfo.contains(":")) {
                put("users", JSONArray().apply {
                    put(JSONObject().apply {
                        put("user", decodeUrl(userInfo.substringBefore(":")))
                        put("pass", decodeUrl(userInfo.substringAfter(":")))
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
        val sni = params["sni"] ?: params["host"] ?: defaultHost
        val fp = params["fp"] ?: "chrome"
        val path = params["path"] ?: "/"
        val hostHeader = params["host"] ?: sni

        return JSONObject().apply {
            put("network", network)
            put("security", security)

            when (network) {
                "ws" -> put("wsSettings", JSONObject().apply {
                    put("path", path)
                    put("headers", JSONObject().apply {
                        put("Host", hostHeader)
                    })
                })
                "xhttp", "splithttp" -> put("xhttpSettings", JSONObject().apply {
                    put("mode", params["mode"] ?: "auto")
                    put("host", hostHeader)
                    put("path", path)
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
                    put("spiderX", params["spx"] ?: "/")
                    put("fingerprint", fp)
                })
                "tls" -> put("tlsSettings", JSONObject().apply {
                    put("serverName", sni)
                    put("fingerprint", fp)
                    val alpn = params["alpn"]?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
                    if (!alpn.isNullOrEmpty()) {
                        put("alpn", JSONArray(alpn))
                    }
                    if (params["allowInsecure"] == "1" || params["insecure"] == "1") {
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
            "socks" -> "SOCKS5"
            else -> obProto.uppercase()
        }
    }

    private fun parseHostPort(hostPortRaw: String, defaultPort: Int): Pair<String, Int>? {
        val clean = hostPortRaw.trim()
        if (clean.isBlank()) return null
        return if (clean.startsWith("[")) {
            val host = clean.substringAfter("[").substringBefore("]")
            val port = clean.substringAfter("]:", "").toIntOrNull() ?: defaultPort
            host to port
        } else if (clean.contains(":")) {
            val host = clean.substringBeforeLast(":")
            val port = clean.substringAfterLast(":").toIntOrNull() ?: defaultPort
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
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }

    private fun decodeBase64Safe(input: String): String? {
        val cleaned = input.trim().replace("\n", "").replace("\r", "")
        if (cleaned.isBlank()) return null
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return try {
            val bytes = if (padded.contains('-') || padded.contains('_')) {
                Base64.getUrlDecoder().decode(padded)
            } else {
                Base64.getDecoder().decode(padded)
            }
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
            "🇷🇺" to "RU"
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
