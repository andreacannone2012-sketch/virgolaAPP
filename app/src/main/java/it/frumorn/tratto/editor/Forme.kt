package it.frumorn.tratto.editor

import it.frumorn.tratto.data.Tratto
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Raddrizza un tratto se la penna e' rimasta ferma a fine tratto (come sulla carta, quando si tiene
 * la punta giu'): una linea diventa dritta, una chiusa diventa un cerchio, un'ellisse o un rettangolo.
 * Prudente di proposito: se il tratto non somiglia chiaramente a una di queste forme resta com'e'.
 * Senza dipendenze Android.
 */
object Forme {
    /** Quanto deve restare ferma la penna prima di staccarla, in ms. */
    const val ATTESA_MS = 600L
    private const val FERMA_ENTRO = 3f
    private const val DIAGONALE_MIN = 60f
    private const val PASSO = 6f

    /** Vero se negli ultimi [ATTESA_MS] ms prima di staccare la penna non si e' mossa. */
    fun ferma(t: Tratto): Boolean {
        val n = t.quanti
        if (n < 3) return false
        val c = Tratto.CAMPI
        val p = t.punti
        val lx = p[(n - 1) * c]; val ly = p[(n - 1) * c + 1]
        var j = n - 1
        while (j > 0 && hypot(p[(j - 1) * c] - lx, p[(j - 1) * c + 1] - ly) <= FERMA_ENTRO) j--
        return p[(n - 1) * c + 5] - p[j * c + 5] >= ATTESA_MS
    }

    /** I punti del tratto raddrizzato (nel formato di [Tratto]), o null se non somiglia a niente di preciso. */
    fun raddrizza(t: Tratto): FloatArray? {
        val n = t.quanti
        if (n < 5) return null
        val c = Tratto.CAMPI
        val x = FloatArray(n) { t.punti[it * c] }
        val y = FloatArray(n) { t.punti[it * c + 1] }
        val minX = x.min(); val maxX = x.max(); val minY = y.min(); val maxY = y.max()
        val diagonale = hypot(maxX - minX, maxY - minY)
        if (diagonale < DIAGONALE_MIN) return null
        var lunghezza = 0f
        for (i in 1 until n) lunghezza += hypot(x[i] - x[i - 1], y[i] - y[i - 1])
        val vertici = if (hypot(x[n - 1] - x[0], y[n - 1] - y[0]) <= 0.2f * diagonale) {
            if (lunghezza < 2f * diagonale) null else chiusa(x, y, minX, minY, maxX, maxY, diagonale)
        } else retta(x, y)
        if (vertici == null) return null
        val pressione = (0 until n).sumOf { t.punti[it * c + 2].toDouble() }.toFloat() / n
        return costruisci(vertici, pressione, t.punti[5])
    }

    private fun retta(x: FloatArray, y: FloatArray): FloatArray? {
        val n = x.size
        val x0 = x[0]; val y0 = y[0]; var x1 = x[n - 1]; var y1 = y[n - 1]
        val corda = hypot(x1 - x0, y1 - y0)
        if (corda < DIAGONALE_MIN) return null
        var scarto = 0f
        for (i in 0 until n) scarto = max(scarto, abs((x[i] - x0) * (y1 - y0) - (y[i] - y0) * (x1 - x0)) / corda)
        if (scarto > max(8f, 0.07f * corda)) return null
        // Quasi orizzontale o verticale (entro 4 gradi): la si fa precisa.
        if (abs(y1 - y0) <= 0.07f * abs(x1 - x0)) y1 = y0 else if (abs(x1 - x0) <= 0.07f * abs(y1 - y0)) x1 = x0
        return floatArrayOf(x0, y0, x1, y1)
    }

    private fun chiusa(x: FloatArray, y: FloatArray, minX: Float, minY: Float, maxX: Float, maxY: Float, diagonale: Float): FloatArray? {
        val cx = (minX + maxX) / 2f; val cy = (minY + maxY) / 2f
        val a = (maxX - minX) / 2f; val b = (maxY - minY) / 2f
        if (a < 15f || b < 15f) return null
        val n = x.size
        // Ellisse: la distanza normalizzata dal centro resta vicina a 1.
        var somma = 0f
        val r = FloatArray(n) { hypot((x[it] - cx) / a, (y[it] - cy) / b).also { v -> somma += v } }
        val media = somma / n
        var varianza = 0f
        for (v in r) varianza += (v - media) * (v - media)
        if (abs(media - 1f) <= 0.12f && kotlin.math.sqrt(varianza / n) <= 0.1f) {
            val tonda = abs(a - b) <= 0.15f * max(a, b)
            val ra = if (tonda) (a + b) / 2f else a
            val rb = if (tonda) (a + b) / 2f else b
            val passi = 72
            val v = FloatArray((passi + 1) * 2)
            for (i in 0..passi) {
                val ang = (2.0 * Math.PI * i / passi)
                v[2 * i] = cx + ra * cos(ang).toFloat(); v[2 * i + 1] = cy + rb * sin(ang).toFloat()
            }
            return v
        }
        // Rettangolo (non ruotato): i punti stanno vicino ai quattro lati della scatola.
        var dSomma = 0f; var dMax = 0f
        val lato = IntArray(4)
        val vicino = 0.06f * diagonale
        for (i in 0 until n) {
            val s = abs(x[i] - minX); val d = abs(x[i] - maxX); val su = abs(y[i] - minY); val giu = abs(y[i] - maxY)
            val m = min(min(s, d), min(su, giu))
            dSomma += m; dMax = max(dMax, m)
            if (s <= vicino) lato[0]++; if (d <= vicino) lato[1]++; if (su <= vicino) lato[2]++; if (giu <= vicino) lato[3]++
        }
        if (dSomma / n <= 0.04f * diagonale && dMax <= 0.1f * diagonale && lato.all { it >= n / 10 }) {
            return floatArrayOf(minX, minY, maxX, minY, maxX, maxY, minX, maxY, minX, minY)
        }
        return null
    }

    /** Punti fitti lungo la spezzata [vertici] (x, y, x, y...), nel formato dei punti di [Tratto]. */
    private fun costruisci(vertici: FloatArray, pressione: Float, t0: Float): FloatArray {
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>()
        xs += vertici[0]; ys += vertici[1]
        for (i in 1 until vertici.size / 2) {
            val ax = vertici[2 * i - 2]; val ay = vertici[2 * i - 1]; val bx = vertici[2 * i]; val by = vertici[2 * i + 1]
            val passi = max(1, (hypot(bx - ax, by - ay) / PASSO).toInt())
            for (k in 1..passi) { xs += ax + (bx - ax) * k / passi; ys += ay + (by - ay) * k / passi }
        }
        val c = Tratto.CAMPI
        val out = FloatArray(xs.size * c)
        for (i in xs.indices) {
            val o = i * c
            out[o] = xs[i]; out[o + 1] = ys[i]; out[o + 2] = pressione
            out[o + 3] = -1f; out[o + 4] = -1f; out[o + 5] = t0 + i * 2f
        }
        return out
    }
}
