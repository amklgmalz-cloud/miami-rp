package com.example

import com.example.core.SampLauncherBridge
import com.example.core.SecurityUtils
import com.example.network.ManifestFileDto
import com.example.updater.FileIntegrityStatus
import com.example.updater.IntegrityScanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UpdaterLogicTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `delta scan skips unchanged files and detects missing or corrupted files`() {
        val gameDir = tempFolder.newFolder("game")
        val okFile = File(gameDir, "data/ok.cfg").apply {
            parentFile?.mkdirs()
            writeText("unchanged-content")
        }
        val badFile = File(gameDir, "data/corrupt.cfg").apply {
            parentFile?.mkdirs()
            writeText("tampered-bytes")
        }

        val okHash = SecurityUtils.sha256(okFile)
        val expectedBadHash = SecurityUtils.sha256("original-bytes".toByteArray())
        val missingHash = SecurityUtils.sha256("missing-bytes".toByteArray())

        val manifest = listOf(
            ManifestFileDto("data/ok.cfg", okHash, okFile.length(), "https://example.com/ok"),
            ManifestFileDto("data/corrupt.cfg", expectedBadHash, 14L, "https://example.com/corrupt"),
            ManifestFileDto("data/missing.cfg", missingHash, 13L, "https://example.com/missing"),
        )

        val report = IntegrityScanner.scan(gameDir, manifest)
        assertEquals(3, report.totalFiles)
        assertEquals(1, report.verifiedCount)
        assertEquals(1, report.corruptedCount)
        assertEquals(1, report.missingCount)
        assertFalse(report.isHealthy)
        assertEquals(2, report.filesNeedingDownload.size)
        assertEquals(FileIntegrityStatus.VERIFIED, report.entries.first().status)
    }

    @Test
    fun `atomic commit swaps verified temp file and rejects mismatched hash without corrupting original`() {
        val gameDir = tempFolder.newFolder("game_swap")
        val stageDir = tempFolder.newFolder("stage")
        val dest = File(gameDir, "mod.img").apply { writeText("old-valid-data") }
        val tmpGood = File(stageDir, "mod.img.tmp").apply { writeText("new-valid-data") }
        val expectedNewHash = SecurityUtils.sha256(tmpGood)

        // Reject wrong checksum without overwriting destination
        assertFalse(IntegrityScanner.commitTempFileWithBackup(tmpGood, dest, "0".repeat(64)))
        assertEquals("old-valid-data", dest.readText())

        // Accept valid checksum and replace destination atomically
        assertTrue(IntegrityScanner.commitTempFileWithBackup(tmpGood, dest, expectedNewHash))
        assertEquals("new-valid-data", dest.readText())

        // Rollback restores original backup cleanly
        assertTrue(IntegrityScanner.rollbackFromBackup(dest))
        assertEquals("old-valid-data", dest.readText())
    }

    @Test
    fun `byte speed and eta formatters return readable output`() {
        assertEquals("1.5 MB", SampLauncherBridge.formatByteSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("512 KB/s", SampLauncherBridge.formatSpeed(512L * 1024L))
        assertEquals("10s", SampLauncherBridge.formatEta(10_000L, 1_000L, isArabic = false))
        assertEquals("10ث", SampLauncherBridge.formatEta(10_000L, 1_000L, isArabic = true))
    }
}
