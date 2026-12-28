package com.noctuasilens.claves.autofill

import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import java.util.Locale

data class AutofillTarget(
    val packageName: String? = null,
    val webDomain: String? = null
)

/**
 * Pure JVM strict credential target matcher for Android Autofill.
 *
 * Security guarantees:
 * - Rejects lookalike domains (e.g. `evil-bank.com` vs `bank.com`).
 * - Rejects suffix-spoofing domains (e.g. `bank.com.attacker.net` vs `bank.com`).
 * - Never matches empty targets or Garras's own package name.
 * - Matches subdomains only at exact dot boundaries and rejects bare public suffixes.
 */
object AutofillTargetMatcher {

    const val SELF_PACKAGE = "com.noctuasilens.claves"

    private val SECOND_LEVEL_PUBLIC_SUFFIXES = setOf(
        "co.uk", "org.uk", "gov.uk", "ac.uk",
        "com.mx", "org.mx", "gob.mx", "edu.mx", "net.mx",
        "com.br", "org.br", "gov.br", "net.br",
        "com.ar", "org.ar", "gov.ar",
        "com.es", "org.es", "gob.es",
        "com.co", "org.co", "gov.co",
        "com.au", "net.au", "org.au",
        "co.jp", "ne.jp", "or.jp",
        // Shared multi-tenant hosting suffixes (prevent cross-tenant autofill)
        "github.io", "gitlab.io", "pages.dev", "netlify.app",
        "vercel.app", "web.app", "firebaseapp.com", "appspot.com",
        "cloudfront.net", "herokuapp.com", "workers.dev", "onrender.com",
        "azurewebsites.net", "blogspot.com", "wordpress.com", "notion.site"
    )

    fun normalizeDomain(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var value = raw.trim().lowercase(Locale.US)

        // Strip scheme if present
        val schemeIdx = value.indexOf("://")
        if (schemeIdx >= 0) {
            value = value.substring(schemeIdx + 3)
        }

        // Strip userinfo if present (user:pass@host)
        val atIdx = value.lastIndexOf('@')
        if (atIdx >= 0) {
            value = value.substring(atIdx + 1)
        }

        // Strip path, query, fragment
        val endIdx = value.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (endIdx >= 0) {
            value = value.substring(0, endIdx)
        }

        // Strip port
        val colonIdx = value.indexOf(':')
        if (colonIdx >= 0) {
            value = value.substring(0, colonIdx)
        }

        // Strip leading www.
        if (value.startsWith("www.")) {
            value = value.removePrefix("www.")
        }

        // Strip trailing dot
        value = value.trimEnd('.')

        if (value.isBlank() || value.contains(' ') || !value.contains('.')) {
            return null
        }

        // Reject malformed labels or bare public suffixes
        val labels = value.split('.')
        if (labels.any { it.isBlank() }) return null
        if (value in SECOND_LEVEL_PUBLIC_SUFFIXES) return null

        return value
    }

    fun normalizePackage(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == SELF_PACKAGE) return null
        return trimmed
    }

    fun matchesDomain(targetDomain: String, entryUrlOrDomain: String): Boolean {
        val normalizedTarget = normalizeDomain(targetDomain) ?: return false
        val normalizedEntry = normalizeDomain(entryUrlOrDomain) ?: return false

        if (normalizedTarget == normalizedEntry) return true

        val targetBase = registrableDomain(normalizedTarget) ?: return false
        val entryBase = registrableDomain(normalizedEntry) ?: return false
        return targetBase == entryBase
    }

    fun findMatchingLogins(
        entries: List<VaultEntry>,
        target: AutofillTarget
    ): List<VaultEntry> {
        val pkg = normalizePackage(target.packageName)
        val domain = normalizeDomain(target.webDomain)
        if (pkg == null && domain == null) return emptyList()

        return entries.filter { entry ->
            if (entry.type != VaultEntryType.LOGIN) return@filter false
            if (entry.username.isBlank() && entry.password.isBlank()) return@filter false

            val packageMatch = pkg != null &&
                entry.packageName.isNotBlank() &&
                entry.packageName.trim() == pkg

            val domainMatch = domain != null &&
                entry.url.isNotBlank() &&
                matchesDomain(domain, entry.url)

            packageMatch || domainMatch
        }
    }

    private fun registrableDomain(host: String): String? {
        if (host in SECOND_LEVEL_PUBLIC_SUFFIXES) return null
        val labels = host.split('.')
        if (labels.size < 2) return null

        if (labels.size >= 3) {
            val lastTwo = "${labels[labels.size - 2]}.${labels[labels.size - 1]}"
            if (lastTwo in SECOND_LEVEL_PUBLIC_SUFFIXES) {
                return "${labels[labels.size - 3]}.$lastTwo"
            }
        }
        return "${labels[labels.size - 2]}.${labels[labels.size - 1]}"
    }
}
