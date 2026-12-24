package com.example.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

sealed class ApkInstallStatus {
    data object NeedsPermission : ApkInstallStatus()
    data object InstallerOpened : ApkInstallStatus()
    data class Error(val reason: String) : ApkInstallStatus()
}

/**
 * Safely triggers Android package installation for a verified APK file
 * using FileProvider (`FLAG_GRANT_READ_URI_PERMISSION`) and proper Android O+
 * unknown-app-source permission checks. Never claims success before system confirmation.
 */
object ApkInstaller {

    fun canRequestInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchInstaller(context: Context, apkFile: File): ApkInstallStatus {
        if (!apkFile.exists() || !apkFile.isFile) {
            return ApkInstallStatus.Error("APK file not found")
        }
        if (!canRequestInstalls(context)) {
            return ApkInstallStatus.NeedsPermission
        }
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            ApkInstallStatus.InstallerOpened
        } catch (e: Exception) {
            ApkInstallStatus.Error(e.localizedMessage ?: "Failed to launch installer")
        }
    }
}
