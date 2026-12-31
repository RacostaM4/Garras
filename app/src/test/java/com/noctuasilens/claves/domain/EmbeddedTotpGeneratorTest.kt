package com.noctuasilens.claves.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EmbeddedTotpGeneratorTest {

    // RFC 6238 Appendix B secret: "12345678901234567890" in Base32
    private val rfcSecretBase32 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    @Test
    fun `matches RFC 6238 SHA1 test vectors`() {
        val vectors = listOf(
            59L to "94287082",
            1111111109L to "07081804",
            1111111111L to "14050471",
            1234567890L to "89005924",
            2000000000L to "69279037",
            20000000000L to "65353130"
        )

        for ((timestamp, expected8) in vectors) {
            val uri = "otpauth://totp/Noctua:test?secret=$rfcSecretBase32&digits=8&period=30&algorithm=SHA1"
            val result = EmbeddedTotpGenerator.generate(uri, unixTimeSeconds = timestamp)
            assertNotNull("Expected TOTP for t=$timestamp", result)
            assertEquals("Mismatch at t=$timestamp", expected8, result!!.code)
        }
    }

    @Test
    fun `parses raw base32 secret with spaces and lowercase and computes remaining seconds`() {
        val spaced = "gezd gnbv gy3t qojq gezd gnbv gy3t qojq"
        val result = EmbeddedTotpGenerator.generate(spaced, unixTimeSeconds = 59L)
        assertNotNull(result)
        assertEquals("287082", result!!.code)
        assertEquals(1, result.remainingSeconds)
        assertEquals(30, result.periodSeconds)
        assertEquals("287 082", EmbeddedTotpGenerator.formatDisplay(result.code))
    }

    @Test
    fun `returns null for invalid or blank secrets`() {
        assertNull(EmbeddedTotpGenerator.generate(""))
        assertNull(EmbeddedTotpGenerator.generate("   "))
        assertNull(EmbeddedTotpGenerator.generate("not-base32-!!"))
        assertNull(EmbeddedTotpGenerator.generate("otpauth://totp/Test?issuer=NoSecret"))
    }

    @Test
    fun `rejects unknown algorithm instead of falling back to SHA1`() {
        val md5Uri = "otpauth://totp/Noctua:test?secret=$rfcSecretBase32&algorithm=MD5"
        val unknownUri = "otpauth://totp/Noctua:test?secret=$rfcSecretBase32&algorithm=SHA3"
        assertNull(EmbeddedTotpGenerator.parseConfig(md5Uri))
        assertNull(EmbeddedTotpGenerator.generate(md5Uri, unixTimeSeconds = 59L))
        assertNull(EmbeddedTotpGenerator.parseConfig(unknownUri))
        assertNull(EmbeddedTotpGenerator.generate(unknownUri, unixTimeSeconds = 59L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `generateHotp throws for unsupported algorithm`() {
        EmbeddedTotpGenerator.generateHotp(
            keyBytes = "12345678901234567890".toByteArray(Charsets.US_ASCII),
            counter = 1L,
            digits = 6,
            algorithm = "MD5"
        )
    }
}
