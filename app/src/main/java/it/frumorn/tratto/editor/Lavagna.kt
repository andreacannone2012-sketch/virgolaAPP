package it.frumorn.tratto.editor

import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.data.Tratto
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Regole della lavagna infinita: una sola tela senza bordi, dove tratti, immagini e caselle di
 * testo possono stare anche fuori dalla pagina A4 (coordinate negative o molto grandi).
 *
 * Tutto qui e' puro Kotlin, senza Android: si prova con i test JVM.
 */
object Lavagna {
    /** Passo della griglia di puntini, in unita' di tela. */
    const val PASSO = 48f

    /** Passi delle righe e dei quadretti dello sfondo, in unita' di tela. */
    const val PASSO_RIGHE = 38f
    const val PASSO_QUADRETTI = 24f

    /** Margine attorno al contenuto quando si calcola l'area da mostrare (anteprima, immagine). */
    const val MARGINE = 80f

    /** Area di una tela vuota: una pagina A4. */
    const val LARGHEZZA_MINIMA = 1000f
    const val ALTEZZA_MINIMA = 1414f

    /** Proporzioni della pagina A4, le stesse dell'anteprima nella libreria. */
    const val RAPPORTO = LARGHEZZA_MINIMA / ALTEZZA_MINIMA

    /** Gli sfondi semplici, gli unici che si possono scegliere sulla lavagna infinita. */
    val SFONDI: List<Sfondo> = listOf(Sfondo.BIANCO, Sfondo.RIGHE, Sfondo.QUADRETTI, Sfondo.PUNTINI)

    /** Lo sfondo da disegnare sulla lavagna: se non e' tra [SFONDI] (es. Cornell), si usano i puntini. */
    fun sfondoValido(sfondo: Sfondo): Sfondo = if (sfondo in SFONDI) sfondo else Sfondo.PUNTINI

    /** Unione dei riquadri [scatole] e [riquadri], ognuno [minX, minY, maxX, maxY]; null se non ce n'e' nessuno. */
    private fun unione(scatole: List<FloatArray>, riquadri: List<FloatArray>): FloatArray? {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        fun includi(r: FloatArray) {
            if (r.size < 4) return
            if (r[0] < minX) minX = r[0]; if (r[1] < minY) minY = r[1]
            if (r[2] > maxX) maxX = r[2]; if (r[3] > maxY) maxY = r[3]
        }
        scatole.forEach(::includi)
        riquadri.forEach(::includi)
        return if (minX > maxX || minY > maxY) null else floatArrayOf(minX, minY, maxX, maxY)
    }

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
        val u = unione(scatole, riquadri) ?: return floatArrayOf(0f, 0f, LARGHEZZA_MINIMA, ALTEZZA_MINIMA)
        var sinistra = u[0] - MARGINE; var alto = u[1] - MARGINE
        var destra = u[2] + MARGINE; var basso = u[3] + MARGINE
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
     * Le pagine A4 che contengono il contenuto della lavagna, ognuna [sinistra, alto, destra, basso]
     * in unita' di tela e in ordine di lettura (dall'alto in basso, da sinistra a destra).
     *
     * Il contenuto non si rimpicciolisce: se sta in una pagina, su quell'asse viene centrato;
     * altrimenti le pagine si affiancano e il taglio cade ai loro bordi. Senza contenuto: una pagina A4.
     */
    fun pagineA4(scatole: List<FloatArray>, riquadri: List<FloatArray>): List<FloatArray> {
        val u = unione(scatole, riquadri) ?: return listOf(floatArrayOf(0f, 0f, LARGHEZZA_MINIMA, ALTEZZA_MINIMA))
        val larghezza = (u[2] - u[0]).coerceAtLeast(0f)
        val altezza = (u[3] - u[1]).coerceAtLeast(0f)
        val colonne = max(1, ceil(larghezza / LARGHEZZA_MINIMA).toInt())
        val righe = max(1, ceil(altezza / ALTEZZA_MINIMA).toInt())
        val x0 = u[0] - if (colonne == 1) (LARGHEZZA_MINIMA - larghezza) / 2f else 0f
        val y0 = u[1] - if (righe == 1) (ALTEZZA_MINIMA - altezza) / 2f else 0f
        val pagine = ArrayList<FloatArray>(colonne * righe)
        for (r in 0 until righe) for (c in 0 until colonne) {
            val sx = x0 + c * LARGHEZZA_MINIMA
            val sy = y0 + r * ALTEZZA_MINIMA
            pagine += floatArrayOf(sx, sy, sx + LARGHEZZA_MINIMA, sy + ALTEZZA_MINIMA)
        }
        return pagine
    }

    /** Vero se i riquadri [a] e [b] (ognuno [minX, minY, maxX, maxY]) si toccano o si sovrappongono. */
    fun interseca(a: FloatArray, b: FloatArray): Boolean =
        a[0] <= b[2] && a[2] >= b[0] && a[1] <= b[3] && a[3] >= b[1]

    /**
     * Come rimpicciolire l'area [sinistra, alto, destra, basso] dentro un riquadro di [larghezza] x
     * [altezza] pixel, con un [margine] interno e le proporzioni della tela. Restituisce [scala, offsetX, offsetY].
     */
    fun miniMappa(sinistra: Float, alto: Float, destra: Float, basso: Float, larghezza: Float, altezza: Float, margine: Float): FloatArray {
        val w = (destra - sinistra).coerceAtLeast(1f)
        val h = (basso - alto).coerceAtLeast(1f)
        val scala = min((larghezza - 2 * margine) / w, (altezza - 2 * margine) / h).coerceAtLeast(0.00001f)
        return floatArrayOf(scala, (larghezza - w * scala) / 2f, (altezza - h * scala) / 2f)
    }

    /** Coordinate della tela del punto ([px], [py]) della mini-mappa (stesso riquadro e margine di [miniMappa]). */
    fun puntoMiniMappa(
        px: Float, py: Float,
        sinistra: Float, alto: Float, destra: Float, basso: Float,
        larghezza: Float, altezza: Float, margine: Float,
    ): FloatArray {
        val m = miniMappa(sinistra, alto, destra, basso, larghezza, altezza, margine)
        return floatArrayOf(sinistra + (px - m[1]) / m[0], alto + (py - m[2]) / m[0])
    }

    /**
     * Tiene [valore] entro [minimo] e [massimo] nelle note normali. Nella lavagna infinita non limita
     * nulla: testi, immagini e incollaggi restano dove si e' toccato, anche fuori dalla pagina A4.
     */
    fun vincola(lavagna: Boolean, valore: Float, minimo: Float, massimo: Float): Float =
        if (lavagna) valore else valore.coerceIn(minimo, massimo)

    /** Vero se i comandi delle pagine (aggiungi, elimina, sfondo, duplica...) valgono per questa nota. */
    fun comandiPagina(libro: Boolean, lavagna: Boolean): Boolean = !libro && !lavagna

    /**
     * Bounding box che contiene tutti i riquadri [riquadri] (ognuno [minX, minY, maxX, maxY]),
     * oppure null se non ce n'e' nessuno di valido.
     */
    fun areaOccupata(riquadri: List<FloatArray>): FloatArray? {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (r in riquadri) {
            if (r.size < 4) continue
            if (r[0] < minX) minX = r[0]; if (r[1] < minY) minY = r[1]
            if (r[2] > maxX) maxX = r[2]; if (r[3] > maxY) maxY = r[3]
        }
        return if (minX > maxX || minY > maxY) null else floatArrayOf(minX, minY, maxX, maxY)
    }

    /**
     * Sceglie dove mettere un contenuto largo [larghezza] e alto [altezza] rispetto ai riquadri gia'
     * occupati [occupati] (ognuno [minX, minY, maxX, maxY]), lasciando [spazio] di aria.
     * Prova a destra, in basso, a sinistra e in alto rispetto all'area occupata e prende il posto
     * che la allarga meno; a parita' di area, prende quello piu' vicino al centro dell'area.
     * Restituisce [x, y] dell'angolo in alto a sinistra del nuovo contenuto.
     * Senza contenuto esistente restituisce [margine, margine].
     */
    fun posizionaNuovoContenuto(
        occupati: List<FloatArray>,
        larghezza: Float,
        altezza: Float,
        spazio: Float = 140f,
        margine: Float = 80f,
    ): FloatArray {
        val u = areaOccupata(occupati) ?: return floatArrayOf(margine, margine)
        val cx = (u[0] + u[2]) / 2f; val cy = (u[1] + u[3]) / 2f
        val candidati = arrayOf(
            floatArrayOf(u[2] + spazio, u[1]),                 // a destra
            floatArrayOf(u[0], u[3] + spazio),                  // in basso
            floatArrayOf(u[0] - spazio - larghezza, u[1]),      // a sinistra
            floatArrayOf(u[0], u[1] - spazio - altezza),        // in alto
        )
        var migliore = candidati[0]
        var areaMigliore = Float.MAX_VALUE
        var distMigliore = Float.MAX_VALUE
        for (c in candidati) {
            val sx0 = min(u[0], c[0]); val sy0 = min(u[1], c[1])
            val sx1 = max(u[2], c[0] + larghezza); val sy1 = max(u[3], c[1] + altezza)
            val area = (sx1 - sx0) * (sy1 - sy0)
            val dx = (c[0] + larghezza / 2f) - cx; val dy = (c[1] + altezza / 2f) - cy
            val dist = dx * dx + dy * dy
            if (area < areaMigliore - 0.5f || (abs(area - areaMigliore) <= 0.5f && dist < distMigliore)) {
                migliore = c; areaMigliore = area; distMigliore = dist
            }
        }
        return migliore
    }

    /**
     * Scala da usare per il testo di una lezione rispetto a quello gia' presente sulla lavagna.
     * [misure] sono le dimensioni (in unita' di tela) della scrittura gia' presente;
     * [misuraLezione] e' la dimensione del testo normale della lezione. Si usa la mediana, cosi'
     * un titolo isolato non cambia la scala; senza misure valide la scala resta 1.
     */
    fun scalaPerTestiEsistenti(misure: List<Float>, misuraLezione: Float): Float {
        if (misuraLezione <= 0f) return 1f
        val valide = misure.filter { it > 0f && it.isFinite() }.sorted()
        if (valide.isEmpty()) return 1f
        val mediana = if (valide.size % 2 == 1) valide[valide.size / 2]
            else (valide[valide.size / 2 - 1] + valide[valide.size / 2]) / 2f
        return (mediana / misuraLezione).coerceIn(0.7f, 2.0f)
    }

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
