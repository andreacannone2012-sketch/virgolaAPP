package it.frumorn.tratto.lezione

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * La mappa concettuale disegnata a raggiera: il concetto al centro, i rami intorno, i sotto-rami piu'
 * all'esterno. Lo stesso disegno serve alla lavagna (con lo zoom), alla nota e al PDF.
 */
object MappaDisegno {
    /** Una mappa gia' misurata: [disegna] la mette in un Canvas che parte da (0, 0), grande [larghezza] x [altezza]. */
    class Disegno(val larghezza: Float, val altezza: Float, val disegna: (Canvas) -> Unit)

    /** Un nodo della mappa in coordinate del disegno (origine in alto a sinistra). */
    class NodoGeo(
        val testo: String,
        val legame: String,
        val livello: Int,
        val padre: Int,
        /** Centro del riquadro del nodo. */
        val cx: Float,
        val cy: Float,
        val larghezza: Float,
        val altezza: Float,
        /** Larghezza interna disponibile per il testo del concetto. */
        val larghezzaTesto: Float,
        /** Misura del testo della relazione (0 se non c'e'). */
        val larghezzaLegame: Float,
        val altezzaLegame: Float,
    ) {
        val sinistra: Float get() = cx - larghezza / 2f
        val alto: Float get() = cy - altezza / 2f
    }

    /** Tutta la geometria della mappa, per costruirne oggetti modificabili (riquadri, testi, tratti). */
    class Geometria(val larghezza: Float, val altezza: Float, val nodi: List<NodoGeo>)

    private const val ALTI = "⁰¹²³⁴⁵⁶⁷⁸⁹"

    /** "x^2" diventa "x²": nelle immagini non si puo' usare l'apice del testo formattato. */
    fun apici(s: String): String =
        Regex("\\^(-?[0-9]+)").replace(s) { m -> m.groupValues[1].map { if (it == '-') '⁻' else ALTI[it - '0'] }.joinToString("") }

    private const val MARGINE = 28f
    private const val DENTRO_X = 16f
    private const val DENTRO_Y = 10f
    private const val LARGHEZZA_NODO = 240f
    private const val LARGHEZZA_CENTRO = 320f

    private class Nodo(val testo: String, val legame: String, val livello: Int, val padre: Int) {
        val figli = ArrayList<Int>()
        var foglie = 1
        var angolo = 0f
        var x = 0f
        var y = 0f
        var w = 0f
        var h = 0f
        lateinit var layoutTesto: StaticLayout
        var layoutLegame: StaticLayout? = null
    }

    fun carattere(c: Context, file: String, ripiego: Typeface): Typeface {
        val presente = runCatching { c.assets.list("fonts")?.contains(file) == true }.getOrDefault(false)
        return if (presente) runCatching { Typeface.createFromAsset(c.assets, "fonts/$file") }.getOrDefault(ripiego) else ripiego
    }

    private fun pennello(f: Typeface, dim: Float, colore: Int) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = f; textSize = dim; color = colore }

    private fun layout(t: CharSequence, p: TextPaint, larghezza: Float) =
        StaticLayout.Builder.obtain(t, 0, t.length, p, max(1f, larghezza).toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.05f).build()

    private fun larghezzaMassima(l: StaticLayout): Float {
        var m = 0f
        for (i in 0 until l.lineCount) m = max(m, l.getLineWidth(i))
        return m
    }

    /** Il punto in cui la retta dal centro di [da] verso [verso] esce dal riquadro di [da]. */
    private fun bordo(da: Nodo, verso: Nodo): PointF {
        val dx = verso.x - da.x
        val dy = verso.y - da.y
        val tx = if (dx != 0f) (da.w / 2) / abs(dx) else Float.MAX_VALUE
        val ty = if (dy != 0f) (da.h / 2) / abs(dy) else Float.MAX_VALUE
        val t = min(tx, ty)
        return PointF(da.x + dx * t, da.y + dy * t)
    }

    private class Calcolo(val nodi: ArrayList<Nodo>, val ox: Float, val oy: Float, val larghezza: Float, val altezza: Float)

    private fun calcola(b: Blocco, mano: Typeface, etichette: Typeface, inchiostro: Int, accento: Int, pulisci: (String) -> CharSequence): Calcolo {
        val n = ArrayList<Nodo>()
        n += Nodo(b.testo.ifBlank { "·" }, "", 0, -1)
        fun aggiungi(m: NodoMappa, livello: Int, padre: Int) {
            val i = n.size
            n += Nodo(m.testo, m.legame, livello, padre)
            n[padre].figli += i
            m.figli.forEach { aggiungi(it, livello + 1, i) }
        }
        b.nodi.forEach { aggiungi(it, 1, 0) }
        // I figli hanno indice maggiore del padre: dall'ultimo al primo i conti delle foglie tornano.
        for (i in n.indices.reversed()) if (n[i].figli.isNotEmpty()) n[i].foglie = n[i].figli.sumOf { n[it].foglie }

        // Ogni ramo prende uno spicchio di giro proporzionale alle sue foglie.
        fun assegna(i: Int, a0: Float, a1: Float) {
            n[i].angolo = (a0 + a1) / 2
            var a = a0
            for (c in n[i].figli) {
                val s = (a1 - a0) * n[c].foglie / n[i].foglie
                assegna(c, a, a + s)
                a += s
            }
        }
        var a = (-PI / 2).toFloat()
        for (c in n[0].figli) {
            val s = (2 * PI).toFloat() * n[c].foglie / n[0].foglie
            assegna(c, a, a + s)
            a += s
        }

        for (m in n) {
            val radice = m.livello == 0
            val larghezza = (if (radice) LARGHEZZA_CENTRO else LARGHEZZA_NODO) - 2 * DENTRO_X
            m.layoutTesto = layout(pulisci(m.testo), pennello(etichette, if (radice) 32f else 26f, inchiostro), larghezza)
            m.layoutLegame = m.legame.takeIf { it.isNotBlank() }?.let { layout(pulisci(it), pennello(mano, 27f, accento), larghezza) }
            // Il nodo contiene solo il concetto: la relazione si scrive sulla linea che lo lega al padre.
            val wt = max(larghezzaMassima(m.layoutTesto), m.layoutLegame?.let { larghezzaMassima(it) } ?: 0f)
            m.w = wt + 2 * DENTRO_X
            m.h = m.layoutTesto.height + 2 * DENTRO_Y
        }

        val livelloMax = n.maxOf { it.livello }
        val raggio = 300f + 50f * max(0, livelloMax - 1)
        for (m in n) if (m.livello > 0) {
            m.x = raggio * m.livello * cos(m.angolo)
            m.y = raggio * m.livello * sin(m.angolo) * 0.8f   // un po' piu' larga che alta
        }
        // Se due riquadri si sovrappongono li si allontana, lungo l'asse dove la sovrapposizione e' minore (il centro resta fermo).
        val aria = 14f
        for (giro in 0 until 80) {
            var mosso = false
            for (i in n.indices) for (j in i + 1 until n.size) {
                val dx = abs(n[i].x - n[j].x) - (n[i].w + n[j].w) / 2 - aria
                val dy = abs(n[i].y - n[j].y) - (n[i].h + n[j].h) / 2 - aria
                if (dx >= 0 || dy >= 0) continue
                mosso = true
                val perX = -dx < -dy
                val quanto = (if (perX) -dx else -dy) / (if (i == 0) 1f else 2f)
                val verso = if (perX) (if (n[j].x >= n[i].x) 1f else -1f) else (if (n[j].y >= n[i].y) 1f else -1f)
                if (perX) { n[j].x += verso * quanto; if (i != 0) n[i].x -= verso * quanto }
                else { n[j].y += verso * quanto; if (i != 0) n[i].y -= verso * quanto }
            }
            if (!mosso) break
        }

        val minX = n.minOf { it.x - it.w / 2 }
        val minY = n.minOf { it.y - it.h / 2 }
        val maxX = n.maxOf { it.x + it.w / 2 }
        val maxY = n.maxOf { it.y + it.h / 2 }
        val ox = MARGINE - minX
        val oy = MARGINE - minY
        return Calcolo(n, ox, oy, maxX - minX + 2 * MARGINE, maxY - minY + 2 * MARGINE)
    }

    fun prepara(b: Blocco, mano: Typeface, etichette: Typeface, inchiostro: Int, accento: Int, pulisci: (String) -> CharSequence = { it }): Disegno {
        val calcolo = calcola(b, mano, etichette, inchiostro, accento, pulisci)
        val n = calcolo.nodi
        val ox = calcolo.ox; val oy = calcolo.oy
        return Disegno(calcolo.larghezza, calcolo.altezza) { c ->
            c.save()
            c.translate(ox, oy)
            val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inchiostro; strokeWidth = 3f; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
            }
            for (i in 1 until n.size) {
                val m = n[i]
                val p = n[m.padre]
                val da = bordo(p, m)
                val a2 = bordo(m, p)
                val legame = m.layoutLegame
                if (legame == null) {
                    c.drawLine(da.x, da.y, a2.x, a2.y, linea)
                } else {
                    // La linea si interrompe dove c'e' la scritta della relazione: la relazione sta sulla linea.
                    val mx = (da.x + a2.x) / 2f
                    val my = (da.y + a2.y) / 2f
                    val dx = a2.x - da.x
                    val dy = a2.y - da.y
                    val len = hypot(dx, dy).coerceAtLeast(1f)
                    val ux = dx / len
                    val uy = dy / len
                    val meta = abs(ux) * larghezzaMassima(legame) / 2f + abs(uy) * legame.height / 2f + 4f
                    if (len > 2f * meta + 6f) {
                        c.drawLine(da.x, da.y, mx - ux * meta, my - uy * meta, linea)
                        c.drawLine(mx + ux * meta, my + uy * meta, a2.x, a2.y, linea)
                    } else {
                        c.drawLine(da.x, da.y, a2.x, a2.y, linea)
                    }
                    c.save()
                    c.translate(mx - legame.width / 2f, my - legame.height / 2f)
                    legame.draw(c)
                    c.restore()
                }
            }
            for (m in n) {
                val r = RectF(m.x - m.w / 2, m.y - m.h / 2, m.x + m.w / 2, m.y + m.h / 2)
                if (m.livello == 0) {
                    c.drawRoundRect(r, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (accento and 0x00FFFFFF) or 0x2A000000 })
                    c.drawRoundRect(r, 22f, 22f, Paint(linea).apply { color = accento; strokeWidth = 4f })
                } else {
                    c.drawRoundRect(r, 16f, 16f, linea)
                }
                val yt = r.top + DENTRO_Y
                c.save(); c.translate(r.left + (m.w - m.layoutTesto.width) / 2, yt); m.layoutTesto.draw(c); c.restore()
            }
            c.restore()
        }
    }

    /**
     * La stessa mappa come elenco di nodi e misure, in coordinate del disegno (0..larghezza, 0..altezza):
     * serve a costruire riquadri, testi e tratti modificabili sulla lavagna.
     */
    fun geometria(b: Blocco, mano: Typeface, etichette: Typeface, inchiostro: Int, accento: Int, pulisci: (String) -> CharSequence = { it }): Geometria {
        val calcolo = calcola(b, mano, etichette, inchiostro, accento, pulisci)
        val nodi = calcolo.nodi.map { m ->
            val legame = m.layoutLegame
            NodoGeo(
                testo = m.testo,
                legame = m.legame,
                livello = m.livello,
                padre = m.padre,
                cx = calcolo.ox + m.x,
                cy = calcolo.oy + m.y,
                larghezza = m.w,
                altezza = m.h,
                larghezzaTesto = m.w - 2 * DENTRO_X,
                larghezzaLegame = if (legame == null) 0f else larghezzaMassima(legame),
                altezzaLegame = if (legame == null) 0f else legame.height.toFloat(),
            )
        }
        return Geometria(calcolo.larghezza, calcolo.altezza, nodi)
    }
}
