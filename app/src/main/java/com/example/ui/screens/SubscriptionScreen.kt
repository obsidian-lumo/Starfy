package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.SubscriptionInfo
import com.example.ui.VpnViewModel
import com.example.ui.components.StarfyLogoBadge
import com.example.ui.theme.StatusConnected
import com.example.ui.util.FormatUtils
import com.example.ui.util.cosmicCardColor
import com.example.ui.util.cosmicElevatedSurfaceColor
import com.example.ui.util.rememberSmoothFlingBehavior
import com.example.ui.util.rememberSmoothLazyListState
import com.example.ui.util.starfyGlassBorderStroke
import com.example.ui.util.starfySurface

@Composable
fun SubscriptionScreen(
    viewModel: VpnViewModel,
    listState: LazyListState = rememberSmoothLazyListState(),
    modifier: Modifier = Modifier
) {
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val subscriptionInfo by viewModel.subscriptionInfo.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSub.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val flingBehavior = rememberSmoothFlingBehavior()
    val cardBg = cosmicCardColor()
    val heroCardBg = cosmicCardColor(0.64f)

    var showEditUrlDialog by remember { mutableStateOf(false) }
    var showAddMoreDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var editedUrl by remember { mutableStateOf("") }
    var addMoreInput by remember { mutableStateOf("") }
    var inputNewSubUrl by remember { mutableStateOf("") }

    // Hoist banner painter outside LazyColumn so scrolling never re-decodes the bitmap
    val bannerPainter: Painter? = if (subscriptions.isEmpty()) {
        painterResource(id = R.drawable.img_starfy_cosmos_banner)
    } else {
        null
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        modifier = modifier
            .fillMaxSize()
            .testTag("subscription_screen"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (subscriptions.isEmpty() && bannerPainter != null) {
            item(key = "add_sub_card", contentType = "add_sub") {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = heroCardBg),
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
                                .height(120.dp)
                        ) {
                            Image(
                                painter = bannerPainter,
                                contentDescription = "Звёздное небо Starfy",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithCache {
                                        val gradient = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, heroCardBg)
                                        )
                                        onDrawBehind {
                                            drawRect(brush = gradient)
                                        }
                                    }
                            )
                            StarfyLogoBadge(
                                size = 48.dp,
                                containerColor = cosmicElevatedSurfaceColor(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Подключение подписок ✦",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Вставьте одну или несколько ссылок подписок (каждую с новой строки), либо прямые ключи: VLESS, XHTTP, Hysteria 2, VMess, Trojan, SS или WireGuard",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            OutlinedTextField(
                                value = inputNewSubUrl,
                                onValueChange = { inputNewSubUrl = it },
                                placeholder = { Text("https://...\nhttps://... или vless:// / hy2://", fontSize = 13.sp) },
                                singleLine = false,
                                maxLines = 4,
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                            if (clip.isNotBlank()) {
                                                inputNewSubUrl = clip.trim()
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentPaste,
                                            contentDescription = "Вставить",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subscription_input_field"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                )
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            Button(
                                onClick = {
                                    if (inputNewSubUrl.isNotBlank()) {
                                        viewModel.addSubscriptions(inputNewSubUrl)
                                        inputNewSubUrl = ""
                                    } else {
                                        Toast.makeText(context, "Введите ссылку на подписку", Toast.LENGTH_SHORT).show()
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
                                    Text("✦ Подключить подписки", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "subscriptions_switcher", contentType = "sub_switcher") {
                SubscriptionsSwitcherCard(
                    subscriptions = subscriptions,
                    activeId = subscriptionInfo.id,
                    isRefreshing = isRefreshing,
                    cardBg = cardBg,
                    onSelect = { viewModel.selectSubscription(it) },
                    onAddMore = {
                        addMoreInput = ""
                        showAddMoreDialog = true
                    },
                    onRefreshAll = { viewModel.refreshAllSubscriptions() }
                )
            }

            val subError = subscriptionInfo.errorMessage
            if (!subError.isNullOrBlank()) {
                item(key = "subscription_error_banner", contentType = "sub_error") {
                    SubscriptionErrorCard(
                        errorMessage = subError,
                        isRefreshing = isRefreshing,
                        onRetry = { viewModel.refreshSubscription(subscriptionInfo.id) }
                    )
                }
            }

            item(key = "gauge_card", contentType = "gauge") {
                SubscriptionGaugeCard(
                    subscriptionInfo = subscriptionInfo,
                    isRefreshing = isRefreshing,
                    cardBg = heroCardBg,
                    onRefresh = { viewModel.refreshSubscription(subscriptionInfo.id) }
                )
            }

            item(key = "stats_grid", contentType = "stats") {
                SubscriptionStatsGrid(
                    subscriptionInfo = subscriptionInfo,
                    cardBg = cardBg
                )
            }

            item(key = "dates_card", contentType = "dates") {
                DatesDetailCard(
                    subscriptionInfo = subscriptionInfo,
                    cardBg = cardBg
                )
            }

            if (subscriptionInfo.announcement.isNotBlank()) {
                item(key = "announcement_card", contentType = "announcement") {
                    AnnouncementCard(
                        announcement = subscriptionInfo.announcement,
                        cardBg = cardBg
                    )
                }
            }

            item(key = "url_card", contentType = "url") {
                SubscriptionUrlCard(
                    url = subscriptionInfo.url,
                    cardBg = cardBg,
                    onCopy = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("VPN Subscription URL", subscriptionInfo.url)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Ссылка на подписку скопирована", Toast.LENGTH_SHORT).show()
                    },
                    onEdit = {
                        editedUrl = subscriptionInfo.url
                        showEditUrlDialog = true
                    },
                    onDelete = {
                        showDeleteConfirmDialog = true
                    }
                )
            }

            if (subscriptionInfo.supportUrl.isNotBlank() || subscriptionInfo.websiteUrl.isNotBlank()) {
                item(key = "provider_links", contentType = "links") {
                    ProviderLinksSection(
                        supportUrl = subscriptionInfo.supportUrl,
                        websiteUrl = subscriptionInfo.websiteUrl,
                        cardBg = cardBg,
                        onOpenUrl = { url ->
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Не удалось открыть ссылку", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }

        item(key = "bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showAddMoreDialog) {
        AlertDialog(
            onDismissRequest = { showAddMoreDialog = false },
            title = { Text("Добавить подписки") },
            text = {
                Column {
                    Text(
                        text = "Вставьте одну или сразу несколько ссылок подписок (каждую с новой строки) или ключи vless://, hy2://, trojan://, wireguard://:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = addMoreInput,
                        onValueChange = { addMoreInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_more_subscriptions_input"),
                        singleLine = false,
                        maxLines = 5,
                        placeholder = { Text("https://sub1...\nhttps://sub2...") },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                    if (clip.isNotBlank()) {
                                        addMoreInput = clip.trim()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentPaste,
                                    contentDescription = "Вставить",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (addMoreInput.isNotBlank()) {
                            viewModel.addSubscriptions(addMoreInput)
                            showAddMoreDialog = false
                        } else {
                            Toast.makeText(context, "Вставьте хотя бы одну ссылку", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Добавить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMoreDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showEditUrlDialog) {
        AlertDialog(
            onDismissRequest = { showEditUrlDialog = false },
            title = { Text("Изменить ссылку подписки") },
            text = {
                Column {
                    Text(
                        text = "Вставьте новую ссылку подписки или ключ (vless://, hy2://, vmess://, trojan://, ss://, wireguard://):",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = editedUrl,
                        onValueChange = { editedUrl = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        maxLines = 3,
                        placeholder = { Text("https://... или vless://...") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateActiveSubscriptionUrl(editedUrl)
                        showEditUrlDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Сохранить и обновить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditUrlDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Удалить подписку «${subscriptionInfo.title}»?") },
            text = {
                Text("Эта подписка и её кэшированный список серверов будут удалены.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.removeSubscription(subscriptionInfo.id)
                        showDeleteConfirmDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Удалить", color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun SubscriptionsSwitcherCard(
    subscriptions: List<SubscriptionInfo>,
    activeId: String,
    isRefreshing: Boolean,
    cardBg: Color,
    onSelect: (String) -> Unit,
    onAddMore: () -> Unit,
    onRefreshAll: () -> Unit
) {
    val cardShape = MaterialTheme.shapes.large
    val chipShape = remember { RoundedCornerShape(12.dp) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .starfySurface(shape = cardShape, backgroundColor = cardBg)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Мои подписки (${subscriptions.size})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (subscriptions.size > 1) {
                    IconButton(
                        onClick = onRefreshAll,
                        enabled = !isRefreshing,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("refresh_all_subscriptions_button")
                    ) {
                        RefreshSpinIcon(isRefreshing = isRefreshing)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(chipShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), chipShape)
                        .clickable(onClick = onAddMore)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("add_more_subscriptions_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Добавить подписки",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Добавить",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = subscriptions,
                key = { it.id }
            ) { sub ->
                val isSelected = sub.id == activeId
                val itemBg = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                }
                val itemBorder = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
                val subtitleText = when {
                    sub.isLoading -> "Обновление..."
                    !sub.errorMessage.isNullOrBlank() -> "Ошибка"
                    sub.totalBytes > 0L -> "Осталось ${FormatUtils.formatBytes(sub.remainingBytes)}"
                    else -> "Подключена"
                }

                Column(
                    modifier = Modifier
                        .width(164.dp)
                        .clip(chipShape)
                        .background(itemBg, chipShape)
                        .border(if (isSelected) 1.5.dp else 1.dp, itemBorder, chipShape)
                        .clickable { onSelect(sub.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("sub_chip_${sub.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Активная подписка",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = sub.title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sub.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionGaugeCard(
    subscriptionInfo: SubscriptionInfo,
    isRefreshing: Boolean,
    cardBg: Color,
    onRefresh: () -> Unit
) {
    val activePillShape = remember { RoundedCornerShape(12.dp) }
    val animatedRatio by animateFloatAsState(
        targetValue = subscriptionInfo.usageRatio,
        animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing),
        label = "gauge_sweep_progress"
    )

    val hasError = !subscriptionInfo.errorMessage.isNullOrBlank()
    val hasLimit = subscriptionInfo.totalBytes > 0L

    val cardShape = MaterialTheme.shapes.extraLarge
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .starfySurface(shape = cardShape, backgroundColor = cardBg)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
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
                StarfyLogoBadge(size = 30.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = subscriptionInfo.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing
            ) {
                RefreshSpinIcon(isRefreshing = isRefreshing)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(170.dp)
        ) {
            CircularProgressIndicator(
                progress = { 1f },
                modifier = Modifier.fillMaxSize(),
                strokeWidth = 14.dp,
                color = MaterialTheme.colorScheme.surface
            )
            CircularProgressIndicator(
                progress = { if (hasLimit) animatedRatio else 1f },
                modifier = Modifier.fillMaxSize(),
                strokeWidth = 14.dp,
                strokeCap = StrokeCap.Round,
                color = if (hasError) {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (hasLimit) "${(animatedRatio * 100).toInt()}%" else "∞",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (hasLimit) "израсходовано" else "безлимит",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        val pillColor = when {
            isRefreshing -> MaterialTheme.colorScheme.primary
            hasError -> MaterialTheme.colorScheme.error
            else -> StatusConnected
        }
        val pillText = when {
            isRefreshing -> "Обновление…"
            hasError -> "Ошибка обновления"
            else -> "Подписка активна"
        }
        val pillIcon = if (hasError && !isRefreshing) Icons.Default.ErrorOutline else Icons.Default.Verified

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(activePillShape)
                .background(pillColor.copy(alpha = 0.15f))
                .border(1.dp, pillColor.copy(alpha = 0.4f), activePillShape)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = pillIcon,
                contentDescription = null,
                tint = pillColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = pillText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = pillColor
            )
        }
    }
}

@Composable
private fun SubscriptionErrorCard(
    errorMessage: String,
    isRefreshing: Boolean,
    onRetry: () -> Unit
) {
    val shape = MaterialTheme.shapes.large
    val errorBg = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(errorBg, shape)
            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f), shape)
            .padding(14.dp)
            .testTag("subscription_error_card"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "Ошибка подписки",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onRetry,
                enabled = !isRefreshing,
                modifier = Modifier.testTag("subscription_retry_button")
            ) {
                Text(
                    text = if (isRefreshing) "Обновление..." else "Повторить",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun RefreshSpinIcon(isRefreshing: Boolean) {
    if (isRefreshing) {
        val infiniteTransition = rememberInfiniteTransition(label = "spin")
        val rotationState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(1350, easing = LinearEasing)
            ),
            label = "spinRot"
        )
        Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "Обновление",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.graphicsLayer { rotationZ = rotationState.value }
        )
    } else {
        Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = "Обновить подписку",
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun SubscriptionStatsGrid(
    subscriptionInfo: SubscriptionInfo,
    cardBg: Color
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val hasLimit = subscriptionInfo.totalBytes > 0L
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                title = "Остаток трафика",
                value = if (hasLimit) FormatUtils.formatBytes(subscriptionInfo.remainingBytes) else "Без лимита",
                tint = MaterialTheme.colorScheme.primary,
                cardBg = cardBg,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                title = "Использовано",
                value = FormatUtils.formatBytes(subscriptionInfo.usedBytes),
                tint = MaterialTheme.colorScheme.onSurface,
                cardBg = cardBg,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                title = "Общий лимит",
                value = FormatUtils.formatTrafficLimit(subscriptionInfo.totalBytes),
                tint = MaterialTheme.colorScheme.primary,
                cardBg = cardBg,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                title = "До окончания",
                value = FormatUtils.formatDaysRemaining(subscriptionInfo.expireTimestamp),
                tint = StatusConnected,
                cardBg = cardBg,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MetricTile(
    title: String,
    value: String,
    tint: Color,
    cardBg: Color,
    modifier: Modifier = Modifier
) {
    val tileShape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .starfySurface(shape = tileShape, backgroundColor = cardBg)
            .padding(16.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = tint
        )
    }
}

@Composable
private fun DatesDetailCard(
    subscriptionInfo: SubscriptionInfo,
    cardBg: Color
) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .padding(18.dp)
    ) {
        Text(
            text = "Сроки и расчётный период",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(14.dp))

        DateRow(
            label = "Действует до:",
            value = FormatUtils.formatTimestamp(subscriptionInfo.expireTimestamp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        DateRow(
            label = "Дата обновления пакета:",
            value = FormatUtils.formatTimestamp(subscriptionInfo.refillTimestamp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        DateRow(
            label = "Последняя синхронизация:",
            value = FormatUtils.formatTimestamp(subscriptionInfo.lastUpdated / 1000)
        )
    }
}

@Composable
private fun DateRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun AnnouncementCard(
    announcement: String,
    cardBg: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(cardBg)
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f), MaterialTheme.shapes.large)
            .padding(18.dp)
    ) {
        Text(
            text = "Объявление провайдера",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = announcement,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 22.sp
        )
    }
}

@Composable
private fun SubscriptionUrlCard(
    url: String,
    cardBg: Color,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ссылка на подписку",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Row {
                IconButton(onClick = onCopy, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Копировать",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Изменить",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Удалить",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = url,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp)
        )
    }
}

@Composable
private fun ProviderLinksSection(
    supportUrl: String,
    websiteUrl: String,
    cardBg: Color,
    onOpenUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (supportUrl.isNotBlank()) {
            ProviderLinkRow(
                icon = Icons.AutoMirrored.Filled.Send,
                title = "Служба поддержки",
                url = supportUrl,
                cardBg = cardBg,
                onClick = { onOpenUrl(supportUrl) }
            )
        }

        if (websiteUrl.isNotBlank()) {
            ProviderLinkRow(
                icon = Icons.Default.Language,
                title = "Личный кабинет провайдера",
                url = websiteUrl,
                cardBg = cardBg,
                onClick = { onOpenUrl(websiteUrl) }
            )
        }
    }
}

@Composable
private fun ProviderLinkRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    url: String,
    cardBg: Color,
    onClick: () -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .starfySurface(shape = shape, backgroundColor = cardBg)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}
