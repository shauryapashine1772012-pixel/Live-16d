package com.example

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.HexaViewModel
import com.example.ui.NavTab
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.ReverbScreen
import com.example.ui.screens.SplashIntroScreen
import com.example.ui.screens.StageScreen
import com.example.ui.screens.SystemScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.Hexa16DTheme
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.StadiumViolet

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
        com.example.audio.GlobalAudioEngine.configureNativeSampleRate(applicationContext)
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

    val context = LocalContext.current

    var pendingStartIrsAfterNotif by rememberSaveable { mutableStateOf(false) }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startLiveCapture(result.resultCode, data)
        }
    }

    val recordAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val mpm = context.getSystemService<MediaProjectionManager>()
            if (mpm != null) {
                runCatching {
                    mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                }
            }
        }
    }

    val launchTrueIrsFlow: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val hasRecordAudio = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasRecordAudio) {
                val mpm = context.getSystemService<MediaProjectionManager>()
                if (mpm != null) {
                    runCatching {
                        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
                    }
                }
            } else {
                recordAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.refreshDiagnostics()
        if (pendingStartIrsAfterNotif) {
            pendingStartIrsAfterNotif = false
            launchTrueIrsFlow()
        }
    }

    val irsDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.loadCustomIrsUri(uri)
        }
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.setCustomWallpaperUri(uri)
        }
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

    val toggleEngineAndIrs: () -> Unit = {
        if (state.params.engineEnabled) {
            // Stop BOTH Engine and True IRS together in one clean tap
            pendingStartIrsAfterNotif = false
            viewModel.setEngineEnabled(false)
        } else {
            // Start Live 16D Engine AND chain True IRS permission prompts sequentially (never dropped!)
            val needNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !state.diagnostics.postNotificationsGranted
            val canCapture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !state.isCaptureActive

            viewModel.setEngineEnabled(
                enabled = true,
                toastText = if (canCapture) {
                    "Live 16D ON — allow audio prompt for True IRS"
                } else {
                    "Live 16D Engine activated for all apps"
                },
            )

            if (needNotif) {
                pendingStartIrsAfterNotif = canCapture
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else if (canCapture) {
                launchTrueIrsFlow()
            }
        }
    }

    val toggleLiveCapture: () -> Unit = {
        if (state.isCaptureActive) {
            viewModel.stopLiveCapture()
        } else {
            if (!state.params.engineEnabled) {
                viewModel.setEngineEnabled(true, toastText = "Live 16D + True IRS starting...")
            }
            launchTrueIrsFlow()
        }
    }

    val pickCustomIrs: () -> Unit = {
        irsDocumentLauncher.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*"))
    }

    val pickCustomWallpaper: () -> Unit = {
        wallpaperPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidGlassBackdrop(
            customWallpaperPath = state.customWallpaperPath,
            wallpaperDim = state.wallpaperDim,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 680.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(bottom = if (useNavRail) 0.dp else 84.dp),
                        )
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                        ) {
                            if (useNavRail) {
                                NavigationRail(
                                    containerColor = LocalLiquidGlass.current.dockBackground,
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
                                                indicatorColor = ElectricCyan.copy(alpha = 0.22f),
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
                                onToggleEngine = toggleEngineAndIrs,
                                onToggleLiveCapture = toggleLiveCapture,
                                onToggleAudition = viewModel::toggleAuditionSynth,
                                onPickWallpaper = pickCustomWallpaper,
                                onSelectSpace = viewModel::selectAcousticSpace,
                                onSelectOrbitMode = { mode ->
                                    viewModel.updateParams { it.copy(orbitMode = mode, orbitEnabled = true) }
                                },
                                onToggleOrbit = { enabled ->
                                    viewModel.updateParams { it.copy(orbitEnabled = enabled) }
                                },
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
                                onSelectSpace = viewModel::selectAcousticSpace,
                                onImportCustomIrs = pickCustomIrs,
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
                                onPickWallpaper = pickCustomWallpaper,
                                onResetWallpaper = viewModel::resetCustomWallpaper,
                                onWallpaperDimChange = viewModel::setWallpaperDim,
                            )
                        }
                    }
                }
            }

            if (!useNavRail) {
                LiquidGlassBottomDock(
                    selectedTab = state.selectedTab,
                    onSelectTab = viewModel::selectTab,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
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
            SplashIntroScreen(
                onFinished = { showSplash = false },
                customWallpaperPath = state.customWallpaperPath,
                wallpaperDim = state.wallpaperDim,
            )
        }
    }
}

@Composable
private fun LiquidGlassBottomDock(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        cornerRadius = 32.dp,
        accentBorder = null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LocalLiquidGlass.current.dockBackground.copy(alpha = 0.56f))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NAV_DESTINATIONS.forEach { dest ->
                val selected = selectedTab == dest.tab
                val label = stringResource(dest.labelRes)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            if (selected) {
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.24f),
                                        ElectricCyan.copy(alpha = 0.20f),
                                    )
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true, color = ElectricCyan),
                            onClick = { onSelectTab(dest.tab) },
                        )
                        .testTag(dest.testTag),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(26.dp),
                            color = Color.Transparent,
                            border = BorderStroke(
                                1.dp,
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.58f),
                                        ElectricCyan.copy(alpha = 0.52f),
                                        StadiumViolet.copy(alpha = 0.28f),
                                    )
                                ),
                            ),
                        ) {}
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                            contentDescription = label,
                            tint = if (selected) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
