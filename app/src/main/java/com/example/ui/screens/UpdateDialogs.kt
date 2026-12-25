package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.FormatUtils
import com.example.core.LauncherStrings
import com.example.data.MiamiRpCatalog
import com.example.database.VersionHistoryEntity
import com.example.network.UpdateManifestResponse
import com.example.ui.components.DarkGlassButton
import com.example.ui.components.GlassCard
import com.example.ui.components.OrangeGradientButton
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentLime
import com.example.ui.theme.AccentLimeContainer
import com.example.ui.theme.BrandOrangeMid
import com.example.ui.theme.ChakraPetchFontFamily
import com.example.ui.theme.LauncherGlassBorder
import com.example.ui.theme.LauncherGlassElevated
import com.example.ui.theme.LauncherObsidian
import com.example.ui.theme.StatusOfflineRed
import com.example.ui.theme.StatusWarningAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.UrgentCrimsonBorder
import com.example.ui.theme.UrgentCrimsonFill
import com.example.updater.IntegrityScanReport

/**
 * Mirrors reference screenshot #3: Glassmorphic update detected modal with
 * lime circular download icon, version tag, dark crimson highlight bar,
 * orange "تحديث" button, and dark glass "تثبيت يدوي" button.
 * Mandatory updates cannot be dismissed.
 */
@Composable
fun UpdateDetectedModal(
    manifest: UpdateManifestResponse,
    deltaBytes: Long,
    strings: LauncherStrings,
    onUpdateClick: () -> Unit,
    onManualInstallClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isMandatory = manifest.releaseType.equals("mandatory", ignoreCase = true)
    val isUrgent = manifest.releaseType.equals("urgent", ignoreCase = true)
    val displayTitle = when {
        isUrgent -> strings.urgentUpdateTitle
        strings.isArabic -> manifest.titleAr.ifBlank { strings.newUpdateTitle }
        else -> manifest.titleEn.ifBlank { strings.newUpdateTitle }
    }
    val notes = if (strings.isArabic) manifest.notesAr else manifest.notesEn
    val sizeText = FormatUtils.formatByteSize(
        if (deltaBytes > 0L) deltaBytes else manifest.totalSizeBytes,
    )

    Dialog(
        onDismissRequest = { if (!isMandatory) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory,
            dismissOnClickOutside = !isMandatory,
            usePlatformDefaultWidth = false,
        ),
    ) {
        GlassCard(
            modifier = Modifier
                .padding(horizontal = 22.dp)
                .widthIn(max = 540.dp)
                .fillMaxWidth(),
            cornerRadius = 26.dp,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 22.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${strings.versionLabel(manifest.version)} • ${strings.updateSizeLabel(sizeText)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Signature lime circular download icon badge
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(AccentLimeContainer)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(AccentLime),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDownward,
                            contentDescription = displayTitle,
                            tint = LauncherObsidian,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Crimson-tinted summary strip matching reference screenshot
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(UrgentCrimsonFill)
                        .border(1.dp, UrgentCrimsonBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (isMandatory) strings.mandatoryBadge else if (isUrgent) strings.urgentUpdateTitle else strings.optionalBadge,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        if (notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (isMandatory) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.mandatoryCannotSkip,
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusWarningAmber,
                                textAlign = TextAlign.Center,
                            )
                        }
                        val hasApkFile = manifest.files.any {
                            it.fileType.equals("APK", ignoreCase = true) ||
                                it.path.endsWith(".apk", ignoreCase = true)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (hasApkFile) strings.updateFullApkBadge else strings.updateDataOnlyBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasApkFile) AccentEmerald else StatusWarningAmber,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OrangeGradientButton(
                        text = strings.updateNow,
                        onClick = onUpdateClick,
                        height = 54.dp,
                        modifier = Modifier.weight(1f),
                        testTag = "update_now_button",
                    )
                    DarkGlassButton(
                        text = strings.manualInstall,
                        onClick = onManualInstallClick,
                        height = 54.dp,
                        modifier = Modifier.weight(1f),
                        testTag = "update_manual_button",
                    )
                }

                if (!isMandatory) {
                    Spacer(modifier = Modifier.height(10.dp))
                    DarkGlassButton(
                        text = strings.laterButton,
                        onClick = onDismiss,
                        height = 48.dp,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "update_later_button",
                    )
                }
            }
        }
    }
}

@Composable
fun FileRepairDialog(
    isScanning: Boolean,
    report: IntegrityScanReport?,
    strings: LauncherStrings,
    onRepairClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassCard(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            cornerRadius = 24.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = strings.repairTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(14.dp))

                if (isScanning) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = BrandOrangeMid,
                            strokeWidth = 2.5.dp,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = strings.repairScanning,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                } else if (report == null || report.totalFiles == 0) {
                    Text(
                        text = strings.repairNoManifest,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatChip(
                            label = strings.repairVerified,
                            value = "${report.verifiedCount}",
                            color = AccentEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        StatChip(
                            label = strings.repairMissing,
                            value = "${report.missingCount}",
                            color = StatusWarningAmber,
                            modifier = Modifier.weight(1f),
                        )
                        StatChip(
                            label = strings.repairCorrupted,
                            value = "${report.corruptedCount}",
                            color = StatusOfflineRed,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (report.isHealthy) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = AccentEmerald,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.repairAllGood,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                        }
                    } else {
                        Text(
                            text = strings.updateSizeLabel(FormatUtils.formatByteSize(report.totalDownloadBytes)),
                            style = MaterialTheme.typography.labelLarge,
                            color = BrandOrangeMid,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OrangeGradientButton(
                            text = strings.repairDownloadFixes,
                            onClick = onRepairClick,
                            height = 50.dp,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "repair_download_button",
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                DarkGlassButton(
                    text = strings.close,
                    onClick = onDismiss,
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            fontFamily = ChakraPetchFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
        )
    }
}

@Composable
fun VersionHistoryDialog(
    versions: List<VersionHistoryEntity>,
    strings: LauncherStrings,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassCard(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            cornerRadius = 24.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = BrandOrangeMid,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.versionHistoryTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))

                if (versions.isEmpty()) {
                    Text(
                        text = strings.repairNoManifest,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(versions, key = { it.version }) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LauncherGlassElevated)
                                    .border(1.dp, LauncherGlassBorder, RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "v${item.version}",
                                        fontFamily = ChakraPetchFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = if (item.isInstalled) AccentEmerald else TextPrimary,
                                    )
                                    Text(
                                        text = FormatUtils.formatByteSize(item.totalSizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                    )
                                }
                                Text(
                                    text = if (strings.isArabic) item.notesAr else item.notesEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                DarkGlassButton(
                    text = strings.close,
                    onClick = onDismiss,
                    height = 48.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun GameFilesInfoDialog(
    catalog: MiamiRpCatalog,
    serverHost: String,
    serverPort: Int,
    isServerOnline: Boolean,
    strings: LauncherStrings,
    onEnterWorld: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var copiedIp by remember { mutableStateOf(false) }
    val targetAddress = "$serverHost:$serverPort"

    val assetRows = remember(catalog, strings.isArabic) {
        listOf(
            (if (strings.isArabic) "مناطق مدينة ميامي" else "Miami Districts") to "${catalog.districts.size}",
            (if (strings.isArabic) "الوظائف" else "Jobs") to "${catalog.jobs.size}",
            (if (strings.isArabic) "المركبات" else "Vehicles") to "${catalog.vehicles.size}",
            (if (strings.isArabic) "العقارات" else "Properties") to "${catalog.properties.size}",
            (if (strings.isArabic) "عناصر المتجر" else "Shop Items") to "${catalog.shopItems.size}",
            (if (strings.isArabic) "القطاعات الرسمية (MRPD / EMS / GOV)" else "Factions") to "${catalog.factions.size}",
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        GlassCard(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth(),
            cornerRadius = 24.dp,
            fillColor = LauncherObsidian.copy(alpha = 0.94f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = BrandOrangeMid,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.sampDialogTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                    }
                    Text(
                        text = targetAddress,
                        fontFamily = ChakraPetchFontFamily,
                        fontSize = 12.sp,
                        color = if (isServerOnline) AccentEmerald else BrandOrangeMid,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(UrgentCrimsonFill)
                        .border(1.dp, UrgentCrimsonBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = AccentEmerald,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.sampPcWarning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.heightIn(max = 176.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(assetRows, key = { it.first }) { (label, count) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LauncherGlassElevated)
                                .border(1.dp, LauncherGlassBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(text = label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(AccentEmerald.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "$count • ${strings.sampInstalledBadge}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AccentEmerald,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OrangeGradientButton(
                        text = strings.sampLaunchAttempt,
                        onClick = onEnterWorld,
                        leadingIcon = Icons.Rounded.PlayArrow,
                        height = 48.dp,
                        modifier = Modifier.weight(1.25f),
                        testTag = "enter_world_button",
                    )

                    DarkGlassButton(
                        text = if (copiedIp) {
                            if (strings.isArabic) "تم النسخ ✓" else "Copied ✓"
                        } else {
                            if (strings.isArabic) "نسخ IP" else "Copy IP"
                        },
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("MIAMI RP Server", targetAddress))
                            copiedIp = true
                        },
                        leadingIcon = Icons.Rounded.ContentCopy,
                        height = 48.dp,
                        modifier = Modifier.weight(0.9f),
                        testTag = "copy_server_ip_button",
                    )

                    DarkGlassButton(
                        text = strings.close,
                        onClick = onDismiss,
                        height = 48.dp,
                        modifier = Modifier.weight(0.65f),
                        testTag = "game_files_close_button",
                    )
                }
            }
        }
    }
}
