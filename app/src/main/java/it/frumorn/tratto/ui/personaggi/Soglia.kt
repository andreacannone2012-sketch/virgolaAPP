package it.frumorn.tratto.ui.personaggi

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Il passaggio sulla soglia: l'unico momento in cui Punto e Orecchia si vedono insieme.
 * Compare al primo ingresso in Lezioni e dopo una lunga assenza; dura pochi secondi,
 * si chiude al tocco e non blocca nulla.
 */
@Composable
fun Soglia(
    visibile: Boolean,
    onFine: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ridotto = ricordaMovimentoRidotto()
    // Una piccola scena in tre tempi: Orecchia sbircia, Punto la indica, lei drizza l'orecchio.
    var atto by remember { mutableIntStateOf(0) }
    LaunchedEffect(visibile, ridotto) {
        if (!visibile || ridotto) return@LaunchedEffect
        atto = 0
        delay(800)
        atto = 1
        delay(900)
        atto = 2
    }
    // Chi usa TalkBack o ha allungato i tempi nelle impostazioni ha più tempo per leggere.
    val accessibilita = LocalAccessibilityManager.current
    LaunchedEffect(visibile) {
        if (visibile) {
            val durata = 3600L
            delay(accessibilita?.calculateRecommendedTimeoutMillis(durata, containsText = true, containsControls = true) ?: durata)
            onFine()
        }
    }
    val scena = if (ridotto) 2 else atto
    AnimatedVisibility(
        visible = visibile,
        modifier = modifier,
        enter = fadeIn(androidx.compose.animation.core.tween(240)) +
            slideInVertically(androidx.compose.animation.core.tween(280)) { -it / 4 },
        exit = fadeOut(androidx.compose.animation.core.tween(200)),
    ) {
        Surface(
            onClick = onFine,
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Punto(
                    Modifier.size(56.dp),
                    espressione = when (scena) {
                        0 -> Espressione.RIPOSO
                        1 -> Espressione.INDICA
                        else -> Espressione.FELICE
                    },
                    linea = false,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Ti lascio con Orecchia.", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Da qui in poi le lezioni sono sue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Orecchia(
                    Modifier.size(56.dp),
                    espressione = when (scena) {
                        0 -> Espressione.SBIRCIA
                        1 -> Espressione.ASCOLTA
                        else -> Espressione.FELICE
                    },
                )
            }
        }
    }
}
