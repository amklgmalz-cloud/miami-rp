package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.LauncherConfig
import com.example.core.LauncherStrings
import com.example.ui.components.AnimatedAmberProgressBar
import com.example.ui.components.GlassCard
import com.example.ui.components.LauncherBackdrop
import com.example.ui.components.ServerBrandLogo
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.StatusWarningAmber
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LauncherUiState

@Composable
fun SplashScreen(
    state: LauncherUiState,
    strings: LauncherStrings,
) {
    val serverName = state.branding?.serverName ?: LauncherConfig.DEFAULT_SERVER_NAME
    val stepLabel = when (state.splashStepIndex) {
        0 -> strings.splashCheckingNetwork
        1 -> strings.splashCheckingVersion
        2 -> strings.splashCheckingFiles
        3 -> strings.splashCheckingUpdates
        else -> strings.splashQueryingServer
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LauncherBackdrop(
            fallbackRes = R.drawable.img_bg_street,
            remoteUrl = state.branding?.splashBgUrl,
            dimAlpha = 0.24f,
            showParticles = true,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            ServerBrandLogo(
                serverName = serverName,
                logoUrl = state.branding?.logoUrl,
            )

            GlassCard(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 18.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = BrandOrangeMid,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stepLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    AnimatedAmberProgressBar(
                        progress = state.splashProgress,
                        height = 7.dp,
                    )

                    AnimatedVisibility(visible = state.splashErrorNotice != null, enter = fadeIn()) {
                        Row(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(StatusWarningAmber),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.splashOfflineNotice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}
