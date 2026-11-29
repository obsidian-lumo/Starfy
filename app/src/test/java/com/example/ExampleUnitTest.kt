package com.example

import com.example.model.AppSettings
import com.example.model.SubscriptionInfo
import com.example.ui.theme.AppThemeColor
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle
import com.example.ui.util.FormatUtils
import com.example.vpn.SubscriptionLinkParser
import com.example.vpn.VpnBypassEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class ExampleUnitTest {

  @Test
  fun defaultAppearance_isSystemWhiteStandard() {
    val defaultSettings = AppSettings()
    assertEquals(ThemeMode.SYSTEM, defaultSettings.themeMode)
    assertEquals(AppThemeColor.MONOCHROME_WHITE, defaultSettings.themeColor)
    assertEquals(UiStyle.STANDARD, defaultSettings.uiStyle)
    assertEquals("Liquid Glass (iOS)", UiStyle.LIQUID_GLASS.title)
    assertEquals("Стандартная", UiStyle.STANDARD.title)

    val glassSettings = defaultSettings.copy(uiStyle = UiStyle.LIQUID_GLASS)
    assertEquals(UiStyle.LIQUID_GLASS, glassSettings.uiStyle)
  }

  @Test
  fun splitSubscriptionInputs_handlesMultipleUrlsDirectKeysAndSubSchemes() {
    val encodedSub = Base64.getUrlEncoder().withoutPadding()
      .encodeToString("https://panel.example.com/api/v1/sub".toByteArray(StandardCharsets.UTF_8))
    val multiUrls = """
      https://sub1.example.com/feed
      https://sub2.example.com/feed, sub://$encodedSub
      https://sub1.example.com/feed
    """.trimIndent()

    val parsedUrls = SubscriptionLinkParser.splitSubscriptionInputs(multiUrls)
    assertEquals(
      listOf(
        "https://sub1.example.com/feed",
        "https://sub2.example.com/feed",
        "https://panel.example.com/api/v1/sub"
      ),
      parsedUrls
    )

    val directBundle = """
      vless://uuid-1@example.com:443#Node1
      hy2://pass@example.net:443#Node2
    """.trimIndent()
    val parsedDirect = SubscriptionLinkParser.splitSubscriptionInputs(directBundle)
    assertEquals(1, parsedDirect.size)
    assertTrue(parsedDirect.first().contains("vless://uuid-1@example.com:443#Node1"))
    assertTrue(parsedDirect.first().contains("hy2://pass@example.net:443#Node2"))

    val mixed = """
      https://sub1.example.com/api
      vless://uuid-1@example.com:443#Node1
      https://sub2.example.com/api
    """.trimIndent()
    val parsedMixed = SubscriptionLinkParser.splitSubscriptionInputs(mixed)
    assertEquals(3, parsedMixed.size)
    assertEquals("https://sub1.example.com/api", parsedMixed[0])
    assertEquals("https://sub2.example.com/api", parsedMixed[1])
    assertEquals("vless://uuid-1@example.com:443#Node1", parsedMixed[2])

    assertTrue(SubscriptionLinkParser.splitSubscriptionInputs("   \n  ").isEmpty())
  }

  @Test
  fun extractBodyMetadata_andPayloadGuards_workWithoutAndroidFramework() {
    val payload = """
      #profile-title: Starfy Happ Sub
      #subscription-userinfo: upload=1024; download=2048; total=10240; expire=1999999999
      #announce: Тестовое уведомление
      #support-url: https://t.me/starfy_support
      #profile-web-page-url: https://starfy.example.com
      dmxlc3M6Ly90ZXN0
    """.trimIndent()

    val meta = SubscriptionLinkParser.extractBodyMetadata(payload)
    assertEquals("Starfy Happ Sub", meta.title)
    assertEquals("upload=1024; download=2048; total=10240; expire=1999999999", meta.userInfo)
    assertEquals("Тестовое уведомление", meta.announcement)
    assertEquals("https://t.me/starfy_support", meta.supportUrl)
    assertEquals("https://starfy.example.com", meta.websiteUrl)

    assertTrue(SubscriptionLinkParser.isEncryptedHappPayload("happ://crypt3/abcdef"))
    assertFalse(SubscriptionLinkParser.isEncryptedHappPayload("vless://123@example.com:443"))
    assertTrue(SubscriptionLinkParser.isHtmlResponse("<!DOCTYPE html><html><body>Cloudflare</body></html>"))
    assertFalse(SubscriptionLinkParser.isHtmlResponse("vless://123@example.com:443#Node"))
  }

  @Test
  fun telegramCidrsAndDomains_areCoveredAndDoNotOverlapRussianBypass() {
    assertTrue(VpnBypassEngine.TELEGRAM_IPV4_CIDRS.contains("149.154.160.0/20"))
    assertTrue(VpnBypassEngine.TELEGRAM_IPV4_CIDRS.contains("95.161.64.0/20"))
    assertTrue(VpnBypassEngine.TELEGRAM_IPV4_CIDRS.contains("5.28.192.0/18"))
    assertTrue(VpnBypassEngine.TELEGRAM_DOMAINS.contains("domain:telegram.org"))
    assertTrue(VpnBypassEngine.TELEGRAM_DOMAINS.contains("domain:t.me"))
    assertTrue(VpnBypassEngine.TELEGRAM_DOMAINS.contains("domain:updates.tdesktop.com"))

    assertFalse(VpnBypassEngine.RUSSIAN_BYPASS_CIDRS.contains("95.161.0.0/16"))
    assertFalse(VpnBypassEngine.RUSSIAN_SPLIT_APP_PACKAGES.any { it.contains("telegram", ignoreCase = true) })
  }

  @Test
  fun subscriptionInfo_andFormatUtils_handleLimitedAndUnlimitedCleanly() {
    val sub = SubscriptionInfo(
      id = "sub_test",
      url = "https://example.com/sub",
      title = "Starfy Pro",
      uploadBytes = 100L,
      downloadBytes = 400L,
      totalBytes = 1000L
    )
    assertTrue(sub.isConfigured)
    assertEquals("sub_test", sub.id)
    assertEquals(500L, sub.usedBytes)
    assertEquals(500L, sub.remainingBytes)
    assertEquals(0.5f, sub.usageRatio, 0.001f)

    assertEquals("Бессрочно", FormatUtils.formatDaysRemaining(0L))
    assertEquals("Без лимита", FormatUtils.formatTrafficLimit(0L))
  }
}
