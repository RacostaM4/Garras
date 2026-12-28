package com.noctuasilens.claves.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.noctuasilens.claves.autofill.GarrasVaultMemoryBridge
import com.noctuasilens.claves.data.settings.SettingsRepository
import com.noctuasilens.claves.data.storage.EncryptedPasswordVaultRepository
import com.noctuasilens.claves.data.storage.VaultCodec
import com.noctuasilens.claves.domain.PasswordHealthAnalyzer
import com.noctuasilens.claves.domain.VaultHealthReport
import com.noctuasilens.claves.domain.model.GarrasLanguage
import com.noctuasilens.claves.domain.model.GarrasSettings
import com.noctuasilens.claves.domain.model.GarrasVaultSnapshot
import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import com.noctuasilens.core.crypto.CryptoWipe
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import com.noctuasilens.core.security.BiometricCapability
import com.noctuasilens.core.security.BiometricLockHelper
import com.noctuasilens.core.security.InactivityLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

enum class GarrasScreen {
    HOME,
    SETTINGS,
    ABOUT
}

enum class VaultFilter {
    ALL,
    LOGINS,
    CARDS,
    NOTES,
    FAVORITES
}

data class GarrasUiState(
    val activeScreen: GarrasScreen = GarrasScreen.HOME,
    val settings: GarrasSettings = GarrasSettings(),
    val entries: List<VaultEntry> = emptyList(),
    val searchQuery: String = "",
    val activeFilter: VaultFilter = VaultFilter.ALL,
    val isLocked: Boolean = false,
    val healthReport: VaultHealthReport = PasswordHealthAnalyzer.analyzeVault(emptyList()),
    val statusMessage: String? = null,
    val isReplayingOnboarding: Boolean = false,
    val spotlightTrigger: Int = 0
) {
    val isEnglish: Boolean
        get() = settings.language == GarrasLanguage.EN

    val filteredEntries: List<VaultEntry>
        get() {
            val q = searchQuery.trim().lowercase()
            return entries.filter { entry ->
                val matchesFilter = when (activeFilter) {
                    VaultFilter.ALL -> true
                    VaultFilter.LOGINS -> entry.type == VaultEntryType.LOGIN
                    VaultFilter.CARDS -> entry.type == VaultEntryType.CARD
                    VaultFilter.NOTES -> entry.type == VaultEntryType.NOTE
                    VaultFilter.FAVORITES -> entry.isFavorite
                }
                val matchesQuery = q.isEmpty() ||
                    entry.title.lowercase().contains(q) ||
                    entry.username.lowercase().contains(q) ||
                    entry.url.lowercase().contains(q) ||
                    entry.category.lowercase().contains(q) ||
                    entry.cardHolder.lowercase().contains(q)
                matchesFilter && matchesQuery
            }.sortedWith(
                compareByDescending<VaultEntry> { it.isFavorite }
                    .thenBy { it.title.lowercase() }
            )
        }
}

class GarrasViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val vaultRepo = EncryptedPasswordVaultRepository(application)

    private val initialSettings = settingsRepo.load()
    private val biometricAvailable =
        BiometricLockHelper.checkCapability(application) == BiometricCapability.AVAILABLE
    private val startLocked = initialSettings.biometricLockEnabled && biometricAvailable

    private var lockManager = InactivityLockManager(
        timeoutMs = initialSettings.autoLockTimeoutMs,
        startLocked = startLocked
    )

    private val _uiState = MutableStateFlow(
        GarrasUiState(
            settings = initialSettings,
            isLocked = startLocked
        )
    )
    val uiState: StateFlow<GarrasUiState> = _uiState.asStateFlow()

    init {
        GarrasVaultMemoryBridge.setAutofillEnabled(initialSettings.autofillEnabledInApp)
        if (!startLocked) {
            loadVaultEntriesIntoMemory()
        } else {
            GarrasVaultMemoryBridge.clear()
        }
    }

    private fun loadVaultEntriesIntoMemory() {
        val loaded = runCatching { vaultRepo.loadSnapshot().entries }.getOrDefault(emptyList())
        GarrasVaultMemoryBridge.updateUnlockedEntries(loaded)
        _uiState.update {
            it.copy(
                entries = loaded,
                healthReport = PasswordHealthAnalyzer.analyzeVault(loaded)
            )
        }
    }

    private fun persistEntries(entries: List<VaultEntry>) {
        runCatching { vaultRepo.saveSnapshot(GarrasVaultSnapshot(entries)) }
        GarrasVaultMemoryBridge.updateUnlockedEntries(entries)
        _uiState.update {
            it.copy(
                entries = entries,
                healthReport = PasswordHealthAnalyzer.analyzeVault(entries)
            )
        }
    }

    fun navigateTo(screen: GarrasScreen) {
        _uiState.update { it.copy(activeScreen = screen) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setFilter(filter: VaultFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun showStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun upsertEntry(entry: VaultEntry) {
        val now = System.currentTimeMillis()
        val current = _uiState.value.entries
        val exists = current.any { it.id == entry.id }
        val updated = if (exists) {
            current.map { if (it.id == entry.id) entry.copy(updatedAtMs = now) else it }
        } else {
            current + entry.copy(
                id = entry.id.ifBlank { UUID.randomUUID().toString() },
                createdAtMs = now,
                updatedAtMs = now
            )
        }
        persistEntries(updated)
    }

    fun toggleFavorite(entryId: String) {
        val updated = _uiState.value.entries.map { entry ->
            if (entry.id == entryId) entry.copy(isFavorite = !entry.isFavorite, updatedAtMs = System.currentTimeMillis())
            else entry
        }
        persistEntries(updated)
    }

    fun deleteEntry(entryId: String) {
        val updated = _uiState.value.entries.filterNot { it.id == entryId }
        persistEntries(updated)
    }

    fun unlockVault() {
        lockManager.unlock()
        loadVaultEntriesIntoMemory()
        _uiState.update { it.copy(isLocked = false) }
    }

    fun lockVaultNow() {
        if (!_uiState.value.settings.biometricLockEnabled) return
        lockManager.lockNow()
        GarrasVaultMemoryBridge.clear()
        _uiState.update { it.copy(isLocked = true, entries = emptyList()) }
    }

    fun onUserInteraction() {
        lockManager.onUserInteraction()
        if (lockManager.isLocked && _uiState.value.settings.biometricLockEnabled && !_uiState.value.isLocked) {
            GarrasVaultMemoryBridge.clear()
            _uiState.update { it.copy(isLocked = true, entries = emptyList()) }
        }
    }

    fun onAppBackground() {
        if (_uiState.value.settings.biometricLockEnabled) {
            lockManager.onBackground()
        }
    }

    fun onAppForeground() {
        if (_uiState.value.settings.biometricLockEnabled && lockManager.onForeground()) {
            GarrasVaultMemoryBridge.clear()
            _uiState.update { it.copy(isLocked = true, entries = emptyList()) }
        }
    }

    fun updateSettings(transform: (GarrasSettings) -> GarrasSettings) {
        val newSettings = transform(_uiState.value.settings)
        settingsRepo.save(newSettings)
        GarrasVaultMemoryBridge.setAutofillEnabled(newSettings.autofillEnabledInApp)

        if (newSettings.autoLockTimeoutMs != lockManager.timeoutMs) {
            val wasLocked = lockManager.isLocked
            lockManager = InactivityLockManager(
                timeoutMs = newSettings.autoLockTimeoutMs,
                startLocked = wasLocked
            )
        }

        _uiState.update { it.copy(settings = newSettings) }
    }

    fun setLanguage(language: GarrasLanguage) = updateSettings { it.copy(language = language) }
    fun setThemeMode(mode: NoctuaThemeMode) = updateSettings { it.copy(themeMode = mode) }
    fun setPersonality(personality: NoctuaPersonality) = updateSettings { it.copy(personality = personality) }
    fun setBiometricLockEnabled(enabled: Boolean) = updateSettings { it.copy(biometricLockEnabled = enabled) }
    fun setAutoLockTimeoutMs(timeoutMs: Long) = updateSettings { it.copy(autoLockTimeoutMs = timeoutMs) }
    fun setClipboardAutoClearMs(clearMs: Long) = updateSettings { it.copy(clipboardAutoClearMs = clearMs) }
    fun setFlagSecureEnabled(enabled: Boolean) = updateSettings { it.copy(flagSecureEnabled = enabled) }
    fun setAutofillEnabledInApp(enabled: Boolean) = updateSettings { it.copy(autofillEnabledInApp = enabled) }

    fun completeOnboarding() {
        updateSettings { it.copy(onboardingCompleted = true) }
        _uiState.update {
            it.copy(
                isReplayingOnboarding = false,
                activeScreen = GarrasScreen.HOME,
                spotlightTrigger = it.spotlightTrigger + 1
            )
        }
    }

    fun replayGuideAndTour() {
        updateSettings { it.copy(spotlightTourCompleted = false) }
        _uiState.update {
            it.copy(
                isReplayingOnboarding = true,
                activeScreen = GarrasScreen.HOME
            )
        }
    }

    fun completeSpotlightTour() {
        updateSettings { it.copy(spotlightTourCompleted = true) }
    }

    fun importCsvFromUri(uri: Uri) {
        val ctx = getApplication<Application>()
        val isEn = _uiState.value.isEnglish
        runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes()
            } ?: error("Empty stream")
            val imported = VaultCodec.importCsv(bytes)
            if (imported.isEmpty()) {
                showStatus(if (isEn) "No valid entries found in CSV" else "No se encontraron entradas válidas en el CSV")
                return
            }
            val merged = _uiState.value.entries + imported
            persistEntries(merged)
            showStatus(
                if (isEn) "Imported ${imported.size} entries offline"
                else "Se importaron ${imported.size} entradas offline"
            )
        }.onFailure { err ->
            showStatus(
                if (isEn) "CSV import failed: ${err.message}"
                else "Error al importar CSV: ${err.message}"
            )
        }
    }

    fun exportEncryptedBackupToUri(uri: Uri, passphrase: CharArray) {
        val ctx = getApplication<Application>()
        val isEn = _uiState.value.isEnglish
        try {
            val encrypted = VaultCodec.encryptBackup(
                snapshot = GarrasVaultSnapshot(_uiState.value.entries),
                passphrase = passphrase
            )
            ctx.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(encrypted)
                out.flush()
            } ?: error("Cannot open output stream")
            showStatus(
                if (isEn) "Encrypted .noctuavault backup saved"
                else "Respaldo cifrado .noctuavault guardado"
            )
        } catch (e: Exception) {
            showStatus(
                if (isEn) "Export failed: ${e.message}"
                else "Error al exportar: ${e.message}"
            )
        } finally {
            CryptoWipe.wipe(passphrase)
        }
    }

    fun importEncryptedBackupFromUri(uri: Uri, passphrase: CharArray) {
        val ctx = getApplication<Application>()
        val isEn = _uiState.value.isEnglish
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Empty stream")
            val snapshot = VaultCodec.decryptBackup(bytes, passphrase)
            val existingIds = _uiState.value.entries.map { it.id }.toSet()
            val newEntries = snapshot.entries.filterNot { it.id in existingIds }
            persistEntries(_uiState.value.entries + newEntries)
            showStatus(
                if (isEn) "Restored ${newEntries.size} entries from backup"
                else "Se restauraron ${newEntries.size} entradas del respaldo"
            )
        } catch (_: Exception) {
            showStatus(
                if (isEn) "Wrong passphrase or corrupted backup"
                else "Contraseña incorrecta o respaldo dañado"
            )
        } finally {
            CryptoWipe.wipe(passphrase)
        }
    }
}
