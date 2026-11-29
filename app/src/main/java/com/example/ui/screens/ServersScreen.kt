package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.ServerCategory
import com.example.model.VpnServer
import com.example.ui.VpnViewModel
import com.example.ui.components.StarfyLogoBadge
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusConnecting
import com.example.ui.util.cosmicCardColor
import com.example.ui.util.cosmicElevatedSurfaceColor
import com.example.ui.util.cosmicSelectedCardColor
import com.example.ui.util.rememberSmoothFlingBehavior
import com.example.ui.util.rememberSmoothLazyListState
import com.example.ui.util.starfyGlassBorderStroke
import com.example.ui.util.starfyIsGlassStyle
import com.example.ui.util.starfySurface

private val BadgeCornerShape = RoundedCornerShape(4.dp)
private val PingBadgeShape = RoundedCornerShape(10.dp)

@Composable
fun ServersScreen(
    viewModel: VpnViewModel,
    listState: LazyListState = rememberSmoothLazyListState(),
    modifier: Modifier = Modifier
) {
    val servers by viewModel.filteredServers.collectAsStateWithLifecycle()
    val allServers by viewModel.servers.collectAsStateWithLifecycle()
    val selectedServer by viewModel.selectedServer.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isTestingAllPings by viewModel.isTestingAllPings.collectAsStateWithLifecycle()

    val selectedServerId = selectedServer?.id
    val flingBehavior = rememberSmoothFlingBehavior()
    val cardBg = cosmicCardColor()
    val selectedCardBg = cosmicSelectedCardColor()

    val onSelectServer: (VpnServer) -> Unit = remember(viewModel) {
        { server -> viewModel.selectServer(server) }
    }
    val onTestPingServer: (VpnServer) -> Unit = remember(viewModel) {
        { server -> viewModel.testServerPing(server) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("servers_screen")
    ) {
        if (allServers.isEmpty()) {
            val emptyCardColor = cosmicCardColor(0.64f)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp)
            ) {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = emptyCardColor),
                    border = starfyGlassBorderStroke() ?: androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(116.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_starfy_cosmos_banner),
                                contentDescription = "Космос Starfy",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .drawWithCache {
                                        val gradient = Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, emptyCardColor)
                                        )
                                        onDrawBehind {
                                            drawRect(brush = gradient)
                                        }
                                    }
                            )
                            StarfyLogoBadge(
                                size = 52.dp,
                                containerColor = cosmicElevatedSurfaceColor(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
                        ) {
                            Text(
                                text = "Созвездие серверов пусто ✦",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Добавьте ссылку на вашу подписку во вкладке «Главная» или «Подписка», чтобы открыть доступные локации Starfy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .testTag("server_search_input"),
                placeholder = { Text("Поиск локации или протокола...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Поиск",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    AnimatedVisibility(
                        visible = searchQuery.isNotEmpty(),
                        enter = scaleIn(tween(280, easing = FastOutSlowInEasing)) +
                            fadeIn(tween(280, easing = FastOutSlowInEasing)),
                        exit = scaleOut(tween(220, easing = FastOutSlowInEasing)) +
                            fadeOut(tween(220, easing = FastOutSlowInEasing))
                    ) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Очистить"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    focusedContainerColor = cardBg,
                    unfocusedContainerColor = cardBg
                )
            )

            LazyRow(
                flingBehavior = flingBehavior,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = ServerCategory.entries,
                    key = { it.name },
                    contentType = { "category_chip" }
                ) { category ->
                    ServerCategoryChip(
                        category = category,
                        isSelected = selectedCategory == category,
                        unselectedBg = cardBg,
                        onClick = { viewModel.setCategory(category) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${servers.size} серверов",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = { viewModel.testAllPings() },
                    enabled = !isTestingAllPings,
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    AnimatedContent(
                        targetState = isTestingAllPings,
                        transitionSpec = {
                            fadeIn(tween(280, easing = FastOutSlowInEasing)) togetherWith
                                fadeOut(tween(220, easing = FastOutSlowInEasing))
                        },
                        label = "ping_all_button_state"
                    ) { testing ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (testing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Тестируем...", fontSize = 12.sp)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Тест пинга", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                flingBehavior = flingBehavior,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = servers,
                    key = { it.id },
                    contentType = { "server_row" }
                ) { server ->
                    ServerListItem(
                        server = server,
                        isSelected = selectedServerId == server.id,
                        cardBg = cardBg,
                        selectedCardBg = selectedCardBg,
                        onSelect = onSelectServer,
                        onTestPing = onTestPingServer
                    )
                }
                item(key = "bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun ServerCategoryChip(
    category: ServerCategory,
    isSelected: Boolean,
    unselectedBg: Color,
    onClick: () -> Unit
) {
    val isGlass = starfyIsGlassStyle()
    val chipBg = if (isSelected) MaterialTheme.colorScheme.primary else unselectedBg
    val chipText = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isGlass -> Color.White.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val shape = MaterialTheme.shapes.small

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(chipBg, shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp)
    ) {
        Text(
            text = category.title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = chipText
        )
    }
}

@Composable
private fun ServerListItem(
    server: VpnServer,
    isSelected: Boolean,
    cardBg: Color,
    selectedCardBg: Color,
    onSelect: (VpnServer) -> Unit,
    onTestPing: (VpnServer) -> Unit,
    modifier: Modifier = Modifier
) {
    val rowShape = MaterialTheme.shapes.medium
    val bgColor = if (isSelected) selectedCardBg else cardBg
    val onRowClick = remember(server.id, onSelect) { { onSelect(server) } }
    val onPingClick = remember(server.id, onTestPing) { { onTestPing(server) } }
    val primaryColor = MaterialTheme.colorScheme.primary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(rowShape)
            .starfySurface(shape = rowShape, backgroundColor = bgColor, isSelected = isSelected)
            .clickable(onClick = onRowClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("server_item_${server.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
        ) {
            Text(text = server.flag, fontSize = 22.sp)
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = server.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = server.protocol,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(BadgeCornerShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )

                if (server.trafficMultiplier != "x1") {
                    Text(
                        text = server.trafficMultiplier,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(BadgeCornerShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Text(
                    text = server.network.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .clip(PingBadgeShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                .clickable(onClick = onPingClick)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val pingMs = server.pingMs
                when {
                    server.isTestingPing -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.5.dp,
                            color = primaryColor
                        )
                    }
                    pingMs != null && pingMs > 0 -> {
                        val pingColor = when {
                            pingMs < 50 -> StatusConnected
                            pingMs < 90 -> StatusConnecting
                            else -> MaterialTheme.colorScheme.error
                        }
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(pingColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$pingMs ms",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = pingColor
                        )
                    }
                    pingMs != null && pingMs < 0 -> {
                        val errColor = MaterialTheme.colorScheme.error
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(errColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Таймаут",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = errColor
                        )
                    }
                    else -> {
                        Text(
                            text = "– ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Lightweight selection indicator (zero Material RadioButton animators per list item)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    if (isSelected) primaryColor else Color.Transparent,
                    CircleShape
                )
                .border(
                    width = 1.5.dp,
                    color = if (isSelected) primaryColor else MaterialTheme.colorScheme.outline,
                    shape = CircleShape
                )
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Выбран сервер",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
