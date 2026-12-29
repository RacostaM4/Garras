package com.noctuasilens.claves.ui.editor

import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.noctuasilens.claves.domain.PasswordGenerator
import com.noctuasilens.claves.domain.PasswordHealthAnalyzer
import com.noctuasilens.claves.domain.PasswordStrengthLevel
import com.noctuasilens.claves.domain.model.VaultEntry
import com.noctuasilens.claves.domain.model.VaultEntryType
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.designsystem.NoctuaSegmentedFilter
import java.util.UUID

@Composable
fun VaultEntryEditorDialog(
    initialEntry: VaultEntry?,
    isEnglish: Boolean,
    flagSecureEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (VaultEntry) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val colors = NoctuaThemeTokens.colors

    var type by remember(initialEntry) { mutableStateOf(initialEntry?.type ?: VaultEntryType.LOGIN) }
    var title by remember(initialEntry) { mutableStateOf(initialEntry?.title.orEmpty()) }
    var username by remember(initialEntry) { mutableStateOf(initialEntry?.username.orEmpty()) }
    var password by remember(initialEntry) { mutableStateOf(initialEntry?.password.orEmpty()) }
    var url by remember(initialEntry) { mutableStateOf(initialEntry?.url.orEmpty()) }
    var packageName by remember(initialEntry) { mutableStateOf(initialEntry?.packageName.orEmpty()) }
    var cardHolder by remember(initialEntry) { mutableStateOf(initialEntry?.cardHolder.orEmpty()) }
    var cardNumber by remember(initialEntry) { mutableStateOf(initialEntry?.cardNumber.orEmpty()) }
    var cardExpiry by remember(initialEntry) { mutableStateOf(initialEntry?.cardExpiry.orEmpty()) }
    var cardCvv by remember(initialEntry) { mutableStateOf(initialEntry?.cardCvv.orEmpty()) }
    var category by remember(initialEntry) { mutableStateOf(initialEntry?.category.orEmpty()) }
    var totpSecret by remember(initialEntry) { mutableStateOf(initialEntry?.totpSecret.orEmpty()) }
    var recoveryCodes by remember(initialEntry) { mutableStateOf(initialEntry?.recoveryCodes.orEmpty()) }
    var notes by remember(initialEntry) { mutableStateOf(initialEntry?.notes.orEmpty()) }
    var showSecret by remember { mutableStateOf(false) }

    val strength = remember(password) { PasswordHealthAnalyzer.evaluate(password) }
    val strengthColor = when (strength.level) {
        PasswordStrengthLevel.EMPTY -> colors.textMuted
        PasswordStrengthLevel.WEAK -> colors.danger
        PasswordStrengthLevel.FAIR -> colors.warning
        PasswordStrengthLevel.STRONG,
        PasswordStrengthLevel.EXCELLENT -> colors.success
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        containerColor = colors.surface,
        title = {
            if (flagSecureEnabled) {
                val window = (LocalView.current.parent as? DialogWindowProvider)?.window
                SideEffect {
                    window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        initialEntry == null && isEnglish -> "New Entry"
                        initialEntry == null -> "Nueva entrada"
                        isEnglish -> "Edit Entry"
                        else -> "Editar entrada"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                if (initialEntry != null && onDelete != null) {
                    IconButton(onClick = { onDelete(initialEntry.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = if (isEnglish) "Delete" else "Eliminar",
                            tint = colors.danger
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val typeOptions = if (isEnglish) listOf("Login", "Card", "Note") else listOf("Login", "Tarjeta", "Nota")
                NoctuaSegmentedFilter(
                    options = typeOptions,
                    selectedIndex = type.ordinal,
                    onOptionSelected = { idx -> type = VaultEntryType.entries[idx] }
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isEnglish) "Title *" else "Título *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                when (type) {
                    VaultEntryType.LOGIN -> {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(if (isEnglish) "Username or email" else "Usuario o correo") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (isEnglish) "Password" else "Contraseña") },
                            singleLine = true,
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row {
                                    IconButton(onClick = { password = PasswordGenerator.generatePassword() }) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoFixHigh,
                                            contentDescription = if (isEnglish) "Generate" else "Generar",
                                            tint = colors.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(onClick = { showSecret = !showSecret }) {
                                        Icon(
                                            imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (password.isNotEmpty()) {
                            val label = when (strength.level) {
                                PasswordStrengthLevel.WEAK -> if (isEnglish) "Weak" else "Débil"
                                PasswordStrengthLevel.FAIR -> if (isEnglish) "Fair" else "Media"
                                PasswordStrengthLevel.STRONG -> if (isEnglish) "Strong" else "Fuerte"
                                PasswordStrengthLevel.EXCELLENT -> if (isEnglish) "Excellent" else "Excelente"
                                PasswordStrengthLevel.EMPTY -> ""
                            }
                            Text(
                                text = "${if (isEnglish) "Strength" else "Fuerza"}: $label (${strength.entropyBits.toInt()} bits)",
                                style = MaterialTheme.typography.bodySmall,
                                color = strengthColor
                            )
                        }
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            label = { Text(if (isEnglish) "Website / domain" else "Sitio web / dominio") },
                            placeholder = { Text("https://ejemplo.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = packageName,
                            onValueChange = { packageName = it },
                            label = { Text(if (isEnglish) "Android package (optional)" else "Paquete Android (opcional)") },
                            placeholder = { Text("com.ejemplo.app") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = totpSecret,
                            onValueChange = { totpSecret = it },
                            label = { Text(if (isEnglish) "2FA / TOTP secret or otpauth:// (optional)" else "Secreto 2FA / TOTP u otpauth:// (opcional)") },
                            singleLine = true,
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = recoveryCodes,
                            onValueChange = { recoveryCodes = it },
                            label = { Text(if (isEnglish) "Recovery codes (optional)" else "Códigos de recuperación (opcional)") },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    VaultEntryType.CARD -> {
                        OutlinedTextField(
                            value = cardHolder,
                            onValueChange = { cardHolder = it },
                            label = { Text(if (isEnglish) "Cardholder" else "Titular") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = cardNumber,
                            onValueChange = { cardNumber = it.filter { ch -> ch.isDigit() || ch == ' ' }.take(23) },
                            label = { Text(if (isEnglish) "Card number" else "Número de tarjeta") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showSecret = !showSecret }) {
                                    Icon(
                                        imageVector = if (showSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = cardExpiry,
                                onValueChange = { cardExpiry = it.take(7) },
                                label = { Text(if (isEnglish) "MM/YY" else "MM/AA") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = cardCvv,
                                onValueChange = { cardCvv = it.filter { ch -> ch.isDigit() }.take(4) },
                                label = { Text("CVV") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    VaultEntryType.NOTE -> Unit
                }

                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(if (isEnglish) "Category (optional)" else "Categoría (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(if (isEnglish) "Notes" else "Notas") },
                    minLines = 3,
                    maxLines = 6,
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
                    val saved = VaultEntry(
                        id = initialEntry?.id ?: UUID.randomUUID().toString(),
                        type = type,
                        title = title.trim().ifBlank { if (isEnglish) "Untitled" else "Sin título" },
                        username = username.trim(),
                        password = password,
                        url = url.trim(),
                        packageName = packageName.trim(),
                        cardHolder = cardHolder.trim(),
                        cardNumber = cardNumber.trim(),
                        cardExpiry = cardExpiry.trim(),
                        cardCvv = cardCvv.trim(),
                        notes = notes.trim(),
                        totpSecret = totpSecret.trim(),
                        recoveryCodes = recoveryCodes.trim(),
                        category = category.trim(),
                        isFavorite = initialEntry?.isFavorite ?: false,
                        createdAtMs = initialEntry?.createdAtMs ?: System.currentTimeMillis(),
                        updatedAtMs = System.currentTimeMillis()
                    )
                    onSave(saved)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                )
            ) {
                Text(if (isEnglish) "Save" else "Guardar", fontWeight = FontWeight.Bold)
            }
        }
    )
}
