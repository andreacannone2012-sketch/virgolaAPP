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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import it.frumorn.tratto.ui.personaggi.Espressione
import it.frumorn.tratto.ui.personaggi.Orecchia
import it.frumorn.tratto.ui.personaggi.Punto
import it.frumorn.tratto.ui.personaggi.ricordaMovimentoRidotto
import it.frumorn.tratto.ui.theme.MarchioApertura
import it.frumorn.tratto.ui.theme.TrattoLight
import it.frumorn.tratto.ui.theme.TrattoMotion
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.VirgolaInchiostro
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/*
 * L'apertura di Virgola: il giallo, la scritta che si compone lettera per lettera,
 * poi Punto da sinistra e Orecchia da destra che arrivano saltando ai suoi lati.
 * Sono gli stessi disegni e lo stesso glifo (Allo 900) del resto dell'app: qui si animano soltanto.
 */

private const val PAROLA = "virgola"
private val LARGHEZZA_BASE = 360.dp

private const val MS_TOTALE = 2140
private const val MS_LETTERA_INIZIO = 120
private const val MS_LETTERA_PASSO = 55
private const val MS_LETTERA_DURATA = 340
private const val MS_PUNTO_INIZIO = 640
private const val MS_ORECCHIA_INIZIO = 700
private const val MS_PERSONAGGIO_DURATA = 560
private const val MS_SALUTO = 1120
private const val MS_USCITA_INIZIO = 1900
private const val MS_USCITA_DURATA = 240

/** Entra e si assesta con un piccolo rimbalzo: morbido, non esagerato. */
private val Atterraggio = CubicBezierEasing(0.22f, 1.18f, 0.36f, 1f)
/** Il volo verso il titolo: parte deciso e arriva preciso, senza indugio. */
private val Volo = CubicBezierEasing(0.36f, 0f, 0.22f, 1f)

@Composable
fun SplashApertura(
    titoloLibreria: Rect?,
    onFine: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
    // Appena arrivati ai lati della scritta, i due personaggi sorridono e fanno un saltello.
    var saluto by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(MS_SALUTO.toLong())
        saluto = true
    }
    val espressione = if (saluto) Espressione.FELICE else Espressione.RIPOSO
    val ms: () -> Float = { tempo.value * MS_TOTALE }
    val fase: (Int, Int) -> Float = { da, durata ->
        (((tempo.value * MS_TOTALE) - da) / durata).coerceIn(0f, 1f)
    }
    val etichetta = stringResource(R.string.app_name)
    // Posizione della scritta sullo schermo, per portarla dove sta il titolo della libreria.
    var parolaBounds by remember { mutableStateOf<Rect?>(null) }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clearAndSetSemantics { contentDescription = etichetta },
        contentAlignment = Alignment.Center,
    ) {
        // Solo il fondo sfuma: la scritta resta visibile finché non arriva al titolo.
        Box(
            Modifier
                .matchParentSize()
                .background(VirgolaGiallo)
                .graphicsLayer {
                    alpha = 1f - Volo.transform(fase(MS_USCITA_INIZIO, MS_USCITA_DURATA))
                },
        )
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
                    Personaggio(lato, fase, ms, inizio = MS_PUNTO_INIZIO, daSinistra = true) {
                        // Punto è giallo come il fondo: un alone appena più scuro lo stacca senza toccarne il disegno.
                        Box(
                            Modifier
                                .size(lato * 0.94f)
                                .clip(CircleShape)
                                .background(VirgolaInchiostro.copy(alpha = 0.08f)),
                        )
                        Punto(Modifier.size(lato), espressione = espressione, linea = false)
                    }

                    Box(
                        Modifier
                            .onGloballyPositioned { parolaBounds = it.boundsInRoot() }
                            .graphicsLayer {
                                val b = parolaBounds
                                val t = titoloLibreria
                                if (b != null && t != null && b.width > 0f) {
                                    val p = Volo.transform(fase(MS_USCITA_INIZIO, MS_USCITA_DURATA))
                                    val scalaArrivo = t.width / b.width
                                    val scala = 1f + (scalaArrivo - 1f) * p
                                    val centroT = t.top + t.height / 2f
                                    val cimaArrivo = centroT - b.height * scalaArrivo / 2f
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = scala
                                    scaleY = scala
                                    translationX = (t.left - b.left) * p
                                    translationY = (cimaArrivo - b.top) * p
                                }
                            },
                    ) {
                        // Finché resta ferma la scritta ondeggia piano, come per prendere il volo.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.graphicsLayer {
                                val t = ms()
                                val uscita = Volo.transform(fase(MS_USCITA_INIZIO, MS_USCITA_DURATA))
                                val k = ((t - 1180f) / 300f).coerceAtLeast(0f)
                                val vivo = (1f - uscita)
                                rotationZ = sin(k) * 2.2f * vivo
                                translationY = -abs(sin(k)) * 2.5.dp.toPx() * vivo
                            },
                        ) {
                            PAROLA.forEachIndexed { i, lettera ->
                                Text(
                                    text = lettera.toString(),
                                    style = MarchioApertura.copy(
                                        fontSize = (46f * scala).sp,
                                        lineHeight = (54f * scala).sp,
                                    ),
                                    color = VirgolaInchiostro,
                                    modifier = Modifier.graphicsLayer {
                                        val p = fase(MS_LETTERA_INIZIO + i * MS_LETTERA_PASSO, MS_LETTERA_DURATA)
                                        val e = Atterraggio.transform(p)
                                        alpha = (p * 2f).coerceIn(0f, 1f)
                                        translationY = (1f - e) * 24.dp.toPx()
                                        rotationZ = (1f - e) * (if (i % 2 == 0) -14f else 14f)
                                        val s = (0.5f + 0.5f * e).coerceAtLeast(0.1f)
                                        scaleX = s
                                        scaleY = s
                                        transformOrigin = TransformOrigin(0.5f, 0.75f)
                                    },
                                )
                            }
                        }
                    }

                    Personaggio(lato, fase, ms, inizio = MS_ORECCHIA_INIZIO, daSinistra = false) {
                        Orecchia(Modifier.size(lato), espressione = espressione, entrata = false)
                    }
                }
            }
        }
    }
}

/** Un personaggio che arriva dal proprio lato saltando, atterra, ondeggia e fa un saltello. */
@Composable
private fun Personaggio(
    lato: Dp,
    fase: (Int, Int) -> Float,
    ms: () -> Float,
    inizio: Int,
    daSinistra: Boolean,
    contenuto: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .size(lato)
            .graphicsLayer {
                val verso = if (daSinistra) -1f else 1f
                val arrivo = inizio + MS_PERSONAGGIO_DURATA
                val p = fase(inizio, MS_PERSONAGGIO_DURATA)
                val e = Atterraggio.transform(p)
                // Aria sotto i piedi durante l'ingresso, poi lo schiacciarsi dell'atterraggio.
                val volo = sin(PI.toFloat() * p)
                val atterra = fase(arrivo - 60, 320)
                val schiaccia = sin(PI.toFloat() * atterra) * 0.13f
                // Dopo l'arrivo oscilla piano; al sorriso fa un saltello di saluto.
                val t = ms()
                val cull = if (t > arrivo) sin((t - arrivo) / 300f) else 0f
                val salutoP = fase(MS_SALUTO, 440)
                val saltello = sin(PI.toFloat() * salutoP)
                val uscita = Volo.transform(fase(MS_USCITA_INIZIO, MS_USCITA_DURATA))

                alpha = (p * 2.4f).coerceIn(0f, 1f) * (1f - uscita)
                translationX = verso * (1f - e) * 130.dp.toPx()
                translationY = -volo * 30.dp.toPx() - saltello * 13.dp.toPx() - cull * 1.5.dp.toPx()
                rotationZ = -verso * (1f - e) * 22f + cull * 3.5f + saltello * verso * 8f
                val stira = 1f + volo * 0.12f - schiaccia - saltello * 0.07f
                scaleX = 1f - (stira - 1f) * 0.55f
                scaleY = stira
                transformOrigin = TransformOrigin(0.5f, 0.9f)
            },
        contentAlignment = Alignment.Center,
        content = contenuto,
    )
}
