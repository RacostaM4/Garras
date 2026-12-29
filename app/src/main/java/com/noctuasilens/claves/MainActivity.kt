package com.noctuasilens.claves

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import com.noctuasilens.claves.ui.home.GarrasHomeScreen
import com.noctuasilens.claves.ui.lock.VaultLockScreen
import com.noctuasilens.claves.ui.onboarding.GarrasOnboardingScreen
import com.noctuasilens.claves.ui.settings.GarrasSettingsScreen
import com.noctuasilens.claves.ui.viewmodel.GarrasScreen
import com.noctuasilens.claves.ui.viewmodel.GarrasViewModel
import com.noctuasilens.core.design.NoctuaTheme
import com.noctuasilens.core.design.branding.NoctuaAppBrand
import com.noctuasilens.core.design.branding.NoctuaBrandSplash
import com.noctuasilens.core.design.designsystem.NoctuaAboutConfig
import com.noctuasilens.core.design.designsystem.NoctuaAboutScreen
import com.noctuasilens.core.design.designsystem.NoctuaFaqItem
import com.noctuasilens.core.design.designsystem.NoctuaHalftoneBackground
import com.noctuasilens.core.design.designsystem.NoctuaHaptics
import com.noctuasilens.core.security.AuthResult
import com.noctuasilens.core.security.BiometricLockHelper
import com.noctuasilens.core.security.SecureScreenEffect

class MainActivity : FragmentActivity() {

    private val viewModel: GarrasViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            var showSplash by rememberSaveable { mutableStateOf(true) }
            val isEn = uiState.isEnglish

            NoctuaTheme(
                mode = uiState.settings.themeMode,
                personality = uiState.settings.personality
            ) {
                SecureScreenEffect(enabled = uiState.settings.flagSecureEnabled)

                NoctuaHalftoneBackground(modifier = Modifier.fillMaxSize()) {
                    when {
                        showSplash -> {
                            NoctuaBrandSplash(
                                brand = NoctuaAppBrand.GARRAS,
                                onFinished = { showSplash = false }
                            )
                        }

                        uiState.isLocked -> {
                            var lockError by remember { mutableStateOf<String?>(null) }

                            val promptBiometric = {
                                lockError = null
                                BiometricLockHelper.authenticate(
                                    activity = this@MainActivity,
                                    title = getString(R.string.vault_unlock_title),
                                    subtitle = getString(R.string.vault_unlock_subtitle)
                                ) { result ->
                                    when (result) {
                                        AuthResult.Success -> {
                                            NoctuaHaptics.securityConfirm(this@MainActivity)
                                            viewModel.unlockVault()
                                        }
                                        AuthResult.Cancelled -> Unit
                                        is AuthResult.Error -> {
                                            lockError = result.message
                                        }
                                    }
                                }
                            }

                            LaunchedEffect(Unit) {
                                promptBiometric()
                            }

                            VaultLockScreen(
                                isEnglish = isEn,
                                statusMessage = lockError,
                                onUnlockClick = promptBiometric
                            )
                        }

                        !uiState.settings.onboardingCompleted || uiState.isReplayingOnboarding -> {
                            GarrasOnboardingScreen(
                                isEnglish = isEn,
                                onFinish = { viewModel.completeOnboarding() }
                            )
                        }

                        uiState.activeScreen == GarrasScreen.ABOUT -> {
                            BackHandler { viewModel.navigateTo(GarrasScreen.SETTINGS) }
                            val aboutConfig = remember {
                                NoctuaAboutConfig(
                                    brand = NoctuaAppBrand.GARRAS,
                                    appName = "Garras",
                                    versionName = "0.1.0-alpha",
                                    versionCode = 1,
                                    privacyPolicyUrl = "https://racostam4.github.io/Garras/privacy.html",
                                    repositoryUrl = "https://github.com/RacostaM4/Garras",
                                    internetPermissionDeclared = false,
                                    faqsEs = listOf(
                                        NoctuaFaqItem(
                                            question = "¿Garras sube mis contraseñas a la nube?",
                                            answer = "No. Garras no declara permiso INTERNET. Toda la bóveda se cifra y guarda únicamente en tu dispositivo con AES-256-GCM."
                                        ),
                                        NoctuaFaqItem(
                                            question = "¿Cómo funciona el Autofill anti-phishing?",
                                            answer = "Garras valida de forma estricta el paquete Android o dominio web exacto y rechaza sitios similares como evil-banco.com."
                                        ),
                                        NoctuaFaqItem(
                                            question = "¿Qué pasa si la bóveda está bloqueada?",
                                            answer = "Autofill se cierra de inmediato (fail-closed) y no expone ninguna credencial hasta que desbloquees la app."
                                        ),
                                        NoctuaFaqItem(
                                            question = "¿Cómo respaldo mis contraseñas?",
                                            answer = "Desde Ajustes puedes exportar un archivo portátil .noctuavault cifrado con PBKDF2-HMAC-SHA256 (310,000 iteraciones) y AES-256-GCM."
                                        )
                                    ),
                                    faqsEn = listOf(
                                        NoctuaFaqItem(
                                            question = "Does Garras upload my passwords to the cloud?",
                                            answer = "No. Garras declares zero INTERNET permission. Your vault is encrypted and stored strictly on this device using AES-256-GCM."
                                        ),
                                        NoctuaFaqItem(
                                            question = "How does anti-phishing Autofill work?",
                                            answer = "Garras strictly validates exact Android package names and web domains, rejecting lookalike sites like evil-bank.com."
                                        ),
                                        NoctuaFaqItem(
                                            question = "What happens when the vault is locked?",
                                            answer = "Autofill fails closed immediately and never exposes credentials until you unlock Garras."
                                        ),
                                        NoctuaFaqItem(
                                            question = "How do I back up my vault?",
                                            answer = "From Settings you can export a portable .noctuavault backup encrypted with PBKDF2-HMAC-SHA256 (310,000 iterations) and AES-256-GCM."
                                        )
                                    )
                                )
                            }
                            NoctuaAboutScreen(
                                config = aboutConfig,
                                isEnglish = isEn,
                                onBack = { viewModel.navigateTo(GarrasScreen.SETTINGS) },
                                onReplayGuide = { viewModel.replayGuideAndTour() }
                            )
                        }

                        uiState.activeScreen == GarrasScreen.SETTINGS -> {
                            BackHandler { viewModel.navigateTo(GarrasScreen.HOME) }
                            GarrasSettingsScreen(
                                settings = uiState.settings,
                                onBack = { viewModel.navigateTo(GarrasScreen.HOME) },
                                onLanguageSelected = viewModel::setLanguage,
                                onPersonalitySelected = viewModel::setPersonality,
                                onThemeSelected = viewModel::setThemeMode,
                                onBiometricChanged = viewModel::setBiometricLockEnabled,
                                onAutoLockChanged = viewModel::setAutoLockTimeoutMs,
                                onClipboardClearChanged = viewModel::setClipboardAutoClearMs,
                                onFlagSecureChanged = viewModel::setFlagSecureEnabled,
                                onAutofillInAppChanged = viewModel::setAutofillEnabledInApp,
                                onImportCsvUri = viewModel::importCsvFromUri,
                                onExportBackup = viewModel::exportEncryptedBackupToUri,
                                onImportBackup = viewModel::importEncryptedBackupFromUri,
                                onReplayGuide = viewModel::replayGuideAndTour,
                                onOpenAbout = { viewModel.navigateTo(GarrasScreen.ABOUT) }
                            )
                        }

                        else -> {
                            GarrasHomeScreen(
                                uiState = uiState,
                                onSearchChange = viewModel::setSearchQuery,
                                onFilterSelect = viewModel::setFilter,
                                onSaveEntry = viewModel::upsertEntry,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeleteEntry = viewModel::deleteEntry,
                                onLockNow = viewModel::lockVaultNow,
                                onOpenSettings = { viewModel.navigateTo(GarrasScreen.SETTINGS) },
                                onStatusMessage = viewModel::showStatus,
                                onClearStatusMessage = viewModel::clearStatusMessage,
                                onSpotlightFinished = viewModel::completeSpotlightTour
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        viewModel.onUserInteraction()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackground()
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForeground()
    }
}
