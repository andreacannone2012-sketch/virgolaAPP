package it.frumorn.tratto.ui.personaggi

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.VirgolaInchiostro

/*
 * Il disegno dei due personaggi: solo primitive vettoriali, nitide a ogni misura.
 * [tratto] è il colore del tema per ciò che poggia sullo sfondo (riga, ombra, bordo), così
 * si vede sia in chiaro sia in scuro. Il volto resta sempre inchiostro, perché sta su giallo o carta.
 */

private val Carta = Color(0xFFF4EEDF)
private val GialloOmbra = Color(0xFFEDB20E)
private val Riflesso = Color(0xFFFFFDF5)
/** L'ombra è sempre scura: sul tema scuro un'ombra chiara sembrerebbe un alone. */
private val Ombra = Color(0xFF000000)

/** Sotto 48 dp restano sagoma e occhi; da 72 dp arrivano i dettagli fini. */
private class Taglia(val micro: Boolean, val grande: Boolean)

private fun DrawScope.taglia() = Taglia(size.minDimension < 48.dp.toPx(), size.minDimension >= 72.dp.toPx())

internal fun DrawScope.disegnaPunto(posa: Posa, respiro: Float, linea: Boolean, tratto: Color) {
    val s = size.minDimension
    if (s <= 0f) return
    val t = taglia()
    val cx = size.width / 2f
    val terra = s * 0.90f
    val allunga = (posa.allunga + (respiro - 0.5f) * 0.022f).coerceIn(-0.16f, 0.14f)
    val rx = s * 0.33f * (1f - allunga * 0.7f)
    val ry = s * 0.29f * (1f + allunga)
    val salto = posa.salto.coerceAtLeast(0f) * s
    val base = terra - salto
    val cy = base - ry

    // L'ombra si stringe e schiarisce mentre Punto si stacca: è quello che dà il peso.
    val ombra = (1f - posa.salto * 4f).coerceIn(0.4f, 1f)
    drawOval(
        Ombra.copy(alpha = 0.14f * ombra),
        topLeft = Offset(cx - s * 0.27f * ombra, terra - s * 0.022f),
        size = Size(s * 0.54f * ombra, s * 0.055f),
    )
    if (linea && !t.micro) {
        drawLine(tratto.copy(alpha = 0.20f), Offset(s * 0.06f + cx - s / 2f, terra + s * 0.05f),
            Offset(cx + s * 0.44f, terra + s * 0.05f), s * 0.016f, StrokeCap.Round)
    }

    rotate(posa.inclina, Offset(cx, base)) {
        // Il ciuffo a virgola: nasce dietro la testa e si piega attorno alla radice.
        val radice = Offset(cx + rx * 0.10f, cy - ry * 0.88f)
        rotate(posa.ciuffo.coerceIn(-50f, 85f), radice) {
            val c = Path().apply {
                moveTo(radice.x - s * 0.085f, radice.y + s * 0.025f)
                cubicTo(radice.x - s * 0.080f, radice.y - s * 0.085f, radice.x + s * 0.015f, radice.y - s * 0.170f,
                    radice.x + s * 0.135f, radice.y - s * 0.145f)
                cubicTo(radice.x + s * 0.065f, radice.y - s * 0.115f, radice.x + s * 0.045f, radice.y - s * 0.060f,
                    radice.x + s * 0.075f, radice.y + s * 0.030f)
                close()
            }
            drawPath(c, VirgolaGiallo)
        }
        val corpo = goccia(cx, cy, rx, ry)
        drawPath(corpo, VirgolaGiallo)
        if (t.grande) {
            // Un solo tono piatto sotto la pancia e un tocco di luce: volume senza sfumature.
            val pancia = Path().apply {
                moveTo(cx - rx * 0.80f, cy + ry * 0.66f)
                quadraticTo(cx, cy + ry * 0.80f, cx + rx * 0.80f, cy + ry * 0.66f)
                cubicTo(cx + rx * 0.52f, cy + ry, cx + rx * 0.30f, cy + ry, cx, cy + ry)
                cubicTo(cx - rx * 0.30f, cy + ry, cx - rx * 0.52f, cy + ry, cx - rx * 0.80f, cy + ry * 0.66f)
                close()
            }
            drawPath(pancia, GialloOmbra.copy(alpha = 0.55f))
            val luce = Path().apply {
                moveTo(cx - rx * 0.72f, cy - ry * 0.28f)
                quadraticTo(cx - rx * 0.62f, cy - ry * 0.64f, cx - rx * 0.30f, cy - ry * 0.76f)
            }
            drawPath(luce, Riflesso.copy(alpha = 0.75f), style = Stroke(s * 0.022f, cap = StrokeCap.Round))
        }
        volto(posa, cx, cy - ry * 0.04f, s * 0.118f, s, t)
    }
}

/** Il corpo: tondo sopra, più largo e seduto sotto. */
private fun goccia(cx: Float, cy: Float, rx: Float, ry: Float) = Path().apply {
    val m = cy + ry * 0.12f
    moveTo(cx, cy - ry)
    cubicTo(cx + rx * 0.58f, cy - ry, cx + rx, cy - ry * 0.48f, cx + rx, m)
    cubicTo(cx + rx, cy + ry * 0.76f, cx + rx * 0.64f, cy + ry, cx, cy + ry)
    cubicTo(cx - rx * 0.64f, cy + ry, cx - rx, cy + ry * 0.76f, cx - rx, m)
    cubicTo(cx - rx, cy - ry * 0.48f, cx - rx * 0.58f, cy - ry, cx, cy - ry)
    close()
}

internal fun DrawScope.disegnaOrecchia(posa: Posa, respiro: Float, fuori: Float, tratto: Color) {
    val s = size.minDimension
    if (s <= 0f) return
    val t = taglia()
    val ox = (size.width - s) / 2f
    val x0 = ox + s * 0.13f
    val x1 = ox + s * 0.85f
    val y0 = s * 0.14f
    val y1 = s * 0.90f
    val w = x1 - x0
    val piede = Offset((x0 + x1) / 2f, y1)

    translate(left = fuori * s * 0.5f) {
        val ombra = (1f - posa.salto * 4f).coerceIn(0.4f, 1f)
        drawOval(Ombra.copy(alpha = 0.14f * ombra), Offset(piede.x - s * 0.32f * ombra, y1 - s * 0.012f),
            Size(s * 0.64f * ombra, s * 0.055f))
        // Salta meno di Punto: l’orecchio dritto arriva già vicino al bordo.
        translate(top = -posa.salto.coerceAtLeast(0f) * s * 0.55f) {
            rotate(posa.inclina - fuori * 14f, piede) {
                val a = (posa.allunga + (respiro - 0.5f) * 0.016f).coerceIn(-0.1f, 0.08f)
                scale(1f - a * 0.6f, 1f + a, piede) { foglio(posa, x0, y0, x1, y1, w, s, t, tratto) }
            }
        }
    }
}

private fun DrawScope.foglio(
    posa: Posa, x0: Float, y0: Float, x1: Float, y1: Float, w: Float, s: Float, t: Taglia, tratto: Color,
) {
    val taglio = w * posa.piega.coerceIn(0.28f, 0.50f)
    val r = s * 0.11f
    val forma = Path().apply {
        moveTo(x0 + r, y0)
        lineTo(x1 - taglio, y0)
        lineTo(x1, y0 + taglio)
        lineTo(x1, y1 - r)
        quadraticTo(x1, y1, x1 - r, y1)
        lineTo(x0 + r, y1)
        quadraticTo(x0, y1, x0, y1 - r)
        lineTo(x0, y0 + r)
        quadraticTo(x0, y0, x0 + r, y0)
        close()
    }
    drawPath(forma, Carta)
    drawPath(forma, tratto.copy(alpha = 0.24f), style = Stroke(s * 0.014f))
    if (t.grande) {
        // Due righe di quaderno ai piedi: è un foglio, non una tessera.
        for ((k, lunga) in listOf(0.085f to 0.70f, 0.040f to 0.46f)) {
            drawLine(VirgolaInchiostro.copy(alpha = 0.10f), Offset(x0 + w * 0.15f, y1 - s * k),
                Offset(x0 + w * (0.15f + lunga), y1 - s * k), s * 0.012f, StrokeCap.Round)
        }
    }

    // L'orecchio: la punta va dal foglio (adagiata) fino oltre l'angolo (dritta).
    val su = posa.orecchio.coerceIn(0f, 1.15f)
    val a = Offset(x1 - taglio, y0)
    val b = Offset(x1, y0 + taglio)
    val adagiata = Offset(x1 - taglio * 0.98f, y0 + taglio * 1.02f)
    val dritta = Offset(x1 + s * 0.090f, y0 - s * 0.115f)
    val punta = Offset(adagiata.x + (dritta.x - adagiata.x) * su, adagiata.y + (dritta.y - adagiata.y) * su)
    fun verso(da: Offset, ad: Offset, k: Float) = Offset(da.x + (ad.x - da.x) * k, da.y + (ad.y - da.y) * k)
    val morbida = if (su > 0.6f) 0.13f else 0.22f
    val p1 = verso(punta, a, morbida)
    val p2 = verso(punta, b, morbida)
    // I fianchi si gonfiano di poco verso l'esterno: un orecchio morbido, non un triangolo.
    val ga = verso(verso(a, p1, 0.5f), b, -0.10f)
    val gb = verso(verso(b, p2, 0.5f), a, -0.10f)
    val orecchio = Path().apply {
        moveTo(a.x, a.y)
        quadraticTo(ga.x, ga.y, p1.x, p1.y)
        quadraticTo(punta.x, punta.y, p2.x, p2.y)
        quadraticTo(gb.x, gb.y, b.x, b.y)
        close()
    }
    if (su < 0.5f) {
        translate(-s * 0.014f, s * 0.022f) { drawPath(orecchio, VirgolaInchiostro.copy(alpha = 0.12f * (1f - su * 2f))) }
    }
    drawPath(orecchio, VirgolaGiallo)
    if (su > 0.6f && t.grande) {
        // L'incavo dell'orecchio dritto: lo distingue da un angolo colorato.
        val dentro = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
        val cima = verso(dentro, punta, 0.68f)
        val conca = Path().apply {
            moveTo(verso(a, b, 0.30f).x, verso(a, b, 0.30f).y)
            quadraticTo(verso(dentro, cima, 0.55f).x - s * 0.02f, verso(dentro, cima, 0.55f).y - s * 0.02f, cima.x, cima.y)
            quadraticTo(verso(dentro, cima, 0.55f).x + s * 0.02f, verso(dentro, cima, 0.55f).y + s * 0.02f,
                verso(a, b, 0.70f).x, verso(a, b, 0.70f).y)
            close()
        }
        drawPath(conca, GialloOmbra.copy(alpha = 0.75f))
    }
    drawLine(GialloOmbra, a, b, s * 0.020f, StrokeCap.Round)

    volto(posa, x0 + w * 0.45f, y0 + (y1 - y0) * 0.56f, s * 0.115f, s, t)
}

/** Il volto comune: occhi tondi d'inchiostro, una bocca che si piega, sopracciglia solo se servono. */
private fun DrawScope.volto(posa: Posa, cx: Float, cy: Float, dx: Float, s: Float, t: Taglia) {
    val gx = posa.sguardoX.coerceIn(-1.1f, 1.1f) * s * 0.034f
    val gy = posa.sguardoY.coerceIn(-1.1f, 1.1f) * s * 0.026f
    val distanza = if (t.micro) dx * 1.15f else dx
    val rx = s * (if (t.micro) 0.052f else 0.034f)
    val ry = s * (if (t.micro) 0.078f else 0.052f)
    val arco = posa.arco.coerceIn(0f, 1f)

    for (lato in intArrayOf(-1, 1)) {
        val x = cx + lato * distanza + gx
        val y = cy + gy
        val apertura = (if (lato < 0) posa.occhioSx else posa.occhioDx).coerceIn(0f, 1.2f)
        if (arco < 0.5f) {
            val h = ry * apertura * (1f - arco * 1.4f)
            if (h > s * 0.009f) {
                drawOval(VirgolaInchiostro, Offset(x - rx, y - h), Size(rx * 2f, h * 2f))
                if (t.grande && h > ry * 0.65f) drawCircle(Riflesso, s * 0.011f, Offset(x + rx * 0.30f, y - h * 0.42f))
            } else {
                drawLine(VirgolaInchiostro, Offset(x - rx, y), Offset(x + rx, y), s * 0.024f, StrokeCap.Round)
            }
        } else {
            val p = Path().apply {
                moveTo(x - rx * 1.35f, y + ry * 0.25f)
                quadraticTo(x, y - ry * (0.25f + arco), x + rx * 1.35f, y + ry * 0.25f)
            }
            drawPath(p, VirgolaInchiostro, style = Stroke(s * (if (t.micro) 0.055f else 0.034f), cap = StrokeCap.Round))
        }
        val ciglia = posa.ciglia.coerceIn(0f, 1f)
        if (!t.micro && ciglia > 0.02f) {
            val alza = if (lato > 0) posa.cigliaSu * s * 0.032f else 0f
            val pena = posa.cigliaPena * s * 0.022f
            val yc = y - ry - s * 0.040f - alza
            drawLine(VirgolaInchiostro.copy(alpha = ciglia), Offset(x - rx * 1.1f, yc - lato * pena),
                Offset(x + rx * 1.1f, yc + lato * pena), s * 0.022f, StrokeCap.Round)
        }
    }
    if (t.micro) return

    // La bocca è sempre la stessa forma: cambiano larghezza, curva, apertura e simmetria.
    val mx = cx + gx * 0.5f + posa.storta * s * 0.018f
    val my = cy + s * 0.118f + gy * 0.4f
    val meta = s * 0.062f * posa.boccaLarga.coerceIn(0.3f, 1.3f)
    val curva = posa.curva.coerceIn(-1f, 1.1f) * s * 0.055f
    val storta = posa.storta * s * 0.020f
    val aperta = posa.aperta.coerceIn(0f, 1f) * s * 0.105f
    val sinistra = Offset(mx - meta, my + storta)
    val destra = Offset(mx + meta, my - storta)
    val bocca = Path().apply {
        moveTo(sinistra.x, sinistra.y)
        quadraticTo(mx, my + curva, destra.x, destra.y)
        if (aperta > s * 0.006f) {
            quadraticTo(mx, my + curva + aperta * 1.6f, sinistra.x, sinistra.y)
            close()
        }
    }
    if (aperta > s * 0.006f) drawPath(bocca, VirgolaInchiostro)
    drawPath(bocca, VirgolaInchiostro, style = Stroke(s * 0.028f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
