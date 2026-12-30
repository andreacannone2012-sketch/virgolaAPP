package it.frumorn.tratto.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlin.math.roundToInt

/** Ricorda dove si trova un controllo sullo schermo, per ancorare il pannello che apre. */
class Ancora {
    var rect by mutableStateOf(Rect.Zero)
}

@Composable
fun ricordaAncora(): Ancora = remember { Ancora() }

/** Segna il controllo come ancora per il pannello che apre. */
fun Modifier.ancora(ancora: Ancora): Modifier = onGloballyPositioned { ancora.rect = it.boundsInRoot() }

/**
 * Pannello che nasce dal controllo [ancora] (coordinate della radice dell'activity), in una finestra
 * a tutto schermo. Sostituisce i dialoghi al centro: compare con una comparsa leggera e si chiude
 * toccando fuori, con Indietro o con [onChiudi].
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
    val comparsa = remember { Animatable(0f) }
    var visibile by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { comparsa.animateTo(1f, tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) }
    LaunchedEffect(visibile) {
        if (!visibile) {
            comparsa.animateTo(0f, tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit))
            onChiudi()
        }
    }
    val chiudi: () -> Unit = { visibile = false }
    Dialog(
        onDismissRequest = chiudi,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            PannelloAncorato(
                ancora = ancora,
                larghezzaMassima = larghezzaMassima,
                margine = margine,
                onChiudi = chiudi,
            ) { pannelloModifier ->
                Surface(
                    shape = forma,
                    color = colore,
                    shadowElevation = 16.dp,
                    modifier = pannelloModifier.graphicsLayer {
                        val p = comparsa.value
                        alpha = p
                        scaleX = 0.94f + 0.06f * p
                        scaleY = 0.94f + 0.06f * p
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    },
                ) {
                    contenuto()
                }
            }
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
    contenuto: @Composable (Modifier) -> Unit,
) {
    val densita = LocalDensity.current
    val larghezzaMassimaPx = with(densita) { larghezzaMassima.roundToPx() }
    val marginePx = with(densita) { margine.roundToPx() }
    val distanzaPx = with(densita) { distanza.roundToPx() }

    Layout(
        content = {
            // Velatura trasparente dietro il pannello: un tocco fuori lo chiude.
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
                pannello.place(x = posizione.x, y = posizione.y)
            }
        } else {
            layout(larghezzaFinestra, altezzaFinestra) {
                pannello.place(x = posizione.x, y = posizione.y)
            }
        }
    }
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
