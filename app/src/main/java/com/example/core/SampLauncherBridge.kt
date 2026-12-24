package com.example.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

/**
 * Honest Android SA-MP client compatibility detector & launcher bridge.
 *
 * Important engineering note:
 * Desktop SA-MP Windows binaries (`samp.exe`, `gta_sa.exe`, `.dll`/`.asi` mods)
 * do NOT run natively on Android. Launching a SA-MP server from Android requires
 * a compatible third-party Android SA-MP client APK installed on the device.
 *
 * This bridge queries PackageManager (with `<queries>` manifest declarations)
 * to detect supported clients, checks `samp://ip:port` URI handlers, and never
 * fakes a successful game launch when no compatible client is installed.
 */
data class SampClientInfo(
    val packageName: String,
    val displayName: String,
    val protocolNoteAr: String,
    val protocolNoteEn: String,
    val isInstalled: Boolean,
    val versionName: String?,
)

data class SampLaunchResult(
    val launched: Boolean,
    val clientUsed: SampClientInfo?,
    val messageAr: String,
    val messageEn: String,
)

object SampLauncherBridge {

    private data class KnownClient(
        val packageName: String,
        val displayName: String,
        val protocolNoteAr: String,
        val protocolNoteEn: String,
    )

    private val KNOWN_CLIENTS = listOf(
        KnownClient(
            packageName = "ru.unisamp_mobile.launcher",
            displayName = "SA-MP Launcher (UniSAMP)",
            protocolNoteAr = "بروتوكول SA-MP 0.3.7-R5 متوافق عبر Intent",
            protocolNoteEn = "Compatible with SA-MP 0.3.7-R5 via Intent",
        ),
        KnownClient(
            packageName = "ro.alyx.samp",
            displayName = "Alyx SA-MP Mobile",
            protocolNoteAr = "يدعم الربط المباشر بعنوان السيرفر والمنفذ",
            protocolNoteEn = "Supports direct IP:Port deep link launch",
        ),
        KnownClient(
            packageName = "ro.alynsampmobile.launcher",
            displayName = "Alyn SA-MP Mobile",
            protocolNoteAr = "نسخة Alyn SA-MP Mobile (متوقف تطويرها — يُنصح بـ SA-MP Launcher)",
            protocolNoteEn = "Alyn SA-MP Mobile client (discontinued — SA-MP Launcher recommended)",
        ),
        KnownClient(
            packageName = "com.samp.mobile",
            displayName = "SA-MP Mobile Client",
            protocolNoteAr = "عميل SA-MP Android — يتطلب ملفات OBB متوافقة",
            protocolNoteEn = "SA-MP Android client — requires compatible game data",
        ),
        KnownClient(
            packageName = "ru.unisamp_mobile.game",
            displayName = "UniSAMP Game Engine",
            protocolNoteAr = "محرك تشغيل SA-MP Mobile مثبت مباشرة",
            protocolNoteEn = "Direct SA-MP Mobile engine installed",
        ),
        KnownClient(
            packageName = "com.arizona.game",
            displayName = "Arizona Mobile Engine",
            protocolNoteAr = "محرك مبني على SA-MP 0.3.7",
            protocolNoteEn = "Engine based on SA-MP 0.3.7",
        ),
    )

    const val UNISAMP_PACKAGE = "ru.unisamp_mobile.launcher"

    fun openClientStore(context: Context, packageName: String = UNISAMP_PACKAGE) {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(marketIntent)
        } catch (_: Exception) {
            try {
                context.startActivity(webIntent)
            } catch (_: Exception) {
                // No browser or Play Store installed on device
            }
        }
    }

    fun inspectClients(context: Context): List<SampClientInfo> {
        val pm = context.packageManager
        return KNOWN_CLIENTS.map { known ->
            val pkgInfo = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(known.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(known.packageName, 0)
                }
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
            SampClientInfo(
                packageName = known.packageName,
                displayName = known.displayName,
                protocolNoteAr = known.protocolNoteAr,
                protocolNoteEn = known.protocolNoteEn,
                isInstalled = pkgInfo != null,
                versionName = pkgInfo?.versionName,
            )
        }
    }

    fun hasSampUriHandler(context: Context, host: String, port: Int): Boolean {
        val uri = buildSampUri(host, port, "Player_1")
        val intent = Intent(Intent.ACTION_VIEW, uri)
        val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return matches.isNotEmpty()
    }

    fun buildSampUri(host: String, port: Int, nickname: String): Uri {
        val safeHost = host.trim()
        val safePort = port.coerceIn(1, 65535)
        val safeNick = nickname.trim().take(LauncherConfig.MAX_PLAYER_NAME_LENGTH)
        return Uri.Builder()
            .scheme("samp")
            .encodedAuthority("$safeHost:$safePort")
            .appendQueryParameter("name", safeNick)
            .build()
    }

    fun launchServer(
        context: Context,
        host: String,
        port: Int,
        nickname: String,
    ): SampLaunchResult {
        val safeNick = nickname.trim()
        if (!SecurityUtils.isValidSampNickname(safeNick)) {
            return SampLaunchResult(
                launched = false,
                clientUsed = null,
                messageAr = "اسم اللاعب غير صالح. استخدم 3 إلى 24 حرفًا إنجليزيًا أو رقمًا أو _",
                messageEn = "Invalid nickname. Use 3–24 ASCII characters, digits, or _",
            )
        }

        // 1. Prefer official samp:// deep link if a handler is registered on the device
        val sampUri = buildSampUri(host, port, safeNick)
        val uriIntent = Intent(Intent.ACTION_VIEW, sampUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra("ip", host.trim())
            putExtra("port", port)
            putExtra("nick", safeNick)
        }
        if (hasSampUriHandler(context, host, port)) {
            return try {
                context.startActivity(uriIntent)
                SampLaunchResult(
                    launched = true,
                    clientUsed = inspectClients(context).firstOrNull { it.isInstalled },
                    messageAr = "تم إرسال أمر الاتصال بالسيرفر $host:$port إلى عميل SA-MP.",
                    messageEn = "Sent connection intent for $host:$port to SA-MP client.",
                )
            } catch (e: Exception) {
                SampLaunchResult(
                    launched = false,
                    clientUsed = null,
                    messageAr = "تعذر تشغيل العميل: ${e.localizedMessage}",
                    messageEn = "Failed to launch client: ${e.localizedMessage}",
                )
            }
        }

        // 2. Fallback: launch a detected known Android SA-MP client package with extras
        val installedClient = inspectClients(context).firstOrNull { it.isInstalled }
        if (installedClient != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(installedClient.packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                launchIntent.putExtra("host", host.trim())
                launchIntent.putExtra("ip", host.trim())
                launchIntent.putExtra("port", port)
                launchIntent.putExtra("nickname", safeNick)
                return try {
                    context.startActivity(launchIntent)
                    SampLaunchResult(
                        launched = true,
                        clientUsed = installedClient,
                        messageAr = "تم فتح ${installedClient.displayName} مع بيانات السيرفر ($host:$port).",
                        messageEn = "Opened ${installedClient.displayName} with server ($host:$port).",
                    )
                } catch (e: Exception) {
                    SampLaunchResult(
                        launched = false,
                        clientUsed = installedClient,
                        messageAr = "فشل فتح ${installedClient.displayName}: ${e.localizedMessage}",
                        messageEn = "Could not open ${installedClient.displayName}: ${e.localizedMessage}",
                    )
                }
            }
        }

        // 3. Honest reporting when no compatible client is installed
        return SampLaunchResult(
            launched = false,
            clientUsed = null,
            messageAr = "لم يتم العثور على عميل SA-MP Android متوافق على جهازك. ملفات SA-MP الخاصة بالكمبيوتر لا تعمل مباشرة على Android.",
            messageEn = "No compatible SA-MP Android client is installed on this device. Windows PC SA-MP binaries cannot run directly on Android.",
        )
    }

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0.0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(java.util.Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(java.util.Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(java.util.Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val kb = 1024.0
        val mb = kb * 1024.0
        return if (bytesPerSec >= mb) {
            String.format(java.util.Locale.US, "%.1f MB/s", bytesPerSec / mb)
        } else {
            String.format(java.util.Locale.US, "%.0f KB/s", (bytesPerSec / kb).coerceAtLeast(1.0))
        }
    }

    fun formatEta(remainingBytes: Long, bytesPerSec: Long, isArabic: Boolean): String {
        if (remainingBytes <= 0L || bytesPerSec <= 0L) {
            return if (isArabic) "جاري الحساب..." else "Calculating..."
        }
        val seconds = (remainingBytes / bytesPerSec).coerceAtLeast(1L)
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return when {
            hours > 0 -> if (isArabic) "${hours}س ${minutes}د" else "${hours}h ${minutes}m"
            minutes > 0 -> if (isArabic) "${minutes}د ${secs}ث" else "${minutes}m ${secs}s"
            else -> if (isArabic) "${secs}ث" else "${secs}s"
        }
    }
}
