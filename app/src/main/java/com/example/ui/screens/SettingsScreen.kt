package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.LauncherStrings
import com.example.ui.components.CircleGlassIconButton
import com.example.ui.components.DarkGlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LauncherBackdrop
import com.example.ui.components.OrangeGradientButton
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.LauncherGlassBorder
import com.example.ui.theme.LauncherGlassElevated
import com.example.ui.theme.StatusOfflineRed
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LauncherUiState

@Composable
fun SettingsScreen(
    state: LauncherUiState,
    strings: LauncherStrings,
    onSetLanguage: (AppLanguage) -> Unit,
    onSavePlayerName: (String) -> Boolean,
    onSetAutoUpdate: (Boolean) -> Unit,
    onSaveEndpoints: (apiUrl: String, host: String, port: Int) -> Boolean,
    onCheckAndRepair: () -> Unit,
    onClearCache: () -> Unit,
    onOpenVersionHistory: () -> Unit,
    onOpenSampCheck: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenDiscord: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    var nameInput by remember(state.preferences.playerName) { mutableStateOf(state.preferences.playerName) }
    var nameError by remember { mutableStateOf(false) }

    var apiInput by remember(state.preferences.apiBaseUrl) { mutableStateOf(state.preferences.apiBaseUrl) }
    var hostInput by remember(state.preferences.serverHost) { mutableStateOf(state.preferences.serverHost) }
    var portInput by remember(state.preferences.serverPort) { mutableStateOf(state.preferences.serverPort.toString()) }
    var endpointSaved by remember { mutableStateOf(false) }
    var endpointError by remember { mutableStateOf(false) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = BrandOrangeMid,
        unfocusedBorderColor = LauncherGlassBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = BrandOrangeMid,
        unfocusedLabelColor = TextMuted,
        cursorColor = BrandOrangeMid,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LauncherBackdrop(
            fallbackRes = R.drawable.img_bg_skyline,
            remoteUrl = state.branding?.homeBgUrl,
            dimAlpha = 0.68f,
            showParticles = false,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.backToHome,
                    onClick = onBack,
                    testTag = "settings_back_button",
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = strings.settingsTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                // Language & RTL/LTR
                item(key = "lang_card") {
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = strings.languageLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AppLanguage.entries.forEach { lang ->
                                    val selected = state.preferences.language == lang
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSetLanguage(lang) },
                                        leadingIcon = {
                                            androidx.compose.material3.Icon(
                                                imageVector = Icons.Rounded.Language,
                                                contentDescription = null,
                                            )
                                        },
                                        label = { Text(lang.displayName) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = BrandOrangeMid,
                                            selectedLabelColor = Color.Black,
                                            selectedLeadingIconColor = Color.Black,
                                            containerColor = LauncherGlassElevated,
                                            labelColor = TextPrimary,
                                        ),
                                        border = BorderStroke(1.dp, if (selected) BrandOrangeMid else LauncherGlassBorder),
                                        modifier = Modifier.testTag("lang_chip_${lang.code}"),
                                    )
                                }
                            }
                        }
                    }
                }

                // Player Nickname
                item(key = "player_name_card") {
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = strings.playerNameLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = {
                                        nameInput = it
                                        nameError = false
                                    },
                                    singleLine = true,
                                    isError = nameError,
                                    placeholder = { Text(strings.playerNameHint, color = TextMuted) },
                                    colors = textFieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).testTag("player_name_input"),
                                )
                                OrangeGradientButton(
                                    text = strings.save,
                                    onClick = { nameError = !onSavePlayerName(nameInput) },
                                    height = 54.dp,
                                    testTag = "save_player_name_button",
                                )
                            }
                            if (nameError) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = strings.playerNameInvalid,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StatusOfflineRed,
                                )
                            }
                        }
                    }
                }

                // Auto-Update & Versions
                item(key = "update_card") {
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.autoUpdateLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        text = strings.autoUpdateDesc,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                    )
                                }
                                Switch(
                                    checked = state.preferences.autoUpdateEnabled,
                                    onCheckedChange = onSetAutoUpdate,
                                    colors = SwitchDefaults.colors(checkedTrackColor = BrandOrangeMid),
                                    modifier = Modifier.testTag("auto_update_switch"),
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(strings.appVersionLabel, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                                Text(
                                    text = "v${state.appVersionName}",
                                    fontFamily = ChakraPetchFontFamily,
                                    color = TextPrimary,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(strings.gameFilesVersionLabel, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                                Text(
                                    text = "v${state.preferences.installedFilesVersion}",
                                    fontFamily = ChakraPetchFontFamily,
                                    color = AccentEmerald,
                                )
                            }
                        }
                    }
                }

                // Backend & Server Connection
                item(key = "endpoints_card") {
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = apiInput,
                                onValueChange = {
                                    apiInput = it
                                    endpointError = false
                                    endpointSaved = false
                                },
                                label = { Text(strings.apiEndpointLabel) },
                                singleLine = true,
                                colors = textFieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = hostInput,
                                    onValueChange = {
                                        hostInput = it
                                        endpointSaved = false
                                    },
                                    label = { Text(strings.serverAddressLabel) },
                                    singleLine = true,
                                    colors = textFieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1.5f),
                                )
                                OutlinedTextField(
                                    value = portInput,
                                    onValueChange = {
                                        portInput = it.filter { ch -> ch.isDigit() }.take(5)
                                        endpointSaved = false
                                    },
                                    label = { Text("Port") },
                                    singleLine = true,
                                    colors = textFieldColors,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(0.7f),
                                )
                            }
                            OrangeGradientButton(
                                text = strings.save,
                                onClick = {
                                    val port = portInput.toIntOrNull() ?: 7793
                                    val ok = onSaveEndpoints(apiInput, hostInput, port)
                                    endpointError = !ok
                                    endpointSaved = ok
                                },
                                height = 48.dp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (endpointError) {
                                Text(
                                    text = "HTTPS URL required (or localhost / 10.0.2.2 for local testing)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StatusOfflineRed,
                                )
                            } else if (endpointSaved) {
                                Text(
                                    text = strings.save,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AccentEmerald,
                                )
                            }
                        }
                    }
                }

                // Maintenance & Diagnostics Actions
                item(key = "actions_card") {
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            DarkGlassButton(
                                text = strings.checkFilesBtn,
                                onClick = onCheckAndRepair,
                                leadingIcon = Icons.Rounded.Build,
                                height = 50.dp,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "settings_repair_button",
                            )
                            DarkGlassButton(
                                text = strings.sampClientStatus,
                                onClick = onOpenSampCheck,
                                leadingIcon = Icons.Rounded.PhoneAndroid,
                                height = 50.dp,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "settings_samp_check_button",
                            )
                            DarkGlassButton(
                                text = strings.viewVersionHistory,
                                onClick = onOpenVersionHistory,
                                leadingIcon = Icons.Rounded.History,
                                height = 50.dp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            DarkGlassButton(
                                text = strings.clearCache,
                                onClick = onClearCache,
                                leadingIcon = Icons.Rounded.DeleteSweep,
                                height = 50.dp,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "settings_clear_cache_button",
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                DarkGlassButton(
                                    text = strings.support,
                                    onClick = onOpenSupport,
                                    leadingIcon = Icons.Rounded.SupportAgent,
                                    height = 48.dp,
                                    modifier = Modifier.weight(1f),
                                )
                                DarkGlassButton(
                                    text = strings.discord,
                                    onClick = onOpenDiscord,
                                    leadingIcon = Icons.Rounded.Forum,
                                    height = 48.dp,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
