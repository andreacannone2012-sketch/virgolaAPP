package it.frumorn.tratto.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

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
    contenuto: @Composable (Modifier) -> Unit,
) {
    val densita = LocalDensity.current
    val larghezzaMassimaPx = with(densita) { larghezzaMassima.roundToPx() }
    val marginePx = with(densita) { margine.roundToPx() }
    val distanzaPx = with(densita) { distanza.roundToPx() }

    Layout(
        content = { contenuto(Modifier) },
        modifier = modifier.fillMaxSize(),
    ) { misurabili, vincoli ->
        val larghezzaFinestra = vincoli.maxWidth
        val altezzaFinestra = vincoli.maxHeight
        val larghezzaDisponibile = (larghezzaFinestra - 2 * marginePx)
            .coerceAtLeast(0)
            .coerceAtMost(larghezzaMassimaPx)
        val altezzaDisponibile = (altezzaFinestra - 2 * marginePx).coerceAtLeast(0)
        val pannello = misurabili.single().measure(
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
        layout(larghezzaFinestra, altezzaFinestra) {
            pannello.place(x = posizione.x, y = posizione.y)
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
