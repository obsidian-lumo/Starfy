package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ConnectionState
import com.example.ui.VpnViewModel
import com.example.ui.components.CosmicStarfieldBackground
import com.example.ui.components.StarfyLogoBadge
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ServersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.util.FormatUtils
import com.example.ui.util.cosmicCardColor
import com.example.ui.util.cosmicElevatedSurfaceColor
import com.example.ui.util.rememberSmoothLazyListState
import com.example.ui.util.starfyIsGlassStyle
import kotlinx.coroutines.launch

enum class NavDestination(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Главная", Icons.Filled.Shield, Icons.Outlined.Shield, "nav_home"),
    SERVERS("Серверы", Icons.Filled.Public, Icons.Outlined.Public, "nav_servers"),
    SUBSCRIPTION("Подписка", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_subscription"),
    SETTINGS("Настройки", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {

    private var quickToggleRequestCounter by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        enableHighRefreshRate()
        consumeQuickToggleIntent(intent)
        setContent {
            val vpnViewModel: VpnViewModel = viewModel()
            val settings by vpnViewModel.appSettings.collectAsStateWithLifecycle()

            MyApplicationTheme(
                themeColor = settings.themeColor,
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                amoledMode = settings.amoledMode,
                cornerStyle = settings.cornerStyle,
                uiStyle = settings.uiStyle
            ) {
                StarfyApp(
                    viewModel = vpnViewModel,
                    quickToggleTrigger = quickToggleRequestCounter
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeQuickToggleIntent(intent)
    }

    private fun consumeQuickToggleIntent(incomingIntent: Intent?) {
        if (incomingIntent == null) return
        val requested = incomingIntent.action == ACTION_QUICK_TOGGLE ||
            incomingIntent.getBooleanExtra(EXTRA_QUICK_TOGGLE, false)
        if (requested) {
            incomingIntent.removeExtra(EXTRA_QUICK_TOGGLE)
            incomingIntent.action = Intent.ACTION_MAIN
            quickToggleRequestCounter++
        }
    }

    companion object {
        const val ACTION_QUICK_TOGGLE = "com.example.starfy.ACTION_QUICK_TOGGLE"
        const val EXTRA_QUICK_TOGGLE = "extra_quick_toggle"
    }

    /**
     * Requests the highest native display refresh rate (90Hz / 120Hz / 144Hz) matching the
     * active physical screen resolution so OEM OS schedulers never cap Starfy at 60Hz/30Hz.
     */
    private fun enableHighRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                @Suppress("DEPRECATION")
                val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    display
                } else {
                    windowManager.defaultDisplay
                } ?: return

                val activeMode = currentDisplay.mode
                val bestMode = currentDisplay.supportedModes
                    .filter {
                        it.physicalWidth == activeMode.physicalWidth &&
                            it.physicalHeight == activeMode.physicalHeight
                    }
                    .maxByOrNull { it.refreshRate }

                if (bestMode != null && bestMode.refreshRate > activeMode.refreshRate) {
                    val params = window.attributes
                    params.preferredDisplayModeId = bestMode.modeId
                    params.preferredRefreshRate = bestMode.refreshRate
                    window.attributes = params
                } else if (bestMode != null) {
                    val params = window.attributes
                    params.preferredRefreshRate = bestMode.refreshRate
                    window.attributes = params
                }
            } catch (_: Throwable) {
                // Safe fallback on emulators or virtual displays without mode switching
            }
        }
    }
}

@Composable
fun StarfyApp(
    viewModel: VpnViewModel = viewModel(),
    quickToggleTrigger: Int = 0
) {
    val context = LocalContext.current
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    val destinations = NavDestination.entries
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { destinations.size }
    )

    val navigateTo: (NavDestination) -> Unit = remember(pagerState, coroutineScope) {
        { destination ->
            if (pagerState.currentPage != destination.ordinal) {
                coroutineScope.launch {
                    pagerState.animateScrollToPage(
                        page = destination.ordinal,
                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                    )
                }
            }
        }
    }

    val systemInDark = isSystemInDarkTheme()
    val isDarkActive = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemInDark
    }

    // Hoisted smooth LazyListStates preserve exact scroll positions across tabs and prefetch ahead
    val homeListState = rememberSmoothLazyListState()
    val serversListState = rememberSmoothLazyListState()
    val subscriptionListState = rememberSmoothLazyListState()
    val settingsListState = rememberSmoothLazyListState()

    val vpnPrepareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.toggleVpn(context)
        } else {
            Toast.makeText(context, "Требуется разрешение на создание туннеля", Toast.LENGTH_SHORT).show()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val initiateVpnToggle = remember(viewModel, context, navigateTo) {
        {
            val subConfigured = viewModel.subscriptionInfo.value.isConfigured
            val server = viewModel.selectedServer.value
            val connState = viewModel.connectionState.value
            if (!subConfigured || server == null) {
                Toast.makeText(context, context.getString(R.string.quick_toggle_add_sub_first), Toast.LENGTH_SHORT).show()
                navigateTo(NavDestination.SUBSCRIPTION)
            } else if (connState == ConnectionState.CONNECTED) {
                viewModel.toggleVpn(context)
            } else {
                val prepareIntent = VpnService.prepare(context)
                if (prepareIntent != null) {
                    vpnPrepareLauncher.launch(prepareIntent)
                } else {
                    viewModel.toggleVpn(context)
                }
            }
        }
    }

    LaunchedEffect(quickToggleTrigger) {
        if (quickToggleTrigger > 0) {
            pagerState.scrollToPage(NavDestination.HOME.ordinal)
            initiateVpnToggle()
        }
    }

    if (pagerState.currentPage != NavDestination.HOME.ordinal) {
        BackHandler {
            navigateTo(NavDestination.HOME)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        CosmicStarfieldBackground(
            enabled = settings.starfieldEnabled,
            isDark = isDarkActive,
            amoledMode = settings.amoledMode
        )

        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                StarfyTopBar(viewModel = viewModel)
            },
            bottomBar = {
                StarfyBottomBar(
                    currentDestination = destinations[pagerState.currentPage],
                    onSelectDestination = navigateTo
                )
            }
        ) { innerPadding ->
            // Pre-keep all 4 lightweight pages composed -> 0ms tab clicks + native silky swipe
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 3,
                key = { page -> destinations[page].name },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) { page ->
                when (destinations[page]) {
                    NavDestination.HOME -> {
                        HomeScreen(
                            viewModel = viewModel,
                            onNavigateToServers = { navigateTo(NavDestination.SERVERS) },
                            onNavigateToSubscription = { navigateTo(NavDestination.SUBSCRIPTION) },
                            onToggleConnection = initiateVpnToggle,
                            listState = homeListState,
                            isPageVisible = pagerState.currentPage == NavDestination.HOME.ordinal
                        )
                    }
                    NavDestination.SERVERS -> {
                        ServersScreen(
                            viewModel = viewModel,
                            listState = serversListState
                        )
                    }
                    NavDestination.SUBSCRIPTION -> {
                        SubscriptionScreen(
                            viewModel = viewModel,
                            listState = subscriptionListState
                        )
                    }
                    NavDestination.SETTINGS -> {
                        SettingsScreen(
                            viewModel = viewModel,
                            listState = settingsListState
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StarfyTopBar(viewModel: VpnViewModel) {
    val subscriptionInfo by viewModel.subscriptionInfo.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSub.collectAsStateWithLifecycle()
    val isGlass = starfyIsGlassStyle()
    val badgeShape = remember { RoundedCornerShape(12.dp) }
    val badgeBg = cosmicCardColor(0.75f)
    val topBarBg = cosmicElevatedSurfaceColor(0.92f)
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    Column {
        CenterAlignedTopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StarfyLogoBadge(size = 34.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Starfy",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    )
                }
            },
            actions = {
                AnimatedVisibility(
                    visible = subscriptionInfo.isConfigured,
                    enter = fadeIn(tween(320, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.92f, animationSpec = tween(320, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(260, easing = FastOutSlowInEasing)) +
                        scaleOut(targetScale = 0.92f, animationSpec = tween(260, easing = FastOutSlowInEasing))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "✦ ${FormatUtils.formatBytes(subscriptionInfo.remainingBytes)} ост.",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(badgeShape)
                                .background(badgeBg)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )

                        IconButton(
                            onClick = { viewModel.refreshSubscription() },
                            enabled = !isRefreshing,
                            modifier = Modifier.testTag("refresh_action_button")
                        ) {
                            if (isRefreshing) {
                                val spinTransition = rememberInfiniteTransition(label = "top_refresh_spin")
                                val spinState = spinTransition.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 360f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(1300, easing = LinearEasing)
                                    ),
                                    label = "top_refresh_deg"
                                )
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Обновление подписки",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.graphicsLayer {
                                        rotationZ = spinState.value
                                    }
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Обновить подписку",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = topBarBg
            )
        )
        if (isGlass) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = if (isLight) {
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.92f),
                                    Color.Transparent
                                )
                            } else {
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            }
                        )
                    )
            )
        }
    }
}

@Composable
private fun StarfyBottomBar(
    currentDestination: NavDestination,
    onSelectDestination: (NavDestination) -> Unit
) {
    val isGlass = starfyIsGlassStyle()
    val dockShape = remember { RoundedCornerShape(32.dp) }
    val itemPillShape = remember { RoundedCornerShape(26.dp) }
    val dockBg = cosmicElevatedSurfaceColor(0.95f)
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val isLight = bg.luminance() > 0.5f
    val outline = MaterialTheme.colorScheme.outlineVariant
    val destinations = NavDestination.entries

    val dockBorderBrush = remember(isGlass, isLight, outline, primary) {
        if (isGlass) {
            if (isLight) {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.98f),
                        Color.White.copy(alpha = 0.45f),
                        primary.copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.90f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.50f),
                        Color.White.copy(alpha = 0.10f),
                        primary.copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.28f)
                    )
                )
            }
        } else {
            Brush.verticalGradient(colors = listOf(outline.copy(alpha = 0.85f), outline.copy(alpha = 0.55f)))
        }
    }

    val glassSheenBrush = remember(isGlass, isLight, primary) {
        if (isGlass) {
            Brush.linearGradient(
                colors = if (isLight) {
                    listOf(
                        Color.White.copy(alpha = 0.58f),
                        Color.White.copy(alpha = 0.14f),
                        primary.copy(alpha = 0.05f),
                        Color.White.copy(alpha = 0.30f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.03f),
                        primary.copy(alpha = 0.06f),
                        Color.White.copy(alpha = 0.10f)
                    )
                }
            )
        } else null
    }

    val lensFillBrush = remember(isGlass, isLight, primary) {
        if (isGlass) {
            Brush.linearGradient(
                colors = if (isLight) {
                    listOf(
                        Color.White.copy(alpha = 0.88f),
                        primary.copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.62f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.26f),
                        primary.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.10f)
                    )
                }
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    primary.copy(alpha = 0.14f),
                    primary.copy(alpha = 0.14f)
                )
            )
        }
    }

    val lensBorderBrush = remember(isGlass, isLight, primary) {
        if (isGlass) {
            Brush.linearGradient(
                colors = if (isLight) {
                    listOf(
                        Color.White,
                        primary.copy(alpha = 0.38f),
                        Color.White.copy(alpha = 0.85f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.58f),
                        primary.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.22f)
                    )
                }
            )
        } else null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("bottom_nav_bar"),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .shadow(
                    elevation = if (isGlass) 18.dp else 6.dp,
                    shape = dockShape,
                    ambientColor = Color.Black.copy(alpha = if (isLight) 0.18f else 0.42f),
                    spotColor = Color.Black.copy(alpha = if (isLight) 0.18f else 0.42f)
                )
                .clip(dockShape)
                .background(dockBg, dockShape)
                .then(if (glassSheenBrush != null) Modifier.background(glassSheenBrush, dockShape) else Modifier)
                .border(if (isGlass) 1.25.dp else 1.dp, dockBorderBrush, dockShape)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val itemWidth = maxWidth / destinations.size
            val lensOffset by animateDpAsState(
                targetValue = itemWidth * currentDestination.ordinal,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                label = "nav_lens_offset"
            )

            // Gliding Liquid Glass lens / Standard active indicator
            Box(
                modifier = Modifier
                    .offset(x = lensOffset)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .then(
                        if (isGlass) {
                            Modifier.shadow(
                                elevation = if (isLight) 6.dp else 4.dp,
                                shape = itemPillShape,
                                ambientColor = primary.copy(alpha = 0.28f),
                                spotColor = primary.copy(alpha = 0.28f)
                            )
                        } else Modifier
                    )
                    .clip(itemPillShape)
                    .background(lensFillBrush, itemPillShape)
                    .then(
                        if (lensBorderBrush != null) {
                            Modifier.border(1.dp, lensBorderBrush, itemPillShape)
                        } else Modifier
                    )
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEach { destination ->
                    val isSelected = currentDestination == destination
                    val interactionSource = remember { MutableInteractionSource() }
                    val targetContentTint = if (isSelected) {
                        primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val contentTint by animateColorAsState(
                        targetValue = targetContentTint,
                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                        label = "nav_tint_${destination.name}"
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(itemPillShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(color = primary),
                                onClick = { onSelectDestination(destination) }
                            )
                            .testTag(destination.testTag)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                                contentDescription = destination.title,
                                tint = contentTint,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = destination.title,
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = contentTint
                            )
                        }
                    }
                }
            }
        }
    }
}
