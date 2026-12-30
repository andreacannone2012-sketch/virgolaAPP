package it.frumorn.tratto.ui.esporta

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.Cartella
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Oggetto
import it.frumorn.tratto.data.Pagina
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.pdf.EsportaPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Esportazione e condivisione di note come PDF o immagine. */
object Esporta {
    /** I file condivisi restano nella cache il tempo di essere letti dall'app che li riceve. */
    private const val CONSERVAZIONE_MS = 24L * 60 * 60 * 1000

    /**
     * Cartella dei file da condividere (cacheDir/condivisi) e dei PDFBox temporanei.
     * A ogni uso toglie i file piu' vecchi di un giorno: prima restavano in cache per sempre.
     */
    fun cartellaCondivisi(context: Context): File {
        val dir = File(context.cacheDir, "condivisi").apply { mkdirs() }
        pulisciVecchi(dir)
        pulisciVecchi(File(context.cacheDir, EsportaPdf.CARTELLA_TEMP))
        return dir
    }

    /** Toglie dalla cache i file condivisi e temporanei piu' vecchi di un giorno; da chiamare anche all'avvio. */
    fun pulisciCache(context: Context) {
        pulisciVecchi(File(context.cacheDir, "condivisi"))
        pulisciVecchi(File(context.cacheDir, EsportaPdf.CARTELLA_TEMP))
    }

    private fun pulisciVecchi(dir: File) {
        val limite = System.currentTimeMillis() - CONSERVAZIONE_MS
        dir.listFiles()?.forEach { if (it.lastModified() < limite) it.deleteRecursively() }
    }

    private fun nomeFile(info: NotaInfo, estensione: String) =
        EsportaPdf.titolo(info).replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60) + ".$estensione"

    /** Prepara un file nella cartella condivisa; se la scrittura fallisce non lascia file a meta'. */
    private suspend fun prepara(context: Context, nome: String, scrivi: (File) -> Unit): File = withContext(Dispatchers.IO) {
        val f = File(cartellaCondivisi(context), nome)
        try {
            scrivi(f)
            f
        } catch (e: Exception) {
            f.delete()
            throw e
        }
    }

    /** Crea il PDF in un file temporaneo e apre il foglio di condivisione di Android. */
    suspend fun condividiPdf(context: Context, archivio: Archivio, info: NotaInfo) {
        val f = prepara(context, nomeFile(info, "pdf")) { f ->
            f.outputStream().use { EsportaPdf.esporta(context, archivio, info, it) }
        }
        condividi(context, f, "application/pdf", EsportaPdf.titolo(info))
    }

    suspend fun salvaPdf(context: Context, archivio: Archivio, info: NotaInfo, destinazione: Uri) {
        withContext(Dispatchers.IO) {
            val out = context.contentResolver.openOutputStream(destinazione, "wt")
                ?: throw IOException("Impossibile scrivere il file scelto.")
            out.use { EsportaPdf.esporta(context, archivio, info, it) }
        }
        Toast.makeText(context, "PDF salvato", Toast.LENGTH_SHORT).show()
    }

    suspend fun condividiPagina(context: Context, archivio: Archivio, info: NotaInfo, pagina: Pagina, numero: Int, etichetta: String = "pagina $numero") {
        val f = prepara(context, nomeFile(info, "png").removeSuffix(".png") + " - $etichetta.png") { f ->
            f.outputStream().use { EsportaPdf.esportaPagina(archivio, info, pagina, 1600, it) }
        }
        condividi(context, f, "image/png", EsportaPdf.titolo(info))
    }

    /** Condivide un'immagine del solo contenuto indicato (per esempio la selezione col lazo). */
    suspend fun condividiRitaglio(context: Context, archivio: Archivio, info: NotaInfo, pagina: Pagina, tratti: List<Tratto>, oggetti: List<Oggetto>) {
        val f = prepara(context, nomeFile(info, "png").removeSuffix(".png") + " - selezione.png") { f ->
            f.outputStream().use { out -> EsportaPdf.esportaPagina(archivio, info, pagina, 1600, out, tratti, oggetti) }
        }
        condividi(context, f, "image/png", EsportaPdf.titolo(info))
    }

    /** Condivide in PDF (una pagina A4) il solo contenuto indicato (per esempio la selezione col lazo). */
    suspend fun condividiRitaglioPdf(context: Context, archivio: Archivio, info: NotaInfo, pagina: Pagina, tratti: List<Tratto>, oggetti: List<Oggetto>) {
        val f = prepara(context, nomeFile(info, "pdf").removeSuffix(".pdf") + " - selezione.pdf") { f ->
            f.outputStream().use { out -> EsportaPdf.esportaRitaglio(context, archivio, info, pagina, tratti, oggetti, out) }
        }
        condividi(context, f, "application/pdf", EsportaPdf.titolo(info))
    }

    /** Il testo delle sole caselle di testo come file .txt; la scrittura a mano non è inclusa. */
    suspend fun condividiTesto(context: Context, archivio: Archivio, info: NotaInfo) {
        val f = prepara(context, nomeFile(info, "txt")) { it.writeText(archivio.testoNota(info.id)) }
        condividi(context, f, "text/plain", EsportaPdf.titolo(info))
    }

    /** Tutte le note di un notebook (copertina per prima) in un solo PDF. */
    suspend fun condividiNotebook(context: Context, archivio: Archivio, c: Cartella) {
        val f = withContext(Dispatchers.IO) {
            val note = archivio.note.value.filter { it.cartellaId == c.id }.sortedWith(compareByDescending<NotaInfo> { it.copertina }.thenBy { it.creata })
            require(note.isNotEmpty()) { "Il notebook è vuoto" }
            // Cartella di lavoro tutta sua: niente nomi fissi nella cache condivisa con altre esportazioni.
            val lavoro = File(context.cacheDir, "esporta-${System.nanoTime()}").apply { mkdirs() }
            try {
                val parti = note.mapIndexed { i, n ->
                    File(lavoro, "parte-$i.pdf").also { p -> p.outputStream().use { EsportaPdf.esporta(context, archivio, n, it) } }
                }
                val fuori = File(cartellaCondivisi(context), c.nome.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60) + ".pdf")
                try {
                    val unione = com.tom_roush.pdfbox.multipdf.PDFMergerUtility()
                    parti.forEach { unione.addSource(it) }
                    unione.destinationFileName = fuori.path
                    unione.mergeDocuments(com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly().setTempDir(lavoro))
                    fuori
                } catch (e: Exception) {
                    fuori.delete()
                    throw e
                }
            } finally {
                lavoro.deleteRecursively()
            }
        }
        condividi(context, f, "application/pdf", c.nome)
    }

    fun nomePdf(info: NotaInfo) = nomeFile(info, "pdf")

    private fun condividi(context: Context, f: File, tipo: String, titolo: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.file", f)
        val invio = Intent(Intent.ACTION_SEND).setType(tipo).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, titolo)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(invio, "Condividi «$titolo»").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
