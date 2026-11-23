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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
                cornerStyle = settings.cornerStyle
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
    var currentDestination by remember { mutableStateOf(NavDestination.HOME) }
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()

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

    val initiateVpnToggle = remember(viewModel, context) {
        {
            val subConfigured = viewModel.subscriptionInfo.value.isConfigured
            val server = viewModel.selectedServer.value
            val connState = viewModel.connectionState.value
            if (!subConfigured || server == null) {
                Toast.makeText(context, context.getString(R.string.quick_toggle_add_sub_first), Toast.LENGTH_SHORT).show()
                currentDestination = NavDestination.SUBSCRIPTION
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
            currentDestination = NavDestination.HOME
            initiateVpnToggle()
        }
    }

    if (currentDestination != NavDestination.HOME) {
        BackHandler {
            currentDestination = NavDestination.HOME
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
                    currentDestination = currentDestination,
                    onSelectDestination = { currentDestination = it }
                )
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = currentDestination,
                transitionSpec = {
                    val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    (slideInHorizontally(
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> (fullWidth * 0.04f * direction).toInt() }
                    ) + fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> (-fullWidth * 0.04f * direction).toInt() }
                            ) + fadeOut(animationSpec = tween(durationMillis = 150))
                        )
                        .using(SizeTransform(clip = false))
                },
                label = "starfy_tab_transition",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) { destination ->
                when (destination) {
                    NavDestination.HOME -> {
                        HomeScreen(
                            viewModel = viewModel,
                            onNavigateToServers = { currentDestination = NavDestination.SERVERS },
                            onNavigateToSubscription = { currentDestination = NavDestination.SUBSCRIPTION },
                            onToggleConnection = initiateVpnToggle,
                            listState = homeListState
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
    val badgeShape = remember { RoundedCornerShape(12.dp) }
    val badgeBg = cosmicCardColor(0.75f)
    val topBarBg = cosmicElevatedSurfaceColor(0.92f)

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
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(140))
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
                                    animation = tween(850, easing = LinearEasing)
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
}

@Composable
private fun StarfyBottomBar(
    currentDestination: NavDestination,
    onSelectDestination: (NavDestination) -> Unit
) {
    val navBg = cosmicElevatedSurfaceColor(0.95f)
    NavigationBar(
        containerColor = navBg,
        tonalElevation = 0.dp,
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("bottom_nav_bar")
    ) {
        NavDestination.entries.forEach { destination ->
            val isSelected = currentDestination == destination
            val iconScaleState = animateFloatAsState(
                targetValue = if (isSelected) 1.12f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "nav_icon_scale_${destination.name}"
            )
            NavigationBarItem(
                selected = isSelected,
                onClick = { onSelectDestination(destination) },
                icon = {
                    Icon(
                        imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                        contentDescription = destination.title,
                        modifier = Modifier.graphicsLayer {
                            val s = iconScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                    )
                },
                label = {
                    Text(
                        text = destination.title,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag(destination.testTag)
            )
        }
    }
}
