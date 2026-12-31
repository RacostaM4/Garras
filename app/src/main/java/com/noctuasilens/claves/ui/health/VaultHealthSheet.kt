package com.noctuasilens.claves.ui.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.noctuasilens.claves.domain.PasswordIssueKind
import com.noctuasilens.claves.domain.VaultHealthReport
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.designsystem.NoctuaGroupedSurface
import com.noctuasilens.core.design.designsystem.NoctuaListRow
import com.noctuasilens.core.design.designsystem.NoctuaPanel
import com.noctuasilens.core.design.designsystem.NoctuaSurfaceDivider
import com.noctuasilens.core.security.DialogSecureScreenEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultHealthSheet(
    report: VaultHealthReport,
    isEnglish: Boolean,
    flagSecureEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onSelectEntry: (String) -> Unit
) {
    val colors = NoctuaThemeTokens.colors
    val scoreColor = when {
        report.score >= 80 -> colors.success
        report.score >= 55 -> colors.warning
        else -> colors.danger
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        DialogSecureScreenEffect(enabled = flagSecureEnabled)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (isEnglish) "Offline Vault Health" else "Salud de la bóveda (offline)",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )

            NoctuaPanel(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${report.score}/100",
                        style = MaterialTheme.typography.displaySmall,
                        color = scoreColor,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatChip(
                            label = if (isEnglish) "Logins" else "Logins",
                            value = report.totalLogins.toString(),
                            color = colors.textPrimary
                        )
                        StatChip(
                            label = if (isEnglish) "Strong" else "Fuertes",
                            value = report.strongCount.toString(),
                            color = colors.success
                        )
                        StatChip(
                            label = if (isEnglish) "Weak" else "Débiles",
                            value = (report.weakCount + report.emptyCount).toString(),
                            color = colors.danger
                        )
                        StatChip(
                            label = if (isEnglish) "Reused" else "Repetidas",
                            value = report.reusedCount.toString(),
                            color = colors.warning
                        )
                    }
                }
            }

            if (report.issues.isEmpty()) {
                NoctuaGroupedSurface {
                    NoctuaListRow(
                        title = if (isEnglish) "All checked logins look healthy" else "Todas tus claves lucen saludables",
                        subtitle = if (isEnglish) "Analysis performed 100% locally on this device." else "Análisis realizado 100% local en este dispositivo.",
                        icon = Icons.Rounded.CheckCircle,
                        iconTint = colors.success,
                        showChevron = false
                    )
                }
            } else {
                NoctuaGroupedSurface {
                    report.issues.forEachIndexed { index, issue ->
                        if (index > 0) {
                            NoctuaSurfaceDivider(startIndent = 52.dp)
                        }
                        val kindLabel = when (issue.kind) {
                            PasswordIssueKind.EMPTY -> if (isEnglish) "Empty password" else "Sin contraseña"
                            PasswordIssueKind.SHORT -> if (isEnglish) "Too short / low entropy" else "Corta o baja entropía"
                            PasswordIssueKind.WEAK_PATTERN -> if (isEnglish) "Common or predictable pattern" else "Patrón común o predecible"
                            PasswordIssueKind.REUSED -> if (isEnglish) "Reused across entries" else "Reutilizada en otra cuenta"
                        }
                        NoctuaListRow(
                            title = issue.title,
                            subtitle = kindLabel,
                            icon = Icons.Rounded.WarningAmber,
                            iconTint = if (issue.kind == PasswordIssueKind.REUSED) colors.warning else colors.danger,
                            trailingText = "${issue.entropyBits.toInt()}b",
                            onClick = { onSelectEntry(issue.entryId) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    val colors = NoctuaThemeTokens.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
    }
}
