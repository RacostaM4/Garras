package com.noctuasilens.claves.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.noctuasilens.claves.domain.model.GarrasLanguage
import com.noctuasilens.claves.domain.model.GarrasSettings
import com.noctuasilens.core.design.NoctuaThemeMode
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.designsystem.NoctuaGroupedSurface
import com.noctuasilens.core.design.designsystem.NoctuaListRow
import com.noctuasilens.core.design.designsystem.NoctuaPersonality
import com.noctuasilens.core.design.designsystem.NoctuaPersonalitySelector
import com.noctuasilens.core.design.designsystem.NoctuaSectionHeader
import com.noctuasilens.core.design.designsystem.NoctuaSegmentedFilter
import com.noctuasilens.core.design.designsystem.NoctuaSurfaceDivider
import com.noctuasilens.core.design.designsystem.rememberNoctuaHaptics
import com.noctuasilens.core.security.BiometricCapability
import com.noctuasilens.core.security.BiometricLockHelper

private enum class PassphraseDialogMode {
    EXPORT,
    IMPORT
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarrasSettingsScreen(
    settings: GarrasSettings,
    onBack: () -> Unit,
    onLanguageSelected: (GarrasLanguage) -> Unit,
    onPersonalitySelected: (NoctuaPersonality) -> Unit,
    onThemeSelected: (NoctuaThemeMode) -> Unit,
    onBiometricChanged: (Boolean) -> Unit,
    onAutoLockChanged: (Long) -> Unit,
    onClipboardClearChanged: (Long) -> Unit,
    onFlagSecureChanged: (Boolean) -> Unit,
    onAutofillInAppChanged: (Boolean) -> Unit,
    onImportCsvUri: (Uri) -> Unit,
    onExportBackup: (Uri, CharArray) -> Unit,
    onImportBackup: (Uri, CharArray) -> Unit,
    onReplayGuide: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val colors = NoctuaThemeTokens.colors
    val context = LocalContext.current
    val haptics = rememberNoctuaHaptics()
    val isEn = settings.language == GarrasLanguage.EN
    val biometricReady = remember(context) {
        BiometricLockHelper.checkCapability(context) == BiometricCapability.AVAILABLE
    }

    var pendingPassphraseMode by remember { mutableStateOf<PassphraseDialogMode?>(null) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportCsvUri(uri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingPassphraseMode = PassphraseDialogMode.EXPORT
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingUri = uri
            pendingPassphraseMode = PassphraseDialogMode.IMPORT
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = colors.textPrimary,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (isEn) "Back" else "Volver"
                            )
                        }
                    },
                    title = {
                        Text(
                            text = if (isEn) "Settings" else "Ajustes",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
                HorizontalDivider(
                    color = colors.subtleDivider,
                    thickness = NoctuaThemeTokens.surfaceStyle.dividerThickness
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = NoctuaThemeTokens.spacing.screenHorizontal,
                    vertical = 12.dp
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            NoctuaSectionHeader(title = if (isEn) "Language" else "Idioma")
            NoctuaSegmentedFilter(
                options = listOf("Español", "English"),
                selectedIndex = if (isEn) 1 else 0,
                onOptionSelected = { idx ->
                    onLanguageSelected(if (idx == 1) GarrasLanguage.EN else GarrasLanguage.ES)
                }
            )

            NoctuaSectionHeader(title = if (isEn) "Visual personality" else "Personalidad visual")
            NoctuaPersonalitySelector(
                selectedPersonality = settings.personality,
                onSelectPersonality = onPersonalitySelected,
                classicTitle = if (isEn) "Classic" else "Clásica",
                classicSubtitle = if (isEn) "Sober obsidian" else "Obsidiana sobria",
                mangaTitle = "Manga",
                mangaSubtitle = if (isEn) "Ink & halftone" else "Tinta y trama",
                tacticalTitle = if (isEn) "Tactical" else "Táctico",
                tacticalSubtitle = if (isEn) "Dark HUD" else "HUD oscuro"
            )

            NoctuaSectionHeader(title = if (isEn) "Appearance" else "Apariencia")
            val themeModes = listOf(
                NoctuaThemeMode.DARK,
                NoctuaThemeMode.LIGHT,
                NoctuaThemeMode.AMOLED,
                NoctuaThemeMode.EMERALD
            )
            val themeLabels = if (isEn) {
                listOf("Dark", "Light", "AMOLED", "Emerald")
            } else {
                listOf("Oscuro", "Claro", "AMOLED", "Esmeralda")
            }
            NoctuaSegmentedFilter(
                options = themeLabels,
                selectedIndex = themeModes.indexOf(settings.themeMode).coerceAtLeast(0),
                onOptionSelected = { onThemeSelected(themeModes[it]) }
            )

            NoctuaSectionHeader(title = if (isEn) "Android Autofill" else "Autofill de Android")
            NoctuaGroupedSurface(modifier = Modifier.fillMaxWidth()) {
                NoctuaListRow(
                    title = if (isEn) "Enable Garras as Autofill service" else "Activar Garras como servicio Autofill",
                    subtitle = if (isEn) "Opens Android system settings to select Garras." else "Abre los ajustes del sistema para elegir Garras.",
                    icon = Icons.Rounded.VpnKey,
                    iconTint = colors.primary,
                    onClick = {
                        haptics.subtlePress()
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }.onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        }
                    }
                )
                NoctuaSurfaceDivider(startIndent = 52.dp)
                NoctuaListRow(
                    title = if (isEn) "Serve matches while unlocked" else "Responder mientras está desbloqueada",
                    subtitle = if (isEn) "Always fails closed when the vault is locked." else "Siempre se bloquea cuando cierras la bóveda.",
                    icon = Icons.Rounded.VpnKey,
                    iconTint = colors.textSecondary,
                    trailingControl = {
                        Switch(
                            checked = settings.autofillEnabledInApp,
                            onCheckedChange = onAutofillInAppChanged,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimary,
                                checkedTrackColor = colors.primary
                            )
                        )
                    }
                )
            }

            NoctuaSectionHeader(title = if (isEn) "Vault security" else "Seguridad de la bóveda")
            NoctuaGroupedSurface(modifier = Modifier.fillMaxWidth()) {
                NoctuaListRow(
                    title = if (isEn) "Biometric / PIN lock" else "Bloqueo biométrico / PIN",
                    subtitle = if (isEn) "Require fingerprint, face or device PIN on open." else "Exige huella, rostro o PIN del sistema al abrir.",
                    icon = Icons.Rounded.Fingerprint,
                    iconTint = colors.primary,
                    trailingControl = {
                        Switch(
                            checked = settings.biometricLockEnabled,
                            onCheckedChange = { want ->
                                if (!want || biometricReady) {
                                    onBiometricChanged(want)
                                }
                            },
                            enabled = biometricReady || settings.biometricLockEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimary,
                                checkedTrackColor = colors.primary
                            )
                        )
                    }
                )
                NoctuaSurfaceDivider(startIndent = 52.dp)
                NoctuaListRow(
                    title = if (isEn) "Screen capture protection" else "Bloqueo de capturas (FLAG_SECURE)",
                    subtitle = if (isEn) "Prevents screenshots and hides app preview in recents." else "Impide capturas y oculta la vista en recientes.",
                    icon = Icons.Rounded.Screenshot,
                    iconTint = colors.primary,
                    trailingControl = {
                        Switch(
                            checked = settings.flagSecureEnabled,
                            onCheckedChange = onFlagSecureChanged,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimary,
                                checkedTrackColor = colors.primary
                            )
                        )
                    }
                )
            }

            NoctuaSectionHeader(title = if (isEn) "Auto-lock timeout" else "Tiempo de autobloqueo")
            val lockOptions = listOf(0L, 60_000L, 300_000L)
            val lockLabels = if (isEn) listOf("Immediate", "1 min", "5 min") else listOf("Inmediato", "1 min", "5 min")
            NoctuaSegmentedFilter(
                options = lockLabels,
                selectedIndex = lockOptions.indexOf(settings.autoLockTimeoutMs).coerceAtLeast(1),
                onOptionSelected = { onAutoLockChanged(lockOptions[it]) }
            )

            NoctuaSectionHeader(title = if (isEn) "Clipboard auto-clear" else "Auto-limpieza de portapapeles")
            val clipOptions = listOf(30_000L, 45_000L, 60_000L)
            NoctuaSegmentedFilter(
                options = listOf("30s", "45s", "60s"),
                selectedIndex = clipOptions.indexOf(settings.clipboardAutoClearMs).coerceAtLeast(1),
                onOptionSelected = { onClipboardClearChanged(clipOptions[it]) }
            )

            NoctuaSectionHeader(title = if (isEn) "Import & encrypted backup" else "Importación y respaldo cifrado")
            NoctuaGroupedSurface(modifier = Modifier.fillMaxWidth()) {
                NoctuaListRow(
                    title = if (isEn) "Import CSV (Chrome / Firefox / Bitwarden)" else "Importar CSV (Chrome / Firefox / Bitwarden)",
                    subtitle = if (isEn) "Parsed 100% locally (2 MB limit)." else "Procesado 100% local (límite 2 MB).",
                    icon = Icons.Rounded.UploadFile,
                    iconTint = colors.primary,
                    onClick = { csvImportLauncher.launch(arrayOf("text/*", "application/csv")) }
                )
                NoctuaSurfaceDivider(startIndent = 52.dp)
                NoctuaListRow(
                    title = if (isEn) "Export encrypted .noctuavault" else "Exportar respaldo .noctuavault",
                    subtitle = if (isEn) "PBKDF2 310k + AES-256-GCM." else "PBKDF2 310k + AES-256-GCM.",
                    icon = Icons.Rounded.FileDownload,
                    iconTint = colors.primary,
                    onClick = { exportBackupLauncher.launch("garras_backup.noctuavault") }
                )
                NoctuaSurfaceDivider(startIndent = 52.dp)
                NoctuaListRow(
                    title = if (isEn) "Import encrypted .noctuavault" else "Importar respaldo .noctuavault",
                    subtitle = if (isEn) "Merge entries from a portable backup." else "Fusiona entradas de un respaldo portátil.",
                    icon = Icons.Rounded.FileUpload,
                    iconTint = colors.textSecondary,
                    onClick = { importBackupLauncher.launch(arrayOf("*/*")) }
                )
            }

            NoctuaSectionHeader(title = if (isEn) "Help & legal" else "Ayuda y legal")
            NoctuaGroupedSurface(modifier = Modifier.fillMaxWidth()) {
                NoctuaListRow(
                    title = if (isEn) "Replay welcome & tour" else "Repetir bienvenida y recorrido",
                    icon = Icons.Rounded.Explore,
                    iconTint = colors.primary,
                    onClick = onReplayGuide
                )
                NoctuaSurfaceDivider(startIndent = 52.dp)
                NoctuaListRow(
                    title = if (isEn) "About Garras & Support" else "Acerca de Garras y Soporte",
                    subtitle = "v0.1.0 · Zero INTERNET · Noctua Security",
                    icon = Icons.Rounded.Info,
                    iconTint = colors.primary,
                    onClick = onOpenAbout
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    val dialogMode = pendingPassphraseMode
    val targetUri = pendingUri
    if (dialogMode != null && targetUri != null) {
        PassphrasePromptDialog(
            isExport = dialogMode == PassphraseDialogMode.EXPORT,
            isEnglish = isEn,
            flagSecureEnabled = settings.flagSecureEnabled,
            onDismiss = {
                pendingPassphraseMode = null
                pendingUri = null
            },
            onConfirm = { chars ->
                if (dialogMode == PassphraseDialogMode.EXPORT) {
                    onExportBackup(targetUri, chars)
                } else {
                    onImportBackup(targetUri, chars)
                }
                pendingPassphraseMode = null
                pendingUri = null
            }
        )
    }
}

@Composable
private fun PassphrasePromptDialog(
    isExport: Boolean,
    isEnglish: Boolean,
    flagSecureEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (CharArray) -> Unit
) {
    val colors = NoctuaThemeTokens.colors
    var passphrase by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        title = {
            if (flagSecureEnabled) {
                val window = (LocalView.current.parent as? DialogWindowProvider)?.window
                SideEffect {
                    window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            Text(
                text = when {
                    isExport && isEnglish -> "Encrypt backup"
                    isExport -> "Cifrar respaldo"
                    isEnglish -> "Decrypt backup"
                    else -> "Descifrar respaldo"
                },
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isEnglish) {
                        "Enter a strong passphrase for this .noctuavault file."
                    } else {
                        "Ingresa una frase de contraseña segura para este archivo .noctuavault."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text(if (isEnglish) "Passphrase" else "Contraseña") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isEnglish) "Cancel" else "Cancelar", color = colors.textSecondary)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chars = passphrase.toCharArray()
                    passphrase = ""
                    onConfirm(chars)
                },
                enabled = passphrase.length >= 4,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                )
            ) {
                Text(if (isEnglish) "Continue" else "Continuar", fontWeight = FontWeight.Bold)
            }
        }
    )
}
