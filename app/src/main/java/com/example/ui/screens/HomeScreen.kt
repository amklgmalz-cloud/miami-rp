package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.LauncherConfig
import com.example.core.LauncherStrings
import com.example.ui.components.CircleGlassIconButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LauncherBackdrop
import com.example.ui.components.OrangeGradientButton
import com.example.ui.components.ServerBrandLogo
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentEmeraldBorder
import com.example.ui.theme.AccentEmeraldPill
import com.example.ui.theme.AccentLime
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.LauncherGlassBorder
import com.example.ui.theme.LauncherGlassFill
import com.example.ui.theme.StatusOfflineRed
import com.example.ui.theme.StatusWarningAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.FilesStatus
import com.example.ui.viewmodel.LauncherUiState

@Composable
fun HomeScreen(
    state: LauncherUiState,
    strings: LauncherStrings,
    onPlayClick: () -> Unit,
    onPlayerBadgeClick: () -> Unit,
    onDiscordClick: () -> Unit,
    onWebsiteClick: () -> Unit,
    onNewsClick: () -> Unit,
    onRepairClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onRefreshStatus: () -> Unit,
    onUpdateBadgeClick: () -> Unit,
) {
    val serverName = state.branding?.serverName ?: state.serverStatus.serverName.ifBlank { LauncherConfig.DEFAULT_SERVER_NAME }
    val isOnline = state.serverStatus.online

    Box(modifier = Modifier.fillMaxSize()) {
        LauncherBackdrop(
            fallbackRes = R.drawable.img_bg_skyline,
            remoteUrl = state.branding?.homeBgUrl,
            dimAlpha = 0.16f,
            showParticles = true,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            val isLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // TOP BAR: Player pill | Server Logo | Discord Emerald pill
                TopHudBar(
                    playerName = state.preferences.playerName,
                    serverName = serverName,
                    logoUrl = state.branding?.logoUrl,
                    discordLabel = strings.discord,
                    compact = !isLandscape,
                    onPlayerClick = onPlayerBadgeClick,
                    onDiscordClick = onDiscordClick,
                )

                // BOTTOM SECTION: Adaptive Landscape (reference layout) vs Portrait
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        QuickActionsDock(
                            strings = strings,
                            filesStatus = state.filesStatus,
                            onDiscordClick = onDiscordClick,
                            onWebsiteClick = onWebsiteClick,
                            onNewsClick = onNewsClick,
                            onRepairClick = onRepairClick,
                            onSettingsClick = onSettingsClick,
                        )

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(
                            modifier = Modifier.widthIn(min = 270.dp, max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ServerStatusGlassCard(
                                serverName = serverName,
                                isOnline = isOnline,
                                players = state.serverStatus.players,
                                maxPlayers = state.serverStatus.maxPlayers,
                                pingMs = state.serverStatus.pingMs,
                                filesStatus = state.filesStatus,
                                strings = strings,
                                onRefresh = onRefreshStatus,
                                onFilesClick = onUpdateBadgeClick,
                            )

                            OrangeGradientButton(
                                text = strings.play,
                                onClick = onPlayClick,
                                height = 62.dp,
                                cornerRadius = 18.dp,
                                showPlayBadge = true,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "play_button",
                            )
                        }
                    }
                } else {
                    // Portrait stacked layout for handheld portrait phones
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ServerStatusGlassCard(
                            serverName = serverName,
                            isOnline = isOnline,
                            players = state.serverStatus.players,
                            maxPlayers = state.serverStatus.maxPlayers,
                            pingMs = state.serverStatus.pingMs,
                            filesStatus = state.filesStatus,
                            strings = strings,
                            onRefresh = onRefreshStatus,
                            onFilesClick = onUpdateBadgeClick,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OrangeGradientButton(
                            text = strings.play,
                            onClick = onPlayClick,
                            height = 60.dp,
                            cornerRadius = 18.dp,
                            showPlayBadge = true,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "play_button",
                        )

                        QuickActionsDock(
                            strings = strings,
                            filesStatus = state.filesStatus,
                            onDiscordClick = onDiscordClick,
                            onWebsiteClick = onWebsiteClick,
                            onNewsClick = onNewsClick,
                            onRepairClick = onRepairClick,
                            onSettingsClick = onSettingsClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopHudBar(
    playerName: String,
    serverName: String,
    logoUrl: String?,
    discordLabel: String,
    compact: Boolean,
    onPlayerClick: () -> Unit,
    onDiscordClick: () -> Unit,
) {
    if (compact) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerPill(playerName = playerName, onClick = onPlayerClick)
                DiscordPill(label = discordLabel, onClick = onDiscordClick)
            }
            ServerBrandLogo(serverName = serverName, logoUrl = logoUrl, compact = true)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerPill(playerName = playerName, onClick = onPlayerClick)
            ServerBrandLogo(serverName = serverName, logoUrl = logoUrl, compact = true)
            DiscordPill(label = discordLabel, onClick = onDiscordClick)
        }
    }
}

@Composable
private fun PlayerPill(
    playerName: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .testTag("player_badge_button")
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = null,
                indication = ripple(color = Color.White.copy(alpha = 0.2f)),
                onClick = onClick,
            ),
        shape = CircleShape,
        color = LauncherGlassFill,
        border = BorderStroke(1.dp, LauncherGlassBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = playerName,
                fontFamily = ChakraPetchFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DiscordPill(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .testTag("discord_top_button")
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                interactionSource = null,
                indication = ripple(color = Color.White.copy(alpha = 0.2f)),
                onClick = onClick,
            ),
        shape = CircleShape,
        color = AccentEmeraldPill,
        border = BorderStroke(1.dp, AccentEmeraldBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(AccentEmerald),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
        }
    }
}

@Composable
private fun ServerStatusGlassCard(
    serverName: String,
    isOnline: Boolean,
    players: Int,
    maxPlayers: Int,
    pingMs: Int?,
    filesStatus: FilesStatus,
    strings: LauncherStrings,
    onRefresh: () -> Unit,
    onFilesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fileBadgeColor = when (filesStatus) {
        FilesStatus.READY -> AccentEmerald
        FilesStatus.UPDATE_AVAILABLE -> AccentLime
        FilesStatus.CORRUPTED -> StatusOfflineRed
        FilesStatus.CHECKING -> StatusWarningAmber
        FilesStatus.NOT_VERIFIED -> TextMuted
    }
    val fileBadgeIcon = when (filesStatus) {
        FilesStatus.READY -> Icons.Rounded.Verified
        FilesStatus.UPDATE_AVAILABLE -> Icons.Rounded.SystemUpdate
        FilesStatus.CORRUPTED -> Icons.Rounded.WarningAmber
        else -> Icons.Rounded.Build
    }
    val fileBadgeText = when (filesStatus) {
        FilesStatus.READY -> strings.filesReady
        FilesStatus.UPDATE_AVAILABLE -> strings.filesNeedUpdate
        FilesStatus.CORRUPTED -> strings.filesCorrupted
        FilesStatus.CHECKING -> strings.filesChecking
        FilesStatus.NOT_VERIFIED -> strings.filesNotChecked
    }

    GlassCard(
        modifier = modifier,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (isOnline) AccentEmerald else StatusOfflineRed),
                    )
                    Text(
                        text = if (isOnline) {
                            if (maxPlayers > 0) strings.playersOfMax(players, maxPlayers) else strings.onlinePlayers(players)
                        } else {
                            strings.serverOffline
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isOnline) TextPrimary else StatusOfflineRed,
                    )
                    if (isOnline && pingMs != null) {
                        Text(
                            text = "• ${strings.pingMs(pingMs)}",
                            fontFamily = ChakraPetchFontFamily,
                            fontSize = 11.sp,
                            color = AccentEmerald,
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = strings.serverLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                    val hasArabic = serverName.any { it in '\u0600'..'\u06FF' }
                    Text(
                        text = if (hasArabic) serverName else serverName.uppercase(),
                        fontFamily = if (hasArabic) com.example.ui.theme.CairoFontFamily else ChakraPetchFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(fileBadgeColor.copy(alpha = 0.14f))
                        .border(1.dp, fileBadgeColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .clickable(onClick = onFilesClick)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = fileBadgeIcon,
                        contentDescription = null,
                        tint = fileBadgeColor,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = fileBadgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRefresh)
                        .testTag("refresh_server_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = strings.retry,
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionsDock(
    strings: LauncherStrings,
    filesStatus: FilesStatus,
    onDiscordClick: () -> Unit,
    onWebsiteClick: () -> Unit,
    onNewsClick: () -> Unit,
    onRepairClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleGlassIconButton(
            icon = Icons.Rounded.Forum,
            contentDescription = strings.discord,
            onClick = onDiscordClick,
            testTag = "dock_discord_button",
        )
        CircleGlassIconButton(
            icon = Icons.Rounded.Language,
            contentDescription = strings.website,
            onClick = onWebsiteClick,
            testTag = "dock_website_button",
        )
        CircleGlassIconButton(
            icon = Icons.Rounded.Newspaper,
            contentDescription = strings.news,
            onClick = onNewsClick,
            testTag = "dock_news_button",
        )
        CircleGlassIconButton(
            icon = Icons.Rounded.Build,
            contentDescription = strings.repairFiles,
            onClick = onRepairClick,
            badgeDot = when (filesStatus) {
                FilesStatus.CORRUPTED -> StatusOfflineRed
                FilesStatus.UPDATE_AVAILABLE -> AccentLime
                else -> null
            },
            testTag = "dock_repair_button",
        )
        CircleGlassIconButton(
            icon = Icons.Rounded.Settings,
            contentDescription = strings.settings,
            onClick = onSettingsClick,
            testTag = "dock_settings_button",
        )
    }
}
