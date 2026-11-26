package it.frumorn.tratto.pdf

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import java.io.File

/** L'indice (i capitoli) incorporato in un PDF, se c'e'. */
object IndicePdf {
    /** [pagina] e' l'indice della pagina del PDF (da 0), [livello] la profondita' (0 = capitolo). */
    class Voce(val titolo: String, val pagina: Int, val livello: Int)

    private const val MAX_VOCI = 1500
    private const val MAX_LIVELLO = 4

    /** Da chiamare fuori dal thread principale: puo' essere lento su un PDF grande. Senza indice restituisce una lista vuota. */
    fun leggi(contesto: Context, file: File): List<Voce> {
        if (!PDFBoxResourceLoader.isReady()) PDFBoxResourceLoader.init(contesto.applicationContext)
        return PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
            val radice = doc.documentCatalog.documentOutline ?: return@use emptyList<Voce>()
            val uscita = ArrayList<Voce>()
            fun visita(primo: PDOutlineItem?, livello: Int) {
                var voce = primo
                while (voce != null && uscita.size < MAX_VOCI) {
                    val titolo = voce.title?.trim().orEmpty()
                    val pagina = runCatching { voce.findDestinationPage(doc)?.let { doc.pages.indexOf(it) } }.getOrNull() ?: -1
                    if (titolo.isNotEmpty() && pagina >= 0) uscita += Voce(titolo, pagina, livello)
                    if (livello < MAX_LIVELLO) visita(voce.firstChild, livello + 1)
                    voce = voce.nextSibling
                }
            }
            visita(radice.firstChild, 0)
            uscita
        }
    }
}
