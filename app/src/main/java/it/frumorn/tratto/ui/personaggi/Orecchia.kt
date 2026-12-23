package it.frumorn.tratto.ui.personaggi

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.VirgolaInchiostro
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Orecchia: il personaggio di Lezioni. È l'angolo di pagina piegato, con il retro giallo.
 * Vive sul bordo del foglio e si affaccia da lì: carta davanti, piega dietro.
 */
@Composable
fun Orecchia(
    modifier: Modifier = Modifier,
    espressione: Espressione = Espressione.RIPOSO,
    animato: Boolean = true,
    entrata: Boolean = true,
) {
    val ridotto = ricordaMovimentoRidotto()
    val muovi = animato && !ridotto
    val respiro = respiroLento(muovi, periodoMs = 5200)
    val blink = remember { Animatable(1f) }
    val occhiAperti = espressione != Espressione.FELICE && espressione != Espressione.SBIRCIA

    LaunchedEffect(muovi, occhiAperti) {
        if (!muovi || !occhiAperti) {
            blink.snapTo(1f)
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(3600, 6200))
            blink.animateTo(0f, tween(90))
            blink.animateTo(1f, tween(130))
        }
    }

    // Si affaccia dal bordo: parte fuori dal foglio e si assesta.
    val affaccio = remember { Animatable(if (muovi && entrata) 0f else 1f) }
    LaunchedEffect(muovi, entrata) {
        if (muovi && entrata) affaccio.animateTo(1f, spring(dampingRatio = 0.66f, stiffness = 240f))
        else affaccio.snapTo(1f)
    }

    Box(
        modifier.decorativo().drawBehind {
            disegnaOrecchia(
                espressione = espressione,
                respiro = respiro?.invoke() ?: 0.35f,
                blink = blink.value,
                fuori = 1f - affaccio.value,
            )
        },
    )
}

private fun DrawScope.disegnaOrecchia(
    espressione: Espressione,
    respiro: Float,
    blink: Float,
    fuori: Float,
) {
    val s = size.minDimension
    if (s <= 0f) return
    val (micro, mini) = misuraPiccola()
    val spostamento = fuori * s * 0.34f
    val x0 = s * 0.08f + spostamento
    val y0 = s * 0.09f - respiro * s * 0.012f
    val x1 = s * 0.94f + spostamento
    val y1 = s * 0.94f
    val taglio = (x1 - x0) * (0.40f + respiro * 0.03f)
    val raggio = s * 0.06f
    val forma = pagina(x0, y0, x1, y1, taglio, raggio)

    // Ombra piana: niente sfocatura, un solo tono d'inchiostro trasparente.
    drawPath(pagina(x0 + s * 0.03f, y0 + s * 0.04f, x1 + s * 0.02f, y1 + s * 0.02f, taglio, raggio), VirgolaInchiostro.copy(alpha = 0.12f))
    drawPath(forma, CartaOrecchia)
    drawPath(forma, VirgolaInchiostro.copy(alpha = 0.14f), style = Stroke(s * 0.012f))

    // La piega gialla: il retro del foglio che si vede nell'angolo tagliato.
    val piega = Path().apply {
        moveTo(x1 - taglio, y0)
        lineTo(x1, y0 + taglio)
        lineTo(x1, y0)
        close()
    }
    drawPath(piega, VirgolaGiallo)
    drawLine(
        color = VirgolaInchiostro.copy(alpha = 0.16f),
        start = Offset(x1 - taglio, y0),
        end = Offset(x1, y0 + taglio),
        strokeWidth = s * 0.012f,
        cap = StrokeCap.Round,
    )

    val cx = (x0 + x1) / 2f - (x1 - x0) * 0.10f
    val occhiY = (y0 + y1) / 2f + (y1 - y0) * 0.02f
    volto(
        cx = cx,
        occhiY = occhiY,
        boccaY = occhiY + s * 0.14f,
        dx = (x1 - x0) * (if (micro) 0.17f else 0.15f),
        unita = s,
        espressione = espressione,
        blink = blink,
        micro = micro,
        mini = mini,
        unSoloOcchio = espressione == Espressione.SBIRCIA,
    )
}

/** Silhouette di un foglio con l'angolo in alto a destra tagliato per la piega. */
private fun pagina(x0: Float, y0: Float, x1: Float, y1: Float, taglio: Float, r: Float): Path {
    val p = Path()
    p.moveTo(x0 + r, y0)
    p.lineTo(x1 - taglio, y0)
    p.lineTo(x1, y0 + taglio)
    p.lineTo(x1, y1 - r)
    p.quadraticBezierTo(x1, y1, x1 - r, y1)
    p.lineTo(x0 + r, y1)
    p.quadraticBezierTo(x0, y1, x0, y1 - r)
    p.lineTo(x0, y0 + r)
    p.quadraticBezierTo(x0, y0, x0 + r, y0)
    p.close()
    return p
}
