package it.frumorn.tratto.ui.esporta

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.Cartella
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Pagina
import it.frumorn.tratto.pdf.EsportaPdf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Esportazione e condivisione di note come PDF o immagine. */
object Esporta {
    private fun cartella(context: Context) = File(context.cacheDir, "condivisi").apply { mkdirs() }

    private fun nomeFile(info: NotaInfo, estensione: String) =
        EsportaPdf.titolo(info).replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60) + ".$estensione"

    /** Crea il PDF in un file temporaneo e apre il foglio di condivisione di Android. */
    suspend fun condividiPdf(context: Context, archivio: Archivio, info: NotaInfo) {
        val f = withContext(Dispatchers.IO) {
            File(cartella(context), nomeFile(info, "pdf")).also { f -> f.outputStream().use { EsportaPdf.esporta(context, archivio, info, it) } }
        }
        condividi(context, f, "application/pdf", EsportaPdf.titolo(info))
    }

    suspend fun salvaPdf(context: Context, archivio: Archivio, info: NotaInfo, destinazione: Uri) {
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(destinazione, "wt")!!.use { EsportaPdf.esporta(context, archivio, info, it) }
        }
        Toast.makeText(context, "PDF salvato", Toast.LENGTH_SHORT).show()
    }

    suspend fun condividiPagina(context: Context, archivio: Archivio, info: NotaInfo, pagina: Pagina, numero: Int) {
        val f = withContext(Dispatchers.IO) {
            File(cartella(context), nomeFile(info, "png").removeSuffix(".png") + " - pagina $numero.png").also { f ->
                f.outputStream().use { EsportaPdf.esportaPagina(archivio, info, pagina, 1600, it) }
            }
        }
        condividi(context, f, "image/png", EsportaPdf.titolo(info))
    }

    /** Il testo delle caselle di testo (anche quello trascritto dalla scrittura a mano) come file .txt. */
    suspend fun condividiTesto(context: Context, archivio: Archivio, info: NotaInfo) {
        val f = withContext(Dispatchers.IO) {
            File(cartella(context), nomeFile(info, "txt")).also { it.writeText(archivio.testoNota(info.id)) }
        }
        condividi(context, f, "text/plain", EsportaPdf.titolo(info))
    }

    /** Tutte le note di un notebook (copertina per prima) in un solo PDF. */
    suspend fun condividiNotebook(context: Context, archivio: Archivio, c: Cartella) {
        val f = withContext(Dispatchers.IO) {
            val note = archivio.note.value.filter { it.cartellaId == c.id }.sortedWith(compareByDescending<NotaInfo> { it.copertina }.thenBy { it.creata })
            require(note.isNotEmpty()) { "Il notebook è vuoto" }
            val parti = note.mapIndexed { i, n ->
                File(context.cacheDir, "nb-$i.pdf").also { p -> p.outputStream().use { EsportaPdf.esporta(context, archivio, n, it) } }
            }
            val fuori = File(cartella(context), c.nome.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60) + ".pdf")
            try {
                val unione = com.tom_roush.pdfbox.multipdf.PDFMergerUtility()
                parti.forEach { unione.addSource(it) }
                unione.destinationFileName = fuori.path
                unione.mergeDocuments(com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly().setTempDir(context.cacheDir))
            } finally {
                parti.forEach { it.delete() }
            }
            fuori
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
