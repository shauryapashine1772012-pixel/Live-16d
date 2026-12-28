package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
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
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Palette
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.HexaViewModel
import com.example.ui.NavTab
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SplashIntroScreen
import com.example.ui.screens.ThemeScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.Hexa16DTheme
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.StadiumViolet
import kotlinx.coroutines.launch

private data class NavDestination(
    val tab: NavTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val NAV_DESTINATIONS = listOf(
    NavDestination(
        tab = NavTab.HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Headphones,
        unselectedIcon = Icons.Outlined.Headphones,
        testTag = "nav_tab_home",
    ),
    NavDestination(
        tab = NavTab.THEME,
        labelRes = R.string.nav_appearance,
        selectedIcon = Icons.Rounded.Palette,
        unselectedIcon = Icons.Outlined.Palette,
        testTag = "nav_tab_theme",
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
                CleanLiquidApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun CleanLiquidApp(viewModel: HexaViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.setCustomWallpaperUri(uri)
        }
    }

    val songPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.onSongPicked(uri)
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startLiveCapture(result.resultCode, data)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Capture permission canceled.")
            }
        }
    }

    val launchProjectionConsent: () -> Unit = {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    val capturePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            launchProjectionConsent()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Audio permission needed for Live App Capture. Try My Song for zero-permission 16D.")
            }
        }
    }

    val requestStartLiveCapture: () -> Unit = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            scope.launch {
                snackbarHostState.showSnackbar("Live App Capture needs Android 10+. Use My Song for pure 16D.")
            }
        } else {
            val needed = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.RECORD_AUDIO)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (needed.isEmpty()) {
                launchProjectionConsent()
            } else {
                capturePermissionsLauncher.launch(needed.toTypedArray())
            }
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    BackHandler(enabled = !showSplash && state.selectedTab != NavTab.HOME) {
        viewModel.selectTab(NavTab.HOME)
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
                                        NavTab.HOME -> HomeScreen(
                                            state = state,
                                            onSelectSource = viewModel::selectSourceMode,
                                            onToggleMaster16D = viewModel::toggleMaster16D,
                                            onSelectPattern = viewModel::selectPattern,
                                            onPickSong = { songPickerLauncher.launch(arrayOf("audio/*")) },
                                            onToggleSongPlay = viewModel::toggleSongPlayPause,
                                            onSeekSong = viewModel::seekSongTo,
                                            onToggleSongLoop = viewModel::toggleSongLoop,
                                            onToggleTestAudio = viewModel::toggleTestAudio,
                                            onStartLiveCapture = requestStartLiveCapture,
                                            onToggleCapturePause = viewModel::toggleCapturePause,
                                            onStopLiveCapture = viewModel::stopLiveCapture,
                                            onSpeedChange = viewModel::updateSpeedHz,
                                            onDepthChange = viewModel::updateDepth,
                                            onHeadShadowChange = viewModel::updateHeadShadow,
                                            onExternalizationChange = viewModel::updateExternalization,
                                            onElevationChange = viewModel::updateElevationRange,
                                            onBassWarmthChange = viewModel::updateBassWarmth,
                                            onStereoWidthChange = viewModel::updateStereoWidth,
                                            onToggleReverb = viewModel::toggleReverb,
                                            onSelectReverbPreset = viewModel::selectReverbPreset,
                                            onReverbMixChange = viewModel::updateReverbMix,
                                            onReverbSizeChange = viewModel::updateReverbSize,
                                            onReverbToneChange = viewModel::updateReverbTone,
                                            onReverbPreDelayChange = viewModel::updateReverbPreDelay,
                                            onReverbWidthChange = viewModel::updateReverbWidth,
                                            onReverbLowCutChange = viewModel::updateReverbLowCut,
                                            onReverbDiffusionChange = viewModel::updateReverbDiffusion,
                                            onReverbModulationChange = viewModel::updateReverbModulation,
                                            onToggleLossless = viewModel::toggleLossless,
                                            onLosslessClarityChange = viewModel::updateLosslessClarity,
                                            onLosslessAirChange = viewModel::updateLosslessAir,
                                            onLosslessBassChange = viewModel::updateLosslessBass,
                                            onLosslessWidthChange = viewModel::updateLosslessWidth,
                                            onResetDefaults = viewModel::resetAudioDefaults,
                                        )
                                        NavTab.THEME -> ThemeScreen(
                                            state = state,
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
                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(420)),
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
            .widthIn(max = 360.dp),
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
