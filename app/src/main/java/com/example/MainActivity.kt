package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.NavTab
import com.example.ui.HexaViewModel
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SplashIntroScreen
import com.example.ui.screens.ThemeScreen
import com.example.ui.theme.CyanPearl
import com.example.ui.theme.GlassDockBg
import com.example.ui.theme.Live16DTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Live16DTheme {
                Live16DRootApp()
            }
        }
    }
}

@Composable
private fun Live16DRootApp(vm: HexaViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showSplash by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshAdbDiagnostics()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            vm.startCaptureWithResult(result.resultCode, data)
        }
    }

    val requestCaptureConsent: () -> Unit = {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (mpm != null) {
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val audioGranted = results[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        vm.refreshAdbDiagnostics()
        if (audioGranted) {
            requestCaptureConsent()
        }
    }

    val audioOnlyPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        vm.refreshAdbDiagnostics()
    }

    val songPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            vm.onSongPicked(uri)
        }
    }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            vm.setWallpaperUri(uri.toString())
        }
    }

    val startLiveCaptureFlow: () -> Unit = {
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
            requestCaptureConsent()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    Crossfade(targetState = showSplash, label = "splash_transition") { splash ->
        if (splash) {
            SplashIntroScreen(
                customWallpaperUri = state.customWallpaperUri,
                wallpaperDim = state.wallpaperDim,
                onFinished = { showSplash = false }
            )
        } else {
            LiquidGlassBackdrop(
                customWallpaperUri = state.customWallpaperUri,
                wallpaperDim = state.wallpaperDim
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    Crossfade(targetState = state.activeTab, label = "tab_transition") { tab ->
                        when (tab) {
                            NavTab.HOME -> HomeScreen(
                                state = state,
                                onSelectSource = vm::selectSource,
                                onRefreshAdb = vm::refreshAdbDiagnostics,
                                onRequestAudioPermission = {
                                    audioOnlyPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                onToggleMaster16D = vm::toggleMaster16D,
                                onSelectPattern = vm::selectPattern,
                                onPickSong = { songPickerLauncher.launch(arrayOf("audio/*")) },
                                onToggleSongPlay = vm::toggleSongPlayPause,
                                onSeekSong = vm::seekSong,
                                onToggleSongLoop = vm::toggleSongLoop,
                                onToggleTestAudio = vm::toggleTestAudio,
                                onStartLiveCapture = startLiveCaptureFlow,
                                onToggleCapturePause = vm::toggleCapturePause,
                                onStopLiveCapture = vm::stopAllAudio,
                                onUpdateParam = vm::updateBinauralParam,
                                onToggleReverb = vm::toggleReverb,
                                onSelectReverbPreset = vm::selectReverbPreset,
                                onUpdateReverb = vm::updateReverb,
                                onToggleLossless = vm::toggleLossless,
                                onUpdateLossless = vm::updateLossless,
                                onResetDefaults = vm::resetDefaults
                            )

                            NavTab.THEME -> ThemeScreen(
                                customWallpaperUri = state.customWallpaperUri,
                                wallpaperDim = state.wallpaperDim,
                                onPickWallpaper = {
                                    wallpaperPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onSelectPresetWallpaper = vm::setWallpaperUri,
                                onResetWallpaper = vm::resetWallpaper,
                                onWallpaperDimChange = vm::setWallpaperDim,
                                onBack = { vm.selectTab(NavTab.HOME) }
                            )
                        }
                    }

                    // Floating Velvet Glass Bottom Navigation Dock
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 36.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(30.dp))
                                .background(GlassDockBg)
                                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(30.dp))
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DockTabButton(
                                label = NavTab.HOME.label,
                                icon = Icons.Rounded.Headphones,
                                selected = state.activeTab == NavTab.HOME,
                                onClick = { vm.selectTab(NavTab.HOME) },
                                testTag = "nav_tab_16d"
                            )
                            DockTabButton(
                                label = NavTab.THEME.label,
                                icon = Icons.Rounded.Palette,
                                selected = state.activeTab == NavTab.THEME,
                                onClick = { vm.selectTab(NavTab.THEME) },
                                testTag = "nav_tab_theme"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = if (selected) CyanPearl.copy(alpha = 0.22f) else Color.Transparent,
        border = BorderStroke(
            1.dp,
            if (selected) CyanPearl.copy(alpha = 0.6f) else Color.Transparent
        ),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) CyanPearl else TextSecondary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) TextPrimary else TextSecondary
            )
        }
    }
}
