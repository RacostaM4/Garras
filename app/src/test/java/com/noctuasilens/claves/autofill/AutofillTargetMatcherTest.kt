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

    @Test
    fun `matchesDomain requires exact equality for IPv4 and IPv6 literals`() {
        assertFalse(AutofillTargetMatcher.matchesDomain("127.0.0.1", "10.0.0.1"))
        assertFalse(AutofillTargetMatcher.matchesDomain("http://127.0.0.1:8080/login", "https://10.0.0.1/login"))
        assertTrue(AutofillTargetMatcher.matchesDomain("127.0.0.1", "http://127.0.0.1:8080/login"))
        assertTrue(AutofillTargetMatcher.matchesDomain("[::1]:8443", "http://[::1]/login"))
        assertFalse(AutofillTargetMatcher.matchesDomain("[::1]", "[2001:db8::1]"))
    }

    @Test
    fun `public suffix isolation blocks cross-tenant matches on s3 amazonaws and new suffixes`() {
        assertNull(AutofillTargetMatcher.normalizeDomain("s3.amazonaws.com"))
        assertNull(AutofillTargetMatcher.normalizeDomain("amazonaws.com"))
        assertNull(AutofillTargetMatcher.normalizeDomain("duckdns.org"))
        assertNull(AutofillTargetMatcher.normalizeDomain("ngrok.io"))
        assertNull(AutofillTargetMatcher.normalizeDomain("co.in"))

        assertFalse(
            AutofillTargetMatcher.matchesDomain(
                "bucket-a.s3.amazonaws.com",
                "https://bucket-b.s3.amazonaws.com/app"
            )
        )
        assertTrue(
            AutofillTargetMatcher.matchesDomain(
                "bucket-a.s3.amazonaws.com",
                "https://bucket-a.s3.amazonaws.com/login"
            )
        )
        assertFalse(
            AutofillTargetMatcher.matchesDomain(
                "alice.duckdns.org",
                "https://bob.duckdns.org"
            )
        )
        assertFalse(
            AutofillTargetMatcher.matchesDomain(
                "a.ngrok.io",
                "https://b.ngrok.io"
            )
        )
        assertFalse(
            AutofillTargetMatcher.matchesDomain(
                "site-a.co.in",
                "https://site-b.co.in"
            )
        )
    }

    @Test
    fun `findMatchingLogins ignores packageName when webDomain is present`() {
        val browserEntry = VaultEntry(
            id = "browser-1",
            type = VaultEntryType.LOGIN,
            title = "Chrome Saved",
            username = "user@example.com",
            password = "Strong!Password#1",
            url = "https://other.example.com",
            packageName = "com.android.chrome"
        )

        val matchesValidDomain = AutofillTargetMatcher.findMatchingLogins(
            listOf(browserEntry),
            AutofillTarget(packageName = "com.android.chrome", webDomain = "bank.com", webScheme = "https")
        )
        assertTrue(matchesValidDomain.isEmpty())

        val matchesUnnormalizedDomain = AutofillTargetMatcher.findMatchingLogins(
            listOf(browserEntry),
            AutofillTarget(packageName = "com.android.chrome", webDomain = "localhost")
        )
        assertTrue(matchesUnnormalizedDomain.isEmpty())

        val matchesNativeApp = AutofillTargetMatcher.findMatchingLogins(
            listOf(browserEntry),
            AutofillTarget(packageName = "com.android.chrome")
        )
        assertEquals(listOf("browser-1"), matchesNativeApp.map { it.id })
    }

    @Test
    fun `findMatchingLogins rejects http scheme for https entry`() {
        val httpTarget = AutofillTargetMatcher.findMatchingLogins(
            listOf(bankEntry),
            AutofillTarget(webDomain = "bank.com", webScheme = "http")
        )
        assertTrue(httpTarget.isEmpty())

        val httpInDomain = AutofillTargetMatcher.findMatchingLogins(
            listOf(bankEntry),
            AutofillTarget(webDomain = "http://bank.com")
        )
        assertTrue(httpInDomain.isEmpty())

        val httpsTarget = AutofillTargetMatcher.findMatchingLogins(
            listOf(bankEntry),
            AutofillTarget(webDomain = "bank.com", webScheme = "https")
        )
        assertEquals(listOf("bank-1"), httpsTarget.map { it.id })
    }
}
