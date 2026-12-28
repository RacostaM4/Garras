package com.noctuasilens.claves.domain

import com.noctuasilens.claves.domain.model.GarrasLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorTest {

    @Test
    fun `generatePassword honors exact length and includes all selected classes`() {
        val pwd = PasswordGenerator.generatePassword(
            PasswordOptions(
                length = 24,
                includeLowercase = true,
                includeUppercase = true,
                includeDigits = true,
                includeSymbols = true,
                avoidAmbiguous = true
            )
        )
        assertEquals(24, pwd.length)
        assertTrue(pwd.any { it.isLowerCase() })
        assertTrue(pwd.any { it.isUpperCase() })
        assertTrue(pwd.any { it.isDigit() })
        assertTrue(pwd.any { !it.isLetterOrDigit() })
    }

    @Test
    fun `generatePassword avoids ambiguous characters when enabled`() {
        val ambiguous = setOf('0', 'O', 'o', '1', 'l', 'I', '|')
        repeat(10) {
            val pwd = PasswordGenerator.generatePassword(
                PasswordOptions(length = 40, avoidAmbiguous = true)
            )
            assertFalse("Unexpected ambiguous character in $pwd", pwd.any { it in ambiguous })
        }
    }

    @Test
    fun `generatePassword clamps out of bounds length`() {
        val shortPwd = PasswordGenerator.generatePassword(PasswordOptions(length = 2))
        val longPwd = PasswordGenerator.generatePassword(PasswordOptions(length = 200))
        assertEquals(PasswordGenerator.MIN_PASSWORD_LENGTH, shortPwd.length)
        assertEquals(PasswordGenerator.MAX_PASSWORD_LENGTH, longPwd.length)
    }

    @Test
    fun `generatePassword falls back to lowercase if all classes disabled`() {
        val pwd = PasswordGenerator.generatePassword(
            PasswordOptions(
                length = 16,
                includeLowercase = false,
                includeUppercase = false,
                includeDigits = false,
                includeSymbols = false
            )
        )
        assertEquals(16, pwd.length)
        assertTrue(pwd.all { it.isLowerCase() })
    }

    @Test
    fun `generatePassphrase builds bilingual words with separator and trailing digit`() {
        val es = PasswordGenerator.generatePassphrase(
            PassphraseOptions(wordCount = 5, separator = "-", appendDigit = true, language = GarrasLanguage.ES)
        )
        val en = PasswordGenerator.generatePassphrase(
            PassphraseOptions(wordCount = 6, separator = "_", appendDigit = false, language = GarrasLanguage.EN)
        )
        assertEquals(6, es.split("-").size)
        assertTrue(es.split("-").last().all { it.isDigit() })
        assertEquals(6, en.split("_").size)
        assertNotEquals(es, en)
    }
}
