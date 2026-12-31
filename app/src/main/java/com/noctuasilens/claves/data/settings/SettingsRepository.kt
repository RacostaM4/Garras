package com.noctuasilens.claves.data.settings

import android.content.Context
import com.noctuasilens.claves.domain.model.GarrasLanguage
import com.noctuasilens.claves.domain.model.GarrasSettings
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import java.util.Locale

class SettingsRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): GarrasSettings {
        val defaultLang = if (Locale.getDefault().language.startsWith("en")) {
            GarrasLanguage.EN
        } else {
            GarrasLanguage.ES
        }
        val lang = prefs.getString(KEY_LANGUAGE, defaultLang.name)
            ?.let { runCatching { GarrasLanguage.valueOf(it) }.getOrNull() }
            ?: defaultLang

        val theme = prefs.getString(KEY_THEME, NoctuaThemeMode.DARK.name)
            ?.let { runCatching { NoctuaThemeMode.valueOf(it) }.getOrNull() }
            ?: NoctuaThemeMode.DARK

        val personality = prefs.getString(KEY_PERSONALITY, NoctuaPersonality.CLASSIC.name)
            ?.let { runCatching { NoctuaPersonality.valueOf(it) }.getOrNull() }
            ?: NoctuaPersonality.CLASSIC

        return GarrasSettings(
            language = lang,
            themeMode = theme,
            personality = personality,
            biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false),
            autoLockTimeoutMs = prefs.getLong(KEY_AUTO_LOCK_MS, 60_000L),
            clipboardAutoClearMs = prefs.getLong(KEY_CLIPBOARD_CLEAR_MS, 45_000L),
            flagSecureEnabled = prefs.getBoolean(KEY_FLAG_SECURE, true),
            autofillEnabledInApp = prefs.getBoolean(KEY_AUTOFILL_IN_APP, true),
            onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_DONE, false),
            spotlightTourCompleted = prefs.getBoolean(KEY_SPOTLIGHT_DONE, false)
        )
    }

    fun save(settings: GarrasSettings) {
        prefs.edit()
            .putString(KEY_LANGUAGE, settings.language.name)
            .putString(KEY_THEME, settings.themeMode.name)
            .putString(KEY_PERSONALITY, settings.personality.name)
            .putBoolean(KEY_BIOMETRIC_LOCK, settings.biometricLockEnabled)
            .putLong(KEY_AUTO_LOCK_MS, settings.autoLockTimeoutMs)
            .putLong(KEY_CLIPBOARD_CLEAR_MS, settings.clipboardAutoClearMs)
            .putBoolean(KEY_FLAG_SECURE, settings.flagSecureEnabled)
            .putBoolean(KEY_AUTOFILL_IN_APP, settings.autofillEnabledInApp)
            .putBoolean(KEY_ONBOARDING_DONE, settings.onboardingCompleted)
            .putBoolean(KEY_SPOTLIGHT_DONE, settings.spotlightTourCompleted)
            .apply()
    }

    fun loadDuressPinRecord(): String? = prefs.getString(KEY_DURESS_PIN_RECORD, null)

    fun saveDuressPinRecord(encoded: String?) {
        prefs.edit().apply {
            if (encoded.isNullOrBlank()) {
                remove(KEY_DURESS_PIN_RECORD)
            } else {
                putString(KEY_DURESS_PIN_RECORD, encoded)
            }
        }.apply()
    }

    fun loadPinFailedAttempts(): Int = prefs.getInt(KEY_PIN_FAILED_ATTEMPTS, 0)

    fun loadPinLockoutUntilMs(): Long = prefs.getLong(KEY_PIN_LOCKOUT_UNTIL_MS, 0L)

    fun savePinBackoffState(failedAttempts: Int, lockoutUntilMs: Long) {
        prefs.edit()
            .putInt(KEY_PIN_FAILED_ATTEMPTS, failedAttempts)
            .putLong(KEY_PIN_LOCKOUT_UNTIL_MS, lockoutUntilMs)
            .apply()
    }

    fun clearPinBackoffState() {
        prefs.edit()
            .remove(KEY_PIN_FAILED_ATTEMPTS)
            .remove(KEY_PIN_LOCKOUT_UNTIL_MS)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "garras_settings"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_PERSONALITY = "personality"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_AUTO_LOCK_MS = "auto_lock_ms"
        private const val KEY_CLIPBOARD_CLEAR_MS = "clipboard_clear_ms"
        private const val KEY_FLAG_SECURE = "flag_secure"
        private const val KEY_AUTOFILL_IN_APP = "autofill_in_app"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        private const val KEY_SPOTLIGHT_DONE = "spotlight_done"
        private const val KEY_DURESS_PIN_RECORD = "duress_pin_record_v1"
        private const val KEY_PIN_FAILED_ATTEMPTS = "pin_failed_attempts"
        private const val KEY_PIN_LOCKOUT_UNTIL_MS = "pin_lockout_until_ms"
    }
}
