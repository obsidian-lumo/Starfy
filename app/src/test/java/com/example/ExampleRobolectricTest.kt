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

        // Check TUN MTU 1280 & no geoip:private crash
        val tunInbound = root.getJSONArray("inbounds").getJSONObject(0)
        assertEquals("tun", tunInbound.getString("protocol"))
        assertEquals(1280, tunInbound.getJSONObject("settings").getInt("mtu"))
        val rules = root.getJSONObject("routing").getJSONArray("rules")
        val allRulesStr = rules.toString().replace("\\/", "/")
        assertFalse(allRulesStr.contains("geoip:private"))
        assertTrue(allRulesStr.contains("100.64.0.0/10"))

        // Check fragment-out & dialerProxy without unsafe tcpFastOpen
        assertTrue(finalJson.contains("\"fragment-out\""))
        assertTrue(finalJson.contains("\"dialerProxy\":\"fragment-out\""))
        assertTrue(finalJson.contains("\"noises\""))
        assertFalse(finalJson.contains("\"tcpFastOpen\":true"))

        // Check Telegram is explicitly forced through proxy and never leaked via direct RU CIDRs
        assertTrue(allRulesStr.contains("\"ruleTag\":\"proxy-telegram-domains\""))
        assertTrue(allRulesStr.contains("\"ruleTag\":\"proxy-telegram-cidrs\""))
        assertTrue(allRulesStr.contains("domain:telegram.org"))
        assertTrue(allRulesStr.contains("95.161.64.0/20"))
        assertTrue(allRulesStr.contains("149.154.160.0/20"))
        assertFalse(com.example.vpn.VpnBypassEngine.RUSSIAN_BYPASS_CIDRS.contains("95.161.0.0/16"))

        // Check RU bypasses, QUIC block, AdBlock, DNS, and stats
        assertTrue(allRulesStr.contains("domain:gosuslugi.ru"))
        assertTrue(allRulesStr.contains("domain:sberbank.ru"))
        assertTrue(allRulesStr.contains("\"ruleTag\":\"block-quic-lte\""))
        assertTrue(allRulesStr.contains("\"ruleTag\":\"block-ads\""))
        val dnsStr = root.getJSONObject("dns").toString().replace("\\/", "/")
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
}
