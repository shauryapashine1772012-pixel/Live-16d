package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.HexaViewModel
import com.example.ui.NavTab
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.ReverbScreen
import com.example.ui.screens.SplashIntroScreen
import com.example.ui.screens.StageScreen
import com.example.ui.screens.SystemScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.Hexa16DTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SlateSurfaceLow
import com.example.ui.theme.StadiumViolet
import com.example.ui.theme.WarmAmber

private data class NavDestination(
    val tab: NavTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(
        tab = NavTab.STAGE,
        labelRes = R.string.nav_stage,
        selectedIcon = Icons.Rounded.Radar,
        unselectedIcon = Icons.Outlined.Radar,
        testTag = "nav_tab_stage",
    ),
    NavDestination(
        tab = NavTab.REVERB,
        labelRes = R.string.nav_reverb,
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_reverb",
    ),
    NavDestination(
        tab = NavTab.PRESETS,
        labelRes = R.string.nav_presets,
        selectedIcon = Icons.Rounded.LibraryMusic,
        unselectedIcon = Icons.Outlined.LibraryMusic,
        testTag = "nav_tab_presets",
    ),
    NavDestination(
        tab = NavTab.SYSTEM,
        labelRes = R.string.nav_system,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_system",
    ),
)

class MainActivity : ComponentActivity() {

    private val viewModel: HexaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            Hexa16DTheme {
                Hexa16DApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnostics()
    }
}

@Composable
fun Hexa16DApp(viewModel: HexaViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.refreshDiagnostics()
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    // Back gesture from secondary tabs returns to Stage
    BackHandler(enabled = !showSplash && state.selectedTab != NavTab.STAGE) {
        viewModel.selectTab(NavTab.STAGE)
    }

    val requestNotifAndToggleEngine: () -> Unit = {
        if (!state.params.engineEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !state.diagnostics.postNotificationsGranted
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        viewModel.toggleGlobalEngine()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(ElectricCyan.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.12f, size.height * 0.08f),
                            radius = size.width * 0.85f,
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.08f),
                        radius = size.width * 0.85f,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(StadiumViolet.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.92f, size.height * 0.38f),
                            radius = size.width * 0.90f,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.38f),
                        radius = size.width * 0.90f,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(WarmAmber.copy(alpha = 0.07f), Color.Transparent),
                            center = Offset(size.width * 0.15f, size.height * 0.86f),
                            radius = size.width * 0.72f,
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.86f),
                        radius = size.width * 0.72f,
                    )
                },
        ) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = state.selectedTab == dest.tab
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding(),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.safeDrawing),
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        NAV_DESTINATIONS.forEach { dest ->
                            val selected = state.selectedTab == dest.tab
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Crossfade(
                        targetState = state.selectedTab,
                        animationSpec = tween(durationMillis = 180),
                        label = "tab_crossfade",
                    ) { tab ->
                        when (tab) {
                            NavTab.STAGE -> StageScreen(
                                state = state,
                                onToggleEngine = requestNotifAndToggleEngine,
                                onToggleAudition = viewModel::toggleAuditionSynth,
                                onSelectSpace = viewModel::selectAcousticSpace,
                                onSelectOrbitMode = { mode ->
                                    viewModel.updateParams { it.copy(orbitMode = mode, orbitEnabled = true) }
                                },
                                onToggleOrbit = { enabled ->
                                    viewModel.updateParams { it.copy(orbitEnabled = enabled) }
                                },
                                onManualAngleChange = viewModel::setManualOrbitAngle,
                                onOrbitSpeedChange = { v ->
                                    viewModel.updateParams { it.copy(orbitSpeedHz = v) }
                                },
                                onOrbitDepthChange = { v ->
                                    viewModel.updateParams { it.copy(orbitDepth = v) }
                                },
                                onSpatialWidthChange = { v ->
                                    viewModel.updateParams { it.copy(spatialWidth = v) }
                                },
                                onBassBoostChange = { v ->
                                    viewModel.updateParams { it.copy(bassBoost = v) }
                                },
                                onOpenReverb = { viewModel.selectTab(NavTab.REVERB) },
                            )

                            NavTab.REVERB -> ReverbScreen(
                                state = state,
                                onSelectFocus = viewModel::selectReverbFocus,
                                onToggleAudition = viewModel::toggleAuditionSynth,
                                onUpdateParams = viewModel::updateParams,
                                onResetRoom = viewModel::resetRoomDefaults,
                                onResetStadium = viewModel::resetStadiumDefaults,
                                onResetEcho = viewModel::resetEchoDefaults,
                            )

                            NavTab.PRESETS -> PresetsScreen(
                                state = state,
                                onApplyPreset = viewModel::applyPreset,
                                onSaveCustomPreset = viewModel::saveCustomPreset,
                                onDeleteCustomPreset = viewModel::deleteCustomPreset,
                            )

                            NavTab.SYSTEM -> SystemScreen(
                                state = state,
                                onRefreshDiagnostics = viewModel::refreshDiagnostics,
                                onCopyAdbCommand = viewModel::copyAdbCommand,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onOpenBatterySettings = viewModel::openBatteryOptimizationSettings,
                                onOpenAppSettings = viewModel::openAppDetailsSettings,
                                onToggleAutoStartBoot = viewModel::setAutoStartOnBoot,
                                onToggleKeepAlive = viewModel::setKeepAliveEnabled,
                                onStopService = viewModel::stopForegroundService,
                            )
                        }
                    }
                }
            }
        }
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(520)),
        ) {
            SplashIntroScreen(onFinished = { showSplash = false })
        }
    }
}
