package it.frumorn.tratto.verifiche

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider

/** Ponte tra l'archivio delle verifiche e Android (selettore documenti, apertura con un'altra app). */
object AllegatiAndroid {

    /** Nomi MIME per il selettore documenti. Il formato vero si controlla comunque dal contenuto. */
    val TIPI_DOCUMENTO = arrayOf(
        "application/pdf",
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp",
    )

    fun nomeFile(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /** Copia l'URI scelto nello spazio privato dell'app. Fa I/O: va chiamato fuori dal thread principale. */
    fun importa(context: Context, archivio: ArchivioVerifiche, uri: Uri): Allegato {
        val nome = nomeFile(context, uri)
        val input = context.contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("Il sistema non fornisce il file scelto.")
        return input.use { archivio.importa(nome, it) }
    }

    /**
     * Apre un allegato con l'app adatta (visualizzatore PDF, galleria, ...) tramite il FileProvider
     * di Virgola, che concede solo la lettura di quel file. Ritorna false se non c'e' un'app.
     */
    fun apri(context: Context, allegato: Allegato, archivio: ArchivioVerifiche): Boolean {
        val file = archivio.file(allegato)
        if (!archivio.esiste(allegato)) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.file", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, allegato.tipo.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            if (intent.resolveActivity(context.packageManager) == null) return false
            context.startActivity(intent)
            true
        }.getOrElse { e ->
            if (e is ActivityNotFoundException) false else false
        }
    }
}
