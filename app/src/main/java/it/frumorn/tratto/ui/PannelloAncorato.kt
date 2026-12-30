package it.frumorn.tratto.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

/** Ricorda dove si trova un controllo sullo schermo, per ancorare il pannello che apre. */
class Ancora {
    var rect by mutableStateOf(Rect.Zero)
}

@Composable
fun ricordaAncora(): Ancora = remember { Ancora() }

/** Segna il controllo come ancora per il pannello che apre. */
fun Modifier.ancora(ancora: Ancora): Modifier = onGloballyPositioned { ancora.rect = it.boundsInRoot() }

/** Un pannello ancorato disegnato sopra la schermata, senza una finestra a parte e senza velare il fondo. */
internal class VocePannello(val id: Long) {
    var ancora by mutableStateOf(Rect.Zero)
    var larghezzaMassima by mutableStateOf(420.dp)
    var margine by mutableStateOf(12.dp)
    var forma by mutableStateOf<Shape?>(null)
    var colore by mutableStateOf<Color?>(null)
    var contenuto by mutableStateOf<@Composable () -> Unit>({})
    var onChiudiEsterno by mutableStateOf<() -> Unit>({})
    var entrata by mutableFloatStateOf(0f)
    var arretramento by mutableFloatStateOf(0f)
    var chiusura by mutableStateOf(false)
}

/** Elenco dei pannelli ancorati aperti nella schermata: li disegna [OspitePannelliUi] in cima. */
class OspitePannelli {
    internal val voci = mutableStateListOf<VocePannello>()
    private val prossimoId = AtomicLong(1L)

    internal fun nuovaVoce(): VocePannello = VocePannello(prossimoId.getAndIncrement())
    internal fun aggiungi(v: VocePannello) { if (v !in voci) voci += v }
    internal fun rimuovi(v: VocePannello) { voci.remove(v) }
}

val LocalOspitePannelli = compositionLocalOf<OspitePannelli?> { null }

/**
 * Disegna i pannelli ancorati sopra il contenuto della schermata. Stanno nella stessa finestra
 * dell'app: niente finestra di dialogo, niente fondo scurito, apertura piu' rapida.
 */
@Composable
fun OspitePannelliUi(ospite: OspitePannelli, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        osservaSpazioClic()
        ospite.voci.forEachIndexed { indice, voce ->
            key(voce.id) {
                PannelloOspite(ospite, voce, inCima = indice == ospite.voci.lastIndex)
            }
        }
    }
}

@Composable
private fun osservaSpazioClic() {}

@Composable
private fun PannelloOspite(ospite: OspitePannelli, voce: VocePannello, inCima: Boolean) {
    // Un solo Animatable per l'apertura e la chiusura: la chiusura parte dal punto in cui si trova.
    val apertura = remember { Animatable(0f) }
    val arretramento = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var ritorno by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(Unit) {
        if (voce.chiusura) return@LaunchedEffect
        voce.entrata = 0f
        apertura.animateTo(1f, tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) {
            voce.entrata = value
        }
    }
    LaunchedEffect(voce.chiusura) {
        if (!voce.chiusura) return@LaunchedEffect
        apertura.animateTo(0f, tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) {
            voce.entrata = value
        }
        ospite.rimuovi(voce)
        voce.onChiudiEsterno()
    }
    PredictiveBackHandler(enabled = inCima && !voce.chiusura) { eventi ->
        ritorno?.cancel()
        ritorno = null
        try {
            eventi.collect { e ->
                arretramento.snapTo(e.progress)
                voce.arretramento = e.progress
            }
            voce.chiusura = true
        } catch (annullato: CancellationException) {
            ritorno = scope.launch {
                arretramento.animateTo(0f, tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) {
                    voce.arretramento = value
                }
            }
            throw annullato
        }
    }
    val forma = voce.forma ?: MaterialTheme.shapes.extraLarge
    val colore = voce.colore ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val contenuto = voce.contenuto
    val chiudi: () -> Unit = { if (!voce.chiusura) voce.chiusura = true }
    PannelloAncorato(
        ancora = voce.ancora,
        larghezzaMassima = voce.larghezzaMassima,
        margine = voce.margine,
        onChiudi = chiudi,
        // Il pannello si espande dal controllo e, chiudendo, ritorna verso di lui.
        espansione = { voce.entrata },
    ) { pannelloModifier ->
        Surface(
            shape = forma,
            color = colore,
            shadowElevation = 12.dp,
            modifier = pannelloModifier.graphicsLayer {
                val r = voce.arretramento.coerceIn(0f, 1f)
                val scala = 1f - 0.06f * r
                alpha = 1f - 0.12f * r
                scaleX = scala
                scaleY = scala
            },
        ) {
            contenuto()
        }
    }
}

/**
 * Pannello ancorato nato dal controllo che lo apre. Non usa una finestra di dialogo: vive sopra la
 * schermata senza scurire il fondo e si chiude toccando fuori, con Indietro o con [onChiudi].
 */
@Composable
fun DialogoAncorato(
    ancora: Rect,
    onChiudi: () -> Unit,
    larghezzaMassima: Dp = 420.dp,
    margine: Dp = 12.dp,
    forma: Shape = MaterialTheme.shapes.extraLarge,
    colore: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contenuto: @Composable () -> Unit,
) {
    val ospite = LocalOspitePannelli.current ?: return
    val voce = remember { ospite.nuovaVoce() }
    val chiudi by rememberUpdatedState(onChiudi)
    val contenutoAggiornato by rememberUpdatedState(contenuto)
    SideEffect {
        voce.ancora = ancora
        voce.larghezzaMassima = larghezzaMassima
        voce.margine = margine
        voce.forma = forma
        voce.colore = colore
        voce.contenuto = { contenutoAggiornato() }
        voce.onChiudiEsterno = { chiudi() }
    }
    DisposableEffect(voce) {
        ospite.aggiungi(voce)
        onDispose {
            // Chiusura da un comando del pannello: lascia finire l'animazione verso il controllo.
            if (voce.chiusura) ospite.rimuovi(voce) else voce.chiusura = true
        }
    }
}

/**
 * Misura un pannello come overlay della schermata e lo colloca vicino al controllo che lo ha aperto.
 * [ancora] e' espresso in coordinate locali alla radice Compose che ospita questo layout.
 */
@Composable
fun PannelloAncorato(
    ancora: Rect,
    modifier: Modifier = Modifier,
    larghezzaMassima: Dp = 420.dp,
    margine: Dp = 12.dp,
    distanza: Dp = 8.dp,
    onChiudi: (() -> Unit)? = null,
    espansione: () -> Float = { 1f },
    contenuto: @Composable (Modifier) -> Unit,
) {
    val densita = LocalDensity.current
    val larghezzaMassimaPx = with(densita) { larghezzaMassima.roundToPx() }
    val marginePx = with(densita) { margine.roundToPx() }
    val distanzaPx = with(densita) { distanza.roundToPx() }

    Layout(
        content = {
            // Tocco fuori dal pannello: lo chiude, senza velare lo sfondo.
            if (onChiudi != null) {
                val interazione = remember { MutableInteractionSource() }
                Box(
                    Modifier.fillMaxSize().clickable(
                        interactionSource = interazione,
                        indication = null,
                        onClickLabel = "Chiudi il pannello",
                        onClick = onChiudi,
                    ),
                )
            }
            contenuto(Modifier)
        },
        modifier = modifier.fillMaxSize(),
    ) { misurabili, vincoli ->
        val larghezzaFinestra = vincoli.maxWidth
        val altezzaFinestra = vincoli.maxHeight
        val larghezzaDisponibile = (larghezzaFinestra - 2 * marginePx)
            .coerceAtLeast(0)
            .coerceAtMost(larghezzaMassimaPx)
        val altezzaDisponibile = (altezzaFinestra - 2 * marginePx).coerceAtLeast(0)
        val conSfondo = onChiudi != null
        val pannello = (if (conSfondo) misurabili[1] else misurabili.single()).measure(
            Constraints(
                minWidth = 0,
                maxWidth = larghezzaDisponibile,
                minHeight = 0,
                maxHeight = altezzaDisponibile,
            ),
        )
        val posizione = posizionePannelloAncorato(
            ancora = IntRect(
                ancora.left.roundToInt(),
                ancora.top.roundToInt(),
                ancora.right.roundToInt(),
                ancora.bottom.roundToInt(),
            ),
            dimensioniPannello = IntSize(pannello.width, pannello.height),
            dimensioniFinestra = IntSize(larghezzaFinestra, altezzaFinestra),
            margine = marginePx,
            distanza = distanzaPx,
        )
        if (conSfondo) {
            val sfondo = misurabili[0].measure(Constraints.fixed(larghezzaFinestra, altezzaFinestra))
            layout(larghezzaFinestra, altezzaFinestra) {
                sfondo.place(0, 0)
                val e = espansione().coerceIn(0f, 1f)
                if (e >= 0.999f) {
                    pannello.place(x = posizione.x, y = posizione.y)
                } else {
                    val t = trasformazioneEspansione(ancora, posizione, IntSize(pannello.width, pannello.height), e)
                    pannello.placeWithLayer(x = posizione.x, y = posizione.y) {
                        translationX = t.translationX
                        translationY = t.translationY
                        scaleX = t.scalaX
                        scaleY = t.scalaY
                        alpha = t.alpha
                    }
                }
            }
        } else {
            layout(larghezzaFinestra, altezzaFinestra) {
                val e = espansione().coerceIn(0f, 1f)
                if (e >= 0.999f) {
                    pannello.place(x = posizione.x, y = posizione.y)
                } else {
                    val t = trasformazioneEspansione(ancora, posizione, IntSize(pannello.width, pannello.height), e)
                    pannello.placeWithLayer(x = posizione.x, y = posizione.y) {
                        translationX = t.translationX
                        translationY = t.translationY
                        scaleX = t.scalaX
                        scaleY = t.scalaY
                        alpha = t.alpha
                    }
                }
            }
        }
    }
}

internal data class TrasformazionePannello(
    val translationX: Float,
    val translationY: Float,
    val scalaX: Float,
    val scalaY: Float,
    val alpha: Float,
)

/**
 * Trasforma il pannello, gia' misurato nella sua posizione finale, in modo che a progresso 0
 * coincida con il controllo [ancora] e a progresso 1 resti esattamente dove e' stato disposto.
 * Il bordo del rettangolo interpolato resta tra l'ancora e la posizione finale, quindi dentro
 * lo schermo anche se il controllo e' vicino a un bordo.
 */
internal fun trasformazioneEspansione(
    ancora: Rect,
    posizione: IntOffset,
    dimensioni: IntSize,
    progresso: Float,
): TrasformazionePannello {
    val e = progresso.coerceIn(0f, 1f)
    val w = dimensioni.width.toFloat()
    val h = dimensioni.height.toFloat()
    if (e >= 0.999f || w <= 0f || h <= 0f) {
        return TrasformazionePannello(0f, 0f, 1f, 1f, 1f)
    }
    val cx = posizione.x + w / 2f
    val cy = posizione.y + h / 2f
    val haAncora = ancora.width > 0f && ancora.height > 0f
    val bx = if (haAncora) ancora.center.x else cx
    val by = if (haAncora) ancora.center.y else cy
    val s0x = if (haAncora) (ancora.width / w).coerceIn(0.08f, 1f) else 0.35f
    val s0y = if (haAncora) (ancora.height / h).coerceIn(0.08f, 1f) else 0.35f
    val scalaX = s0x + (1f - s0x) * e
    val scalaY = s0y + (1f - s0y) * e
    val mx = bx + (cx - bx) * e
    val my = by + (cy - by) * e
    return TrasformazionePannello(
        translationX = mx - cx,
        translationY = my - cy,
        scalaX = scalaX,
        scalaY = scalaY,
        alpha = 0.2f + 0.8f * e,
    )
}

/** Posizione deterministica: sotto l'ancora se c'e' spazio, altrimenti sopra, sempre dentro la finestra. */
internal fun posizionePannelloAncorato(
    ancora: IntRect,
    dimensioniPannello: IntSize,
    dimensioniFinestra: IntSize,
    margine: Int,
    distanza: Int,
): IntOffset {
    val massimoX = (dimensioniFinestra.width - dimensioniPannello.width - margine).coerceAtLeast(margine)
    val x = (ancora.left + (ancora.width - dimensioniPannello.width) / 2)
        .coerceIn(margine, massimoX)

    val massimoY = (dimensioniFinestra.height - dimensioniPannello.height - margine).coerceAtLeast(margine)
    val sotto = (ancora.bottom + distanza).coerceAtLeast(margine)
    val sopra = ancora.top - distanza - dimensioniPannello.height
    val y = when {
        sotto <= massimoY -> sotto
        sopra >= margine -> sopra
        else -> sotto.coerceIn(margine, massimoY)
    }
    return IntOffset(x, y)
}
