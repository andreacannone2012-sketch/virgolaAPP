package it.frumorn.tratto.ui.personaggi

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.VirgolaInchiostro

/**
 * I due personaggi di Virgola, disegnati a vettori con le primitive di Compose.
 *
 * Stesso inchiostro per il volto, stesso giallo di marca: Punto è la guida dell'app (un punto
 * fermo giallo sulla riga), Orecchia è il personaggio di Lezioni (l'angolo di pagina piegato).
 * Il disegno avviene sempre alla dimensione finale, quindi resta nitido a ogni misura.
 */
enum class Espressione { RIPOSO, ASCOLTA, INDICA, PENSA, DUBBIO, FELICE, DISPIACIUTO, SBIRCIA }

/** Carta calda di Orecchia: si stacca dal foglio bianco senza sparire. */
internal val CartaOrecchia = Color(0xFFF2ECDE)

/** Le figure sono decorative: TalkBack legge il testo accanto, non il disegno. */
internal fun Modifier.decorativo(): Modifier = this.clearAndSetSemantics {}

/**
 * Vero quando il sistema chiede di ridurre le animazioni (opzione "Rimuovi animazioni").
 * Si rilegge al ritorno in primo piano: la scelta dell'utente vale senza riavviare l'app.
 */
@Composable
internal fun ricordaMovimentoRidotto(): Boolean {
    val contesto = androidx.compose.ui.platform.LocalContext.current
    var ridotto by remember { mutableStateOf(animazioniSpente(contesto)) }
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo, contesto) {
        val osservatore = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) ridotto = animazioniSpente(contesto)
        }
        ciclo.lifecycle.addObserver(osservatore)
        onDispose { ciclo.lifecycle.removeObserver(osservatore) }
    }
    return ridotto
}

private fun animazioniSpente(contesto: Context): Boolean = runCatching {
    Settings.Global.getFloat(contesto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/** Respiro lento e continuo: muove di pochi decimi di dp e non chiede attenzione. */
@Composable
internal fun respiroLento(muovi: Boolean, periodoMs: Int = 4200): (() -> Float)? {
    if (!muovi) return null
    val transizione = rememberInfiniteTransition(label = "respiro")
    val valore by transizione.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(periodoMs, easing = LinearEasing), RepeatMode.Reverse),
        label = "respiro",
    )
    return { valore }
}

/** Un punto fermo arrotondato: il corpo dei due personaggi. */
internal fun squircle(cx: Float, cy: Float, rx: Float, ry: Float, k: Float = 0.62f): Path {
    val p = Path()
    val ox = rx * k
    val oy = ry * k
    p.moveTo(cx, cy - ry)
    p.cubicTo(cx + ox, cy - ry, cx + rx, cy - oy, cx + rx, cy)
    p.cubicTo(cx + rx, cy + oy, cx + ox, cy + ry, cx, cy + ry)
    p.cubicTo(cx - ox, cy + ry, cx - rx, cy + oy, cx - rx, cy)
    p.cubicTo(cx - rx, cy - oy, cx - ox, cy - ry, cx, cy - ry)
    p.close()
    return p
}

/**
 * Il volto comune: occhi a trattino, pochi tratti, nessun contorno né guance.
 * [dx] è la distanza dal centro di ogni occhio, [unita] dà gli spessori.
 */
internal fun DrawScope.volto(
    cx: Float,
    occhiY: Float,
    boccaY: Float,
    dx: Float,
    unita: Float,
    espressione: Espressione,
    blink: Float,
    micro: Boolean,
    mini: Boolean,
    unSoloOcchio: Boolean = false,
) {
    val inchiostro = VirgolaInchiostro
    val spessore = unita * (if (micro) 0.052f else 0.038f)
    val cap = StrokeCap.Round
    val occhioW = unita * (if (micro) 0.05f else 0.04f)
    val occhioH = unita * (if (micro) 0.14f else if (mini) 0.10f else 0.088f)
    val sguardoX = when (espressione) { Espressione.INDICA -> unita * 0.035f; Espressione.DUBBIO -> unita * 0.010f; else -> 0f }
    val sguardoY = when (espressione) { Espressione.PENSA -> -unita * 0.010f; Espressione.DISPIACIUTO -> unita * 0.012f; else -> 0f }
    val h = occhioH * if (espressione == Espressione.FELICE) 1f else blink.coerceIn(0.06f, 1f)

    fun occhio(x: Float, primo: Boolean) {
        when (espressione) {
            Espressione.FELICE -> {
                val p = Path()
                val y = occhiY + h * 0.35f
                p.moveTo(x - occhioW * 1.4f, y)
                p.quadraticBezierTo(x, y - h * 1.15f, x + occhioW * 1.4f, y)
                drawPath(p, inchiostro, style = Stroke(spessore * 0.95f, cap = cap))
            }
            Espressione.ASCOLTA, Espressione.PENSA, Espressione.INDICA ->
                drawCircle(inchiostro, radius = occhioW * 1.15f, center = Offset(x + sguardoX, occhiY + sguardoY))
            Espressione.DUBBIO -> {
                if (primo) {
                    drawLine(
                        inchiostro,
                        Offset(x - occhioW * 0.7f, occhiY - h * 0.3f),
                        Offset(x + occhioW * 0.7f, occhiY - h * 0.3f),
                        spessore * 0.9f, cap,
                    )
                } else {
                    drawCircle(inchiostro, radius = occhioW * 1.2f, center = Offset(x + sguardoX, occhiY + sguardoY))
                }
            }
            Espressione.DISPIACIUTO -> drawLine(
                inchiostro,
                Offset(x - occhioW * 0.55f, occhiY - h * 0.16f),
                Offset(x + occhioW * 0.55f, occhiY + h * 0.12f),
                spessore * 0.95f, cap,
            )
            else -> drawLine(
                inchiostro,
                Offset(x + sguardoX, occhiY + sguardoY - h / 2f),
                Offset(x + sguardoX, occhiY + sguardoY + h / 2f),
                spessore, cap,
            )
        }
    }

    if (unSoloOcchio) {
        // Sbircia: un occhio solo, verso il bordo del foglio, senza bocca.
        drawLine(
            inchiostro,
            Offset(cx + dx * 0.4f, occhiY - occhioH * 0.45f),
            Offset(cx + dx * 0.4f, occhiY + occhioH * 0.45f),
            spessore, cap,
        )
        return
    }
    occhio(cx - dx, true)
    occhio(cx + dx, false)
    if (micro) return

    val mw = unita * (if (mini) 0.075f else 0.065f)
    fun arco(su: Boolean) {
        val p = Path()
        if (su) {
            p.moveTo(cx - mw, boccaY)
            p.quadraticBezierTo(cx, boccaY + unita * 0.055f, cx + mw, boccaY)
        } else {
            p.moveTo(cx - mw, boccaY + unita * 0.035f)
            p.quadraticBezierTo(cx, boccaY - unita * 0.04f, cx + mw, boccaY + unita * 0.035f)
        }
        drawPath(p, inchiostro, style = Stroke(spessore * 0.95f, cap = cap))
    }
    when (espressione) {
        Espressione.FELICE -> arco(true)
        Espressione.DISPIACIUTO -> arco(false)
        Espressione.ASCOLTA -> drawCircle(inchiostro, radius = unita * 0.026f, center = Offset(cx, boccaY))
        Espressione.PENSA -> drawLine(
            inchiostro,
            Offset(cx - mw * 0.6f, boccaY),
            Offset(cx + mw * 0.4f, boccaY),
            spessore * 0.85f, cap,
        )
        Espressione.DUBBIO -> {
            val p = Path()
            p.moveTo(cx - mw, boccaY + unita * 0.012f)
            p.quadraticBezierTo(cx - mw * 0.35f, boccaY - unita * 0.025f, cx, boccaY + unita * 0.006f)
            p.quadraticBezierTo(cx + mw * 0.35f, boccaY + unita * 0.03f, cx + mw, boccaY - unita * 0.008f)
            drawPath(p, inchiostro, style = Stroke(spessore * 0.85f, cap = cap))
        }
        else -> drawLine(
            inchiostro,
            Offset(cx - mw * 0.8f, boccaY),
            Offset(cx + mw * 0.6f, boccaY),
            spessore * 0.9f, cap,
        )
    }
}

/** Taglie: da 72 dp il volto è intero; 48–71 dp è mini; sotto 48 dp restano sagoma e occhi. */
internal fun DrawScope.misuraPiccola(): Pair<Boolean, Boolean> {
    val s = size.minDimension
    return (s < 48.dp.toPx()) to (s < 72.dp.toPx())
}
