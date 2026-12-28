package com.noctuasilens.claves.ui.onboarding

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noctuasilens.core.design.NoctuaThemeTokens
import com.noctuasilens.core.design.designsystem.NoctuaPanel
import com.noctuasilens.core.design.designsystem.noctuaPressScale
import kotlinx.coroutines.launch

private data class OnboardingCardData(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val bullet1: String,
    val bullet2: String
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GarrasOnboardingScreen(
    isEnglish: Boolean,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = NoctuaThemeTokens.colors
    val shapes = NoctuaThemeTokens.shapes
    val scope = rememberCoroutineScope()

    val pages = listOf(
        OnboardingCardData(
            icon = Icons.Rounded.Shield,
            title = if (isEnglish) "Zero-Network Password Vault" else "Bóveda de contraseñas sin red",
            description = if (isEnglish) {
                "Garras has zero INTERNET permission. Every login, card and secure note is encrypted locally with AndroidKeyStore AES-256-GCM."
            } else {
                "Garras no declara permiso INTERNET. Cada login, tarjeta y nota segura se cifra en tu dispositivo con AndroidKeyStore AES-256-GCM."
            },
            bullet1 = if (isEnglish) "Strong password & diceware passphrase generator" else "Generador de contraseñas y frases diceware",
            bullet2 = if (isEnglish) "Offline entropy audit & reuse detector" else "Auditoría offline de entropía y contraseñas repetidas"
        ),
        OnboardingCardData(
            icon = Icons.Rounded.VpnKey,
            title = if (isEnglish) "Strict Anti-Phishing Autofill" else "Autofill estricto anti-phishing",
            description = if (isEnglish) {
                "Enable Garras as your Android Autofill service. It matches exact packages and domains—never leaking credentials to lookalike sites."
            } else {
                "Activa Garras como servicio de autocompletar en Android. Coincide solo paquetes y dominios exactos para bloquear sitios falsos."
            },
            bullet1 = if (isEnglish) "Fails closed immediately when vault is locked" else "Se cierra al instante cuando la bóveda está bloqueada",
            bullet2 = if (isEnglish) "Portable .noctuavault backups & CSV import" else "Respaldos cifrados .noctuavault e importación CSV"
        )
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val isLast = pagerState.currentPage == pages.lastIndex

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                    text = "GARRAS",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }
            TextButton(onClick = onFinish) {
                Text(
                    text = if (isEnglish) "Skip" else "Saltar",
                    color = colors.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth()
        ) { pageIdx ->
            val card = pages[pageIdx]
            NoctuaPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(colors.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = card.icon,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = card.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "• ${card.bullet1}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "• ${card.bullet2}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(pages.size) { index ->
                val selected = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .size(if (selected) 10.dp else 7.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.primary else colors.border)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = {
                if (isLast) {
                    onFinish()
                } else {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .noctuaPressScale(),
            shape = shapes.control,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary
            )
        ) {
            Text(
                text = when {
                    isLast && isEnglish -> "Start using Garras"
                    isLast -> "Empezar a usar Garras"
                    isEnglish -> "Next"
                    else -> "Siguiente"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
