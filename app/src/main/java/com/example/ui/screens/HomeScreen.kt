package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ConnectionState
import com.example.model.SubscriptionInfo
import com.example.model.VpnServer
import com.example.ui.VpnViewModel
import com.example.ui.components.OrbitalStarRingCanvas
import com.example.ui.components.StarfyLogoBadge
import com.example.ui.theme.SpeedUnit
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusConnecting
import com.example.ui.util.FormatUtils
import com.example.ui.util.cosmicCardColor
import com.example.ui.util.cosmicElevatedSurfaceColor
import com.example.ui.util.cosmicPressScale
import com.example.ui.util.rememberSmoothFlingBehavior
import com.example.ui.util.rememberSmoothLazyListState
import com.example.ui.util.starfyGlassBorderStroke
import com.example.ui.util.starfyGlassSheenBrush
import com.example.ui.util.starfyIsGlassStyle
import com.example.ui.util.starfySurface
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun HomeScreen(
    viewModel: VpnViewModel,
    onNavigateToServers: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    onToggleConnection: () -> Unit,
    listState: LazyListState = rememberSmoothLazyListState(),
    isPageVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val selectedServer by viewModel.selectedServer.collectAsStateWithLifecycle()
    val subscriptionInfo by viewModel.subscriptionInfo.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSub.collectAsStateWithLifecycle()
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val flingBehavior = rememberSmoothFlingBehavior()
    var inputUrl by remember { mutableStateOf("") }
    val cardColor = cosmicCardColor(0.64f)

    // Hoist banner painter outside LazyColumn so scrolling never re-decodes the bitmap
    val bannerPainter: Painter? = if (!subscriptionInfo.isConfigured) {
        painterResource(id = R.drawable.img_starfy_cosmos_banner)
    } else {
        null
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!subscriptionInfo.isConfigured && bannerPainter != null) {
            item(key = "onboarding_card", contentType = "onboarding") {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    border = starfyGlassBorderStroke() ?: androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp)
                        ) {
                            Image(
                                painter = bannerPainter,
                                contentDescription = "Звёздный космос Starfy",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithCache {
                                        val gradient = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, cardColor)
                                        )
                                        onDrawBehind {
                                            drawRect(brush = gradient)
                                        }
                                    }
                            )
                            StarfyLogoBadge(
                                size = 50.dp,
                                containerColor = cosmicElevatedSurfaceColor(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Добро пожаловать в Starfy ✦",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Вставьте одну или сразу несколько ссылок подписок (с новой строки), либо ключи vless://, hy2://, vmess://, trojan://, ss://, wireguard://",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            OutlinedTextField(
                                value = inputUrl,
                                onValueChange = { inputUrl = it },
                                placeholder = { Text("https://...\nhttps://... или vless://...", fontSize = 13.sp) },
                                singleLine = false,
                                maxLines = 4,
                                shape = MaterialTheme.shapes.medium,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                                ),
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = clipboard.primaryClip
                                            if (clip != null && clip.itemCount > 0) {
                                                inputUrl = clip.getItemAt(0).text?.toString()?.trim() ?: ""
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentPaste,
                                            contentDescription = "Вставить из буфера",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = {
                                    if (inputUrl.isNotBlank()) {
                                        viewModel.addSubscriptions(inputUrl.trim())
                                    } else {
                                        Toast.makeText(context, "Вставьте ссылку подписки", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = !isRefreshing,
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isRefreshing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Загрузка...")
                                } else {
                                    Text(
                                        "✦ Загрузить серверы",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "hero_connect", contentType = "hero") {
            ConnectionHeroSection(
                connectionState = connectionState,
                isConfigured = subscriptionInfo.isConfigured && selectedServer != null,
                isPageVisible = isPageVisible,
                onToggle = {
                    if (subscriptionInfo.isConfigured && selectedServer != null) {
                        if (settings.hapticFeedback) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onToggleConnection()
                    } else {
                        Toast.makeText(context, "Сначала добавьте подписку выше", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        selectedServer?.let { srv ->
            item(key = "selected_server_card_slot", contentType = "selected_server") {
                SelectedServerCard(
                    server = srv,
                    onClick = onNavigateToServers
                )
            }
        }

        item(key = "live_traffic_section", contentType = "traffic") {
            AnimatedVisibility(
                visible = connectionState == ConnectionState.CONNECTED,
                enter = expandVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessLow)
                ) + fadeIn(tween(380, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessLow)
                ) + fadeOut(tween(280, easing = FastOutSlowInEasing))
            ) {
                LiveTrafficSection(
                    viewModel = viewModel,
                    speedUnit = settings.speedUnit,
                    showLiveGraph = settings.showLiveGraph,
                    isPageVisible = isPageVisible
                )
            }
        }

        if (subscriptionInfo.isConfigured) {
            item(key = "subscription_preview", contentType = "sub_preview") {
                SubscriptionPreviewCard(
                    subscriptionInfo = subscriptionInfo,
                    onClick = onNavigateToSubscription
                )
            }
        }

        if (subscriptionInfo.announcement.isNotBlank()) {
            item(key = "announcement_banner", contentType = "announcement") {
                AnnouncementBanner(announcement = subscriptionInfo.announcement)
            }
        }
    }
}

@Composable
private fun ConnectionHeroSection(
    connectionState: ConnectionState,
    isConfigured: Boolean,
    isPageVisible: Boolean,
    onToggle: () -> Unit
) {
    val isConnected = connectionState == ConnectionState.CONNECTED
    val isConnecting = connectionState == ConnectionState.CONNECTING

    val targetStatusColor = when (connectionState) {
        ConnectionState.CONNECTED -> StatusConnected
        ConnectionState.CONNECTING -> StatusConnecting
        ConnectionState.DISCONNECTING -> StatusConnecting
        ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.primary
    }

    val primaryStatusColor by animateColorAsState(
        targetValue = targetStatusColor,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "hero_status_color"
    )

    val isGlass = starfyIsGlassStyle()
    val glassSheen = starfyGlassSheenBrush()

    val coreContainerColor by animateColorAsState(
        targetValue = when {
            isConnected -> StatusConnected
            isGlass -> cosmicElevatedSurfaceColor(0.84f)
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "hero_core_bg"
    )

    val radialBrush = remember(primaryStatusColor) {
        Brush.radialGradient(
            colors = listOf(
                primaryStatusColor.copy(alpha = 0.32f),
                Color.Transparent
            )
        )
    }

    val borderBrush = remember(primaryStatusColor, isGlass) {
        if (isGlass) {
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f),
                    primaryStatusColor.copy(alpha = 0.82f),
                    primaryStatusColor.copy(alpha = 0.32f),
                    Color.White.copy(alpha = 0.65f)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    primaryStatusColor,
                    primaryStatusColor.copy(alpha = 0.5f)
                )
            )
        }
    }

    val pillShape = remember { RoundedCornerShape(20.dp) }
    val coreInteraction = remember { MutableInteractionSource() }
    val isCorePressed by coreInteraction.collectIsPressedAsState()

    val coreScaleState = animateFloatAsState(
        targetValue = when {
            isCorePressed -> 0.92f
            isConnected -> 1.04f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "hero_core_scale"
    )

    val statusText = when {
        !isConfigured -> "✦ ТРЕБУЕТСЯ ПОДПИСКА"
        connectionState == ConnectionState.CONNECTED -> "✦ ЗАЩИЩЕНО • НА ОРБИТЕ"
        connectionState == ConnectionState.CONNECTING -> "✦ ВЫХОД НА ОРБИТУ…"
        connectionState == ConnectionState.DISCONNECTING -> "✦ СХОД С ОРБИТЫ…"
        else -> "✦ НЕ ЗАЩИЩЕНО • ОТКЛЮЧЕНО"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(bottom = 22.dp)
                .clip(pillShape)
                .background(primaryStatusColor.copy(alpha = 0.14f))
                .border(1.dp, primaryStatusColor.copy(alpha = 0.4f), pillShape)
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(primaryStatusColor)
            )
            Spacer(modifier = Modifier.width(8.dp))
            AnimatedContent(
                targetState = statusText,
                transitionSpec = {
                    (slideInVertically(tween(340, easing = FastOutSlowInEasing)) { h -> h / 2 } +
                        fadeIn(tween(340, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            slideOutVertically(tween(260, easing = FastOutSlowInEasing)) { h -> -h / 2 } +
                                fadeOut(tween(240, easing = FastOutSlowInEasing))
                        )
                },
                label = "status_pill_text"
            ) { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = primaryStatusColor
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(224.dp)
                .testTag("vpn_toggle_button")
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = isPageVisible && (isConnected || isConnecting),
                enter = fadeIn(tween(480, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.84f, animationSpec = tween(480, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(380, easing = FastOutSlowInEasing)) +
                    scaleOut(targetScale = 0.84f, animationSpec = tween(380, easing = FastOutSlowInEasing))
            ) {
                PulseHaloRing(color = primaryStatusColor)
            }

            OrbitalStarRingCanvas(
                color = primaryStatusColor,
                isActive = isConnected || isConnecting,
                animate = isPageVisible,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .size(164.dp)
                    .clip(CircleShape)
                    .background(radialBrush)
            )

            Surface(
                onClick = onToggle,
                interactionSource = coreInteraction,
                shape = CircleShape,
                color = coreContainerColor,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .size(136.dp)
                    .graphicsLayer {
                        val s = coreScaleState.value
                        scaleX = s
                        scaleY = s
                    }
                    .border(
                        width = 3.dp,
                        brush = borderBrush,
                        shape = CircleShape
                    )
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (glassSheen != null) Modifier.background(glassSheen, CircleShape) else Modifier)
                ) {
                    AnimatedContent(
                        targetState = isConnecting,
                        transitionSpec = {
                            (scaleIn(initialScale = 0.78f, animationSpec = tween(340, easing = FastOutSlowInEasing)) +
                                fadeIn(tween(340, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    scaleOut(targetScale = 0.78f, animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                                        fadeOut(tween(260, easing = FastOutSlowInEasing))
                                )
                        },
                        label = "core_icon_transition"
                    ) { connecting ->
                        if (connecting) {
                            CircularProgressIndicator(
                                color = StatusConnecting,
                                modifier = Modifier.size(44.dp),
                                strokeWidth = 3.5.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.PowerSettingsNew,
                                contentDescription = "Подключиться в Starfy",
                                modifier = Modifier.size(54.dp),
                                tint = if (isConnected) Color.White else primaryStatusColor
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val hintText = when {
            !isConfigured -> "Добавьте ссылку на подписку для старта"
            connectionState == ConnectionState.CONNECTED -> "Космический туннель активен • Нажмите для отключения"
            connectionState == ConnectionState.CONNECTING -> "Установка защищённого звёздного канала…"
            connectionState == ConnectionState.DISCONNECTING -> "Завершение полёта…"
            else -> "Нажмите на ядро для мгновенного запуска"
        }

        AnimatedContent(
            targetState = hintText,
            transitionSpec = {
                fadeIn(tween(340, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(260, easing = FastOutSlowInEasing))
            },
            label = "hero_hint_text"
        ) { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PulseHaloRing(color: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    // Read strictly inside graphicsLayer to avoid any recomposition or layout pass
    val progressState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseProgress"
    )

    Box(
        modifier = Modifier
            .size(188.dp)
            .graphicsLayer {
                val progress = progressState.value
                val scale = 1f + 0.22f * progress
                scaleX = scale
                scaleY = scale
                alpha = 0.40f - 0.34f * progress
            }
            .drawBehind {
                drawCircle(color = color)
            }
    )
}

@Composable
private fun SelectedServerCard(
    server: VpnServer,
    onClick: () -> Unit
) {
    val cardBg = cosmicCardColor(0.64f)
    val badgeShape = remember { RoundedCornerShape(6.dp) }
    val pingShape = remember { RoundedCornerShape(12.dp) }

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = starfyGlassBorderStroke(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("selected_server_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                Text(text = server.flag, fontSize = 24.sp)
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = server.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${server.protocol} • ${server.security.uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(badgeShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )

                    if (server.trafficMultiplier != "x1") {
                        Text(
                            text = server.trafficMultiplier,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .clip(badgeShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            server.pingMs?.let { ping ->
                val isTimeout = ping < 0
                val pingColor = when {
                    isTimeout -> MaterialTheme.colorScheme.error
                    ping < 50 -> StatusConnected
                    ping < 90 -> StatusConnecting
                    else -> MaterialTheme.colorScheme.error
                }
                val pingText = if (isTimeout) "Таймаут" else "$ping ms"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(pingShape)
                        .background(pingColor.copy(alpha = 0.14f))
                        .border(1.dp, pingColor.copy(alpha = 0.3f), pingShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(pingColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = pingText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = pingColor
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveTrafficSection(
    viewModel: VpnViewModel,
    speedUnit: SpeedUnit,
    showLiveGraph: Boolean,
    isPageVisible: Boolean
) {
    val trafficStats by viewModel.trafficStats.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AnimatedVisibility(
            visible = showLiveGraph,
            enter = expandVertically(tween(360, easing = FastOutSlowInEasing)) +
                fadeIn(tween(320, easing = FastOutSlowInEasing)),
            exit = shrinkVertically(tween(300, easing = FastOutSlowInEasing)) +
                fadeOut(tween(240, easing = FastOutSlowInEasing))
        ) {
            LiveSpeedWaveCard(
                speedBps = trafficStats.downloadSpeedBps,
                speedUnit = speedUnit,
                animate = isPageVisible
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TrafficMetricCard(
                icon = Icons.Default.ArrowDownward,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Загрузка",
                value = FormatUtils.formatSpeed(trafficStats.downloadSpeedBps, speedUnit),
                modifier = Modifier.weight(1f)
            )

            TrafficMetricCard(
                icon = Icons.Default.ArrowUpward,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Отдача",
                value = FormatUtils.formatSpeed(trafficStats.uploadSpeedBps, speedUnit),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TrafficMetricCard(
                icon = Icons.Default.Schedule,
                iconTint = StatusConnecting,
                title = "Время сессии",
                value = FormatUtils.formatDuration(trafficStats.durationSeconds),
                modifier = Modifier.weight(1f)
            )

            TrafficMetricCard(
                icon = Icons.Default.CloudDownload,
                iconTint = StatusConnected,
                title = "Трафик сессии",
                value = FormatUtils.formatBytes(trafficStats.sessionDownloadedBytes + trafficStats.sessionUploadedBytes),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TrafficMetricCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val cardBg = cosmicCardColor()
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.15f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun LiveSpeedWaveCard(
    speedBps: Long,
    speedUnit: SpeedUnit,
    animate: Boolean
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val cardBg = cosmicCardColor()
    val shape = MaterialTheme.shapes.medium

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Timeline,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "График скорости в реальном времени",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = FormatUtils.formatSpeed(speedBps, speedUnit),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = primaryColor
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        SpeedWaveCanvas(
            isFlowing = speedBps > 0,
            animate = animate,
            primaryColor = primaryColor
        )
    }
}

@Composable
private fun SpeedWaveCanvas(
    isFlowing: Boolean,
    animate: Boolean,
    primaryColor: Color
) {
    val phaseProvider: () -> Float = if (animate) {
        val infiniteTransition = rememberInfiniteTransition(label = "wave_anim")
        val anim = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 2f * PI.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        val provider = { anim.value }
        provider
    } else {
        { 0f }
    }
    val ampFactorState = animateFloatAsState(
        targetValue = if (isFlowing) 1f else 0.28f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "wave_amp"
    )

    Spacer(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .drawWithCache {
                val wavePath = Path()
                val fillPath = Path()
                val stroke = Stroke(width = 2.5f.dp.toPx(), cap = StrokeCap.Round)
                val fillBrush = Brush.verticalGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.24f), Color.Transparent)
                )
                val steps = 40
                val dx = size.width / steps
                val midY = size.height * 0.52f

                onDrawBehind {
                    val phase = phaseProvider()
                    val amplitude = (size.height * 0.34f) * ampFactorState.value
                    wavePath.reset()
                    fillPath.reset()

                    for (i in 0..steps) {
                        val x = i * dx
                        val t = i.toFloat() / steps
                        val y = midY +
                            sin(t * 4f * PI.toFloat() + phase) * amplitude * 0.75f +
                            sin(t * 2f * PI.toFloat() - phase * 0.5f) * amplitude * 0.25f
                        if (i == 0) {
                            wavePath.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            wavePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()

                    drawPath(path = fillPath, brush = fillBrush)
                    drawPath(path = wavePath, color = primaryColor, style = stroke)
                }
            }
    )
}

@Composable
private fun SubscriptionPreviewCard(
    subscriptionInfo: SubscriptionInfo,
    onClick: () -> Unit
) {
    val cardBg = cosmicCardColor(0.64f)
    val glassSheen = starfyGlassSheenBrush()
    val activeBadgeShape = remember { RoundedCornerShape(8.dp) }
    val hasError = !subscriptionInfo.errorMessage.isNullOrBlank()
    val hasLimit = subscriptionInfo.totalBytes > 0L
    val animatedProgress by animateFloatAsState(
        targetValue = if (hasLimit) subscriptionInfo.usageRatio else 0f,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "home_sub_progress"
    )

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = starfyGlassBorderStroke(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (glassSheen != null) Modifier.background(glassSheen) else Modifier)
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    StarfyLogoBadge(size = 28.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = subscriptionInfo.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val badgeColor = if (hasError) MaterialTheme.colorScheme.error else StatusConnected
                Text(
                    text = if (hasError) "Ошибка" else "Активна",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor,
                    modifier = Modifier
                        .clip(activeBadgeShape)
                        .background(badgeColor.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (hasError) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subscriptionInfo.errorMessage ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            LinearProgressIndicator(
                progress = { if (hasLimit) animatedProgress else 1f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = if (hasError) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                } else if (hasLimit) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                },
                trackColor = MaterialTheme.colorScheme.surface
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (hasLimit) {
                        "Использовано: ${FormatUtils.formatBytes(subscriptionInfo.usedBytes)} / ${FormatUtils.formatBytes(subscriptionInfo.totalBytes)}"
                    } else {
                        "Использовано: ${FormatUtils.formatBytes(subscriptionInfo.usedBytes)} / ∞"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (hasLimit) {
                        "Осталось: ${FormatUtils.formatBytes(subscriptionInfo.remainingBytes)}"
                    } else {
                        "Без лимита"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun AnnouncementBanner(announcement: String) {
    val cardBg = cosmicCardColor(0.45f)
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(20.dp)
                .padding(top = 2.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = announcement,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp
        )
    }
}
