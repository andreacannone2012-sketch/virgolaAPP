package it.frumorn.tratto.editor

import it.frumorn.tratto.data.Tratto
import kotlin.math.max

/**
 * Regole della lavagna infinita: una sola tela senza bordi, dove tratti, immagini e caselle di
 * testo possono stare anche fuori dalla pagina A4 (coordinate negative o molto grandi).
 *
 * Tutto qui e' puro Kotlin, senza Android: si prova con i test JVM.
 */
object Lavagna {
    /** Passo della griglia di puntini, in unita' di tela. */
    const val PASSO = 48f

    /** Margine attorno al contenuto quando si calcola l'area da mostrare (anteprima, PDF, immagine). */
    const val MARGINE = 80f

    /** Area di una tela vuota: una pagina A4. */
    const val LARGHEZZA_MINIMA = 1000f
    const val ALTEZZA_MINIMA = 1414f

    /** Proporzioni della pagina A4, le stesse dell'anteprima nella libreria. */
    const val RAPPORTO = LARGHEZZA_MINIMA / ALTEZZA_MINIMA

    /**
     * L'area [sinistra, alto, destra, basso] che contiene tutto il contenuto, con un margine attorno.
     * [scatole] sono i riquadri dei tratti, [riquadri] quelli degli oggetti, ognuno [minX, minY, maxX, maxY].
     * Senza contenuto e' la pagina A4 di partenza. Con [proporzioni] l'area viene allargata (restando
     * centrata sul contenuto) fino ad avere il rapporto [RAPPORTO] della pagina.
     */
    fun areaContenuto(
        scatole: List<FloatArray>,
        riquadri: List<FloatArray>,
        proporzioni: Boolean = false,
    ): FloatArray {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        fun includi(r: FloatArray) {
            if (r.size < 4) return
            if (r[0] < minX) minX = r[0]; if (r[1] < minY) minY = r[1]
            if (r[2] > maxX) maxX = r[2]; if (r[3] > maxY) maxY = r[3]
        }
        scatole.forEach(::includi)
        riquadri.forEach(::includi)
        if (minX > maxX || minY > maxY) {
            return floatArrayOf(0f, 0f, LARGHEZZA_MINIMA, ALTEZZA_MINIMA)
        }
        var sinistra = minX - MARGINE; var alto = minY - MARGINE
        var destra = maxX + MARGINE; var basso = maxY + MARGINE
        if (proporzioni) {
            val cx = (sinistra + destra) / 2f; val cy = (alto + basso) / 2f
            var w = max(destra - sinistra, LARGHEZZA_MINIMA)
            var h = max(basso - alto, ALTEZZA_MINIMA)
            if (w / h > RAPPORTO) h = w / RAPPORTO else w = h * RAPPORTO
            sinistra = cx - w / 2f; destra = cx + w / 2f
            alto = cy - h / 2f; basso = cy + h / 2f
        }
        return floatArrayOf(sinistra, alto, destra, basso)
    }

    /**
     * Tiene [valore] entro [minimo] e [massimo] nelle note normali. Nella lavagna infinita non limita
     * nulla: testi, immagini e incollaggi restano dove si e' toccato, anche fuori dalla pagina A4.
     */
    fun vincola(lavagna: Boolean, valore: Float, minimo: Float, massimo: Float): Float =
        if (lavagna) valore else valore.coerceIn(minimo, massimo)

    /** Vero se i comandi delle pagine (aggiungi, elimina, sfondo, duplica...) valgono per questa nota. */
    fun comandiPagina(libro: Boolean, lavagna: Boolean): Boolean = !libro && !lavagna

    /** Riquadro [minX, minY, maxX, maxY] di un tratto, allargato di mezzo spessore. */
    fun scatola(t: Tratto): FloatArray {
        var a = Float.MAX_VALUE; var b = Float.MAX_VALUE; var c = -Float.MAX_VALUE; var d = -Float.MAX_VALUE
        val p = t.punti
        for (i in 0 until t.quanti) {
            val x = p[i * Tratto.CAMPI]; val y = p[i * Tratto.CAMPI + 1]
            if (x < a) a = x; if (y < b) b = y; if (x > c) c = x; if (y > d) d = y
        }
        val m = t.spessore * 1.6f
        return floatArrayOf(a - m, b - m, c + m, d + m)
    }

    /** Copia dei punti di un tratto spostata di (dx, dy) in unita' di tela. */
    fun puntiSpostati(punti: FloatArray, dx: Float, dy: Float): FloatArray {
        val out = punti.copyOf()
        var i = 0
        while (i + 1 < out.size) {
            out[i] += dx; out[i + 1] += dy
            i += Tratto.CAMPI
        }
        return out
    }

    /** Copia di un tratto con tutti i punti spostati di (dx, dy). */
    fun trattoSpostato(t: Tratto, dx: Float, dy: Float): Tratto =
        Tratto(t.id, t.penna, t.colore, t.spessore, puntiSpostati(t.punti, dx, dy))
}
