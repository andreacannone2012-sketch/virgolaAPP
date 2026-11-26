package it.frumorn.tratto.lezione

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Le lezioni salvate: un file JSON ciascuna, in `<radice dell'archivio>/lezioni` (files/tratto/lezioni).
 * Stando dentro l'albero dell'archivio entrano da sole nel backup `.tratto` e tornano con il ripristino.
 */
class ArchivioLezioni(context: Context, radice: File) {
    private val cartella = File(radice, "lezioni").apply { mkdirs() }

    init {
        // Dove stavano prima (files/lezioni): si spostano qui una volta sola.
        val vecchia = File(context.applicationContext.filesDir, "lezioni")
        if (vecchia.isDirectory) {
            vecchia.listFiles { f -> f.extension == "json" }.orEmpty().forEach { f ->
                val a = File(cartella, f.name)
                if (!a.exists()) f.copyTo(a)
            }
            vecchia.deleteRecursively()
        }
    }

    suspend fun elenco(): List<Lezione> = withContext(Dispatchers.IO) {
        cartella.listFiles { f -> f.extension == "json" }.orEmpty()
            .mapNotNull { f -> runCatching { Lezione.daJson(f.readText()) }.getOrNull() }
            .sortedByDescending { it.creata }
    }

    suspend fun leggi(id: String): Lezione? = withContext(Dispatchers.IO) {
        runCatching { Lezione.daJson(File(cartella, "$id.json").readText()) }.getOrNull()
    }

    /** L'id della lezione da cui e' nata la nota [notaId], se c'e' ancora. */
    suspend fun idPerNota(notaId: String): String? = withContext(Dispatchers.IO) {
        // Prima un controllo sul testo grezzo: solo le lezioni che nominano la nota vengono interpretate.
        val chiave = "\"$notaId\""
        cartella.listFiles { f -> f.extension == "json" }.orEmpty().firstNotNullOfOrNull { f ->
            runCatching {
                val testo = f.readText()
                if (chiave !in testo) null else Lezione.daJson(testo).takeIf { notaId in it.note }?.id
            }.getOrNull()
        }
    }

    suspend fun salva(l: Lezione) = withContext(Dispatchers.IO) {
        val temp = File(cartella, "${l.id}.tmp")
        temp.writeText(l.toJson())
        temp.renameTo(File(cartella, "${l.id}.json"))
        Unit
    }

    suspend fun elimina(id: String) = withContext(Dispatchers.IO) { File(cartella, "$id.json").delete() }
}
