package com.noctuasilens.claves.domain.model

import androidx.compose.runtime.Immutable
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import kotlinx.serialization.Serializable

@Serializable
enum class VaultEntryType {
    LOGIN,
    CARD,
    NOTE
}

@Serializable
enum class GarrasLanguage(val code: String) {
    ES("es"),
    EN("en")
}

@Immutable
@Serializable
data class VaultEntry(
    val id: String,
    val type: VaultEntryType = VaultEntryType.LOGIN,
    val title: String,
    val username: String = "",
    val password: String = "",
    val url: String = "",
    val packageName: String = "",
    val cardHolder: String = "",
    val cardNumber: String = "",
    val cardExpiry: String = "",
    val cardCvv: String = "",
    val notes: String = "",
    val totpSecret: String = "",
    val recoveryCodes: String = "",
    val category: String = "",
    val isFavorite: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Immutable
@Serializable
data class GarrasVaultSnapshot(
    val entries: List<VaultEntry> = emptyList()
)

@Immutable
data class GarrasSettings(
    val language: GarrasLanguage = GarrasLanguage.ES,
    val themeMode: NoctuaThemeMode = NoctuaThemeMode.DARK,
    val personality: NoctuaPersonality = NoctuaPersonality.CLASSIC,
    val biometricLockEnabled: Boolean = false,
    val autoLockTimeoutMs: Long = 60_000L,
    val clipboardAutoClearMs: Long = 45_000L,
    val flagSecureEnabled: Boolean = true,
    val autofillEnabledInApp: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val spotlightTourCompleted: Boolean = false
)
