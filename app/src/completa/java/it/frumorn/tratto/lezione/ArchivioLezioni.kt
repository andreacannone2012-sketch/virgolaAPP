package it.frumorn.tratto.lezione

import android.content.Context
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.scriviAtomico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Le lezioni salvate: in `<radice dell'archivio>/lezioni`.
 *
 * Ogni lezione ha due file:
 *  - `<id>.json`  il testo (titolo, domanda, passi), riscritto solo quando la lezione cambia;
 *  - `<id>.ann`   i tratti di penna in forma binaria (vettori di punti), riscritti a ogni tratto
 *                 senza toccare il testo.
 *
 * L'elenco resta in memoria: la sezione Lezioni non rilegge e non reinterpreta tutti i JSON a ogni
 * richiesta. I file stanno dentro l'albero dell'archivio, quindi entrano nel backup `.tratto`.
 */
class ArchivioLezioni(context: Context, radice: File) {
    private val app = context.applicationContext
    private val cartella = File(radice, "lezioni")
    private val avvio = Any()
    private val serratura = Any()
    @Volatile private var pronta = false
    @Volatile private var cache: List<Lezione>? = null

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
                    if (!f.isFile || f.extension !in setOf("json", "ann") || !Lezione.idValido(f.nameWithoutExtension)) {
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

    private fun fileTesto(id: String) = File(cartella, "$id.json")
    private fun fileAnnotazioni(id: String) = File(cartella, "$id.ann")

    private fun leggiDaDisco(): List<Lezione> =
        cartella.listFiles { f -> f.isFile && f.extension == "json" && Lezione.idValido(f.nameWithoutExtension) }.orEmpty()
            .mapNotNull { f -> runCatching { leggiFile(f, f.nameWithoutExtension) }.getOrNull() }
            .sortedByDescending { it.creata }

    suspend fun elenco(): List<Lezione> = withContext(Dispatchers.IO) {
        cache?.let { return@withContext it }
        assicura()
        val lette = leggiDaDisco()
        synchronized(serratura) {
            val attuale = cache
            if (attuale != null) attuale else lette.also { cache = it }
        }
    }

    suspend fun leggi(id: String): Lezione? = withContext(Dispatchers.IO) {
        if (!Lezione.idValido(id)) return@withContext null
        assicura()
        cache?.firstOrNull { it.id == id }?.let { return@withContext it }
        runCatching { leggiFile(fileTesto(id), id) }.getOrNull()?.also { l ->
            synchronized(serratura) { cache = (cache.orEmpty().filter { it.id != l.id } + l).sortedByDescending { it.creata } }
        }
    }

    private fun leggiFile(f: File, idAtteso: String): Lezione? {
        if (!f.isFile || f.length() > MAX_BYTE) return null
        val l = Lezione.daJson(f.readText())
        if (l.id != idAtteso) return null
        val ann = leggiAnnotazioni(idAtteso)
        return if (ann != null) l.copy(annotazioni = ann) else l
    }

    private fun leggiAnnotazioni(id: String): List<Annotazione>? {
        val f = fileAnnotazioni(id)
        if (!f.isFile || f.length() > MAX_BYTE) return null
        return runCatching {
            val dati = DataInputStream(ByteArrayInputStream(f.readBytes()))
            val magic = ByteArray(4).also { dati.readFully(it) }
            if (magic[0] != 'T'.code.toByte() || magic[1] != 'R'.code.toByte() || magic[2] != 'A'.code.toByte() || magic[3] != 1.toByte()) return null
            val quanti = dati.readInt()
            if (quanti < 0 || quanti > MAX_TRATTI) return null
            val out = ArrayList<Annotazione>(quanti)
            for (i in 0 until quanti) {
                val blocco = dati.readInt()
                val colore = dati.readInt()
                val evidenziatore = dati.readBoolean()
                val n = dati.readInt()
                if (n < 0 || n > MAX_PUNTI) return null
                val punti = FloatArray(n) { dati.readFloat() }
                out += Annotazione(blocco, colore, evidenziatore, punti)
            }
            out
        }.getOrNull()
    }

    private fun scriviAnnotazioni(id: String, ann: List<Annotazione>) {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { dati ->
            dati.write(byteArrayOf('T'.code.toByte(), 'R'.code.toByte(), 'A'.code.toByte(), 1))
            dati.writeInt(ann.size)
            for (a in ann) {
                dati.writeInt(a.blocco)
                dati.writeInt(a.colore)
                dati.writeBoolean(a.evidenziatore)
                dati.writeInt(a.punti.size)
                a.punti.forEach { dati.writeFloat(it) }
            }
        }
        scriviAtomico(fileAnnotazioni(id), buffer.toByteArray())
    }

    /** L'id della lezione da cui e' nata la nota [notaId], se c'e' ancora. */
    suspend fun idPerNota(notaId: String): String? = withContext(Dispatchers.IO) {
        if (!Archivio.idSicuro(notaId)) return@withContext null
        assicura()
        cache?.firstOrNull { notaId in it.note }?.let { return@withContext it.id }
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

    private fun aggiornaCache(l: Lezione) {
        synchronized(serratura) {
            val attuale = cache ?: return
            cache = (attuale.filter { it.id != l.id } + l).sortedByDescending { it.creata }
        }
    }

    /** Salva tutto: testo e tratti. */
    suspend fun salva(l: Lezione) = withContext(Dispatchers.IO) {
        if (!Lezione.idValido(l.id)) throw IllegalArgumentException("Id lezione non valido")
        assicura()
        scriviAtomico(fileTesto(l.id), l.toJson().toByteArray(Charsets.UTF_8))
        scriviAnnotazioni(l.id, l.annotazioni)
        aggiornaCache(l)
        Unit
    }

    /** Salva solo il testo della lezione: i tratti restano quelli gia' salvati a parte. */
    suspend fun salvaContenuto(l: Lezione) = withContext(Dispatchers.IO) {
        if (!Lezione.idValido(l.id)) throw IllegalArgumentException("Id lezione non valido")
        assicura()
        scriviAtomico(fileTesto(l.id), l.toJson().toByteArray(Charsets.UTF_8))
        if (!fileAnnotazioni(l.id).exists()) scriviAnnotazioni(l.id, l.annotazioni)
        aggiornaCache(l)
        Unit
    }

    /**
     * Salva solo i tratti di penna, nel file vettoriale binario: non riscrive il JSON della lezione.
     * E' il salvataggio frequente (ogni tratto scritto sopra la lavagna).
     */
    suspend fun salvaAnnotazioni(id: String, annotazioni: List<Annotazione>) = withContext(Dispatchers.IO) {
        if (!Lezione.idValido(id)) throw IllegalArgumentException("Id lezione non valido")
        assicura()
        scriviAnnotazioni(id, annotazioni)
        synchronized(serratura) {
            val attuale = cache ?: return@synchronized
            cache = attuale.map { if (it.id == id) it.copy(annotazioni = annotazioni) else it }
        }
        Unit
    }

    suspend fun elimina(id: String) = withContext(Dispatchers.IO) {
        if (Lezione.idValido(id)) {
            assicura()
            fileTesto(id).delete()
            fileAnnotazioni(id).delete()
            synchronized(serratura) { cache = cache?.filter { it.id != id } }
        }
        Unit
    }

    private companion object {
        /** Una lezione e' testo: oltre questa dimensione il file e' rovinato o estraneo. */
        const val MAX_BYTE = 8L shl 20
        const val MAX_TRATTI = 500_000
        const val MAX_PUNTI = 4_000_000
    }
}
