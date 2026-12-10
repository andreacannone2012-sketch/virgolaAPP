package it.frumorn.tratto.pdf

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/** Ricerca testuale locale nel contenuto di un PDF, senza inviare il documento a servizi esterni. */
object RicercaTestoPdf {
    data class Risultato(
        val pagina: Int,
        val estratto: String,
        val occorrenze: Int,
    )

    private const val MASSIMO_RISULTATI = 200
    private const val RAGGIO_ESTRATTO = 72

    internal fun analizzaTesto(pagina: Int, testoOriginale: String, query: String): Risultato? {
        val testo = testoOriginale.replace(Regex("\\s+"), " ").trim()
        if (testo.isEmpty()) return null
        val termine = query.trim()
        if (termine.length < 2) return null
        val minuscolo = testo.lowercase(Locale.ROOT)
        val cercato = termine.lowercase(Locale.ROOT)
        var da = 0
        var conteggio = 0
        var prima = -1
        while (da <= minuscolo.length - cercato.length) {
            val trovata = minuscolo.indexOf(cercato, da)
            if (trovata < 0) break
            if (prima < 0) prima = trovata
            conteggio++
            da = trovata + cercato.length
        }
        if (conteggio == 0) return null
        val inizio = (prima - RAGGIO_ESTRATTO).coerceAtLeast(0)
        val fine = (prima + termine.length + RAGGIO_ESTRATTO).coerceAtMost(testo.length)
        val prefisso = if (inizio > 0) "…" else ""
        val suffisso = if (fine < testo.length) "…" else ""
        return Risultato(pagina, prefisso + testo.substring(inizio, fine).trim() + suffisso, conteggio)
    }

    suspend fun cerca(context: Context, file: File, query: String): List<Risultato> =
        withContext(Dispatchers.IO) {
            val cercato = query.trim()
            require(cercato.length >= 2) { "Inserisci almeno due caratteri." }
            require(file.isFile && file.canRead()) { "Il PDF non è disponibile." }
            if (!PDFBoxResourceLoader.isReady()) PDFBoxResourceLoader.init(context.applicationContext)

            PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { documento ->
                val risultati = ArrayList<Risultato>()
                val stripper = PDFTextStripper().apply {
                    sortByPosition = true
                    suppressDuplicateOverlappingText = true
                }
                for (pagina in 0 until documento.numberOfPages) {
                    currentCoroutineContext().ensureActive()
                    stripper.startPage = pagina + 1
                    stripper.endPage = pagina + 1
                    val risultato = analizzaTesto(pagina, stripper.getText(documento), cercato)
                    if (risultato != null) {
                        risultati += risultato
                        if (risultati.size >= MASSIMO_RISULTATI) break
                    }
                }
                risultati
            }
        }
}
