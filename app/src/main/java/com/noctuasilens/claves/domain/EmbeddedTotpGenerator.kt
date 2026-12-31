package com.noctuasilens.claves.domain

import java.net.URI
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

/**
 * Pure JVM RFC 6238 / RFC 4226 TOTP generator.
 * Parses either a raw Base32 secret or an `otpauth://totp/...` URI.
 */
object EmbeddedTotpGenerator {

    data class TotpConfig(
        val secretBase32: String,
        val digits: Int = 6,
        val periodSeconds: Int = 30,
        val algorithm: String = "SHA1"
    )

    data class TotpCode(
        val code: String,
        val remainingSeconds: Int,
        val periodSeconds: Int
    )

    /**
     * Parses a raw Base32 secret or an `otpauth://` URI into a [TotpConfig].
     * Returns `null` if the input is blank or does not contain a valid Base32 secret.
     */
    fun parseConfig(rawInput: String): TotpConfig? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            return runCatching {
                val uri = URI(trimmed)
                val query = uri.rawQuery ?: return null
                val params = query.split('&')
                    .mapNotNull { pair ->
                        val idx = pair.indexOf('=')
                        if (idx <= 0) return@mapNotNull null
                        val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8").lowercase(Locale.US)
                        val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        key to value
                    }
                    .toMap()

                val secret = sanitizeBase32(params["secret"].orEmpty())
                if (secret.isEmpty()) return null
                val decoded = decodeBase32(secret)
                try {
                    if (decoded.isEmpty()) return null
                } finally {
                    decoded.fill(0)
                }

                val digits = params["digits"]?.toIntOrNull()?.takeIf { it in 6..8 } ?: 6
                val period = params["period"]?.toIntOrNull()?.takeIf { it in 10..120 } ?: 30
                val rawAlgo = params["algorithm"]?.uppercase(Locale.US)
                val algo = when {
                    rawAlgo.isNullOrBlank() || rawAlgo == "SHA1" -> "SHA1"
                    rawAlgo == "SHA256" -> "SHA256"
                    rawAlgo == "SHA512" -> "SHA512"
                    else -> return null
                }

                TotpConfig(
                    secretBase32 = secret,
                    digits = digits,
                    periodSeconds = period,
                    algorithm = algo
                )
            }.getOrNull()
        }

        val cleaned = sanitizeBase32(trimmed)
        if (cleaned.isEmpty()) return null
        val decoded = decodeBase32(cleaned)
        try {
            if (decoded.isEmpty()) return null
        } finally {
            decoded.fill(0)
        }
        return TotpConfig(secretBase32 = cleaned)
    }

    /**
     * Generates a live TOTP code and remaining validity window for [unixTimeSeconds].
     */
    fun generate(
        rawSecretOrUri: String,
        unixTimeSeconds: Long = System.currentTimeMillis() / 1000L
    ): TotpCode? {
        val config = parseConfig(rawSecretOrUri) ?: return null
        val keyBytes = decodeBase32(config.secretBase32)
        if (keyBytes.isEmpty()) return null

        return try {
            val period = config.periodSeconds.toLong()
            val counter = Math.floorDiv(unixTimeSeconds, period)
            val remaining = (period - Math.floorMod(unixTimeSeconds, period)).toInt()
            val code = generateHotp(keyBytes, counter, config.digits, config.algorithm)

            TotpCode(
                code = code,
                remainingSeconds = remaining,
                periodSeconds = config.periodSeconds
            )
        } finally {
            keyBytes.fill(0)
        }
    }

    /**
     * Formats a 6-digit code as `123 456` for easier reading.
     */
    fun formatDisplay(code: String): String {
        return when (code.length) {
            6 -> "${code.substring(0, 3)} ${code.substring(3, 6)}"
            8 -> "${code.substring(0, 4)} ${code.substring(4, 8)}"
            else -> code
        }
    }

    internal fun generateHotp(
        keyBytes: ByteArray,
        counter: Long,
        digits: Int = 6,
        algorithm: String = "SHA1"
    ): String {
        val jcaAlgo = when (algorithm.uppercase(Locale.US)) {
            "SHA1" -> "HmacSHA1"
            "SHA256" -> "HmacSHA256"
            "SHA512" -> "HmacSHA512"
            else -> throw IllegalArgumentException("Unsupported TOTP algorithm: $algorithm")
        }
        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance(jcaAlgo)
        mac.init(SecretKeySpec(keyBytes, jcaAlgo))
        val hash = mac.doFinal(counterBytes)

        val offset = hash.last().toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)

        val modulus = 10.0.pow(digits).toInt()
        val otp = binary % modulus
        return otp.toString().padStart(digits, '0')
    }

    private fun sanitizeBase32(input: String): String {
        return input
            .uppercase(Locale.US)
            .replace(" ", "")
            .replace("-", "")
            .trimEnd('=')
    }

    internal fun decodeBase32(input: String): ByteArray {
        val cleaned = sanitizeBase32(input)
        if (cleaned.isEmpty()) return ByteArray(0)

        var buffer = 0
        var bitsLeft = 0
        val out = ArrayList<Byte>((cleaned.length * 5) / 8)

        for (ch in cleaned) {
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in '2'..'7' -> (ch - '2') + 26
                else -> return ByteArray(0)
            }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out += ((buffer shr bitsLeft) and 0xFF).toByte()
            }
        }

        return out.toByteArray()
    }
}
