package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.LauncherConfig
import com.example.core.LauncherStrings
import com.example.ui.screens.FileRepairDialog
import com.example.ui.screens.GameFilesInfoDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MiamiWorldScreen
import com.example.ui.screens.NewsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.UpdateCompleteScreen
import com.example.ui.screens.UpdateDetectedModal
import com.example.ui.screens.UpdateDownloadingScreen
import com.example.ui.screens.VersionHistoryDialog
import com.example.ui.theme.HorizonLauncherTheme
import com.example.ui.viewmodel.LauncherDestination
import com.example.ui.viewmodel.LauncherViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )
        setContent {
            HorizonLauncherTheme {
                HorizonLauncherApp()
            }
        }
    }
}

@Composable
fun HorizonLauncherApp(
    viewModel: LauncherViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = remember(state.preferences.language) {
        LauncherStrings.forLanguage(state.preferences.language)
    }
    val layoutDirection = if (state.preferences.language.isRtl) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.toastMessage) {
        if (state.toastMessage == "cache_cleared") {
            snackbarHostState.showSnackbar(strings.cacheCleared)
            viewModel.clearToast()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        BackHandler(enabled = state.destination != LauncherDestination.HOME && state.destination != LauncherDestination.SPLASH) {
            viewModel.handleBack()
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.destination,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "screen_transition",
            ) { destination ->
                when (destination) {
                    LauncherDestination.SPLASH -> SplashScreen(
                        state = state,
                        strings = strings,
                    )

                    LauncherDestination.HOME -> HomeScreen(
                        state = state,
                        strings = strings,
                        onPlayClick = { viewModel.onPlayClicked() },
                        onPlayerBadgeClick = { viewModel.navigateTo(LauncherDestination.SETTINGS) },
                        onDiscordClick = { viewModel.openDiscord() },
                        onWebsiteClick = { viewModel.openWebsite() },
                        onNewsClick = { viewModel.navigateTo(LauncherDestination.NEWS) },
                        onRepairClick = { viewModel.openRepairDialogAndScan() },
                        onSettingsClick = { viewModel.navigateTo(LauncherDestination.SETTINGS) },
                        onRefreshStatus = { viewModel.refreshServerStatusNow() },
                        onUpdateBadgeClick = { viewModel.openUpdateDialogIfAvailable() },
                    )

                    LauncherDestination.GAME_WORLD -> MiamiWorldScreen(
                        state = state,
                        catalog = state.gameCatalog,
                        strings = strings,
                        onBack = { viewModel.navigateTo(LauncherDestination.HOME) },
                    )

                    LauncherDestination.UPDATE_DOWNLOADING -> UpdateDownloadingScreen(
                        state = state,
                        strings = strings,
                        onPauseClick = { viewModel.pauseDownload() },
                        onResumeClick = { viewModel.resumeDownload() },
                        onCancelClick = { viewModel.cancelDownload() },
                        onBack = { viewModel.handleBack() },
                    )

                    LauncherDestination.UPDATE_COMPLETE -> UpdateCompleteScreen(
                        state = state,
                        strings = strings,
                        onInstallNow = { viewModel.triggerInstallNow() },
                        onManualInstall = { viewModel.openManualInstallLink() },
                        onOpenPermissionSettings = { viewModel.openInstallPermissionSettings() },
                        onBackHome = { viewModel.navigateTo(LauncherDestination.HOME) },
                    )

                    LauncherDestination.NEWS -> NewsScreen(
                        state = state,
                        strings = strings,
                        onSelectCategory = { viewModel.selectNewsCategory(it) },
                        onRefresh = { viewModel.refreshNews() },
                        onBack = { viewModel.navigateTo(LauncherDestination.HOME) },
                    )

                    LauncherDestination.SETTINGS -> SettingsScreen(
                        state = state,
                        strings = strings,
                        onSetLanguage = { viewModel.setLanguage(it) },
                        onSavePlayerName = { viewModel.savePlayerName(it) },
                        onSetAutoUpdate = { viewModel.setAutoUpdate(it) },
                        onSaveServerAddress = { host, port -> viewModel.saveServerAddress(host, port) },
                        onCheckAndRepair = { viewModel.openRepairDialogAndScan() },
                        onClearCache = { viewModel.clearCache() },
                        onOpenVersionHistory = { viewModel.openVersionHistoryDialog() },
                        onOpenSampCheck = { viewModel.openGameFilesDialog() },
                        onOpenSupport = { viewModel.openSupport() },
                        onOpenDiscord = { viewModel.openDiscord() },
                        onBack = { viewModel.navigateTo(LauncherDestination.HOME) },
                    )
                }
            }

            // Glassmorphic Modals
            if (state.showUpdateDialog && state.pendingManifest != null) {
                val manifest = state.pendingManifest!!
                val deltaBytes = state.pendingDeltaFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                UpdateDetectedModal(
                    manifest = manifest,
                    deltaBytes = deltaBytes,
                    strings = strings,
                    onUpdateClick = { viewModel.startUpdateDownload() },
                    onManualInstallClick = { viewModel.openManualInstallLink() },
                    onDismiss = { viewModel.dismissUpdateDialog() },
                )
            }

            if (state.showRepairDialog) {
                FileRepairDialog(
                    isScanning = state.isScanningFiles,
                    report = state.scanReport,
                    strings = strings,
                    onRepairClick = { viewModel.startUpdateDownload(state.scanReport?.filesNeedingDownload) },
                    onDismiss = { viewModel.dismissRepairDialog() },
                )
            }

            if (state.showVersionHistoryDialog) {
                VersionHistoryDialog(
                    versions = state.versionHistory,
                    strings = strings,
                    onDismiss = { viewModel.dismissVersionHistoryDialog() },
                )
            }

            if (state.showGameFilesDialog) {
                GameFilesInfoDialog(
                    catalog = state.gameCatalog,
                    serverHost = state.branding?.serverHost ?: state.preferences.serverHost,
                    serverPort = state.branding?.serverPort ?: state.preferences.serverPort,
                    isServerOnline = state.serverStatus.online,
                    strings = strings,
                    onEnterWorld = { viewModel.onPlayClicked() },
                    onDismiss = { viewModel.dismissGameFilesDialog() },
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp),
            )
        }
    }
}
