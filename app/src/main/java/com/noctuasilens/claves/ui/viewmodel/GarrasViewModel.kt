package com.noctuasilens.claves.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.noctuasilens.claves.autofill.GarrasVaultMemoryBridge
import com.noctuasilens.claves.data.settings.SettingsRepository
import com.noctuasilens.claves.data.storage.EncryptedPasswordVaultRepository
import com.noctuasilens.claves.data.storage.ImportFormat
import com.noctuasilens.claves.data.storage.UniversalPasswordImporter
import com.noctuasilens.claves.data.storage.VaultCodec
import com.noctuasilens.claves.domain.PasswordHealthAnalyzer
import com.noctuasilens.claves.domain.VaultHealthReport
import com.noctuasilens.claves.domain.model.GarrasLanguage
import com.noctuasilens.claves.domain.model.GarrasSettings
import com.noctuasilens.claves.domain.model.GarrasVaultSnapshot
import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import com.noctuasilens.core.crypto.CryptoWipe
import com.noctuasilens.core.crypto.DuressPinManager
import com.noctuasilens.core.crypto.DuressPinOutcome
import com.noctuasilens.core.crypto.DuressPinRecord
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import com.noctuasilens.core.security.BiometricCapability
import com.noctuasilens.core.security.BiometricLockHelper
import com.noctuasilens.core.security.InactivityLockManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayOutputStream
import java.io.InputStream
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
    val isDuressMode: Boolean = false,
    val vaultLoadFailed: Boolean = false,
    val duressPinConfigured: Boolean = false,
    val pinLockoutUntilMs: Long = 0L,
    val healthReport: VaultHealthReport = PasswordHealthAnalyzer.analyzeVault(emptyList()),
    val statusMessage: String? = null,
    val isReplayingOnboarding: Boolean = false,
    val spotlightTrigger: Int = 0,
    val pendingShortcutAction: String? = null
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
    private var duressPinRecord: DuressPinRecord? =
        DuressPinManager.decode(settingsRepo.loadDuressPinRecord())
    private var pinFailedAttempts: Int = settingsRepo.loadPinFailedAttempts()
    private var pinLockoutUntilMs: Long = settingsRepo.loadPinLockoutUntilMs()
    private val biometricAvailable =
        BiometricLockHelper.checkCapability(application) == BiometricCapability.AVAILABLE
    private val startLocked = (initialSettings.biometricLockEnabled && biometricAvailable) ||
        (duressPinRecord != null)

    private var lockManager = InactivityLockManager(
        timeoutMs = initialSettings.autoLockTimeoutMs,
        startLocked = startLocked
    )

    private val _uiState = MutableStateFlow(
        GarrasUiState(
            settings = initialSettings,
            isLocked = startLocked,
            duressPinConfigured = duressPinRecord != null,
            pinLockoutUntilMs = pinLockoutUntilMs
        )
    )
    val uiState: StateFlow<GarrasUiState> = _uiState.asStateFlow()

    init {
        GarrasVaultMemoryBridge.setAutofillEnabled(initialSettings.autofillEnabledInApp)
        GarrasVaultMemoryBridge.setDuressMode(false)
        if (!startLocked) {
            loadVaultEntriesIntoMemory()
        } else {
            GarrasVaultMemoryBridge.clear()
        }
    }

    private fun loadVaultEntriesIntoMemory() {
        runCatching { vaultRepo.loadSnapshot().entries }
            .onSuccess { loaded ->
                GarrasVaultMemoryBridge.setDuressMode(false)
                GarrasVaultMemoryBridge.updateUnlockedEntries(loaded)
                _uiState.update {
                    it.copy(
                        entries = loaded,
                        isDuressMode = false,
                        vaultLoadFailed = false,
                        healthReport = PasswordHealthAnalyzer.analyzeVault(loaded)
                    )
                }
            }
            .onFailure {
                val isEn = _uiState.value.isEnglish
                GarrasVaultMemoryBridge.setDuressMode(false)
                GarrasVaultMemoryBridge.clear()
                _uiState.update {
                    it.copy(
                        entries = emptyList(),
                        isDuressMode = false,
                        vaultLoadFailed = true,
                        healthReport = PasswordHealthAnalyzer.analyzeVault(emptyList()),
                        statusMessage = if (isEn) {
                            "Could not decrypt vault. Writes disabled to protect existing data."
                        } else {
                            "No se pudo descifrar la bóveda. Se bloqueó el guardado para proteger tus datos."
                        }
                    )
                }
            }
    }

    private fun persistEntries(entries: List<VaultEntry>): Boolean {
        val state = _uiState.value
        val isEn = state.isEnglish
        if (state.isDuressMode) {
            // Decoy mode: never mutate the real encrypted vault on disk or expose to Autofill.
            _uiState.update {
                it.copy(
                    entries = entries,
                    healthReport = PasswordHealthAnalyzer.analyzeVault(entries)
                )
            }
            return true
        }
        if (state.vaultLoadFailed) {
            showStatus(
                if (isEn) "Vault is read-only after load error"
                else "La bóveda está en solo lectura tras un error de carga"
            )
            return false
        }
        return runCatching { vaultRepo.saveSnapshot(GarrasVaultSnapshot(entries)) }
            .onSuccess {
                GarrasVaultMemoryBridge.updateUnlockedEntries(entries)
                _uiState.update {
                    it.copy(
                        entries = entries,
                        healthReport = PasswordHealthAnalyzer.analyzeVault(entries)
                    )
                }
            }
            .onFailure {
                showStatus(
                    if (isEn) "Could not save vault changes"
                    else "No se pudieron guardar los cambios en la bóveda"
                )
            }
            .isSuccess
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

    private fun resetPinBackoff() {
        pinFailedAttempts = 0
        pinLockoutUntilMs = 0L
        settingsRepo.clearPinBackoffState()
    }

    fun unlockVault() {
        resetPinBackoff()
        lockManager.unlock()
        loadVaultEntriesIntoMemory()
        _uiState.update {
            it.copy(
                isLocked = false,
                isDuressMode = false,
                pinLockoutUntilMs = 0L,
                statusMessage = if (it.vaultLoadFailed) it.statusMessage else null
            )
        }
    }

    fun verifyUnlockPin(pin: CharArray): Boolean {
        val record = duressPinRecord ?: run {
            CryptoWipe.wipe(pin)
            return false
        }
        val now = System.currentTimeMillis()
        val isEn = _uiState.value.isEnglish
        if (pinLockoutUntilMs > now) {
            CryptoWipe.wipe(pin)
            val remainingMs = (pinLockoutUntilMs - now).coerceAtMost(PIN_MAX_COOLDOWN_MS)
            val remainingSec = (remainingMs + 999L) / 1000L
            _uiState.update {
                it.copy(
                    pinLockoutUntilMs = pinLockoutUntilMs,
                    statusMessage = if (isEn) {
                        "Too many attempts. Try again in ${remainingSec}s"
                    } else {
                        "Demasiados intentos. Reintenta en ${remainingSec}s"
                    }
                )
            }
            return false
        }

        return try {
            when (DuressPinManager.verify(record, pin)) {
                DuressPinOutcome.PRIMARY_UNLOCK -> {
                    unlockVault()
                    true
                }
                DuressPinOutcome.DURESS_UNLOCK -> {
                    resetPinBackoff()
                    lockManager.unlock()
                    GarrasVaultMemoryBridge.setDuressMode(true)
                    GarrasVaultMemoryBridge.clear()
                    _uiState.update {
                        it.copy(
                            isLocked = false,
                            isDuressMode = true,
                            pinLockoutUntilMs = 0L,
                            statusMessage = null,
                            entries = emptyList(),
                            activeScreen = GarrasScreen.HOME,
                            healthReport = PasswordHealthAnalyzer.analyzeVault(emptyList())
                        )
                    }
                    true
                }
                DuressPinOutcome.INVALID -> {
                    pinFailedAttempts += 1
                    var statusMsg: String? = null
                    if (pinFailedAttempts >= PIN_MAX_FREE_ATTEMPTS) {
                        val exponent = (pinFailedAttempts - PIN_MAX_FREE_ATTEMPTS).coerceIn(0, 5)
                        val cooldownMs = minOf(PIN_MAX_COOLDOWN_MS, PIN_BASE_COOLDOWN_MS shl exponent)
                        pinLockoutUntilMs = now + cooldownMs
                        val cooldownSec = cooldownMs / 1000L
                        statusMsg = if (isEn) {
                            "Too many attempts. Try again in ${cooldownSec}s"
                        } else {
                            "Demasiados intentos. Reintenta en ${cooldownSec}s"
                        }
                    }
                    settingsRepo.savePinBackoffState(pinFailedAttempts, pinLockoutUntilMs)
                    _uiState.update {
                        it.copy(
                            pinLockoutUntilMs = pinLockoutUntilMs,
                            statusMessage = statusMsg
                        )
                    }
                    false
                }
            }
        } finally {
            CryptoWipe.wipe(pin)
        }
    }

    fun configureDuressPin(primaryPin: CharArray, duressPin: CharArray): Boolean {
        if (_uiState.value.isDuressMode) {
            CryptoWipe.wipe(primaryPin)
            CryptoWipe.wipe(duressPin)
            return false
        }
        val isEn = _uiState.value.isEnglish
        return try {
            val record = DuressPinManager.createRecord(primaryPin = primaryPin, duressPin = duressPin)
            duressPinRecord = record
            settingsRepo.saveDuressPinRecord(DuressPinManager.encode(record))
            _uiState.update { it.copy(duressPinConfigured = true) }
            showStatus(
                if (isEn) "Duress PIN configured"
                else "PIN de coacción configurado"
            )
            true
        } catch (_: Exception) {
            showStatus(
                if (isEn) "Invalid PINs (use different PINs of at least 4 characters)"
                else "PINs no válidos (usa PINs distintos de al menos 4 caracteres)"
            )
            false
        } finally {
            CryptoWipe.wipe(primaryPin)
            CryptoWipe.wipe(duressPin)
        }
    }

    fun clearDuressPin() {
        if (_uiState.value.isDuressMode) {
            return
        }
        val isEn = _uiState.value.isEnglish
        duressPinRecord = null
        settingsRepo.saveDuressPinRecord(null)
        _uiState.update { it.copy(duressPinConfigured = false, isDuressMode = false) }
        showStatus(
            if (isEn) "Duress PIN removed"
            else "PIN de coacción eliminado"
        )
    }

    fun setPendingShortcutAction(action: String?) {
        if (!action.isNullOrBlank()) {
            _uiState.update { it.copy(pendingShortcutAction = action, activeScreen = GarrasScreen.HOME) }
        }
    }

    fun consumePendingShortcutAction() {
        _uiState.update { it.copy(pendingShortcutAction = null) }
    }

    fun lockVaultNow() {
        if (!_uiState.value.settings.biometricLockEnabled && duressPinRecord == null) return
        lockManager.lockNow()
        GarrasVaultMemoryBridge.setDuressMode(false)
        GarrasVaultMemoryBridge.clear()
        _uiState.update { it.copy(isLocked = true, isDuressMode = false, entries = emptyList()) }
    }

    fun onUserInteraction() {
        lockManager.onUserInteraction()
        val lockingActive = _uiState.value.settings.biometricLockEnabled || duressPinRecord != null
        if (lockManager.isLocked && lockingActive && !_uiState.value.isLocked) {
            GarrasVaultMemoryBridge.setDuressMode(false)
            GarrasVaultMemoryBridge.clear()
            _uiState.update { it.copy(isLocked = true, isDuressMode = false, entries = emptyList()) }
        }
    }

    fun onAppBackground() {
        if (_uiState.value.settings.biometricLockEnabled || duressPinRecord != null) {
            lockManager.onBackground()
        }
    }

    fun onAppForeground() {
        val lockingActive = _uiState.value.settings.biometricLockEnabled || duressPinRecord != null
        if (lockingActive && lockManager.onForeground()) {
            GarrasVaultMemoryBridge.setDuressMode(false)
            GarrasVaultMemoryBridge.clear()
            _uiState.update { it.copy(isLocked = true, isDuressMode = false, entries = emptyList()) }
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

    private fun readBytesWithLimit(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8 * 1024)
        val output = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            if (read > maxBytes - total) {
                throw IllegalArgumentException("File exceeds maximum allowed size")
            }
            total += read
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    fun importCsvFromUri(uri: Uri) {
        val ctx = getApplication<Application>()
        val isEn = _uiState.value.isEnglish
        runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                readBytesWithLimit(stream, UniversalPasswordImporter.MAX_IMPORT_BYTES)
            } ?: error("Empty stream")
            val result = UniversalPasswordImporter.detectAndImport(bytes, fileName = uri.lastPathSegment)
            if (result.entries.isEmpty()) {
                showStatus(
                    if (isEn) "No valid entries found in file"
                    else "No se encontraron entradas válidas en el archivo"
                )
                return
            }
            val merged = _uiState.value.entries + result.entries
            if (!persistEntries(merged)) return
            val formatLabel = when (result.format) {
                ImportFormat.BITWARDEN_JSON -> "Bitwarden JSON"
                ImportFormat.KEEPASS_XML -> "KeePass XML"
                ImportFormat.KEEPASS_CSV -> "KeePass CSV"
                ImportFormat.CHROME_CSV -> "CSV"
                ImportFormat.UNKNOWN -> "file"
            }
            showStatus(
                if (isEn) "Imported ${result.entries.size} entries ($formatLabel)"
                else "Se importaron ${result.entries.size} entradas ($formatLabel)"
            )
        }.onFailure {
            showStatus(
                if (isEn) "Import failed: invalid or oversized file"
                else "Error al importar: archivo inválido o demasiado grande"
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
                if (isEn) "Encrypted Argon2id .noctuavault backup saved"
                else "Respaldo cifrado Argon2id .noctuavault guardado"
            )
        } catch (_: Exception) {
            showStatus(
                if (isEn) "Export failed. Check destination and passphrase."
                else "Error al exportar. Verifica el destino y la contraseña."
            )
        } finally {
            CryptoWipe.wipe(passphrase)
        }
    }

    fun importEncryptedBackupFromUri(uri: Uri, passphrase: CharArray) {
        val ctx = getApplication<Application>()
        val isEn = _uiState.value.isEnglish
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                readBytesWithLimit(stream, VaultCodec.MAX_BACKUP_BYTES)
            } ?: error("Empty stream")
            val snapshot = VaultCodec.decryptBackup(bytes, passphrase)
            val existingIds = _uiState.value.entries.map { it.id }.toSet()
            val newEntries = snapshot.entries.filterNot { it.id in existingIds }
            if (!persistEntries(_uiState.value.entries + newEntries)) return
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

    companion object {
        private const val PIN_MAX_FREE_ATTEMPTS = 5
        private const val PIN_BASE_COOLDOWN_MS = 30_000L
        private const val PIN_MAX_COOLDOWN_MS = 15L * 60L * 1000L
    }
}
