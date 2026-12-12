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
    private val indice = IndiceNotaLezione(File(cartella, NOME_INDICE))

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
        cartella.listFiles { f -> f.extension == "json" && f.name != NOME_INDICE }.orEmpty()
            .mapNotNull { f -> runCatching { Lezione.daJson(f.readText()) }.getOrNull() }
            .sortedByDescending { it.creata }
    }

    suspend fun leggi(id: String): Lezione? = withContext(Dispatchers.IO) {
        runCatching { Lezione.daJson(File(cartella, "$id.json").readText()) }.getOrNull()
    }

    /** L'id della lezione da cui e' nata la nota [notaId], se c'e' ancora. */
    suspend fun idPerNota(notaId: String): String? = withContext(Dispatchers.IO) {
        indice.lezioneDi(notaId)?.takeIf { File(cartella, "$it.json").isFile }
            ?: cercaScansionando(notaId)
    }

    /** Le lezioni piu' vecchie non sono nell'indice: una scansione lo ricostruisce. */
    private fun cercaScansionando(notaId: String): String? {
        // Prima un controllo sul testo grezzo: solo le lezioni che nominano la nota vengono interpretate.
        val chiave = "\"$notaId\""
        val trovate = HashMap<String, String>()
        val trovata = cartella.listFiles { f -> f.extension == "json" && f.name != NOME_INDICE }.orEmpty()
            .firstNotNullOfOrNull { f ->
                runCatching {
                    val testo = f.readText()
                    if (chiave !in testo) null else Lezione.daJson(testo).takeIf { notaId in it.note }?.id
                }.getOrNull()
            }
        // Col senso del tiro: mentre guardiamo, registriamo tutti i collegamenti che incontriamo.
        cartella.listFiles { f -> f.extension == "json" && f.name != NOME_INDICE }.orEmpty().forEach { f ->
            runCatching {
                val testo = f.readText()
                val l = Lezione.daJson(testo)
                l.note.forEach { n -> trovate[n] = l.id }
            }
        }
        if (trovate.isNotEmpty()) indice.aggiungiTutte(trovate)
        return trovata
    }

    suspend fun salva(l: Lezione) = withContext(Dispatchers.IO) {
        val temp = File(cartella, "${l.id}.tmp")
        temp.writeText(l.toJson())
        temp.renameTo(File(cartella, "${l.id}.json"))
        if (l.note.isNotEmpty()) indice.aggiungiTutte(l.note.associateWith { l.id })
        Unit
    }

    suspend fun elimina(id: String) = withContext(Dispatchers.IO) {
        File(cartella, "$id.json").delete()
        indice.eliminaLezione(id)
        Unit
    }

    private companion object {
        const val NOME_INDICE = "indice-note.json"
    }
}
