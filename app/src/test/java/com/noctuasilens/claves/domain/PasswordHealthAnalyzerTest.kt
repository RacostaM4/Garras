package com.noctuasilens.claves.domain

import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHealthAnalyzerTest {

    @Test
    fun `evaluate flags empty and blacklisted common passwords as weak`() {
        assertTrue("Blacklist should contain >= 300 entries", CommonPasswordsBlacklist.size >= 300)
        assertEquals(PasswordStrengthLevel.EMPTY, PasswordHealthAnalyzer.evaluate("").level)

        val common = PasswordHealthAnalyzer.evaluate("password123")
        assertEquals(PasswordStrengthLevel.WEAK, common.level)
        assertTrue(common.hasCommonPattern)

        val spanishCommon = PasswordHealthAnalyzer.evaluate("contrasena")
        assertEquals(PasswordStrengthLevel.WEAK, spanishCommon.level)
        assertTrue(spanishCommon.hasCommonPattern)

        val seq = PasswordHealthAnalyzer.evaluate("qwerty123456")
        assertTrue(seq.hasCommonPattern)
    }

    @Test
    fun `evaluate scores generated 24 char password as excellent`() {
        val strong = PasswordGenerator.generatePassword(PasswordOptions(length = 24))
        val eval = PasswordHealthAnalyzer.evaluate(strong)
        assertEquals(PasswordStrengthLevel.EXCELLENT, eval.level)
        assertTrue(eval.entropyBits >= 75.0)
    }

    @Test
    fun `analyzeVault detects reused empty and weak logins and ignores notes`() {
        val reusedSecret = "CorrectHorse!92Battery"
        val entries = listOf(
            VaultEntry(id = "1", type = VaultEntryType.LOGIN, title = "Mail A", password = reusedSecret),
            VaultEntry(id = "2", type = VaultEntryType.LOGIN, title = "Mail B", password = reusedSecret),
            VaultEntry(id = "3", type = VaultEntryType.LOGIN, title = "Empty Login", password = ""),
            VaultEntry(id = "4", type = VaultEntryType.LOGIN, title = "Weak Login", password = "password123"),
            VaultEntry(id = "5", type = VaultEntryType.NOTE, title = "Private Note", notes = "secret memo")
        )
        val report = PasswordHealthAnalyzer.analyzeVault(entries)
        assertEquals(4, report.totalLogins)
        assertEquals(2, report.reusedCount)
        assertEquals(1, report.emptyCount)
        assertEquals(1, report.weakCount)
        assertTrue(report.score < 80)
        assertTrue(report.issues.any { it.kind == PasswordIssueKind.REUSED })
        assertTrue(report.issues.any { it.kind == PasswordIssueKind.EMPTY })
    }

    @Test
    fun `analyzeVault returns perfect score when empty or all unique strong`() {
        assertEquals(100, PasswordHealthAnalyzer.analyzeVault(emptyList()).score)

        val strongEntries = listOf(
            VaultEntry(
                id = "a",
                type = VaultEntryType.LOGIN,
                title = "Bank",
                password = PasswordGenerator.generatePassword(PasswordOptions(length = 24))
            ),
            VaultEntry(
                id = "b",
                type = VaultEntryType.LOGIN,
                title = "Email",
                password = PasswordGenerator.generatePassword(PasswordOptions(length = 24))
            )
        )
        val report = PasswordHealthAnalyzer.analyzeVault(strongEntries)
        assertEquals(100, report.score)
        assertEquals(2, report.strongCount)
        assertTrue(report.issues.isEmpty())
    }
}
