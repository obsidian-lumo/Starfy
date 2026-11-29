package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.SubscriptionRepository
import com.example.ui.theme.AppThemeColor
import com.example.ui.util.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Starfy", appName)
    }

    @Test
    fun `subscription repository can parse servers from json`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repository = SubscriptionRepository(context)
        val servers = repository.defaultServers
        assertTrue(servers.isNotEmpty())
        assertTrue(servers.any { it.name.contains("Вена") })
        assertTrue(servers.any { it.protocol == "VLESS" })
    }

    @Test
    fun `theme colors contain all available palettes and respect dark-light filtering`() {
        val colors = AppThemeColor.entries
        assertEquals(12, colors.size)
        assertTrue(colors.contains(AppThemeColor.MONOCHROME_WHITE))
        assertTrue(colors.contains(AppThemeColor.MONOCHROME_BLACK))
        assertTrue(colors.contains(AppThemeColor.CYAN))
        assertTrue(colors.contains(AppThemeColor.EMERALD))
        assertTrue(colors.contains(AppThemeColor.CRIMSON))
        assertTrue(colors.contains(AppThemeColor.GOLD))

        // Dark theme hides black palette and maps MONOCHROME_BLACK -> MONOCHROME_WHITE
        val darkAvailable = colors.filter { !it.isDarkSwatch }
        assertFalse(darkAvailable.contains(AppThemeColor.MONOCHROME_BLACK))
        assertTrue(darkAvailable.contains(AppThemeColor.MONOCHROME_WHITE))
        assertEquals(AppThemeColor.MONOCHROME_WHITE, AppThemeColor.MONOCHROME_BLACK.compatibleWith(isDarkTheme = true))

        // Light theme hides white palette and maps MONOCHROME_WHITE -> MONOCHROME_BLACK
        val lightAvailable = colors.filter { !it.isLightSwatch }
        assertFalse(lightAvailable.contains(AppThemeColor.MONOCHROME_WHITE))
        assertTrue(lightAvailable.contains(AppThemeColor.MONOCHROME_BLACK))
        assertEquals(AppThemeColor.MONOCHROME_BLACK, AppThemeColor.MONOCHROME_WHITE.compatibleWith(isDarkTheme = false))
    }

    @Test
    fun `format utils converts bytes and speed correctly`() {
        val formattedBytes = FormatUtils.formatBytes(175383337052L)
        assertTrue(formattedBytes.contains("GB"))

        val formattedSpeedBytes = FormatUtils.formatSpeed(5_200_000L, com.example.ui.theme.SpeedUnit.BYTES)
        assertTrue(formattedSpeedBytes.contains("MB/s"))

        val formattedSpeedBits = FormatUtils.formatSpeed(5_200_000L, com.example.ui.theme.SpeedUnit.BITS)
        assertTrue(formattedSpeedBits.contains("Мбит/с"))
    }

    @Test
    fun `vpn quick store persists server for control panel tile and resources load`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("starfy_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("pref_subscription_url", "https://example.com/sub").commit()

        val sampleServer = SubscriptionRepository(context).defaultServers.first()
        com.example.data.VpnQuickStore.saveSelectedServer(context, sampleServer)

        val resolved = com.example.data.VpnQuickStore.resolveQuickConnectServer(context)
        assertEquals(sampleServer.id, resolved?.id)
        assertEquals(sampleServer.address, resolved?.address)

        // Verify Quick Settings Tile & Launcher icons resolve properly
        val qsDrawable = context.getDrawable(R.drawable.ic_qs_starfy)
        val launcherDrawable = context.getDrawable(R.mipmap.ic_launcher)
        assertTrue(qsDrawable != null)
        assertTrue(launcherDrawable != null)

        com.example.data.VpnQuickStore.clear(context)
        prefs.edit().clear().commit()
    }

    @Test
    fun `subscription link parser decodes multi-protocol base64 and direct uris`() {
        val vlessReality = "vless://11111111-2222-3333-4444-555555555555@example.org:443?type=xhttp&security=reality&sni=yandex.ru&pbk=testPubKey&sid=1234&fp=firefox#%F0%9F%87%A9%F0%9F%87%AA%20Frankfurt%20LTE"
        val hy2 = "hy2://secretpass@hy.example.org:443?sni=hy.example.org&insecure=0#%F0%9F%87%B3%F0%9F%87%B1%20Amsterdam%20Hy2"
        val trojan = "trojan://pass123@tr.example.org:443?type=ws&security=tls&path=/ws&sni=tr.example.org#Trojan%20WS"
        val ssUserInfo = android.util.Base64.encodeToString("2022-blake3-aes-128-gcm:key123".toByteArray(), android.util.Base64.NO_WRAP)
        val ss = "ss://$ssUserInfo@ss.example.org:8388#SS2022"
        val wg = "wireguard://privKeyBase64=@wg.example.org:51820?publickey=pubKeyBase64=&address=10.0.0.2/32&mtu=1280#WireGuard%20Node"
        val vmessJson = """{"v":"2","ps":"VMess WS","add":"vm.example.org","port":"443","id":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","aid":"0","net":"ws","type":"none","host":"vm.example.org","path":"/vm","tls":"tls"}"""
        val vmess = "vmess://" + android.util.Base64.encodeToString(vmessJson.toByteArray(), android.util.Base64.NO_WRAP)

        val feed = listOf(vlessReality, hy2, trojan, ss, wg, vmess).joinToString("\n")
        val base64Feed = android.util.Base64.encodeToString(feed.toByteArray(), android.util.Base64.NO_WRAP)

        val parsed = com.example.vpn.SubscriptionLinkParser.parsePayload(base64Feed)
        assertEquals(6, parsed.size)
        assertEquals("VLESS", parsed[0].protocol)
        assertEquals("xhttp", parsed[0].network)
        assertEquals("reality", parsed[0].security)
        assertEquals("Hysteria 2", parsed[1].protocol)
        assertEquals("Trojan", parsed[2].protocol)
        assertEquals("ws", parsed[2].network)
        assertEquals("Shadowsocks", parsed[3].protocol)
        assertEquals("ss2022", parsed[3].security)
        assertEquals("WireGuard", parsed[4].protocol)
        assertEquals("VMess", parsed[5].protocol)
        assertTrue(parsed.all { !it.rawConfig.isNullOrBlank() })
    }

    @Test
    fun `vpn bypass engine configures lte fragment ru bypasses quic block and preferred protocol`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SubscriptionRepository(context)
        val multiOutboundServer = repo.defaultServers.first { (it.rawConfig ?: "").contains("\"ws\"") }

        val settings = com.example.model.AppSettings(
            bypassRussianDomains = true,
            bypassRussianIps = true,
            bypassRussianApps = true,
            dpiBypassMode = com.example.model.DpiBypassMode.ULTRA,
            lteMtuMode = com.example.model.LteMtuMode.LTE_SAFE,
            blockQuic = true,
            blockAds = true,
            ipv6Enabled = false,
            dnsProvider = "Comss.one DoH (Обход блокировок РФ)",
            protocolMode = "VLESS WebSocket + TLS (CDN)"
        )

        val finalJson = com.example.vpn.VpnBypassEngine.buildTunConfig(
            rawConfigStr = multiOutboundServer.rawConfig!!,
            settings = settings,
            resolvedMtu = 1280,
            hasGeoFiles = false
        )
        val root = org.json.JSONObject(finalJson)

        // Check TUN MTU 1280 & routeOnly sniffing (critical for Telegram MTProto DCs)
        val tunInbound = root.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("tun", tunInbound.getString("protocol"))
        assertEquals(1280, tunInbound.getJSONObject("settings").getInt("mtu"))
        assertTrue(tunInbound.getJSONObject("sniffing").getBoolean("routeOnly"))

        val rules = root.getJSONObject("routing").getJSONArray("rules")
        val ruleTags = (0 until rules.length()).map { rules.getJSONObject(it).optString("ruleTag") }
        val allRulesStr = rules.toString().replace("\\/", "/")
        assertFalse(allRulesStr.contains("geoip:private"))
        assertTrue(allRulesStr.contains("100.64.0.0/10"))

        // Check fragment-out & dialerProxy without unsafe tcpFastOpen or mux stalls
        assertTrue(finalJson.contains("\"fragment-out\""))
        assertTrue(finalJson.contains("\"dialerProxy\":\"fragment-out\""))
        assertTrue(finalJson.contains("\"noises\""))
        assertFalse(finalJson.contains("\"tcpFastOpen\":true"))
        assertFalse(finalJson.contains("\"xudpProxyUDP443\""))

        // Check Telegram is placed strictly ABOVE block-quic-lte and direct RU CIDRs
        val tgDomIdx = ruleTags.indexOf("proxy-telegram-domains")
        val tgIpIdx = ruleTags.indexOf("proxy-telegram-cidrs")
        val blockIpv6Idx = ruleTags.indexOf("block-ipv6-disabled")
        val blockQuicIdx = ruleTags.indexOf("block-quic-lte")
        val ruDomIdx = ruleTags.indexOf("direct-ru-domains")
        assertTrue(tgDomIdx >= 0 && tgIpIdx > tgDomIdx)
        assertTrue(blockIpv6Idx > tgIpIdx)
        assertTrue(blockQuicIdx > tgIpIdx)
        assertTrue(ruDomIdx > tgIpIdx)

        assertTrue(allRulesStr.contains("domain:telegram.org"))
        assertTrue(allRulesStr.contains("95.161.64.0/20"))
        assertTrue(allRulesStr.contains("149.154.160.0/20"))
        assertTrue(allRulesStr.contains("5.28.192.0/18"))
        assertFalse(com.example.vpn.VpnBypassEngine.RUSSIAN_BYPASS_CIDRS.contains("95.161.0.0/16"))

        // Check RU bypasses, QUIC block, AdBlock, DNS module tag/hosts, and stats
        assertTrue(allRulesStr.contains("domain:gosuslugi.ru"))
        assertTrue(allRulesStr.contains("domain:sberbank.ru"))
        assertTrue(allRulesStr.contains("\"ruleTag\":\"block-ads\""))
        val dnsObj = root.getJSONObject("dns")
        assertEquals("dns-module", dnsObj.getString("tag"))
        val dnsStr = dnsObj.toString().replace("\\/", "/")
        assertTrue(dnsStr.contains("https://dns.comss.one/dns-query"))
        assertTrue(root.has("stats"))

        // Check preferred WebSocket outbound tag selected for catch-all rule
        val catchAll = rules.getJSONObject(rules.length() - 1)
        assertEquals("l1", catchAll.getString("outboundTag"))

        // Verify Reality outbound stays clean in BALANCED mode (no fragment dialerProxy interference)
        val realityServer = repo.defaultServers.first { it.security == "reality" && !it.rawConfig.isNullOrBlank() }
        val balancedJson = com.example.vpn.VpnBypassEngine.buildTunConfig(
            rawConfigStr = realityServer.rawConfig!!,
            settings = com.example.model.AppSettings(dpiBypassMode = com.example.model.DpiBypassMode.BALANCED),
            resolvedMtu = 1280,
            hasGeoFiles = false
        )
        assertFalse(balancedJson.contains("\"dialerProxy\":\"fragment-out\""))
        assertFalse(balancedJson.contains("\"tcpFastOpen\":true"))
    }

    @Test
    fun `subscription link parser handles comment-prefixed base64 sing-box and clash yaml`() {
        val rawLinks = """
          vless://11111111-1111-1111-1111-111111111111@nl.example.com:443?security=reality&sni=google.com&pbk=pubkey123&fp=chrome#🇳🇱 Netherlands | Fast
          hy2://secretPass@fi.example.com:443,10000-20000?sni=fi.example.com&obfs=salamander&obfs-password=salam#🇫🇮 Finland Hy2
        """.trimIndent()
        val b64Links = android.util.Base64.encodeToString(rawLinks.toByteArray(), android.util.Base64.NO_WRAP)
        val payload = """
          #profile-title: Starfy Happ Sub
          #subscription-userinfo: upload=1024; download=2048; total=10240; expire=1999999999
          $b64Links
        """.trimIndent()

        val servers = com.example.vpn.SubscriptionLinkParser.parsePayload(payload)
        assertEquals(2, servers.size)
        assertEquals("VLESS", servers[0].protocol)
        assertTrue(servers[0].name.contains("Netherlands | Fast"))
        assertEquals("Hysteria 2", servers[1].protocol)
        assertTrue((servers[1].rawConfig ?: "").contains("salamander"))

        val singBoxJson = """
          {
            "outbounds": [
              {
                "type": "vless",
                "tag": "🇩🇪 Frankfurt Reality",
                "server": "de.example.com",
                "server_port": 443,
                "uuid": "22222222-2222-2222-2222-222222222222",
                "flow": "xtls-rprx-vision",
                "tls": {
                  "enabled": true,
                  "server_name": "yahoo.com",
                  "utls": { "enabled": true, "fingerprint": "chrome" },
                  "reality": { "enabled": true, "public_key": "abc123", "short_id": "1a2b" }
                }
              },
              {
                "type": "hysteria2",
                "tag": "🇸🇪 Stockholm Hy2",
                "server": "se.example.com",
                "server_port": 8443,
                "password": "mypassword",
                "tls": { "enabled": true, "server_name": "se.example.com", "insecure": true }
              }
            ]
          }
        """.trimIndent()
        val singServers = com.example.vpn.SubscriptionLinkParser.parsePayload(singBoxJson)
        assertEquals(2, singServers.size)
        assertEquals("VLESS", singServers[0].protocol)
        assertEquals("reality", singServers[0].security)
        assertTrue((singServers[0].rawConfig ?: "").contains("abc123"))
        assertEquals("Hysteria 2", singServers[1].protocol)
        assertTrue((singServers[1].rawConfig ?: "").contains("\"allowInsecure\":true"))

        val clashYaml = """
          proxies:
            - name: 🇺🇸 New York Trojan
              type: trojan
              server: us.example.com
              port: 443
              password: trojan-password
              sni: us.example.com
              network: ws
              ws-opts:
                path: /ws
            - name: 🇵🇱 Warsaw VLESS
              type: vless
              server: pl.example.com
              port: 443
              uuid: 33333333-3333-3333-3333-333333333333
              tls: true
              servername: pl.example.com
              network: grpc
              grpc-opts:
                grpc-service-name: gun
        """.trimIndent()
        val clashServers = com.example.vpn.SubscriptionLinkParser.parsePayload(clashYaml)
        assertEquals(2, clashServers.size)
        assertEquals("Trojan", clashServers[0].protocol)
        assertEquals("ws", clashServers[0].network)
        assertEquals("VLESS", clashServers[1].protocol)
        assertEquals("grpc", clashServers[1].network)
    }

    @Test
    fun `ui style defaults to standard system white and persists switching to liquid glass`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val prefs = app.getSharedPreferences("starfy_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val vm1 = com.example.ui.VpnViewModel(app)
        assertEquals(com.example.ui.theme.UiStyle.STANDARD, vm1.appSettings.value.uiStyle)
        assertEquals(com.example.ui.theme.ThemeMode.SYSTEM, vm1.appSettings.value.themeMode)
        assertEquals(AppThemeColor.MONOCHROME_WHITE, vm1.appSettings.value.themeColor)
        assertEquals("Liquid Glass (iOS)", com.example.ui.theme.UiStyle.LIQUID_GLASS.title)
        assertEquals("Стандартная", com.example.ui.theme.UiStyle.STANDARD.title)

        vm1.setUiStyle(com.example.ui.theme.UiStyle.LIQUID_GLASS)
        assertEquals(com.example.ui.theme.UiStyle.LIQUID_GLASS, vm1.appSettings.value.uiStyle)

        val vm2 = com.example.ui.VpnViewModel(app)
        assertEquals(com.example.ui.theme.UiStyle.LIQUID_GLASS, vm2.appSettings.value.uiStyle)

        prefs.edit().clear().commit()
    }
}
