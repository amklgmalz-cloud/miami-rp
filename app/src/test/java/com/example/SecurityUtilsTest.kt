package com.example

import com.example.core.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class SecurityUtilsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `sha256 matches known empty vector and file content`() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            SecurityUtils.sha256(ByteArray(0)),
        )

        val file = tempFolder.newFile("sample.bin")
        file.writeText("miami-rp-test")
        val expected = SecurityUtils.sha256("miami-rp-test".toByteArray())
        assertTrue(SecurityUtils.verifySha256(file, expected))
        assertFalse(SecurityUtils.verifySha256(file, "0".repeat(64)))
    }

    @Test
    fun `resolveSafePath allows valid nested path and blocks traversal attacks`() {
        val base = tempFolder.newFolder("game_data")
        val valid = SecurityUtils.resolveSafePath(base, "models/cars/supercar.dff")
        assertTrue(valid.path.startsWith(base.canonicalPath + File.separator))

        val maliciousInputs = listOf(
            "../evil.so",
            "models/../../evil.txt",
            "models\\..\\..\\windows.dll",
            "/etc/passwd",
            "C:\\Windows\\system32\\cmd.exe",
            "valid/file\u0000.png",
            "   ",
        )
        for (bad in maliciousInputs) {
            var threw = false
            try {
                SecurityUtils.resolveSafePath(base, bad)
            } catch (_: SecurityException) {
                threw = true
            }
            assertTrue("Expected SecurityException for '$bad'", threw)
        }
    }

    @Test
    fun `manifest ECDSA signature verification accepts genuine signature and rejects tampered payload`() {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val pair = kpg.generateKeyPair()

        val payload = "{\"version\":\"1.2.0\",\"files\":[]}".toByteArray()
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(payload)
        val sigBase64 = Base64.getEncoder().encodeToString(signer.sign())
        val pubBase64 = Base64.getEncoder().encodeToString(pair.public.encoded)

        assertTrue(SecurityUtils.verifyManifestSignature(payload, sigBase64, pubBase64))
        assertFalse(SecurityUtils.verifyManifestSignature("tampered".toByteArray(), sigBase64, pubBase64))
    }

    @Test
    fun `url and nickname validation enforce safe rules`() {
        assertTrue(SecurityUtils.isSafeExternalUrl("https://discord.gg/pQWK9BeSw"))
        assertTrue(SecurityUtils.isSafeExternalUrl("http://10.0.2.2:3000/"))
        assertFalse(SecurityUtils.isSafeExternalUrl("http://insecure.example.com/"))
        assertFalse(SecurityUtils.isSafeExternalUrl("javascript:alert(1)"))
        assertNull(SecurityUtils.normalizeApiBaseUrl("ftp://bad.host"))
        assertEquals("https://api.test.com/", SecurityUtils.normalizeApiBaseUrl("https://api.test.com"))

        assertTrue(SecurityUtils.isValidSampNickname("Daived_1"))
        assertFalse(SecurityUtils.isValidSampNickname("a"))
        assertFalse(SecurityUtils.isValidSampNickname("bad name with spaces"))
    }
}
