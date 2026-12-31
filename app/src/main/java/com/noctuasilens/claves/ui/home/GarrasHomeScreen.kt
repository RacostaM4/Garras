package com.noctuasilens.claves.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.noctuasilens.claves.domain.EmbeddedTotpGenerator
import com.noctuasilens.claves.domain.PasswordHealthAnalyzer
import com.noctuasilens.claves.domain.PasswordStrengthLevel
import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import kotlinx.coroutines.delay
import com.noctuasilens.claves.ui.editor.VaultEntryEditorDialog
import com.noctuasilens.claves.ui.generator.GeneratorSheet
import com.noctuasilens.claves.ui.health.VaultHealthSheet
import com.noctuasilens.claves.ui.viewmodel.GarrasUiState
import com.noctuasilens.claves.ui.viewmodel.VaultFilter
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.designsystem.LocalNoctuaSpotlightController
import com.noctuasilens.core.design.designsystem.NoctuaEmptyState
import com.noctuasilens.core.design.designsystem.NoctuaGroupedSurface
import com.noctuasilens.core.design.designsystem.NoctuaListRow
import com.noctuasilens.core.design.designsystem.NoctuaSegmentedFilter
import com.noctuasilens.core.design.designsystem.NoctuaSpotlightOverlay
import com.noctuasilens.core.design.designsystem.NoctuaSpotlightStep
import com.noctuasilens.core.design.designsystem.NoctuaSurfaceDivider
import com.noctuasilens.core.design.designsystem.noctuaPressScale
import com.noctuasilens.core.design.designsystem.noctuaSpotlightTarget
import com.noctuasilens.core.design.designsystem.rememberNoctuaHaptics
import com.noctuasilens.core.design.designsystem.rememberNoctuaSpotlightController
import com.noctuasilens.core.security.SensitiveClipboardHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GarrasHomeScreen(
    uiState: GarrasUiState,
    onSearchChange: (String) -> Unit,
    onFilterSelect: (VaultFilter) -> Unit,
    onSaveEntry: (VaultEntry) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onLockNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onStatusMessage: (String) -> Unit,
    onClearStatusMessage: () -> Unit,
    onSpotlightFinished: () -> Unit,
    onShortcutActionConsumed: () -> Unit = {}
) {
    val colors = NoctuaThemeTokens.colors
    val shapes = NoctuaThemeTokens.shapes
    val context = LocalContext.current
    val haptics = rememberNoctuaHaptics()
    val isEn = uiState.isEnglish
    val snackbarHostState = remember { SnackbarHostState() }
    val spotlightController = rememberNoctuaSpotlightController()

    var editingEntry by remember { mutableStateOf<VaultEntry?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showGenerator by remember { mutableStateOf(false) }
    var showHealth by remember { mutableStateOf(false) }
    var epochSeconds by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    val hasAnyTotp = remember(uiState.filteredEntries) {
        uiState.filteredEntries.any { it.type == VaultEntryType.LOGIN && it.totpSecret.isNotBlank() }
    }
    LaunchedEffect(hasAnyTotp) {
        while (hasAnyTotp) {
            epochSeconds = System.currentTimeMillis() / 1000L
            delay(1000L)
        }
    }

    LaunchedEffect(uiState.pendingShortcutAction) {
        when (uiState.pendingShortcutAction) {
            "generator" -> {
                showGenerator = true
                onShortcutActionConsumed()
            }
            "health" -> {
                showHealth = true
                onShortcutActionConsumed()
            }
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearStatusMessage()
        }
    }

    LaunchedEffect(uiState.spotlightTrigger, uiState.settings.onboardingCompleted, uiState.settings.spotlightTourCompleted) {
        if (uiState.settings.onboardingCompleted && !uiState.settings.spotlightTourCompleted) {
            spotlightController.start()
        }
    }

    val spotlightSteps = remember(isEn) {
        listOf(
            NoctuaSpotlightStep(
                targetId = "garras_search",
                title = if (isEn) "Instant search" else "Búsqueda instantánea",
                description = if (isEn) "Find logins, cards or notes offline in milliseconds." else "Encuentra accesos, tarjetas o notas offline al instante."
            ),
            NoctuaSpotlightStep(
                targetId = "garras_health",
                title = if (isEn) "Vault health" else "Salud de la bóveda",
                description = if (isEn) "Audit password entropy and detect reused credentials locally." else "Audita entropía y detecta contraseñas repetidas sin red."
            ),
            NoctuaSpotlightStep(
                targetId = "garras_generator",
                title = if (isEn) "Password generator" else "Generador seguro",
                description = if (isEn) "Create strong random passwords or diceware passphrases." else "Crea contraseñas aleatorias o frases diceware."
            ),
            NoctuaSpotlightStep(
                targetId = "garras_add",
                title = if (isEn) "Add entry" else "Nueva entrada",
                description = if (isEn) "Store logins, cards or encrypted notes in AES-256-GCM." else "Guarda logins, tarjetas o notas cifradas con AES-256-GCM."
            ),
            NoctuaSpotlightStep(
                targetId = "garras_settings",
                title = if (isEn) "Settings & Autofill" else "Ajustes y Autofill",
                description = if (isEn) "Enable Android Autofill, themes, CSV import and .noctuavault backups." else "Activa Autofill, temas, CSV y respaldos .noctuavault."
            )
        )
    }

    CompositionLocalProvider(LocalNoctuaSpotlightController provides spotlightController) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = colors.textPrimary,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "Garras",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { showHealth = true },
                                    modifier = Modifier.noctuaSpotlightTarget("garras_health")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.HealthAndSafety,
                                        contentDescription = if (isEn) "Health" else "Salud",
                                        tint = when {
                                            uiState.healthReport.score >= 80 -> colors.success
                                            uiState.healthReport.score >= 55 -> colors.warning
                                            else -> colors.danger
                                        }
                                    )
                                }
                                if (uiState.settings.biometricLockEnabled || uiState.duressPinConfigured) {
                                    IconButton(onClick = onLockNow) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = if (isEn) "Lock" else "Bloquear",
                                            tint = colors.textSecondary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.noctuaSpotlightTarget("garras_settings")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = if (isEn) "Settings" else "Ajustes",
                                        tint = colors.textPrimary
                                    )
                                }
                            }
                        )
                        HorizontalDivider(
                            color = colors.subtleDivider,
                            thickness = NoctuaThemeTokens.surfaceStyle.dividerThickness
                        )
                    }
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showGenerator = true },
                                shape = shapes.control,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .noctuaPressScale()
                                    .noctuaSpotlightTarget("garras_generator")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (isEn) "Generator" else "Generador",
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = {
                                    editingEntry = null
                                    showEditor = true
                                },
                                shape = shapes.control,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primary,
                                    contentColor = colors.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .noctuaPressScale()
                                    .noctuaSpotlightTarget("garras_add")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (isEn) "New entry" else "Nueva entrada",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(
                        horizontal = NoctuaThemeTokens.spacing.screenHorizontal,
                        vertical = 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchChange,
                            placeholder = {
                                Text(if (isEn) "Search logins, cards, notes..." else "Buscar logins, tarjetas, notas...")
                            },
                            leadingIcon = {
                                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(imageVector = Icons.Rounded.Clear, contentDescription = null)
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .noctuaSpotlightTarget("garras_search")
                        )
                    }

                    item {
                        val labels = if (isEn) {
                            listOf("All", "Logins", "Cards", "Notes", "Favs")
                        } else {
                            listOf("Todos", "Logins", "Tarjetas", "Notas", "Favs")
                        }
                        NoctuaSegmentedFilter(
                            options = labels,
                            selectedIndex = uiState.activeFilter.ordinal,
                            onOptionSelected = { onFilterSelect(VaultFilter.entries[it]) }
                        )
                    }

                    val list = uiState.filteredEntries
                    if (list.isEmpty()) {
                        item {
                            NoctuaEmptyState(
                                title = if (isEn) "No entries yet" else "Aún no hay entradas",
                                subtitle = if (isEn) {
                                    "Create a login, card or note encrypted locally with AES-256-GCM."
                                } else {
                                    "Crea un login, tarjeta o nota cifrada localmente con AES-256-GCM."
                                },
                                icon = Icons.Rounded.Key,
                                actionLabel = if (isEn) "Add first entry" else "Agregar entrada",
                                onActionClick = {
                                    editingEntry = null
                                    showEditor = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 24.dp)
                            )
                        }
                    } else {
                        item {
                            NoctuaGroupedSurface(modifier = Modifier.fillMaxWidth()) {
                                list.forEachIndexed { index, entry ->
                                    if (index > 0) {
                                        NoctuaSurfaceDivider(startIndent = 52.dp)
                                    }
                                    val dotColor = when (entry.type) {
                                        VaultEntryType.LOGIN -> when (PasswordHealthAnalyzer.evaluate(entry.password).level) {
                                            PasswordStrengthLevel.STRONG,
                                            PasswordStrengthLevel.EXCELLENT -> colors.success
                                            PasswordStrengthLevel.FAIR -> colors.warning
                                            PasswordStrengthLevel.WEAK,
                                            PasswordStrengthLevel.EMPTY -> colors.danger
                                        }
                                        VaultEntryType.CARD -> colors.primary
                                        VaultEntryType.NOTE -> colors.textSecondary
                                    }
                                    val subtitle = when (entry.type) {
                                        VaultEntryType.LOGIN -> entry.username.ifBlank { entry.url }
                                        VaultEntryType.CARD -> entry.cardHolder.ifBlank {
                                            entry.cardNumber.takeLast(4).takeIf { it.isNotBlank() }?.let { "•••• $it" }.orEmpty()
                                        }
                                        VaultEntryType.NOTE -> entry.category.ifBlank {
                                            entry.notes.lineSequence().firstOrNull().orEmpty()
                                        }
                                    }
                                    val icon = when (entry.type) {
                                        VaultEntryType.LOGIN -> Icons.Rounded.Key
                                        VaultEntryType.CARD -> Icons.Rounded.CreditCard
                                        VaultEntryType.NOTE -> Icons.Rounded.Description
                                    }
                                    NoctuaListRow(
                                        title = entry.title,
                                        subtitle = subtitle.ifBlank { null },
                                        icon = icon,
                                        iconTint = colors.primary,
                                        statusDotColor = dotColor,
                                        showChevron = false,
                                        trailingControl = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = {
                                                    haptics.subtlePress()
                                                    onToggleFavorite(entry.id)
                                                }) {
                                                    Icon(
                                                        imageVector = if (entry.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                                        contentDescription = null,
                                                        tint = if (entry.isFavorite) colors.warning else colors.textMuted,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                if (entry.type == VaultEntryType.LOGIN && entry.username.isNotBlank()) {
                                                    IconButton(onClick = {
                                                        SensitiveClipboardHelper.copySensitive(
                                                            context = context,
                                                            label = "${entry.title} user",
                                                            secret = entry.username,
                                                            autoClearMs = uiState.settings.clipboardAutoClearMs
                                                        )
                                                        haptics.subtlePress()
                                                        onStatusMessage(
                                                            if (isEn) "Username copied" else "Usuario copiado"
                                                        )
                                                    }) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Person,
                                                            contentDescription = if (isEn) "Copy user" else "Copiar usuario",
                                                            tint = colors.textSecondary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                val secretToCopy = when (entry.type) {
                                                    VaultEntryType.LOGIN -> entry.password
                                                    VaultEntryType.CARD -> entry.cardNumber
                                                    VaultEntryType.NOTE -> entry.notes
                                                }
                                                if (secretToCopy.isNotBlank()) {
                                                    IconButton(onClick = {
                                                        SensitiveClipboardHelper.copySensitive(
                                                            context = context,
                                                            label = entry.title,
                                                            secret = secretToCopy,
                                                            autoClearMs = uiState.settings.clipboardAutoClearMs
                                                        )
                                                        haptics.securityConfirm()
                                                        onStatusMessage(
                                                            if (isEn) "Copied (auto-clears in ${uiState.settings.clipboardAutoClearMs / 1000}s)"
                                                            else "Copiado (se borra en ${uiState.settings.clipboardAutoClearMs / 1000}s)"
                                                        )
                                                    }) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.ContentCopy,
                                                            contentDescription = if (isEn) "Copy secret" else "Copiar secreto",
                                                            tint = colors.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onClick = {
                                            editingEntry = entry
                                            showEditor = true
                                        }
                                    )
                                    val liveTotp = if (entry.type == VaultEntryType.LOGIN && entry.totpSecret.isNotBlank()) {
                                        remember(entry.totpSecret, epochSeconds) {
                                            EmbeddedTotpGenerator.generate(entry.totpSecret, epochSeconds)
                                        }
                                    } else {
                                        null
                                    }
                                    if (liveTotp != null) {
                                        val isExpiringSoon = liveTotp.remainingSeconds <= 5
                                        val totpTint = if (isExpiringSoon) colors.warning else colors.primary
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 52.dp, end = 16.dp, bottom = 10.dp)
                                                .clip(shapes.indicator)
                                                .background(totpTint.copy(alpha = 0.12f))
                                                .border(
                                                    width = 1.dp,
                                                    color = totpTint.copy(alpha = 0.35f),
                                                    shape = shapes.indicator
                                                )
                                                .clickable {
                                                    SensitiveClipboardHelper.copySensitive(
                                                        context = context,
                                                        label = "${entry.title} 2FA",
                                                        secret = liveTotp.code,
                                                        autoClearMs = uiState.settings.clipboardAutoClearMs
                                                    )
                                                    haptics.securityConfirm()
                                                    onStatusMessage(
                                                        if (isEn) "2FA code copied (${liveTotp.remainingSeconds}s left)"
                                                        else "Código 2FA copiado (${liveTotp.remainingSeconds}s restantes)"
                                                    )
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Shield,
                                                contentDescription = null,
                                                tint = totpTint,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = EmbeddedTotpGenerator.formatDisplay(liveTotp.code),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Spacer(modifier = Modifier.weight(1f))
                                            Text(
                                                text = "${liveTotp.remainingSeconds}s",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = totpTint
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = if (isEn) "Copy 2FA" else "Copiar 2FA",
                                                tint = totpTint,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }

            if (spotlightController.isActive) {
                NoctuaSpotlightOverlay(
                    controller = spotlightController,
                    steps = spotlightSteps,
                    skipLabel = if (isEn) "Skip" else "Saltar",
                    backLabel = if (isEn) "Back" else "Atrás",
                    nextLabel = if (isEn) "Next" else "Siguiente",
                    finishLabel = if (isEn) "Done" else "Listo",
                    onSkip = onSpotlightFinished,
                    onFinish = onSpotlightFinished
                )
            }
        }
    }

    if (showEditor) {
        VaultEntryEditorDialog(
            initialEntry = editingEntry,
            isEnglish = isEn,
            flagSecureEnabled = uiState.settings.flagSecureEnabled,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                onSaveEntry(saved)
                showEditor = false
            },
            onDelete = { id ->
                onDeleteEntry(id)
                showEditor = false
            }
        )
    }

    if (showGenerator) {
        GeneratorSheet(
            language = uiState.settings.language,
            clipboardAutoClearMs = uiState.settings.clipboardAutoClearMs,
            flagSecureEnabled = uiState.settings.flagSecureEnabled,
            onDismiss = { showGenerator = false },
            onCopied = { msg ->
                showGenerator = false
                onStatusMessage(msg)
            }
        )
    }

    if (showHealth) {
        VaultHealthSheet(
            report = uiState.healthReport,
            isEnglish = isEn,
            flagSecureEnabled = uiState.settings.flagSecureEnabled,
            onDismiss = { showHealth = false },
            onSelectEntry = { entryId ->
                showHealth = false
                editingEntry = uiState.entries.firstOrNull { it.id == entryId }
                if (editingEntry != null) {
                    showEditor = true
                }
            }
        )
    }
}
