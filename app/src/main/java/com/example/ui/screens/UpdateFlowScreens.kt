package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.LauncherConfig
import com.example.core.LauncherStrings
import com.example.core.FormatUtils
import com.example.ui.components.AnimatedAmberProgressBar
import com.example.ui.components.DarkGlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LauncherBackdrop
import com.example.ui.components.OrangeGradientButton
import com.example.ui.components.ServerBrandLogo
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.LauncherGlassFill
import com.example.ui.theme.StatusOfflineRed
import com.example.ui.theme.StatusWarningAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UrgentCrimsonBorder
import com.example.ui.theme.UrgentCrimsonFill
import com.example.ui.viewmodel.LauncherUiState
import com.example.updater.DownloadPhase

@Composable
fun UpdateDownloadingScreen(
    state: LauncherUiState,
    strings: LauncherStrings,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onCancelClick: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val progress = state.downloadProgress
    val serverName = state.branding?.serverName ?: LauncherConfig.DEFAULT_SERVER_NAME
    val downloadedText = FormatUtils.formatByteSize(progress.downloadedBytes)
    val totalText = FormatUtils.formatByteSize(progress.totalBytes)
    val speedText = FormatUtils.formatSpeed(progress.speedBytesPerSec)
    val remainingBytes = (progress.totalBytes - progress.downloadedBytes).coerceAtLeast(0L)
    val etaText = FormatUtils.formatEta(remainingBytes, progress.speedBytesPerSec, strings.isArabic)
    val isPaused = progress.phase == DownloadPhase.PAUSED
    val isFailed = progress.phase == DownloadPhase.FAILED || progress.phase == DownloadPhase.ROLLED_BACK

    Box(modifier = Modifier.fillMaxSize()) {
        LauncherBackdrop(
            fallbackRes = R.drawable.img_bg_street,
            remoteUrl = state.branding?.splashBgUrl,
            dimAlpha = 0.42f,
            showParticles = false,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Active status pill at top matching reference screenshot
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(LauncherGlassFill)
                    .border(1.dp, UrgentCrimsonBorder, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                Text(
                    text = if (isPaused) strings.pause else strings.downloadRunningHint,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            ServerBrandLogo(
                serverName = serverName,
                logoUrl = state.branding?.logoUrl,
                compact = true,
            )

            Spacer(modifier = Modifier.height(22.dp))

            GlassCard(
                modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth(),
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.launcherUpdateTag,
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusOfflineRed,
                            )
                            Text(
                                text = when (progress.phase) {
                                    DownloadPhase.VERIFYING -> strings.verifyingSha256
                                    DownloadPhase.ROLLED_BACK -> strings.rollbackNotice
                                    else -> strings.downloadingTitle
                                },
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                maxLines = 2,
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = "${progress.percent}%",
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 36.sp,
                            color = TextPrimary,
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    AnimatedAmberProgressBar(
                        progress = progress.percent / 100f,
                        height = 10.dp,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "$downloadedText / $totalText",
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = TextPrimary,
                        )
                        Text(
                            text = speedText,
                            fontFamily = ChakraPetchFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = TextSecondary,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (progress.currentFile.isNotBlank()) {
                            Text(
                                text = strings.currentFileLabel(progress.currentFile),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = strings.remainingFilesLabel(progress.remainingFiles),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                        )
                    }

                    if (!isPaused && !isFailed && progress.speedBytesPerSec > 0L) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.etaLabel(etaText),
                            style = MaterialTheme.typography.bodyMedium,
                            color = BrandOrangeMid,
                        )
                    }

                    AnimatedVisibility(visible = isFailed) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(UrgentCrimsonFill)
                                .border(1.dp, UrgentCrimsonBorder, RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = StatusOfflineRed,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = progress.errorMessage ?: strings.rollbackNotice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (isPaused || isFailed) {
                            OrangeGradientButton(
                                text = if (isFailed) strings.retry else strings.resume,
                                onClick = onResumeClick,
                                leadingIcon = Icons.Rounded.PlayArrow,
                                height = 50.dp,
                                modifier = Modifier.weight(1f),
                                testTag = "resume_download_button",
                            )
                        } else {
                            DarkGlassButton(
                                text = strings.pause,
                                onClick = onPauseClick,
                                leadingIcon = Icons.Rounded.Pause,
                                height = 50.dp,
                                modifier = Modifier.weight(1f),
                                testTag = "pause_download_button",
                            )
                        }
                        DarkGlassButton(
                            text = strings.cancel,
                            onClick = onCancelClick,
                            leadingIcon = Icons.Rounded.Close,
                            height = 50.dp,
                            modifier = Modifier.weight(0.75f),
                            testTag = "cancel_download_button",
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateCompleteScreen(
    state: LauncherUiState,
    strings: LauncherStrings,
    onInstallNow: () -> Unit,
    onManualInstall: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onBackHome: () -> Unit,
) {
    BackHandler { onBackHome() }

    val serverName = state.branding?.serverName ?: LauncherConfig.DEFAULT_SERVER_NAME

    Box(modifier = Modifier.fillMaxSize()) {
        LauncherBackdrop(
            fallbackRes = R.drawable.img_bg_street,
            remoteUrl = state.branding?.splashBgUrl,
            dimAlpha = 0.42f,
            showParticles = false,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            ServerBrandLogo(
                serverName = serverName,
                logoUrl = state.branding?.logoUrl,
                compact = true,
            )

            Spacer(modifier = Modifier.height(22.dp))

            GlassCard(
                modifier = Modifier.widthIn(max = 580.dp).fillMaxWidth(),
                cornerRadius = 26.dp,
                contentPadding = PaddingValues(horizontal = 26.dp, vertical = 26.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val hasApk = state.downloadedApkFile != null && state.downloadedApkFile.exists()

                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background((if (hasApk) AccentEmerald else StatusWarningAmber).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (hasApk) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (hasApk) AccentEmerald else StatusWarningAmber,
                            modifier = Modifier.size(32.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (hasApk) strings.downloadCompleteTitle else strings.dataOnlyCompleteTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = if (hasApk) strings.downloadCompleteDesc else strings.dataOnlyCompleteDesc,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )

                    if (state.installMessage != null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        val isPerm = state.installMessage == "permission"
                        val isErr = state.installMessage.startsWith("error:")
                        val bannerColor = when {
                            isPerm -> StatusWarningAmber
                            isErr -> StatusOfflineRed
                            else -> AccentEmerald
                        }
                        val bannerText = when {
                            isPerm -> strings.installPermissionDesc
                            state.installMessage == "opened" -> strings.installStarted
                            state.installMessage == "data_ok" -> strings.filesInstalledOk
                            else -> strings.installFailed
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(bannerColor.copy(alpha = 0.14f))
                                .border(1.dp, bannerColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isPerm) Icons.Rounded.Security else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = bannerColor,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = bannerText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                )
                            }
                            if (isPerm) {
                                Spacer(modifier = Modifier.height(10.dp))
                                DarkGlassButton(
                                    text = strings.openSettingsPermission,
                                    onClick = onOpenPermissionSettings,
                                    height = 48.dp,
                                    testTag = "open_install_permission_button",
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (hasApk) {
                            OrangeGradientButton(
                                text = strings.installNow,
                                onClick = onInstallNow,
                                leadingIcon = Icons.Rounded.InstallMobile,
                                height = 56.dp,
                                modifier = Modifier.weight(1f),
                                testTag = "install_now_button",
                            )
                            DarkGlassButton(
                                text = strings.manualInstall,
                                onClick = onManualInstall,
                                height = 56.dp,
                                modifier = Modifier.weight(1f),
                                testTag = "manual_install_button",
                            )
                        } else {
                            OrangeGradientButton(
                                text = strings.manualInstall,
                                onClick = onManualInstall,
                                leadingIcon = Icons.Rounded.InstallMobile,
                                height = 56.dp,
                                modifier = Modifier.weight(1f),
                                testTag = "manual_install_button",
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    DarkGlassButton(
                        text = strings.backToHome,
                        onClick = onBackHome,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "back_home_after_complete",
                    )
                }
            }
        }
    }
}
