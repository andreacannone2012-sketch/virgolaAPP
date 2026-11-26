package it.frumorn.tratto.pdf

import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import it.frumorn.tratto.editor.Anteprima
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.editor.PaginaViva
import java.io.OutputStream

/**
 * Esporta un libro con i suoi appunti: un foglio per pagina, con la pagina del libro a sinistra e il suo foglio di appunti a destra.
 * Le pagine sono immagini (come le anteprime): il file e' piu' pesante di un PDF normale, per questo si esportano
 * solo le pagine che hanno appunti. Da eseguire fuori dal thread principale.
 */
object EsportaLibro {
    private const val LARGHEZZA_PT = 595
    private const val LARGHEZZA_PX = 1400

    private fun pagina(d: Documento, i: Int): PaginaViva? {
        val p = d.pagine.getOrNull(i) ?: return null
        if (!p.caricata) d.caricaTratti(p)
        return p
    }

    /** Gli indici delle pagine del libro il cui foglio di appunti non e' vuoto. */
    fun pagineConAppunti(libro: Documento, appunti: Documento): List<Int> =
        libro.pagine.indices.filter { i -> pagina(appunti, i)?.let { it.tratti.isNotEmpty() || it.oggetti.isNotEmpty() } == true }

    fun esporta(libro: Documento, appunti: Documento, pdf: PdfSfondo?, indici: List<Int>, out: OutputStream) {
        val doc = PdfDocument()
        try {
            var numero = 0
            for (i in indici) {
                val pl = pagina(libro, i) ?: continue
                val pa = pagina(appunti, i) ?: continue
                val alto = (LARGHEZZA_PT * pl.pagina.altezza / pl.pagina.larghezza).toInt().coerceAtLeast(1)
                val foglio = doc.startPage(PdfDocument.PageInfo.Builder(2 * LARGHEZZA_PT, alto, ++numero).create())
                val sx = Anteprima.disegna(libro, pl, pdf, LARGHEZZA_PX)
                val dx = Anteprima.disegna(appunti, pa, null, LARGHEZZA_PX)
                try {
                    foglio.canvas.drawBitmap(sx, null, Rect(0, 0, LARGHEZZA_PT, alto), null)
                    foglio.canvas.drawBitmap(dx, null, Rect(LARGHEZZA_PT, 0, 2 * LARGHEZZA_PT, alto), null)
                } finally {
                    sx.recycle()
                    dx.recycle()
                }
                doc.finishPage(foglio)
            }
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }
}
