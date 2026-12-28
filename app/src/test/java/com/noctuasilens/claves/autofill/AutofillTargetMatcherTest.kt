package com.noctuasilens.claves.autofill

import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillTargetMatcherTest {

    private val bankEntry = VaultEntry(
        id = "bank-1",
        type = VaultEntryType.LOGIN,
        title = "Mi Banco",
        username = "rene@ejemplo.mx",
        password = "Strong!Password#2026",
        url = "https://www.bank.com/login",
        packageName = "com.bank.mobile"
    )

    private val mxEntry = VaultEntry(
        id = "mx-1",
        type = VaultEntryType.LOGIN,
        title = "Banco MX",
        username = "user@mx",
        password = "Strong!Password#MX99",
        url = "https://portal.banco.com.mx/auth"
    )

    @Test
    fun `matchesDomain allows exact host and legitimate subdomain`() {
        assertTrue(AutofillTargetMatcher.matchesDomain("bank.com", "https://www.bank.com/login"))
        assertTrue(AutofillTargetMatcher.matchesDomain("m.bank.com", "https://bank.com"))
        assertTrue(AutofillTargetMatcher.matchesDomain("login.banco.com.mx", "https://portal.banco.com.mx"))
    }

    @Test
    fun `matchesDomain rejects phishing lookalikes and suffix spoofing`() {
        assertFalse(AutofillTargetMatcher.matchesDomain("evil-bank.com", "https://bank.com"))
        assertFalse(AutofillTargetMatcher.matchesDomain("bank.com.attacker.net", "https://bank.com"))
        assertFalse(AutofillTargetMatcher.matchesDomain("mybank.com", "https://bank.com"))
        assertFalse(AutofillTargetMatcher.matchesDomain("otro.com.mx", "https://banco.com.mx"))
    }

    @Test
    fun `normalizeDomain rejects bare public suffixes and invalid strings`() {
        assertNull(AutofillTargetMatcher.normalizeDomain("com.mx"))
        assertNull(AutofillTargetMatcher.normalizeDomain("localhost"))
        assertNull(AutofillTargetMatcher.normalizeDomain("   "))
        assertEquals("bank.com", AutofillTargetMatcher.normalizeDomain("https://user:pass@www.bank.com:443/path?a=1"))
    }

    @Test
    fun `findMatchingLogins matches package and webDomain and never matches self package`() {
        val entries = listOf(bankEntry, mxEntry)

        val byPkg = AutofillTargetMatcher.findMatchingLogins(
            entries,
            AutofillTarget(packageName = "com.bank.mobile")
        )
        assertEquals(listOf("bank-1"), byPkg.map { it.id })

        val byDomain = AutofillTargetMatcher.findMatchingLogins(
            entries,
            AutofillTarget(webDomain = "app.bank.com")
        )
        assertEquals(listOf("bank-1"), byDomain.map { it.id })

        val phishing = AutofillTargetMatcher.findMatchingLogins(
            entries,
            AutofillTarget(webDomain = "bank.com.evil.org")
        )
        assertTrue(phishing.isEmpty())

        val selfTarget = AutofillTargetMatcher.findMatchingLogins(
            entries,
            AutofillTarget(packageName = AutofillTargetMatcher.SELF_PACKAGE)
        )
        assertTrue(selfTarget.isEmpty())
    }
}
