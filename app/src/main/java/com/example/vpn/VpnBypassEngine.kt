package com.example.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.model.AppSettings
import com.example.model.DpiBypassMode
import com.example.model.LteMtuMode
import org.json.JSONArray
import org.json.JSONObject

object VpnBypassEngine {

    private const val PREFS_NAME = "starfy_prefs"

    val DNS_OPTIONS = listOf(
        "Cloudflare DoH (1.1.1.1)",
        "Google DoH (8.8.8.8)",
        "Comss.one DoH (Обход блокировок РФ)",
        "AdGuard DoH (Без рекламы)",
        "Quad9 DoH (9.9.9.9)",
        "Yandex DNS (77.88.8.8)"
    )

    val PROTOCOL_OPTIONS = listOf(
        "Авто (Рекомендуется)",
        "VLESS Reality (XTLS Vision)",
        "XHTTP / SplitHTTP (Обход ТСПУ LTE)",
        "Hysteria 2 (QUIC для мобильных сетей)",
        "VLESS WebSocket + TLS (CDN)",
        "gRPC / HTTPUpgrade + TLS",
        "Trojan / Shadowsocks / WireGuard"
    )

    // Private LAN + RFC6598 Carrier-Grade NAT (100.64.0.0/10 used heavily by Russian LTE carriers)
    val PRIVATE_AND_CGNAT_CIDRS = listOf(
        "127.0.0.0/8",
        "10.0.0.0/8",
        "100.64.0.0/10",
        "169.254.0.0/16",
        "172.16.0.0/12",
        "192.0.0.0/24",
        "192.168.0.0/16",
        "224.0.0.0/4",
        "255.255.255.255/32",
        "::1/128",
        "fc00::/7",
        "fe80::/10"
    )

    // Major Russian domains, banks, gov portals, marketplaces, mobile operators, and streaming
    val RUSSIAN_BYPASS_DOMAINS = listOf(
        // Russian national & IDN TLDs
        "regexp:.*\\.ru$",
        "regexp:.*\\.su$",
        "regexp:.*\\.рф$",
        "regexp:.*\\.xn--p1ai$",
        "regexp:.*\\.moscow$",
        "regexp:.*\\.tatar$",
        "regexp:.*\\.xn--80adxhks$",
        "regexp:.*\\.xn--p1acf$",
        // Gov & public infrastructure
        "domain:gosuslugi.ru",
        "domain:gu-st.ru",
        "domain:mos.ru",
        "domain:nalog.ru",
        "domain:cbr.ru",
        "domain:pochta.ru",
        "domain:rzd.ru",
        // Russian banks & Mir/SBP fintech
        "domain:sberbank.ru",
        "domain:sber.ru",
        "domain:sberbank.com",
        "domain:sberdevices.ru",
        "domain:tinkoff.ru",
        "domain:tbank.ru",
        "domain:tbank-online.com",
        "domain:t-static.ru",
        "domain:tcdn.me",
        "domain:alfabank.ru",
        "domain:alfa.me",
        "domain:vtb.ru",
        "domain:gazprombank.ru",
        "domain:raiffeisen.ru",
        "domain:sovcombank.ru",
        "domain:psbank.ru",
        "domain:yoomoney.ru",
        "domain:nspk.ru",
        "domain:mirpay.ru",
        // Marketplaces, delivery, classifieds
        "domain:ozon.ru",
        "domain:ozon.st",
        "domain:ozoncloud.net",
        "domain:ozonusercontent.com",
        "domain:wildberries.ru",
        "domain:wb.ru",
        "domain:wbstatic.net",
        "domain:wbbasket.ru",
        "domain:avito.ru",
        "domain:avito.st",
        "domain:megamarket.ru",
        "domain:megamarket.tech",
        "domain:lamoda.ru",
        "domain:dns-shop.ru",
        "domain:mvideo.ru",
        "domain:citilink.ru",
        "domain:cdek.ru",
        "domain:boxberry.ru",
        "domain:cian.com",
        "domain:cian.ru",
        "domain:domclick.ru",
        "domain:auto.ru",
        // Yandex, VK, Mail, Streaming, Maps
        "domain:yandex.ru",
        "domain:yandex.com",
        "domain:yandex.net",
        "domain:yandex.by",
        "domain:yandex.kz",
        "domain:ya.ru",
        "domain:ya.cc",
        "domain:yadi.sk",
        "domain:yastatic.net",
        "domain:yandexcloud.net",
        "domain:yandexadexchange.net",
        "domain:kinopoisk.ru",
        "domain:vk.com",
        "domain:vk.ru",
        "domain:vk.me",
        "domain:vk.cc",
        "domain:vk.link",
        "domain:vkvideo.ru",
        "domain:vkuser.net",
        "domain:vkuseraudio.net",
        "domain:vkuservideo.net",
        "domain:vk-cdn.net",
        "domain:vk-cdn.me",
        "domain:vk-apps.com",
        "domain:userapi.com",
        "domain:ok.ru",
        "domain:odnoklassniki.ru",
        "domain:mail.ru",
        "domain:my.com",
        "domain:capi.my.com",
        "domain:mycdn.me",
        "domain:mradx.net",
        "domain:rutube.ru",
        "domain:ivi.ru",
        "domain:premier.one",
        "domain:okko.tv",
        "domain:more.tv",
        "domain:wink.ru",
        "domain:kion.ru",
        "domain:start.ru",
        "domain:tvoe.live",
        "domain:2gis.ru",
        "domain:2gis.com",
        "domain:maps.me",
        "domain:dzen.ru",
        "domain:interfax.com",
        "domain:gett.com",
        "domain:toloka.ai",
        "domain:yappy.media",
        "domain:mediascope.net",
        "domain:appsflyersdk.com",
        "domain:mytracker.com",
        "domain:mytrackerapi.com",
        "domain:mytarget.com",
        // Mobile LTE operators & gaming
        "domain:mts.ru",
        "domain:beeline.ru",
        "domain:megafon.ru",
        "domain:tele2.ru",
        "domain:t2.ru",
        "domain:yota.ru",
        "domain:vkplay.ru",
        "domain:lesta.ru",
        "domain:tanki.su",
        "domain:korabli.su"
    )

    // Strictly verified Russian service/telecom IPv4 blocks (never overlapping Telegram 95.161.64.0/20 or foreign CDNs)
    val RUSSIAN_BYPASS_CIDRS = listOf(
        "5.255.192.0/18",
        "77.88.0.0/18",
        "79.137.172.0/22",
        "81.19.64.0/18",
        "87.240.128.0/18",
        "87.250.224.0/19",
        "93.158.128.0/18",
        "94.100.176.0/20",
        "95.108.128.0/17",
        "128.140.168.0/21",
        "178.154.128.0/17",
        "185.5.136.0/22",
        "185.16.148.0/22",
        "185.73.192.0/22",
        "185.215.4.0/22",
        "188.93.56.0/21",
        "195.34.224.0/19",
        "195.208.0.0/16",
        "195.211.20.0/22",
        "212.158.160.0/19",
        "213.180.192.0/19",
        "217.20.144.0/20",
        "217.69.128.0/20"
    )

    // Explicit Telegram IPv4/IPv6 DC ranges & domains: always routed through VPN proxy, never bypassed
    val TELEGRAM_IPV4_CIDRS = listOf(
        "5.28.192.0/18",
        "91.105.192.0/23",
        "91.108.4.0/22",
        "91.108.8.0/22",
        "91.108.12.0/22",
        "91.108.16.0/22",
        "91.108.20.0/22",
        "91.108.56.0/22",
        "95.161.64.0/20",
        "109.239.140.0/24",
        "149.154.160.0/20",
        "185.76.151.0/24"
    )

    val TELEGRAM_IPV6_CIDRS = listOf(
        "2001:67c:4e8::/48",
        "2001:b28:f23c::/48",
        "2001:b28:f23d::/48",
        "2001:b28:f23f::/48",
        "2a0a:f280::/32"
    )

    val TELEGRAM_CIDRS = TELEGRAM_IPV4_CIDRS + TELEGRAM_IPV6_CIDRS

    val TELEGRAM_DOMAINS = listOf(
        "domain:telegram.org",
        "domain:t.me",
        "domain:telegram.me",
        "domain:telegra.ph",
        "domain:tdesktop.com",
        "domain:updates.tdesktop.com",
        "domain:telesco.pe",
        "domain:tg.dev",
        "domain:tx.me",
        "domain:fragment.com",
        "domain:cdn-telegram.org",
        "domain:telegram-cdn.org",
        "domain:stel.com",
        "domain:ton.org",
        "domain:contest.com",
        "domain:graph.org"
    )

    val ADBLOCK_DOMAINS = listOf(
        "domain:doubleclick.net",
        "domain:googlesyndication.com",
        "domain:googleadservices.com",
        "domain:app-measurement.com",
        "domain:adfox.ru",
        "domain:an.yandex.ru",
        "domain:ads.vk.com",
        "domain:r.vk.com",
        "domain:unityads.unity3d.com",
        "domain:applovin.com",
        "domain:ironsrc.com",
        "domain:vungle.com",
        "domain:chartboost.com",
        "domain:adjust.com",
        "domain:appsflyer.com",
        "domain:taboola.com",
        "domain:outbrain.com",
        "domain:criteo.com"
    )

    // Known Russian banking, gov, marketplace and carrier packages that work best outside VPN
    val RUSSIAN_SPLIT_APP_PACKAGES = listOf(
        "ru.sberbankmobile",
        "ru.sberbank.sberbankonline",
        "com.idamob.tinkoff.android",
        "com.tinkoff.investing",
        "ru.alfabank.mobile.android",
        "ru.vtb24.mobilebanking.android",
        "ru.raiffeisennews",
        "ru.gazprombank.android.mobilebank.app",
        "com.openbank",
        "ru.sovcomcard.halva.v1",
        "ru.nspk.mirpay",
        "ru.yoo.money",
        "ru.gosuslugi.android",
        "ru.rostel",
        "ru.nalog.lkfl",
        "ru.russianpost.client.android",
        "ru.ozon.app.android",
        "com.wildberries.ru",
        "ru.avito",
        "ru.yandex.taxi",
        "ru.yandex.yandexmaps",
        "ru.yandex.searchplugin",
        "com.yandex.browser",
        "com.vkontakte.android",
        "com.vk.im",
        "ru.rutube.app",
        "ru.mts.mymts",
        "ru.megafon.mlk",
        "ru.beeline.services",
        "ru.tele2.mytele2",
        "ru.dublgis.dgismobile",
        "ru.rzd.pass"
    )

    fun readSettings(context: Context): AppSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dpiMode = try {
            DpiBypassMode.valueOf(
                prefs.getString("pref_dpi_bypass_mode", DpiBypassMode.BALANCED.name)
                    ?: DpiBypassMode.BALANCED.name
            )
        } catch (_: Exception) {
            DpiBypassMode.BALANCED
        }
        val mtuMode = try {
            LteMtuMode.valueOf(
                prefs.getString("pref_lte_mtu_mode", LteMtuMode.AUTO.name)
                    ?: LteMtuMode.AUTO.name
            )
        } catch (_: Exception) {
            LteMtuMode.AUTO
        }

        return AppSettings(
            bypassRussianDomains = prefs.getBoolean("pref_bypass_ru", true),
            bypassRussianIps = prefs.getBoolean("pref_bypass_ru_ips", true),
            bypassRussianApps = prefs.getBoolean("pref_bypass_ru_apps", true),
            dpiBypassMode = dpiMode,
            lteMtuMode = mtuMode,
            blockQuic = prefs.getBoolean("pref_block_quic", true),
            blockAds = prefs.getBoolean("pref_block_ads", false),
            ipv6Enabled = prefs.getBoolean("pref_ipv6_enabled", false),
            killSwitch = prefs.getBoolean("pref_kill_switch", false),
            autoConnect = prefs.getBoolean("pref_auto_connect", false),
            dnsProvider = prefs.getString("pref_dns_provider", DNS_OPTIONS.first()) ?: DNS_OPTIONS.first(),
            protocolMode = prefs.getString("pref_protocol_mode", PROTOCOL_OPTIONS.first()) ?: PROTOCOL_OPTIONS.first(),
            notificationsEnabled = prefs.getBoolean("pref_notif_enabled", true)
        )
    }

    fun isOnCellularNetwork(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val active = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(active) ?: return false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.type == ConnectivityManager.TYPE_MOBILE
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun resolveMtu(context: Context, settings: AppSettings): Int {
        settings.lteMtuMode.mtu?.let { return it }
        return if (isOnCellularNetwork(context)) 1280 else 1360
    }

    fun buildTunConfig(
        rawConfigStr: String,
        settings: AppSettings,
        resolvedMtu: Int,
        hasGeoFiles: Boolean
    ): String {
        val root = try {
            JSONObject(rawConfigStr)
        } catch (_: Exception) {
            JSONObject()
        }

        // Remove observatory/burstObservatory which can mark LTE paths dead without GMS
        root.remove("burstObservatory")
        root.remove("observatory")

        val existingOutbounds = root.optJSONArray("outbounds") ?: JSONArray()
        val primaryProxyTag = selectPreferredOutboundTag(existingOutbounds, settings.protocolMode)

        // 1. Ensure TUN inbound matches LTE-safe MTU
        val existingInbounds = root.optJSONArray("inbounds") ?: JSONArray()
        val newInbounds = JSONArray()
        val tunInbound = JSONObject().apply {
            put("tag", "tun-in")
            put("protocol", "tun")
            put("settings", JSONObject().apply {
                put("name", "xray0")
                put("mtu", resolvedMtu)
            })
            put("sniffing", JSONObject().apply {
                put("enabled", true)
                put("destOverride", JSONArray().apply {
                    put("http")
                    put("tls")
                    put("quic")
                })
                // Preserve literal destination IPs (critical for Telegram MTProto/obfuscated2 DCs)
                // while still evaluating domain routing rules from sniffed SNI/Host.
                put("routeOnly", true)
            })
        }
        newInbounds.put(tunInbound)
        var hasHttp10809 = false
        var hasSocks10808 = false
        for (i in 0 until existingInbounds.length()) {
            val ib = existingInbounds.getJSONObject(i)
            val ibTag = ib.optString("tag")
            if (ibTag != "tun-in") {
                val port = ib.optInt("port", -1)
                val proto = ib.optString("protocol").lowercase()
                if (port == 10809 || proto == "http") hasHttp10809 = true
                if (port == 10808 || proto == "socks") hasSocks10808 = true
                newInbounds.put(ib)
            }
        }
        if (!hasSocks10808) {
            newInbounds.put(JSONObject().apply {
                put("tag", "socks-internal")
                put("port", 10808)
                put("listen", "127.0.0.1")
                put("protocol", "socks")
                put("settings", JSONObject().apply {
                    put("udp", true)
                    put("auth", "noauth")
                })
            })
        }
        if (!hasHttp10809) {
            newInbounds.put(JSONObject().apply {
                put("tag", "http-internal")
                put("port", 10809)
                put("listen", "127.0.0.1")
                put("protocol", "http")
                put("settings", JSONObject().apply {
                    put("allowTransparent", false)
                })
            })
        }
        root.put("inbounds", newInbounds)

        // 2. Build outbounds + DPI fragment/noise freedom outbound for LTE ТСПУ bypass
        val newOutbounds = JSONArray()
        newOutbounds.put(JSONObject().apply {
            put("tag", "dns-out")
            put("protocol", "dns")
        })

        val useFragment = settings.dpiBypassMode != DpiBypassMode.OFF
        if (useFragment) {
            newOutbounds.put(buildFragmentOutbound(settings.dpiBypassMode, settings.ipv6Enabled))
        }

        var hasDirect = false
        var hasBlock = false

        for (i in 0 until existingOutbounds.length()) {
            val ob = JSONObject(existingOutbounds.getJSONObject(i).toString())
            val tag = ob.optString("tag")
            val proto = ob.optString("protocol").lowercase()

            when (tag) {
                "dns-out", "fragment-out" -> continue
                "direct" -> {
                    hasDirect = true
                    if (settings.dpiBypassMode == DpiBypassMode.ULTRA) {
                        val directSettings = ob.optJSONObject("settings") ?: JSONObject()
                        directSettings.put("noises", buildUdpNoiseArray())
                        ob.put("settings", directSettings)
                    }
                    newOutbounds.put(ob)
                    continue
                }
                "block" -> {
                    hasBlock = true
                    newOutbounds.put(ob)
                    continue
                }
            }

            if (proto != "freedom" && proto != "blackhole" && proto != "loopback" && proto != "dns") {
                applyLteTransportTuning(ob, settings)
            }
            newOutbounds.put(ob)
        }

        if (!hasDirect) {
            newOutbounds.put(JSONObject().apply {
                put("tag", "direct")
                put("protocol", "freedom")
                put("settings", JSONObject().apply {
                    put("domainStrategy", if (settings.ipv6Enabled) "UseIP" else "UseIPv4")
                    if (settings.dpiBypassMode == DpiBypassMode.ULTRA) {
                        put("noises", buildUdpNoiseArray())
                    }
                })
            })
        }
        if (!hasBlock) {
            newOutbounds.put(JSONObject().apply {
                put("tag", "block")
                put("protocol", "blackhole")
            })
        }
        root.put("outbounds", newOutbounds)

        val proxyHosts = extractProxyHostnames(existingOutbounds)

        // 3. Routing rules with Telegram-first protection, IPv6 safety, Russian bypasses & LTE QUIC fix
        val routing = root.optJSONObject("routing") ?: JSONObject()
        routing.remove("balancers")
        routing.put("domainMatcher", "hybrid")
        routing.put("domainStrategy", if (settings.ipv6Enabled) "AsIs" else "IPIfNonMatch")

        val existingRules = routing.optJSONArray("rules") ?: JSONArray()
        val newRules = JSONArray()

        // Rule A: DNS intercept on TUN
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("inboundTag", JSONArray().apply { put("tun-in") })
            put("port", "53")
            put("outboundTag", "dns-out")
        })

        // Rule A2: Xray internal DNS module routing (Russian/bootstrap DNS direct, DoH over proxy)
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "dns-module-direct")
            put("inboundTag", JSONArray().apply { put("dns-module") })
            put("ip", JSONArray(listOf("77.88.8.8", "77.88.8.1")))
            put("outboundTag", "direct")
        })
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "dns-module-proxy")
            put("inboundTag", JSONArray().apply { put("dns-module") })
            put("outboundTag", primaryProxyTag)
        })

        // Rule B: Block BitTorrent
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "block-bittorrent")
            put("protocol", JSONArray().apply { put("bittorrent") })
            put("outboundTag", "block")
        })

        // Rule C: Private LAN & Mobile CGNAT (100.64.0.0/10) direct
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "direct-private-cgnat")
            put("ip", JSONArray(PRIVATE_AND_CGNAT_CIDRS))
            put("outboundTag", "direct")
        })

        // Rule D: Force all Telegram domains and DC IP ranges strictly through the VPN proxy
        // Must sit ABOVE block-quic-lte and direct-ru-* so Telegram TCP & UDP calls are never blocked/bypassed.
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "proxy-telegram-domains")
            put("domain", JSONArray(TELEGRAM_DOMAINS))
            put("outboundTag", primaryProxyTag)
        })
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "proxy-telegram-cidrs")
            put("ip", JSONArray(if (settings.ipv6Enabled) TELEGRAM_CIDRS else TELEGRAM_IPV4_CIDRS))
            put("outboundTag", primaryProxyTag)
        })

        // Rule D2: When IPv6 routing in tunnel is disabled, fast-fail public IPv6 so Telegram & apps
        // switch immediately to IPv4 over the proxy instead of timing out on unreachable IPv6 DC literals.
        if (!settings.ipv6Enabled) {
            newRules.put(JSONObject().apply {
                put("type", "field")
                put("ruleTag", "block-ipv6-disabled")
                put("ip", JSONArray(listOf("2000::/3")))
                put("outboundTag", "block")
            })
        }

        // Rule E: Push services direct for battery & reliable notifications
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "direct-push")
            put("domain", JSONArray(listOf(
                "domain:mtalk.google.com",
                "domain:push.apple.com",
                "domain:api.push.apple.com",
                "domain:push-apple.com.akadns.net"
            )))
            put("outboundTag", "direct")
        })

        // Rule F: LTE QUIC UDP/443 block for general traffic (after Telegram protection)
        if (settings.blockQuic) {
            newRules.put(JSONObject().apply {
                put("type", "field")
                put("ruleTag", "block-quic-lte")
                put("network", "udp")
                put("port", "443")
                put("outboundTag", "block")
            })
        }

        // Rule G: Ad & tracker blocking
        if (settings.blockAds) {
            newRules.put(JSONObject().apply {
                put("type", "field")
                put("ruleTag", "block-ads")
                put("domain", JSONArray(ADBLOCK_DOMAINS))
                put("outboundTag", "block")
            })
        }

        // Rule H: Russian Domains Bypass (130+ domains + .ru/.su/.рф)
        if (settings.bypassRussianDomains) {
            newRules.put(JSONObject().apply {
                put("type", "field")
                put("ruleTag", "direct-ru-domains")
                put("domain", JSONArray(RUSSIAN_BYPASS_DOMAINS))
                put("outboundTag", "direct")
            })
        }

        // Rule I: Russian ISP / Bank / Gov IPv4 CIDRs Bypass
        if (settings.bypassRussianIps) {
            newRules.put(JSONObject().apply {
                put("type", "field")
                put("ruleTag", "direct-ru-cidrs")
                put("ip", JSONArray(RUSSIAN_BYPASS_CIDRS))
                put("outboundTag", "direct")
            })
        }

        // Preserve custom non-conflicting rules from subscription (sanitized if geo files are absent)
        for (i in 0 until existingRules.length()) {
            val rule = JSONObject(existingRules.getJSONObject(i).toString())
            val ruleTag = rule.optString("ruleTag")
            if (ruleTag in setOf("block-bittorrent", "direct-lan", "direct-push", "direct-ru-domains")) {
                continue
            }
            val inTags = rule.optJSONArray("inboundTag")
            if (inTags != null && (0 until inTags.length()).any {
                    val t = inTags.optString(it)
                    t.contains("fb-") || t.contains("lb-")
                }
            ) {
                continue
            }
            if (rule.has("balancerTag")) {
                val bTag = rule.optString("balancerTag")
                if (bTag == "balancer-main") {
                    rule.remove("balancerTag")
                    rule.put("outboundTag", primaryProxyTag)
                } else {
                    continue
                }
            }
            if (!hasGeoFiles && containsGeoPrefix(rule)) {
                sanitizeGeoEntries(rule)
                val hasIp = (rule.optJSONArray("ip")?.length() ?: 0) > 0
                val hasDom = (rule.optJSONArray("domain")?.length() ?: 0) > 0
                val hasOther = rule.has("port") || rule.has("network") || rule.has("protocol")
                if (!hasIp && !hasDom && !hasOther) continue
            }
            newRules.put(rule)
        }

        // Rule Z: Catch-all remaining TCP/UDP traffic -> primary proxy outbound
        newRules.put(JSONObject().apply {
            put("type", "field")
            put("ruleTag", "catch-all-proxy")
            put("network", "tcp,udp")
            put("outboundTag", primaryProxyTag)
        })

        routing.put("rules", newRules)
        root.put("routing", routing)

        // 4. DNS configured strictly from user's selected provider + direct proxy bootstrap + optional RU split-DNS
        root.put("dns", buildDnsConfig(settings, proxyHosts))

        // 5. Enable Xray outbound stats & policy for real speed & traffic metering
        root.put("stats", JSONObject())
        root.put("policy", JSONObject().apply {
            put("system", JSONObject().apply {
                put("statsOutboundUplink", true)
                put("statsOutboundDownlink", true)
            })
        })

        val logObj = root.optJSONObject("log") ?: JSONObject()
        logObj.put("loglevel", "warning")
        root.put("log", logObj)

        return root.toString()
    }

    internal fun selectPreferredOutboundTag(outbounds: JSONArray, protocolMode: String): String {
        val mode = protocolMode.lowercase()
        val candidates = mutableListOf<JSONObject>()
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.getJSONObject(i)
            val proto = ob.optString("protocol").lowercase()
            if (proto !in setOf("freedom", "blackhole", "loopback", "dns")) {
                candidates.add(ob)
            }
        }
        if (candidates.isEmpty()) return "proxy"

        val matched = when {
            mode.contains("xhttp") || mode.contains("splithttp") -> candidates.firstOrNull {
                val net = it.optJSONObject("streamSettings")?.optString("network")?.lowercase()
                net == "xhttp" || net == "splithttp"
            }
            mode.contains("hysteria") -> candidates.firstOrNull {
                it.optString("protocol").equals("hysteria", ignoreCase = true) ||
                    it.optJSONObject("streamSettings")?.optString("network")?.equals("hysteria", ignoreCase = true) == true
            }
            mode.contains("websocket") || mode.contains("ws") -> candidates.firstOrNull {
                it.optJSONObject("streamSettings")?.optString("network")?.equals("ws", ignoreCase = true) == true
            }
            mode.contains("grpc") || mode.contains("httpupgrade") -> candidates.firstOrNull {
                val net = it.optJSONObject("streamSettings")?.optString("network")?.lowercase()
                net == "grpc" || net == "httpupgrade"
            }
            mode.contains("reality") -> candidates.firstOrNull {
                it.optJSONObject("streamSettings")?.optString("security")?.equals("reality", ignoreCase = true) == true
            }
            mode.contains("trojan") || mode.contains("shadowsocks") || mode.contains("wireguard") -> candidates.firstOrNull {
                it.optString("protocol").lowercase() in setOf("trojan", "shadowsocks", "wireguard")
            }
            else -> null
        }

        if (matched != null) return matched.optString("tag", "proxy")
        return candidates.firstOrNull { it.optString("tag") == "proxy" }?.optString("tag")
            ?: candidates.first().optString("tag", "proxy")
    }

    private fun buildFragmentOutbound(mode: DpiBypassMode, ipv6Enabled: Boolean): JSONObject {
        val (packets, length, interval) = when (mode) {
            DpiBypassMode.BALANCED -> Triple("tlshello", "20-60", "5-12")
            DpiBypassMode.LTE_AGGRESSIVE -> Triple("tlshello", "10-35", "3-10")
            DpiBypassMode.ULTRA -> Triple("1-2", "10-25", "2-8")
            DpiBypassMode.OFF -> Triple("tlshello", "50-100", "10-20")
        }

        val settings = JSONObject().apply {
            put("domainStrategy", if (ipv6Enabled) "UseIP" else "UseIPv4")
            put("fragment", JSONObject().apply {
                put("packets", packets)
                put("length", length)
                put("interval", interval)
            })
            if (mode == DpiBypassMode.ULTRA) {
                put("noises", buildUdpNoiseArray())
            }
        }

        return JSONObject().apply {
            put("tag", "fragment-out")
            put("protocol", "freedom")
            put("settings", settings)
        }
    }

    private fun buildUdpNoiseArray(): JSONArray {
        return JSONArray().apply {
            put(JSONObject().apply {
                put("type", "rand")
                put("packet", "16-64")
                put("delay", "5-15")
                put("applyTo", "ip")
            })
        }
    }

    private fun applyLteTransportTuning(outbound: JSONObject, settings: AppSettings) {
        val proto = outbound.optString("protocol").lowercase()
        // Strip mux/xudpProxyUDP443 restrictions from TUN outbounds so long-lived concurrent
        // MTProto TCP/UDP sockets in Telegram never drop or serialize behind mux stalls.
        outbound.remove("mux")

        val stream = outbound.optJSONObject("streamSettings") ?: return
        val net = stream.optString("network", "tcp").lowercase()
        val security = stream.optString("security", "none").lowercase()
        val sockopt = stream.optJSONObject("sockopt") ?: JSONObject()

        val isTcpTransport = proto != "wireguard" &&
            proto != "hysteria" &&
            net !in setOf("hysteria", "kcp", "wireguard")

        if (isTcpTransport) {
            sockopt.put("tcpNoDelay", true)
            sockopt.remove("tcpFastOpen")
            sockopt.put("domainStrategy", if (settings.ipv6Enabled) "UseIP" else "UseIPv4")

            // Reality / XTLS-Vision mimics native TLS records and breaks or stalls under packet fragmentation;
            // apply tlshello fragmentation to TLS-wrapped transports (WS/XHTTP/gRPC/Trojan), or to all in ULTRA.
            val shouldFragment = when (settings.dpiBypassMode) {
                DpiBypassMode.OFF -> false
                DpiBypassMode.BALANCED, DpiBypassMode.LTE_AGGRESSIVE -> security == "tls"
                DpiBypassMode.ULTRA -> security == "tls" || security == "reality"
            }
            if (shouldFragment) {
                sockopt.put("dialerProxy", "fragment-out")
            } else {
                sockopt.remove("dialerProxy")
            }
        } else if (proto == "hysteria" || net == "hysteria") {
            // Keepalive prevents Russian LTE NAT from killing idle Hysteria 2 QUIC sessions
            val finalmask = stream.optJSONObject("finalmask") ?: JSONObject()
            val quicParams = finalmask.optJSONObject("quicParams") ?: JSONObject()
            if (!quicParams.has("keepAlivePeriod")) {
                quicParams.put("keepAlivePeriod", 10)
            }
            finalmask.put("quicParams", quicParams)
            stream.put("finalmask", finalmask)
        }

        stream.put("sockopt", sockopt)
        outbound.put("streamSettings", stream)
    }

    private fun extractProxyHostnames(outbounds: JSONArray): List<String> {
        val hosts = linkedSetOf<String>()
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            val proto = ob.optString("protocol").lowercase()
            if (proto in setOf("freedom", "blackhole", "loopback", "dns")) continue
            val settings = ob.optJSONObject("settings") ?: continue

            fun maybeAddHost(raw: String) {
                val h = raw.trim()
                if (h.isNotBlank() && !isIpAddress(h)) {
                    hosts.add("full:$h")
                }
            }

            settings.optJSONArray("vnext")?.let { arr ->
                for (j in 0 until arr.length()) {
                    arr.optJSONObject(j)?.optString("address")?.let(::maybeAddHost)
                }
            }
            settings.optJSONArray("servers")?.let { arr ->
                for (j in 0 until arr.length()) {
                    arr.optJSONObject(j)?.optString("address")?.let(::maybeAddHost)
                }
            }
            settings.optString("address").takeIf { it.isNotBlank() }?.let(::maybeAddHost)
            settings.optJSONArray("peers")?.let { arr ->
                for (j in 0 until arr.length()) {
                    arr.optJSONObject(j)?.optString("endpoint")
                        ?.substringBeforeLast(":")
                        ?.let(::maybeAddHost)
                }
            }
        }
        return hosts.toList()
    }

    private fun isIpAddress(host: String): Boolean {
        val ipv4 = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        return ipv4.matches(host) || host.contains(":")
    }

    private fun buildDnsConfig(settings: AppSettings, proxyHosts: List<String> = emptyList()): JSONObject {
        val provider = settings.dnsProvider.lowercase()
        val (primaryDoh, fallbackIp) = when {
            provider.contains("google") -> "https://dns.google/dns-query" to "8.8.8.8"
            provider.contains("comss") -> "https://dns.comss.one/dns-query" to "83.220.169.155"
            provider.contains("adguard") -> "https://dns.adguard-dns.com/dns-query" to "94.140.14.14"
            provider.contains("quad9") -> "https://dns.quad9.net/dns-query" to "9.9.9.9"
            provider.contains("yandex") -> "77.88.8.8" to "77.88.8.1"
            else -> "https://1.1.1.1/dns-query" to "1.1.1.1"
        }

        val servers = JSONArray()

        if (proxyHosts.isNotEmpty()) {
            servers.put(JSONObject().apply {
                put("port", 53)
                put("address", "77.88.8.8")
                put("domains", JSONArray(proxyHosts))
                put("skipFallback", false)
            })
            servers.put(JSONObject().apply {
                put("port", 53)
                put("address", "77.88.8.1")
                put("domains", JSONArray(proxyHosts))
                put("skipFallback", false)
            })
        }

        if (settings.bypassRussianDomains) {
            servers.put(JSONObject().apply {
                put("port", 53)
                put("address", "77.88.8.8")
                put("domains", JSONArray(RUSSIAN_BYPASS_DOMAINS))
                put("skipFallback", true)
            })
        }
        servers.put(primaryDoh)
        servers.put(fallbackIp)

        // Pre-resolved bootstrap IPs for DoH endpoints so DoH itself never requires DNS resolution
        val hosts = JSONObject().apply {
            put("domain:dns.google", JSONArray(listOf("8.8.8.8", "8.8.4.4")))
            put("domain:cloudflare-dns.com", JSONArray(listOf("1.1.1.1", "1.0.0.1")))
            put("domain:dns.quad9.net", JSONArray(listOf("9.9.9.9", "149.112.112.112")))
            put("domain:dns.adguard-dns.com", JSONArray(listOf("94.140.14.14", "94.140.15.15")))
            put("domain:dns.comss.one", JSONArray(listOf("83.220.169.155", "212.109.195.93")))
        }

        return JSONObject().apply {
            put("tag", "dns-module")
            put("hosts", hosts)
            put("servers", servers)
            put("disableCache", false)
            put("queryStrategy", if (settings.ipv6Enabled) "UseIP" else "UseIPv4")
        }
    }

    private fun containsGeoPrefix(rule: JSONObject): Boolean {
        val ips = rule.optJSONArray("ip")
        if (ips != null && (0 until ips.length()).any { ips.optString(it).startsWith("geoip:") }) {
            return true
        }
        val doms = rule.optJSONArray("domain")
        if (doms != null && (0 until doms.length()).any { doms.optString(it).startsWith("geosite:") }) {
            return true
        }
        return false
    }

    private fun sanitizeGeoEntries(rule: JSONObject) {
        rule.optJSONArray("ip")?.let { ips ->
            val filtered = JSONArray()
            for (i in 0 until ips.length()) {
                val v = ips.optString(i)
                if (!v.startsWith("geoip:")) filtered.put(v)
            }
            if (filtered.length() > 0) rule.put("ip", filtered) else rule.remove("ip")
        }
        rule.optJSONArray("domain")?.let { doms ->
            val filtered = JSONArray()
            for (i in 0 until doms.length()) {
                val v = doms.optString(i)
                if (!v.startsWith("geosite:")) filtered.put(v)
            }
            if (filtered.length() > 0) rule.put("domain", filtered) else rule.remove("domain")
        }
    }
}
