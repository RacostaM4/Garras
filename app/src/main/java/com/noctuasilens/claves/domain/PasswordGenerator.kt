package com.noctuasilens.claves.domain

import com.noctuasilens.claves.domain.model.GarrasLanguage
import java.security.SecureRandom

data class PasswordOptions(
    val length: Int = 20,
    val includeLowercase: Boolean = true,
    val includeUppercase: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val avoidAmbiguous: Boolean = true
)

data class PassphraseOptions(
    val wordCount: Int = 5,
    val separator: String = "-",
    val capitalizeWords: Boolean = false,
    val appendDigit: Boolean = true,
    val language: GarrasLanguage = GarrasLanguage.ES
)

/**
 * Cryptographically secure offline password and diceware passphrase generator.
 * Pure JVM (zero Android dependencies).
 */
object PasswordGenerator {

    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{}:;,.?"
    private val AMBIGUOUS = setOf('0', 'O', 'o', '1', 'l', 'I', '|')

    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_PASSWORD_LENGTH = 64
    const val MIN_PASSPHRASE_WORDS = 4
    const val MAX_PASSPHRASE_WORDS = 8

    private val defaultRandom = SecureRandom()

    fun generatePassword(
        options: PasswordOptions = PasswordOptions(),
        random: SecureRandom = defaultRandom
    ): String {
        val targetLength = options.length.coerceIn(MIN_PASSWORD_LENGTH, MAX_PASSWORD_LENGTH)
        val pools = mutableListOf<String>()

        if (options.includeLowercase) pools += filterAmbiguous(LOWER, options.avoidAmbiguous)
        if (options.includeUppercase) pools += filterAmbiguous(UPPER, options.avoidAmbiguous)
        if (options.includeDigits) pools += filterAmbiguous(DIGITS, options.avoidAmbiguous)
        if (options.includeSymbols) pools += filterAmbiguous(SYMBOLS, options.avoidAmbiguous)

        // Fallback to lowercase if caller disables every class.
        if (pools.isEmpty()) {
            pools += filterAmbiguous(LOWER, options.avoidAmbiguous)
        }

        val allChars = pools.joinToString("")
        val chars = ArrayList<Char>(targetLength)

        // Guarantee at least one character from each selected class (up to targetLength).
        pools.take(targetLength).forEach { pool ->
            chars += pool[random.nextInt(pool.length)]
        }

        while (chars.size < targetLength) {
            chars += allChars[random.nextInt(allChars.length)]
        }

        // Fisher-Yates shuffle with SecureRandom.
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }

        return String(chars.toCharArray())
    }

    fun generatePassphrase(
        options: PassphraseOptions = PassphraseOptions(),
        random: SecureRandom = defaultRandom
    ): String {
        val count = options.wordCount.coerceIn(MIN_PASSPHRASE_WORDS, MAX_PASSPHRASE_WORDS)
        val dictionary = if (options.language == GarrasLanguage.EN) {
            DicewareWordlists.WORDS_EN
        } else {
            DicewareWordlists.WORDS_ES
        }
        val words = MutableList(count) {
            val picked = dictionary[random.nextInt(dictionary.size)]
            if (options.capitalizeWords) {
                picked.replaceFirstChar { it.uppercaseChar() }
            } else {
                picked
            }
        }
        val base = words.joinToString(options.separator)
        return if (options.appendDigit) {
            "$base${options.separator}${random.nextInt(10)}"
        } else {
            base
        }
    }

    private fun filterAmbiguous(source: String, avoidAmbiguous: Boolean): String {
        if (!avoidAmbiguous) return source
        val filtered = source.filterNot { it in AMBIGUOUS }
        return filtered.ifEmpty { source }
    }
}
