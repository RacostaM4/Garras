package com.noctuasilens.claves.domain

import com.noctuasilens.claves.domain.model.GarrasLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DicewareWordlistsTest {

    @Test
    fun `Spanish wordlist has at least 1500 unique clean lowercase words`() {
        val words = DicewareWordlists.WORDS_ES
        assertTrue("Expected >= 1500 ES words, got ${words.size}", words.size >= 1500)
        assertEquals("Duplicate words found in WORDS_ES", words.size, words.toSet().size)
        assertTrue(words.all { it.length >= 3 && it.all { ch -> ch in 'a'..'z' } })
    }

    @Test
    fun `English wordlist has at least 1500 unique clean lowercase words`() {
        val words = DicewareWordlists.WORDS_EN
        assertTrue("Expected >= 1500 EN words, got ${words.size}", words.size >= 1500)
        assertEquals("Duplicate words found in WORDS_EN", words.size, words.toSet().size)
        assertTrue(words.all { it.length >= 3 && it.all { ch -> ch in 'a'..'z' } })
    }

    @Test
    fun `PasswordGenerator produces valid passphrases from expanded wordlists`() {
        val es = PasswordGenerator.generatePassphrase(
            PassphraseOptions(wordCount = 5, separator = "-", appendDigit = false, language = GarrasLanguage.ES)
        )
        assertEquals(5, es.split("-").size)

        val en = PasswordGenerator.generatePassphrase(
            PassphraseOptions(wordCount = 6, separator = ".", appendDigit = true, language = GarrasLanguage.EN)
        )
        assertEquals(7, en.split(".").size)
    }
}
