package it.frumorn.tratto.pdf

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/**
 * Ricerca nel testo di un PDF.
 */
object RicercaPdf {
    /** Risultato di una ricerca: una frase trovata in una pagina. */
    class Risultato(val pagina: Int, val frase: String, val offset: Int)

    /** Cerca nel testo di un PDF.
     * @param contesto Context per inizializzare PDFBox
     * @param file Il file PDF da cercare
     * @param testo Il testo da cercare (case-insensitive)
     * @param massimoRisultati Numero massimo di risultati da restituire
     * @param attivo Funzione per verificare se la ricerca deve continuare
     * @param trovato Callback per ogni risultato trovato
     * @return Numero di risultati trovati
     */
    fun cerca(
        contesto: Context,
        file: File,
        testo: String,
        massimoRisultati: Int = 100,
        attivo: () -> Boolean = { true },
        trovato: (Risultato) -> Unit
    ): Int {
        if (!PDFBoxResourceLoader.isReady()) PDFBoxResourceLoader.init(contesto.applicationContext)
        if (testo.isBlank()) return 0

        val termineRicerca = testo.lowercase()
        var trovati = 0

        return try {
            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                for (i in 0 until doc.pages.count) {
                    if (!attivo()) break
                    try {
                        val estrattore = PDFTextStripper()
                        estrattore.setStartPage(i)
                        estrattore.setEndPage(i)
                        val testoPagina = estrattore.getText(doc)
                        val lowerTesto = testoPagina.lowercase()

                        var searchStart = 0
                        while (searchStart < lowerTesto.length) {
                            val idx = lowerTesto.indexOf(termineRicerca, searchStart)
                            if (idx == -1) break

                            // Estrai la frase completa intorno al risultato
                            val startFrase = maxOf(0, idx - 50)
                            val endFrase = minOf(lowerTesto.length, idx + termineRicerca.length + 50)
                            val fraseCompleta = testoPagina.substring(startFrase, endFrase).trim()

                            trovato(Risultato(i, fraseCompleta, idx))
                            trovati++
                            if (trovati >= massimoRisultati) break

                            searchStart = idx + 1
                        }
                    } catch (_: Exception) {
                        // Ignora pagine con testo non estraibile
                    }
                }
                trovati
            }
        } catch (_: Exception) {
            0
        }
    }
}