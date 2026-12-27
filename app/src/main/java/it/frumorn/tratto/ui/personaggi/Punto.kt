package it.frumorn.tratto.ui.personaggi

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Punto: la guida di Virgola. Un punto fermo giallo seduto sulla riga, con un ciuffo a forma di
 * virgola che ne tradisce l'umore.
 *
 * La dimensione arriva dal modifier: il disegno si adatta e resta vettoriale.
 */
@Composable
fun Punto(
    modifier: Modifier = Modifier,
    espressione: Espressione = Espressione.RIPOSO,
    linea: Boolean = true,
    animato: Boolean = true,
    toccabile: Boolean = false,
) {
    val muovi = animato && !ricordaMovimentoRidotto()
    val vita = ricordaVita(Chi.PUNTO, espressione, muovi, periodoRespiroMs = 4200)
    val tratto = MaterialTheme.colorScheme.onSurface

    // Entra crescendo dalla riga, una volta sola.
    val entrata = remember { Animatable(if (muovi) 0f else 1f) }
    LaunchedEffect(muovi) {
        if (muovi) entrata.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f)) else entrata.snapTo(1f)
    }

    Box(
        modifier
            .decorativo()
            .salutaAlTocco(toccabile && muovi, vita)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.9f)
                scaleX = 0.7f + 0.3f * entrata.value
                scaleY = 0.7f + 0.3f * entrata.value
                alpha = (entrata.value * 2f).coerceIn(0f, 1f)
            }
            .drawBehind { disegnaPunto(vita.posa(), vita.respiro(), linea, tratto) },
    )
}
