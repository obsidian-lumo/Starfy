package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.VpnQuickToggleActivity
import com.example.model.DpiBypassMode
import com.example.model.LteMtuMode
import com.example.service.StarfyTileService
import com.example.ui.VpnViewModel
import com.example.ui.components.StarfyLogoBadge
import com.example.ui.theme.AppThemeColor
import com.example.ui.theme.CornerStyle
import com.example.ui.theme.SpeedUnit
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiStyle
import com.example.ui.util.GroupedItemPosition
import com.example.ui.util.cosmicCardColor
import com.example.ui.util.rememberGroupedItemShape
import com.example.ui.util.rememberSmoothFlingBehavior
import com.example.ui.util.rememberSmoothLazyListState
import com.example.ui.util.starfyIsGlassStyle
import com.example.ui.util.starfySurface
import com.example.vpn.VpnBypassEngine

@Composable
fun SettingsScreen(
    viewModel: VpnViewModel,
    listState: LazyListState = rememberSmoothLazyListState(),
    modifier: Modifier = Modifier
) {
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val systemIsDark = isSystemInDarkTheme()
    val isDarkActive = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemIsDark
    }

    val availablePalettes = remember(isDarkActive) {
        AppThemeColor.entries.filter { palette ->
            if (isDarkActive) !palette.isDarkSwatch else !palette.isLightSwatch
        }
    }

    val effectiveSelectedColor = settings.themeColor.compatibleWith(isDarkActive)
    val flingBehavior = rememberSmoothFlingBehavior()
    val cardBg = cosmicCardColor()

    val context = LocalContext.current
    var showDnsDialog by remember { mutableStateOf(false) }
    var showProtocolDialog by remember { mutableStateOf(false) }
    var showDpiDialog by remember { mutableStateOf(false) }
    var showMtuDialog by remember { mutableStateOf(false) }
    var showTileManualDialog by remember { mutableStateOf(false) }

    // Comma-separated expanded section IDs in rememberSaveable so all spoilers start collapsed cleanly
    var expandedKeysRaw by rememberSaveable { mutableStateOf("") }
    val expandedSet = remember(expandedKeysRaw) {
        expandedKeysRaw.split(",").filter { it.isNotBlank() }.toSet()
    }
    fun toggleSection(key: String) {
        val mutable = expandedSet.toMutableSet()
        if (!mutable.add(key)) {
            mutable.remove(key)
        }
        expandedKeysRaw = mutable.joinToString(",")
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "spoiler_appearance", contentType = "spoiler_section") {
            SettingsSpoilerSection(
                sectionKey = "appearance",
                icon = Icons.Default.Palette,
                title = "Оформление и кастомизация",
                summary = "${settings.uiStyle.title} • ${settings.themeMode.title} • ${effectiveSelectedColor.title}",
                isExpanded = "appearance" in expandedSet,
                onToggle = { toggleSection("appearance") },
                cardBg = cardBg
            ) {
                val paletteShape = rememberGroupedItemShape(GroupedItemPosition.TOP)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .starfySurface(shape = paletteShape, backgroundColor = cardBg)
                        .padding(16.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Цветовая палитра акцентов",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (settings.dynamicColor) {
                                        "Активны системные цвета Material You"
                                    } else {
                                        "Выбрано: ${effectiveSelectedColor.title}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        LazyRow(
                            flingBehavior = flingBehavior,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 2.dp)
                        ) {
                            items(
                                items = availablePalettes,
                                key = { it.name },
                                contentType = { "color_swatch" }
                            ) { colorOption ->
                                val isSelected = !settings.dynamicColor && effectiveSelectedColor == colorOption
                                PaletteSwatchItem(
                                    colorOption = colorOption,
                                    isSelected = isSelected,
                                    onSelect = { viewModel.setThemeColor(colorOption) }
                                )
                            }
                        }
                    }
                }

                val styleCardShape = rememberGroupedItemShape(GroupedItemPosition.MIDDLE)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .starfySurface(shape = styleCardShape, backgroundColor = cardBg)
                        .padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = "Стиль оформления",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UiStyle.entries.forEach { style ->
                                CosmicChoiceChip(
                                    selected = settings.uiStyle == style,
                                    label = style.title,
                                    icon = if (style == UiStyle.LIQUID_GLASS) {
                                        Icons.Default.AutoAwesome
                                    } else {
                                        Icons.Default.Tune
                                    },
                                    onClick = { viewModel.setUiStyle(style) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ui_style_${style.name.lowercase()}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Режим интерфейса",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                CosmicChoiceChip(
                                    selected = settings.themeMode == mode,
                                    label = mode.title,
                                    icon = when (mode) {
                                        ThemeMode.DARK -> Icons.Default.DarkMode
                                        ThemeMode.LIGHT -> Icons.Default.LightMode
                                        ThemeMode.SYSTEM -> Icons.Default.ColorLens
                                    },
                                    onClick = { viewModel.setThemeMode(mode, systemIsDark) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Стиль скругления углов",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CornerStyle.entries.forEach { style ->
                                CosmicChoiceChip(
                                    selected = settings.cornerStyle == style,
                                    label = style.title,
                                    icon = Icons.Default.RoundedCorner,
                                    onClick = { viewModel.setCornerStyle(style) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                SettingsSwitchRow(
                    icon = Icons.Default.AutoAwesome,
                    title = "Звёздный космос на фоне",
                    subtitle = "Мерцающие созвездия и космическое сияние на всех экранах Starfy",
                    checked = settings.starfieldEnabled,
                    onCheckedChange = { viewModel.setStarfieldEnabled(it) },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                AnimatedVisibility(
                    visible = isDarkActive,
                    enter = expandVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessLow)
                    ) + fadeIn(tween(340, easing = FastOutSlowInEasing)),
                    exit = shrinkVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessLow)
                    ) + fadeOut(tween(260, easing = FastOutSlowInEasing))
                ) {
                    SettingsSwitchRow(
                        icon = Icons.Default.Contrast,
                        title = "Глубокий вакуум (AMOLED)",
                        subtitle = "Абсолютно чёрный космос (#000000) для контрастных звёзд и экономии OLED-экрана",
                        checked = settings.amoledMode,
                        onCheckedChange = { viewModel.setAmoledMode(it) },
                        cardBg = cardBg,
                        position = GroupedItemPosition.MIDDLE
                    )
                }

                SettingsSwitchRow(
                    icon = Icons.Default.ColorLens,
                    title = "Динамические цвета (Material You)",
                    subtitle = "Извлекать цвета интерфейса из обоев устройства (Android 12+)",
                    checked = settings.dynamicColor,
                    onCheckedChange = { viewModel.setDynamicColor(it) },
                    cardBg = cardBg,
                    position = GroupedItemPosition.BOTTOM
                )
            }
        }

        item(key = "spoiler_interface", contentType = "spoiler_section") {
            SettingsSpoilerSection(
                sectionKey = "interface",
                icon = Icons.Default.Speed,
                title = "Интерфейс и графики",
                summary = "Скорость: ${settings.speedUnit.title} • График ${if (settings.showLiveGraph) "вкл" else "выкл"}",
                isExpanded = "interface" in expandedSet,
                onToggle = { toggleSection("interface") },
                cardBg = cardBg
            ) {
                val shape = rememberGroupedItemShape(GroupedItemPosition.TOP)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .starfySurface(shape = shape, backgroundColor = cardBg)
                        .padding(16.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Speed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "Единицы измерения скорости",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Текущий формат: ${settings.speedUnit.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SpeedUnit.entries.forEach { unit ->
                                CosmicChoiceChip(
                                    selected = settings.speedUnit == unit,
                                    label = unit.title,
                                    icon = null,
                                    onClick = { viewModel.setSpeedUnit(unit) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                SettingsSwitchRow(
                    icon = Icons.Default.Timeline,
                    title = "Живой график скорости",
                    subtitle = "Отображать пульсирующий график трафика в реальном времени при активном VPN",
                    checked = settings.showLiveGraph,
                    onCheckedChange = { viewModel.setShowLiveGraph(it) },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsSwitchRow(
                    icon = Icons.Default.Vibration,
                    title = "Тактильный отклик (Вибрация)",
                    subtitle = "Приятная виброотдача при включении и переключении режимов VPN",
                    checked = settings.hapticFeedback,
                    onCheckedChange = { viewModel.setHapticFeedback(it) },
                    cardBg = cardBg,
                    position = GroupedItemPosition.BOTTOM
                )
            }
        }

        item(key = "spoiler_routing", contentType = "spoiler_section") {
            val activeBypassCount = listOf(
                settings.bypassRussianDomains,
                settings.bypassRussianIps,
                settings.bypassRussianApps
            ).count { it }
            SettingsSpoilerSection(
                sectionKey = "routing",
                icon = Icons.AutoMirrored.Filled.AltRoute,
                title = "Обходы для России и фильтрация",
                summary = "Активно правил РФ: $activeBypassCount из 3 • Реклама: ${if (settings.blockAds) "блок" else "выкл"}",
                isExpanded = "routing" in expandedSet,
                onToggle = { toggleSection("routing") },
                cardBg = cardBg
            ) {
                SettingsSwitchRow(
                    icon = Icons.AutoMirrored.Filled.AltRoute,
                    title = "Обход российских доменов (.ru/.рф)",
                    subtitle = "130+ доменов: Госуслуги, банки, Ozon, WB, Yandex, VK, Rutube и операторы LTE напрямую",
                    checked = settings.bypassRussianDomains,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(bypassRussianDomains = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.TOP
                )

                SettingsSwitchRow(
                    icon = Icons.Default.Lan,
                    title = "Обход российских IP-подсетей и CGNAT",
                    subtitle = "Прямая маршрутизация точных РФ-сервисов и CGNAT 100.64.0.0/10 (Telegram идёт через VPN)",
                    checked = settings.bypassRussianIps,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(bypassRussianIps = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsSwitchRow(
                    icon = Icons.Default.Apps,
                    title = "Исключить российские приложения",
                    subtitle = "Сбер, Т‑Банк, ВТБ, Альфа, Госуслуги, Mir Pay, Ozon и WB работают в обход туннеля",
                    checked = settings.bypassRussianApps,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(bypassRussianApps = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsSwitchRow(
                    icon = Icons.Default.Block,
                    title = "Блокировка рекламы и трекеров",
                    subtitle = "Фильтрация рекламных сетей и аналитики на уровне ядра для экономии трафика LTE",
                    checked = settings.blockAds,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(blockAds = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.BOTTOM
                )
            }
        }

        item(key = "spoiler_security", contentType = "spoiler_section") {
            SettingsSpoilerSection(
                sectionKey = "security",
                icon = Icons.Default.Security,
                title = "Анти-DPI, мобильная сеть LTE и стандарты",
                summary = "${settings.dpiBypassMode.title.substringBefore(" (")} • ${settings.lteMtuMode.title.substringBefore(" •")}",
                isExpanded = "security" in expandedSet,
                onToggle = { toggleSection("security") },
                cardBg = cardBg
            ) {
                SettingsClickableRow(
                    icon = Icons.Default.Security,
                    title = "Обход DPI / ТСПУ (Фрагментация)",
                    subtitle = settings.dpiBypassMode.title,
                    onClick = { showDpiDialog = true },
                    cardBg = cardBg,
                    position = GroupedItemPosition.TOP
                )

                SettingsClickableRow(
                    icon = Icons.Default.CellTower,
                    title = "Размер MTU для LTE / Wi‑Fi",
                    subtitle = settings.lteMtuMode.title,
                    onClick = { showMtuDialog = true },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsSwitchRow(
                    icon = Icons.Default.NetworkCheck,
                    title = "Блокировать QUIC (UDP 443) в туннеле",
                    subtitle = "Переводит браузеры и видео с нестабильного QUIC на быстрый TLS (Telegram не затрагивает)",
                    checked = settings.blockQuic,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(blockQuic = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsSwitchRow(
                    icon = Icons.Default.Public,
                    title = "Маршрутизация IPv6 в туннеле",
                    subtitle = "При отключении IPv6 безопасно блокируется в туннеле без утечек на LTE (464XLAT)",
                    checked = settings.ipv6Enabled,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(ipv6Enabled = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsSwitchRow(
                    icon = Icons.Default.Lock,
                    title = "Kill Switch",
                    subtitle = "Не разрешать обход VPN-интерфейса при активной защите устройства",
                    checked = settings.killSwitch,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(killSwitch = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsClickableRow(
                    icon = Icons.Default.Dns,
                    title = "DNS Сервер (DoH)",
                    subtitle = settings.dnsProvider,
                    onClick = { showDnsDialog = true },
                    cardBg = cardBg,
                    position = GroupedItemPosition.MIDDLE
                )

                SettingsClickableRow(
                    icon = Icons.Default.Tune,
                    title = "Предпочитаемый стандарт VPN",
                    subtitle = settings.protocolMode,
                    onClick = { showProtocolDialog = true },
                    cardBg = cardBg,
                    position = GroupedItemPosition.BOTTOM
                )
            }
        }

        item(key = "spoiler_behavior", contentType = "spoiler_section") {
            SettingsSpoilerSection(
                sectionKey = "behavior",
                icon = Icons.Default.Tune,
                title = "Поведение приложения",
                summary = "Автостарт: ${if (settings.autoConnect) "вкл" else "выкл"} • Уведомления: ${if (settings.notificationsEnabled) "вкл" else "выкл"}",
                isExpanded = "behavior" in expandedSet,
                onToggle = { toggleSection("behavior") },
                cardBg = cardBg
            ) {
                SettingsSwitchRow(
                    icon = Icons.Default.PlayArrow,
                    title = "Авто-подключение",
                    subtitle = "Автоматически подключать быстрый сервер при открытии приложения",
                    checked = settings.autoConnect,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(autoConnect = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.TOP
                )

                SettingsSwitchRow(
                    icon = Icons.Default.Notifications,
                    title = "Уведомления в шторке",
                    subtitle = "Отображать постоянный статус и скорость соединения в уведомлениях",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(notificationsEnabled = checked) }
                    },
                    cardBg = cardBg,
                    position = GroupedItemPosition.BOTTOM
                )
            }
        }

        // Kept at the bottom of settings sections per user request
        item(key = "spoiler_quick_controls", contentType = "spoiler_section") {
            SettingsSpoilerSection(
                sectionKey = "quick_controls",
                icon = Icons.Default.Widgets,
                title = stringResource(R.string.settings_header_quick_controls),
                summary = "Плитка быстрых настроек и ярлык на рабочий стол",
                isExpanded = "quick_controls" in expandedSet,
                onToggle = { toggleSection("quick_controls") },
                cardBg = cardBg
            ) {
                val topShape = rememberGroupedItemShape(GroupedItemPosition.TOP)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(topShape)
                        .starfySurface(shape = topShape, backgroundColor = cardBg)
                        .clickable {
                            StarfyTileService.requestAddTileToControlPanel(context) { outcome ->
                                when (outcome) {
                                    StarfyTileService.AddTileOutcome.ADDED -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.qs_tile_added_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    StarfyTileService.AddTileOutcome.ALREADY_ADDED -> {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.qs_tile_already_added_toast),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    StarfyTileService.AddTileOutcome.NEEDS_MANUAL_ADD -> {
                                        showTileManualDialog = true
                                    }
                                    StarfyTileService.AddTileOutcome.DISMISSED -> Unit
                                }
                            }
                        }
                        .padding(16.dp)
                        .testTag("add_qs_tile_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_qs_starfy),
                            contentDescription = stringResource(R.string.settings_add_qs_tile_title),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_add_qs_tile_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_add_qs_tile_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }

                val bottomShape = rememberGroupedItemShape(GroupedItemPosition.BOTTOM)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(bottomShape)
                        .starfySurface(shape = bottomShape, backgroundColor = cardBg)
                        .clickable {
                            val supported = VpnQuickToggleActivity.requestPinToggleShortcut(context)
                            val msgRes = if (supported) {
                                R.string.shortcut_pinned_toast
                            } else {
                                R.string.shortcut_not_supported_toast
                            }
                            Toast.makeText(context, context.getString(msgRes), Toast.LENGTH_SHORT).show()
                        }
                        .padding(16.dp)
                        .testTag("pin_vpn_shortcut_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.AddToHomeScreen,
                        contentDescription = stringResource(R.string.settings_pin_shortcut_title),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_pin_shortcut_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_pin_shortcut_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        item(key = "card_about", contentType = "about") {
            val shape = rememberGroupedItemShape(GroupedItemPosition.SINGLE)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .starfySurface(shape = shape, backgroundColor = cardBg)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StarfyLogoBadge(size = 40.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "Starfy ✦",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Версия 2.2 Cosmic • Xray Core: VLESS Reality, XHTTP, Hysteria 2, VMess, Trojan, Shadowsocks, WireGuard",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDpiDialog) {
        AlertDialog(
            onDismissRequest = { showDpiDialog = false },
            title = { Text("Обход DPI / ТСПУ") },
            text = {
                Column {
                    DpiBypassMode.entries.forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setDpiBypassMode(mode)
                                    showDpiDialog = false
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            RadioButton(
                                selected = settings.dpiBypassMode == mode,
                                onClick = {
                                    viewModel.setDpiBypassMode(mode)
                                    showDpiDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = mode.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDpiDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showMtuDialog) {
        AlertDialog(
            onDismissRequest = { showMtuDialog = false },
            title = { Text("Размер MTU (Мобильный LTE)") },
            text = {
                Column {
                    LteMtuMode.entries.forEach { mtuOption ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setLteMtuMode(mtuOption)
                                    showMtuDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = settings.lteMtuMode == mtuOption,
                                onClick = {
                                    viewModel.setLteMtuMode(mtuOption)
                                    showMtuDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = mtuOption.title, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMtuDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showDnsDialog) {
        AlertDialog(
            onDismissRequest = { showDnsDialog = false },
            title = { Text("Выберите DNS-сервер") },
            text = {
                Column {
                    VpnBypassEngine.DNS_OPTIONS.forEach { dns ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateSettings { it.copy(dnsProvider = dns) }
                                    showDnsDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = settings.dnsProvider == dns,
                                onClick = {
                                    viewModel.updateSettings { it.copy(dnsProvider = dns) }
                                    showDnsDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = dns, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDnsDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showProtocolDialog) {
        AlertDialog(
            onDismissRequest = { showProtocolDialog = false },
            title = { Text("Предпочитаемый стандарт VPN") },
            text = {
                Column {
                    VpnBypassEngine.PROTOCOL_OPTIONS.forEach { proto ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateSettings { it.copy(protocolMode = proto) }
                                    showProtocolDialog = false
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            RadioButton(
                                selected = settings.protocolMode == proto,
                                onClick = {
                                    viewModel.updateSettings { it.copy(protocolMode = proto) }
                                    showProtocolDialog = false
                                },
                                colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = proto, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showProtocolDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showTileManualDialog) {
        AlertDialog(
            onDismissRequest = { showTileManualDialog = false },
            title = { Text(stringResource(R.string.qs_tile_manual_hint_title)) },
            text = { Text(stringResource(R.string.qs_tile_manual_hint_body)) },
            confirmButton = {
                TextButton(
                    onClick = { showTileManualDialog = false },
                    modifier = Modifier.testTag("qs_tile_manual_hint_ok_button")
                ) {
                    Text(stringResource(R.string.qs_tile_manual_hint_ok))
                }
            }
        )
    }
}

@Composable
private fun SettingsSpoilerSection(
    sectionKey: String,
    icon: ImageVector,
    title: String,
    summary: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    cardBg: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    val headerShape = MaterialTheme.shapes.large
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "spoiler_chevron_$sectionKey"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .clip(headerShape)
                .starfySurface(shape = headerShape, backgroundColor = cardBg)
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("spoiler_$sectionKey")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = if (isExpanded) "Свернуть раздел" else "Развернуть раздел",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)) +
                fadeIn(tween(durationMillis = 320, easing = FastOutSlowInEasing)),
            exit = shrinkVertically(animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)) +
                fadeOut(tween(durationMillis = 240, easing = FastOutSlowInEasing))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content
            )
        }
    }
}

@Composable
private fun PaletteSwatchItem(
    colorOption: AppThemeColor,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val borderWidth = if (isSelected) 3.dp else 1.dp
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(colorOption.primary, CircleShape)
            .border(width = borderWidth, color = borderColor, shape = CircleShape)
            .clickable(onClick = onSelect)
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Выбрано: ${colorOption.title}",
                tint = colorOption.onPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun CosmicChoiceChip(
    selected: Boolean,
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isGlass = starfyIsGlassStyle()
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary
        isGlass -> MaterialTheme.colorScheme.surface.copy(alpha = 0.48f)
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isGlass) 0.6f else 1f)
    }
    val shape = MaterialTheme.shapes.small

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    cardBg: Color,
    position: GroupedItemPosition
) {
    val shape = rememberGroupedItemShape(position)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .clickable { onCheckedChange(!checked) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.primary,
                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
            )
        )
    }
}

@Composable
private fun SettingsClickableRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    cardBg: Color,
    position: GroupedItemPosition
) {
    val shape = rememberGroupedItemShape(position)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
