package com.example.core

import java.util.Locale

/**
 * Formatting helpers for download sizes, transfer speeds, currency, and ETA display.
 */
object FormatUtils {

    fun formatByteSize(bytes: Long): String {
        if (bytes <= 0L) return "0.0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val kb = 1024.0
        val mb = kb * 1024.0
        return if (bytesPerSec >= mb) {
            String.format(Locale.US, "%.1f MB/s", bytesPerSec / mb)
        } else {
            String.format(Locale.US, "%.0f KB/s", (bytesPerSec / kb).coerceAtLeast(1.0))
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

    fun formatCurrency(amount: Int): String = String.format(Locale.US, "$%,d", amount)
}
