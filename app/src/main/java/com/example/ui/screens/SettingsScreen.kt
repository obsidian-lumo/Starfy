package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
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
import com.example.service.StarfyTileService
import com.example.ui.VpnViewModel
import com.example.ui.components.StarfyLogoBadge
import com.example.ui.theme.AppThemeColor
import com.example.ui.theme.CornerStyle
import com.example.ui.theme.SpeedUnit
import com.example.ui.theme.ThemeMode
import com.example.ui.util.cosmicBounceClick
import com.example.ui.util.cosmicCardColor
import com.example.ui.util.rememberSmoothFlingBehavior
import com.example.ui.util.rememberSmoothLazyListState

private val DNS_OPTIONS = listOf(
    "Cloudflare (1.1.1.1)",
    "Google DNS (8.8.8.8)",
    "Yandex DNS (77.88.8.8)",
    "AdGuard DNS (Без рекламы)"
)

private val PROTOCOL_OPTIONS = listOf(
    "Авто (Рекомендуется)",
    "VLESS Reality (Максимальная маскировка)",
    "Hysteria 2 (Игры и нестабильная сеть)",
    "VLESS WebSocket (LTE/Обход)"
)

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

    // Filter color palettes:
    // - Dark theme active -> hide black palette (!palette.isDarkSwatch)
    // - Light theme active -> hide light/white palette (!palette.isLightSwatch)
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
    var showTileManualDialog by remember { mutableStateOf(false) }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header_appearance", contentType = "header") {
            SettingsCategoryHeader(title = "Оформление и кастомизация")
        }

        item(key = "card_palette", contentType = "palette_card") {
            SettingsCard(cardBg = cardBg) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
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
        }

        item(key = "card_theme_corners", contentType = "theme_corners") {
            SettingsCard(cardBg = cardBg) {
                Column(modifier = Modifier.padding(16.dp)) {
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
                    SettingsDivider(horizontalPadding = 0.dp)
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
        }

        item(key = "card_display_tuning", contentType = "switch_card") {
            SettingsCard(cardBg = cardBg) {
                SettingsSwitchItem(
                    icon = Icons.Default.AutoAwesome,
                    title = "Звёздный космос на фоне",
                    subtitle = "Мерцающие созвездия и космическое сияние на всех экранах Starfy",
                    checked = settings.starfieldEnabled,
                    onCheckedChange = { viewModel.setStarfieldEnabled(it) }
                )

                SettingsDivider()

                AnimatedVisibility(
                    visible = isDarkActive,
                    enter = expandVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    ) + fadeIn(tween(200)),
                    exit = shrinkVertically(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    ) + fadeOut(tween(150))
                ) {
                    Column {
                        SettingsSwitchItem(
                            icon = Icons.Default.Contrast,
                            title = "Глубокий вакуум (AMOLED)",
                            subtitle = "Абсолютно чёрный космос (#000000) для контрастных звёзд и экономии OLED-экрана",
                            checked = settings.amoledMode,
                            onCheckedChange = { viewModel.setAmoledMode(it) }
                        )

                        SettingsDivider()
                    }
                }

                SettingsSwitchItem(
                    icon = Icons.Default.ColorLens,
                    title = "Динамические цвета (Material You)",
                    subtitle = "Извлекать цвета интерфейса из обоев устройства (Android 12+)",
                    checked = settings.dynamicColor,
                    onCheckedChange = { viewModel.setDynamicColor(it) }
                )
            }
        }

        item(key = "header_interface", contentType = "header") {
            SettingsCategoryHeader(title = "Интерфейс и графики")
        }

        item(key = "card_speed_unit", contentType = "speed_unit_card") {
            SettingsCard(cardBg = cardBg) {
                Column(modifier = Modifier.padding(16.dp)) {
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
        }

        item(key = "card_graph_haptics", contentType = "switch_card") {
            SettingsCard(cardBg = cardBg) {
                SettingsSwitchItem(
                    icon = Icons.Default.Timeline,
                    title = "Живой график скорости",
                    subtitle = "Отображать пульсирующий график трафика в реальном времени при активном VPN",
                    checked = settings.showLiveGraph,
                    onCheckedChange = { viewModel.setShowLiveGraph(it) }
                )

                SettingsDivider()

                SettingsSwitchItem(
                    icon = Icons.Default.Vibration,
                    title = "Тактильный отклик (Вибрация)",
                    subtitle = "Приятная виброотдача при включении и переключении режимов VPN",
                    checked = settings.hapticFeedback,
                    onCheckedChange = { viewModel.setHapticFeedback(it) }
                )
            }
        }

        item(key = "header_routing", contentType = "header") {
            SettingsCategoryHeader(title = "Маршрутизация и правила")
        }

        item(key = "card_routing", contentType = "switch_card") {
            SettingsCard(cardBg = cardBg) {
                SettingsSwitchItem(
                    icon = Icons.Default.AltRoute,
                    title = "Обход российских сервисов",
                    subtitle = "Сайты .ru, Yandex, VK, Ozon, Госуслуги и банки работают напрямую на максимальной скорости",
                    checked = settings.bypassRussianDomains,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(bypassRussianDomains = checked) }
                    }
                )
            }
        }

        item(key = "header_security", contentType = "header") {
            SettingsCategoryHeader(title = "Безопасность и сеть")
        }

        item(key = "card_security", contentType = "security_card") {
            SettingsCard(cardBg = cardBg) {
                SettingsSwitchItem(
                    icon = Icons.Default.Lock,
                    title = "Kill Switch",
                    subtitle = "Блокировать сетевой трафик устройства при случайном обрыве VPN соединения",
                    checked = settings.killSwitch,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(killSwitch = checked) }
                    }
                )

                SettingsDivider()

                SettingsClickableItem(
                    icon = Icons.Default.Dns,
                    title = "DNS Сервер",
                    subtitle = settings.dnsProvider,
                    onClick = { showDnsDialog = true }
                )

                SettingsDivider()

                SettingsClickableItem(
                    icon = Icons.Default.Tune,
                    title = "Предпочитаемый протокол",
                    subtitle = settings.protocolMode,
                    onClick = { showProtocolDialog = true }
                )
            }
        }

        item(key = "header_behavior", contentType = "header") {
            SettingsCategoryHeader(title = "Поведение приложения")
        }

        item(key = "card_behavior", contentType = "switch_card") {
            SettingsCard(cardBg = cardBg) {
                SettingsSwitchItem(
                    icon = Icons.Default.PlayArrow,
                    title = "Авто-подключение",
                    subtitle = "Автоматически подключать быстрый сервер при открытии приложения",
                    checked = settings.autoConnect,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(autoConnect = checked) }
                    }
                )

                SettingsDivider()

                SettingsSwitchItem(
                    icon = Icons.Default.Notifications,
                    title = "Уведомления в шторке",
                    subtitle = "Отображать постоянный статус и скорость соединения в уведомлениях",
                    checked = settings.notificationsEnabled,
                    onCheckedChange = { checked ->
                        viewModel.updateSettings { it.copy(notificationsEnabled = checked) }
                    }
                )
            }
        }

        // Moved to bottom of settings list per user request
        item(key = "header_quick_controls", contentType = "header") {
            SettingsCategoryHeader(title = stringResource(R.string.settings_header_quick_controls))
        }

        item(key = "card_quick_controls", contentType = "quick_controls_card") {
            SettingsCard(cardBg = cardBg) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .cosmicBounceClick(pressedScale = 0.985f) {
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

                SettingsDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .cosmicBounceClick(pressedScale = 0.985f) {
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
                        imageVector = Icons.Default.AddToHomeScreen,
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
            SettingsCard(cardBg = cardBg) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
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
                            text = "Версия 2.0 Cosmic • Нативный Xray Core с VLESS Reality и Hysteria 2",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showDnsDialog) {
        AlertDialog(
            onDismissRequest = { showDnsDialog = false },
            title = { Text("Выберите DNS-сервер") },
            text = {
                Column {
                    DNS_OPTIONS.forEach { dns ->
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
            title = { Text("Предпочитаемый протокол") },
            text = {
                Column {
                    PROTOCOL_OPTIONS.forEach { proto ->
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
private fun PaletteSwatchItem(
    colorOption: AppThemeColor,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val scaleState = animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "swatch_scale"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 3.dp else 1.dp,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "swatch_border"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(180),
        label = "swatch_border_color"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .graphicsLayer {
                val s = scaleState.value
                scaleX = s
                scaleY = s
            }
            .cosmicBounceClick(
                pressedScale = 0.90f,
                shape = CircleShape,
                onClick = onSelect
            )
            .background(colorOption.primary, CircleShape)
            .border(
                width = borderWidth,
                color = borderColor,
                shape = CircleShape
            )
    ) {
        AnimatedVisibility(
            visible = isSelected,
            enter = scaleIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeIn(tween(140)),
            exit = scaleOut(tween(110)) + fadeOut(tween(110))
        ) {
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
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "chip_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = tween(200, easing = FastOutSlowInEasing),
        label = "chip_border"
    )
    val shape = MaterialTheme.shapes.small

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .height(36.dp)
            .cosmicBounceClick(
                pressedScale = 0.95f,
                shape = shape,
                onClick = onClick
            )
            .background(bg, shape)
            .border(1.dp, borderColor, shape)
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
private fun SettingsCategoryHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp)
    )
}

@Composable
private fun SettingsCard(
    cardBg: Color,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(cardBg)
    ) {
        content()
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
private fun SettingsClickableItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cosmicBounceClick(pressedScale = 0.985f, onClick = onClick)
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

@Composable
private fun SettingsDivider(horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp) {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = horizontalPadding)
    )
}
