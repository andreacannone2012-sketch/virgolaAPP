package it.frumorn.tratto.lezione

import android.content.Context
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.scriviAtomico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Le lezioni salvate: un file JSON ciascuna, in `<radice dell'archivio>/lezioni` (files/tratto/lezioni).
 * Stando dentro l'albero dell'archivio entrano da sole nel backup `.tratto` e tornano con il ripristino.
 */
class ArchivioLezioni(context: Context, radice: File) {
    private val app = context.applicationContext
    private val cartella = File(radice, "lezioni")
    private val avvio = Any()
    @Volatile private var pronta = false

    /** La migrazione e la creazione della cartella avvengono su IO, non nel costruttore. */
    private fun assicura() {
        if (pronta) return
        synchronized(avvio) {
            if (pronta) return
            cartella.mkdirs()
            // Dove stavano prima (files/lezioni): si spostano qui una volta sola. La vecchia cartella si
            // cancella solo se TUTTE le lezioni sono state copiate davvero: un errore non deve far perdere nulla.
            val vecchia = File(app.filesDir, "lezioni")
            if (vecchia.isDirectory && vecchia.canonicalPath != cartella.canonicalPath) {
                var tutteCopiate = true
                for (f in vecchia.listFiles().orEmpty()) {
                    if (!f.isFile || f.extension != "json" || !Lezione.idValido(f.nameWithoutExtension)) {
                        tutteCopiate = false
                        continue
                    }
                    val a = File(cartella, f.name)
                    if (a.exists()) continue
                    if (f.length() > MAX_BYTE || runCatching { scriviAtomico(a, f.readBytes()) }.isFailure) {
                        tutteCopiate = false
                    }
                }
                if (tutteCopiate) vecchia.deleteRecursively()
            }
            pronta = true
        }
    }

    suspend fun elenco(): List<Lezione> = withContext(Dispatchers.IO) {
        assicura()
        cartella.listFiles { f -> f.isFile && f.extension == "json" && Lezione.idValido(f.nameWithoutExtension) }.orEmpty()
            .mapNotNull { f -> runCatching { leggiFile(f, f.nameWithoutExtension) }.getOrNull() }
            .sortedByDescending { it.creata }
    }

    suspend fun leggi(id: String): Lezione? = withContext(Dispatchers.IO) {
        if (!Lezione.idValido(id)) return@withContext null
        assicura()
        runCatching { leggiFile(File(cartella, "$id.json"), id) }.getOrNull()
    }

    private fun leggiFile(f: File, idAtteso: String): Lezione? {
        if (!f.isFile || f.length() > MAX_BYTE) return null
        val l = Lezione.daJson(f.readText())
        // Il file deve corrispondere al proprio id: un file rinominato a mano non deve creare doppioni.
        return l.takeIf { it.id == idAtteso }
    }

    /** L'id della lezione da cui e' nata la nota [notaId], se c'e' ancora. */
    suspend fun idPerNota(notaId: String): String? = withContext(Dispatchers.IO) {
        if (!Archivio.idSicuro(notaId)) return@withContext null
        assicura()
        // Prima un controllo sul testo grezzo: solo le lezioni che nominano la nota vengono interpretate.
        val chiave = "\"$notaId\""
        cartella.listFiles { f -> f.isFile && f.extension == "json" && Lezione.idValido(f.nameWithoutExtension) }.orEmpty()
            .firstNotNullOfOrNull { f ->
                runCatching {
                    if (f.length() > MAX_BYTE) return@runCatching null
                    val testo = f.readText()
                    if (chiave !in testo) null
                    else Lezione.daJson(testo).takeIf { it.id == f.nameWithoutExtension && notaId in it.note }?.id
                }.getOrNull()
            }
    }

    suspend fun salva(l: Lezione) = withContext(Dispatchers.IO) {
        if (!Lezione.idValido(l.id)) throw IllegalArgumentException("Id lezione non valido")
        assicura()
        scriviAtomico(File(cartella, "${l.id}.json"), l.toJson().toByteArray(Charsets.UTF_8))
        Unit
    }

    suspend fun elimina(id: String) = withContext(Dispatchers.IO) {
        if (Lezione.idValido(id)) {
            assicura()
            File(cartella, "$id.json").delete()
        }
        Unit
    }

    private companion object {
        /** Una lezione e' testo: oltre questa dimensione il file e' rovinato o estraneo. */
        const val MAX_BYTE = 8L shl 20
    }
}
