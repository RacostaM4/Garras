package com.noctuasilens.claves.autofill

import com.noctuasilens.claves.domain.model.VaultEntry

/**
 * In-memory bridge holding unlocked login entries strictly while the Garras vault
 * is unlocked in this process. Cleared immediately whenever the vault locks.
 */
object GarrasVaultMemoryBridge {

    private val lock = Any()

    @Volatile
    private var unlockedEntries: List<VaultEntry>? = null

    @Volatile
    private var autofillEnabled: Boolean = true

    fun setAutofillEnabled(enabled: Boolean) {
        autofillEnabled = enabled
    }

    fun updateUnlockedEntries(entries: List<VaultEntry>) {
        synchronized(lock) {
            unlockedEntries = entries.toList()
        }
    }

    fun clear() {
        synchronized(lock) {
            unlockedEntries = null
        }
    }

    fun findMatches(target: AutofillTarget): List<VaultEntry> {
        if (!autofillEnabled) return emptyList()
        val snapshot = synchronized(lock) { unlockedEntries } ?: return emptyList()
        return AutofillTargetMatcher.findMatchingLogins(snapshot, target)
    }
}
