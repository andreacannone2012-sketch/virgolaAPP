package it.frumorn.tratto.ui

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.personaggi.Orecchia
import it.frumorn.tratto.ui.personaggi.Punto
import it.frumorn.tratto.ui.personaggi.ricordaMovimentoRidotto
import it.frumorn.tratto.ui.theme.MarchioApertura
import it.frumorn.tratto.ui.theme.TrattoLight
import it.frumorn.tratto.ui.theme.TrattoMotion
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.VirgolaInchiostro

/*
 * L'apertura di Virgola: il giallo, la scritta che si compone lettera per lettera,
 * poi Punto da sinistra e Orecchia da destra che si sistemano ai suoi lati.
 * Sono gli stessi disegni e lo stesso glifo (Allo 900) del resto dell'app: qui si animano soltanto.
 */

private const val PAROLA = "virgola"
private val LARGHEZZA_BASE = 360.dp

private const val MS_TOTALE = 2140
private const val MS_LETTERA_INIZIO = 120
private const val MS_LETTERA_PASSO = 55
private const val MS_LETTERA_DURATA = 300
private const val MS_PUNTO_INIZIO = 640
private const val MS_ORECCHIA_INIZIO = 700
private const val MS_PERSONAGGIO_DURATA = 560
private const val MS_USCITA_INIZIO = 1880
private const val MS_USCITA_DURATA = 260

/** Entra e si assesta con un piccolo rimbalzo: morbido, non esagerato. */
private val Atterraggio = CubicBezierEasing(0.22f, 1.18f, 0.36f, 1f)

@Composable
fun SplashApertura(onFine: () -> Unit, modifier: Modifier = Modifier) {
    val ridotto = ricordaMovimentoRidotto()
    if (ridotto) {
        // Con «Rimuovi animazioni» l'apertura non si mostra: si va subito alla schermata principale.
        LaunchedEffect(Unit) { onFine() }
        return
    }

    // Icone di sistema scure sul giallo, poi si ripristinano quelle del tema.
    val finestra = (LocalContext.current as? Activity)?.window
    DisposableEffect(finestra) {
        if (finestra == null) return@DisposableEffect onDispose {}
        val barre = WindowCompat.getInsetsController(finestra, finestra.decorView)
        val luceStato = barre.isAppearanceLightStatusBars
        val luceNavigazione = barre.isAppearanceLightNavigationBars
        barre.isAppearanceLightStatusBars = true
        barre.isAppearanceLightNavigationBars = true
        onDispose {
            barre.isAppearanceLightStatusBars = luceStato
            barre.isAppearanceLightNavigationBars = luceNavigazione
        }
    }

    val tempo = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        tempo.animateTo(1f, tween(MS_TOTALE, easing = LinearEasing))
        onFine()
    }
    val fase: (Int, Int) -> Float = { da, durata ->
        (((tempo.value * MS_TOTALE) - da) / durata).coerceIn(0f, 1f)
    }
    val etichetta = stringResource(R.string.app_name)

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(VirgolaGiallo)
            .clearAndSetSemantics { contentDescription = etichetta }
            .graphicsLayer { alpha = 1f - fase(MS_USCITA_INIZIO, MS_USCITA_DURATA) },
        contentAlignment = Alignment.Center,
    ) {
        val densita = LocalDensity.current
        // Il logo non segue la dimensione del testo di sistema: sta in proporzione con i personaggi.
        CompositionLocalProvider(LocalDensity provides Density(densita.density, fontScale = 1f)) {
            val scala = (maxWidth / LARGHEZZA_BASE).coerceIn(0.78f, 1.35f)
            val lato = 64.dp * scala
            // Sul giallo i personaggi si disegnano sempre con l'inchiostro del tema chiaro.
            MaterialTheme(colorScheme = TrattoLight) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp * scala),
                ) {
                    Personaggio(lato, fase, inizio = MS_PUNTO_INIZIO, daSinistra = true) {
                        // Punto è giallo come il fondo: un tondo di carta lo stacca senza toccarne il disegno.
                        Box(
                            Modifier
                                .size(lato * 0.86f)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface),
                        )
                        Punto(Modifier.size(lato), linea = false)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PAROLA.forEachIndexed { i, lettera ->
                            Text(
                                text = lettera.toString(),
                                style = MarchioApertura.copy(
                                    fontSize = (46f * scala).sp,
                                    lineHeight = (54f * scala).sp,
                                ),
                                color = VirgolaInchiostro,
                                modifier = Modifier.graphicsLayer {
                                    val p = TrattoMotion.Enter.transform(
                                        fase(MS_LETTERA_INIZIO + i * MS_LETTERA_PASSO, MS_LETTERA_DURATA),
                                    )
                                    alpha = p.coerceIn(0f, 1f)
                                    translationY = (1f - p) * 12.dp.toPx()
                                    scaleX = 0.86f + 0.14f * p
                                    scaleY = scaleX
                                    transformOrigin = TransformOrigin(0.5f, 0.7f)
                                },
                            )
                        }
                    }

                    Personaggio(lato, fase, inizio = MS_ORECCHIA_INIZIO, daSinistra = false) {
                        Orecchia(Modifier.size(lato), entrata = false)
                    }
                }
            }
        }
    }
}

/** Un personaggio che arriva dal proprio lato e si ferma al suo posto. */
@Composable
private fun Personaggio(
    lato: Dp,
    fase: (Int, Int) -> Float,
    inizio: Int,
    daSinistra: Boolean,
    contenuto: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .size(lato)
            .graphicsLayer {
                val p = fase(inizio, MS_PERSONAGGIO_DURATA)
                val e = Atterraggio.transform(p)
                alpha = (p * 2.2f).coerceIn(0f, 1f)
                translationX = (if (daSinistra) -1f else 1f) * (1f - e) * 150.dp.toPx()
            },
        contentAlignment = Alignment.Center,
        content = contenuto,
    )
}
