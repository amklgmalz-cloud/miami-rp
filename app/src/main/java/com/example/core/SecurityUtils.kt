package com.example.core

import java.io.File
import java.io.InputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import android.util.Base64

/**
 * Security utilities for the updater and file manager:
 * - SHA-256 hashing & constant-time verification
 * - Strict path traversal prevention before every filesystem write/read
 * - Optional ECDSA (SHA256withECDSA) manifest signature verification
 * - Safe URL validation (blocks javascript:, file:, data:, etc.)
 */
object SecurityUtils {

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    private val PLAYER_NAME_REGEX = Regex("^[A-Za-z0-9_\\[\\]()$.@=]{3,24}$")

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(bytes).toHexString()
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(64 * 1024).use { input ->
            updateDigest(digest, input)
        }
        return digest.digest().toHexString()
    }

    private fun updateDigest(digest: MessageDigest, input: InputStream) {
        val buffer = ByteArray(64 * 1024)
        var read = input.read(buffer)
        while (read != -1) {
            digest.update(buffer, 0, read)
            read = input.read(buffer)
        }
    }

    fun verifySha256(file: File, expectedHash: String): Boolean {
        if (!file.exists() || !file.isFile) return false
        val normalizedExpected = expectedHash.trim().lowercase()
        if (normalizedExpected.length != 64 || !normalizedExpected.all { it in "0123456789abcdef" }) {
            return false
        }
        val actual = sha256(file)
        return constantTimeEquals(actual, normalizedExpected)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    /**
     * Prevents Path Traversal attacks (`../`, `\..\`, null bytes, absolute paths).
     * Throws SecurityException if the resolved canonical path escapes [baseDir].
     */
    fun resolveSafePath(baseDir: File, relativePath: String): File {
        if (relativePath.isBlank()) {
            throw SecurityException("Empty path rejected")
        }
        if (relativePath.contains('\u0000')) {
            throw SecurityException("Null byte in path rejected")
        }
        val sanitized = relativePath.replace('\\', '/')
        if (sanitized.startsWith("/") || sanitized.matches(Regex("^[A-Za-z]:.*"))) {
            throw SecurityException("Absolute path rejected: $relativePath")
        }
        val segments = sanitized.split("/")
        if (segments.any { it == ".." || it.isBlank() || it == "." }) {
            throw SecurityException("Invalid path segment rejected: $relativePath")
        }

        val canonicalBase = baseDir.canonicalFile
        val target = File(canonicalBase, sanitized).canonicalFile
        val basePrefix = canonicalBase.path.let {
            if (it.endsWith(File.separator)) it else it + File.separator
        }
        if (!target.path.startsWith(basePrefix)) {
            throw SecurityException("Path traversal blocked: $relativePath")
        }
        return target
    }

    /**
     * Verifies an ECDSA SHA-256 signature over a manifest payload using an X.509 PEM/Base64 public key.
     * Note: Only the PUBLIC verification key belongs on the client; signing stays strictly server-side.
     */
    fun verifyManifestSignature(
        payloadBytes: ByteArray,
        signatureBase64: String,
        publicKeyBase64: String,
    ): Boolean {
        return try {
            val cleanKey = publicKeyBase64
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replace("\\s".toRegex(), "")
            val keyBytes = decodeBase64(cleanKey)
            val keyFactory = KeyFactory.getInstance("EC")
            val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(keyBytes))
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(publicKey)
            verifier.update(payloadBytes)
            verifier.verify(decodeBase64(signatureBase64.trim()))
        } catch (_: Exception) {
            false
        }
    }

    private fun decodeBase64(input: String): ByteArray {
        return try {
            Base64.decode(input, Base64.DEFAULT)
        } catch (_: Throwable) {
            // Fallback for pure JVM unit tests where android.util.Base64 may not be stubbed
            java.util.Base64.getDecoder().decode(input)
        }
    }

    /**
     * Accepts only https:// URLs (plus http:// strictly for localhost/10.0.2.2 dev testing).
     */
    fun isSafeExternalUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://localhost", ignoreCase = true) ||
            trimmed.startsWith("http://127.0.0.1", ignoreCase = true) ||
            trimmed.startsWith("http://10.0.2.2", ignoreCase = true)
    }

    /**
     * Validates a configurable LauncherAPI base URL and normalizes trailing slash.
     */
    fun normalizeApiBaseUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (!isSafeExternalUrl(trimmed)) return null
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    /**
     * SA-MP nickname format check (3–24 ASCII characters matching SA-MP server protocol limits).
     */
    fun isValidSampNickname(name: String): Boolean {
        return PLAYER_NAME_REGEX.matches(name.trim())
    }

    private fun ByteArray.toHexString(): String {
        val result = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            result[i * 2] = HEX_CHARS[v ushr 4]
            result[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(result)
    }
}
