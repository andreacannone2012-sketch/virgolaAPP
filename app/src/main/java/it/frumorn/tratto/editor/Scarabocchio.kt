package it.frumorn.tratto.editor

import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Tratto
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Cancellare scarabocchiando: un tratto che va avanti e indietro in fretta sopra altri tratti li toglie.
 * Prudente di proposito, perche' le lettere (m, w, e, s...) non devono mai essere scambiate per uno
 * scarabocchio: serve (1) un tratto piccolo e fitto, (2) con svolte nette o tanti avanti-e-indietro,
 * (3) lungo almeno [FITTEZZA] volte la sua diagonale e (4) che copra davvero altri tratti.
 * Senza qualcosa da cancellare sotto, il tratto resta com'e': e' solo un disegno.
 */
object Scarabocchio {
    private const val PASSO = 5f
    private const val SVOLTE_NETTE = 3
    private const val INVERSIONI_ASSE = 5
    private const val FITTEZZA = 3f
    private const val DIAGONALE_MIN = 16f
    private const val DIAGONALE_MAX = 600f
    private const val COPERTURA = 0.5f
    private const val MARGINE = 16f

    /** La scatola [sinistra, alto, destra, basso] del tratto se somiglia a uno scarabocchio, altrimenti null. */
    fun scatola(t: Tratto): FloatArray? {
        if (t.penna == Penna.EVIDENZIATORE || t.quanti < 10) return null
        val p = t.punti
        val c = Tratto.CAMPI
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var lunghezza = 0f
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>()
        var px = p[0]; var py = p[1]
        xs += px; ys += py
        for (i in 0 until t.quanti) {
            val x = p[i * c]; val y = p[i * c + 1]
            if (x < minX) minX = x; if (y < minY) minY = y; if (x > maxX) maxX = x; if (y > maxY) maxY = y
            if (i > 0) lunghezza += hypot(x - p[(i - 1) * c], y - p[(i - 1) * c + 1])
            if (hypot(x - px, y - py) >= PASSO) { xs += x; ys += y; px = x; py = y }
        }
        val diagonale = hypot(maxX - minX, maxY - minY)
        if (diagonale < DIAGONALE_MIN || diagonale > DIAGONALE_MAX) return null
        if (lunghezza < FITTEZZA * diagonale) return null
        // Svolte nette (piu' di 120 gradi): lo scarabocchio a zigzag.
        var svolte = 0
        for (i in 2 until xs.size) {
            val ax = xs[i - 1] - xs[i - 2]; val ay = ys[i - 1] - ys[i - 2]
            val bx = xs[i] - xs[i - 1]; val by = ys[i] - ys[i - 1]
            val coseno = (ax * bx + ay * by) / (sqrt(ax * ax + ay * ay) * sqrt(bx * bx + by * by))
            if (coseno < -0.5f) svolte++
        }
        if (svolte >= SVOLTE_NETTE) return floatArrayOf(minX, minY, maxX, maxY)
        // Avanti e indietro con curve arrotondate (come strofinare): niente svolte nette, ma tanti
        // cambi di direzione lungo x o lungo y, ciascuno con un'escursione vera.
        val inv = maxOf(
            inversioni(xs, maxOf(5f, 0.15f * (maxX - minX))),
            inversioni(ys, maxOf(5f, 0.15f * (maxY - minY))),
        )
        return if (inv >= INVERSIONI_ASSE) floatArrayOf(minX, minY, maxX, maxY) else null
    }

    /** Quante volte [v] cambia verso, contando solo le escursioni piu' grandi di [soglia]. */
    private fun inversioni(v: List<Float>, soglia: Float): Int {
        var dir = 0; var estremo = v[0]; var n = 0
        for (x in v) {
            when (dir) {
                0 -> if (x - estremo > soglia) { dir = 1; estremo = x } else if (estremo - x > soglia) { dir = -1; estremo = x }
                1 -> if (x > estremo) estremo = x else if (estremo - x > soglia) { n++; dir = -1; estremo = x }
                else -> if (x < estremo) estremo = x else if (x - estremo > soglia) { n++; dir = 1; estremo = x }
            }
        }
        return n
    }

    /** Vero se la [scatola] dello scarabocchio (con margine) copre almeno meta' del riquadro di una casella di testo. */
    fun copre(scatola: FloatArray, sinistra: Float, alto: Float, destra: Float, basso: Float): Boolean {
        val area = (destra - sinistra) * (basso - alto)
        if (area <= 0f) return false
        val w = minOf(destra, scatola[2] + MARGINE) - maxOf(sinistra, scatola[0] - MARGINE)
        val h = minOf(basso, scatola[3] + MARGINE) - maxOf(alto, scatola[1] - MARGINE)
        return w > 0f && h > 0f && w * h >= COPERTURA * area
    }

    /** I tratti di [altri] coperti dalla [scatola] dello scarabocchio (almeno meta' dei loro punti). */
    fun bersagli(scatola: FloatArray, altri: List<Tratto>): List<Tratto> {
        val l = scatola[0] - MARGINE; val a = scatola[1] - MARGINE; val r = scatola[2] + MARGINE; val b = scatola[3] + MARGINE
        val c = Tratto.CAMPI
        return altri.filter { t ->
            if (t.penna == Penna.EVIDENZIATORE || t.quanti == 0) return@filter false
            var dentro = 0
            for (i in 0 until t.quanti) {
                val x = t.punti[i * c]; val y = t.punti[i * c + 1]
                if (x in l..r && y in a..b) dentro++
            }
            dentro >= COPERTURA * t.quanti
        }
    }
}
