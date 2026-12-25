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

/**
 * Orecchia: il personaggio di Lezioni. È un foglio di quaderno e il suo orecchio è la piega
 * gialla nell'angolo: si drizza quando ascolta, si affloscia quando qualcosa va storto.
 */
@Composable
fun Orecchia(
    modifier: Modifier = Modifier,
    espressione: Espressione = Espressione.RIPOSO,
    animato: Boolean = true,
    entrata: Boolean = true,
    toccabile: Boolean = false,
    vivace: Boolean = true,
) {
    val muovi = animato && !ricordaMovimentoRidotto()
    val vita = ricordaVita(Chi.ORECCHIA, espressione, muovi, periodoRespiroMs = 5200, vivace = vivace)
    val tratto = MaterialTheme.colorScheme.onSurface

    // Si affaccia dal bordo: parte inclinata fuori dal foglio e si assesta.
    val affaccio = remember { Animatable(if (muovi && entrata) 0f else 1f) }
    LaunchedEffect(muovi, entrata) {
        if (muovi && entrata) affaccio.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 220f))
        else affaccio.snapTo(1f)
    }

    Box(
        modifier
            .decorativo()
            .salutaAlTocco(toccabile && muovi, vita)
            .drawBehind { disegnaOrecchia(vita.posa(), vita.respiro(), 1f - affaccio.value, tratto) },
    )
}
