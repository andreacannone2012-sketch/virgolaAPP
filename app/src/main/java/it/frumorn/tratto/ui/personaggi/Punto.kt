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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.VirgolaInchiostro
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Punto: la guida di Virgola. Un punto fermo giallo che sta sulla riga di base.
 * Respira, sbatte le palpebre e cambia espressione; non salta se non serve.
 *
 * La dimensione arriva dal modifier: il disegno si adatta e resta vettoriale.
 */
@Composable
fun Punto(
    modifier: Modifier = Modifier,
    espressione: Espressione = Espressione.RIPOSO,
    linea: Boolean = true,
    animato: Boolean = true,
) {
    val ridotto = ricordaMovimentoRidotto()
    val muovi = animato && !ridotto
    val respiro = respiroLento(muovi)
    val blink = remember { Animatable(1f) }
    val occhiAperti = espressione != Espressione.FELICE

    LaunchedEffect(muovi, occhiAperti) {
        if (!muovi || !occhiAperti) {
            blink.snapTo(1f)
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(3200, 5600))
            blink.animateTo(0f, tween(90))
            blink.animateTo(1f, tween(120))
        }
    }

    // Entra assestandosi: una volta sola, quando la schermata si apre.
    val entrata = remember { Animatable(if (muovi) 0f else 1f) }
    LaunchedEffect(muovi) {
        if (muovi) entrata.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 420f)) else entrata.snapTo(1f)
    }

    Box(
        modifier.decorativo().drawBehind {
            disegnaPunto(
                espressione = espressione,
                respiro = respiro?.invoke() ?: 0.35f,
                blink = blink.value,
                entrata = entrata.value,
                linea = linea,
            )
        },
    )
}

private fun DrawScope.disegnaPunto(
    espressione: Espressione,
    respiro: Float,
    blink: Float,
    entrata: Float,
    linea: Boolean,
) {
    val s = size.minDimension
    if (s <= 0f) return
    val (micro, mini) = misuraPiccola()
    val cx = size.width / 2f
    val baseY = s * 0.93f
    val rx = s * 0.315f
    val ry = s * 0.285f
    val scalaX = (1f - respiro * 0.010f) * (0.9f + 0.1f * entrata)
    val scalaY = (1f + respiro * 0.018f) * (0.9f + 0.1f * entrata)
    val cy = baseY - ry * scalaY - s * 0.02f
    val inclinazione = when (espressione) {
        Espressione.INDICA -> -11f
        Espressione.PENSA -> -5f
        Espressione.DUBBIO -> 6f
        else -> 0f
    }

    if (linea && !micro) {
        drawLine(
            color = VirgolaInchiostro.copy(alpha = 0.14f),
            start = Offset(cx - s * 0.36f, baseY + s * 0.035f),
            end = Offset(cx + s * 0.36f, baseY + s * 0.035f),
            strokeWidth = s * 0.018f,
            cap = StrokeCap.Round,
        )
    }

    rotate(inclinazione, Offset(cx, baseY)) {
        drawPath(squircle(cx, cy, rx * scalaX, ry * scalaY), VirgolaGiallo)
        volto(
            cx = cx,
            occhiY = cy - ry * 0.05f,
            boccaY = cy + ry * 0.44f,
            dx = rx * (if (micro) 0.40f else 0.38f),
            unita = s,
            espressione = espressione,
            blink = blink,
            micro = micro,
            mini = mini,
        )
    }
}
