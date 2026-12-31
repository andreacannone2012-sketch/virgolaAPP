package it.frumorn.tratto.verifiche

import it.frumorn.tratto.data.scriviAtomico
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Archivio delle verifiche su disco:
 *
 *   files/tratto/verifiche/verifiche.json      elenco delle verifiche
 *   files/tratto/verifiche/allegati/<sha>.<ext> allegati copiati nello spazio privato dell'app
 *
 * Gli allegati sono indivisibili e con nome derivato dal contenuto (SHA-256): lo stesso file
 * importato due volte occupa un solo posto e resta valido finche' almeno una verifica lo usa.
 * Un file fisico si cancella solo dopo che l'indice e' stato scritto senza quel riferimento,
 * cosi' un'interruzione non lascia mai l'archivio con un riferimento a un file mancante.
 *
 * Tutti i metodi fanno I/O: vanno chiamati fuori dal thread principale.
 */
class ArchivioVerifiche(val radice: File) {
    private val fileIndice get() = File(radice, FormatoVerifiche.NOME_FILE)
    private val cartellaAllegati get() = File(radice, "allegati")

    private val _verifiche = MutableStateFlow<List<Verifica>>(emptyList())
    val verifiche: StateFlow<List<Verifica>> = _verifiche.asStateFlow()

    @Volatile private var caricato = false

    /** Allegati importati per una bozza non ancora salvata: non vanno cancellati come orfani. */
    private val riservati = HashSet<String>()

    @Synchronized
    fun carica() {
        if (caricato) return
        caricato = true
        val lette = leggiIndiceSicuro()
        _verifiche.value = lette.sortedWith(FormatoVerifiche.ordineArchivio)
        pulisciTemporanei()
        pulisciOrfani()
    }

    /** Rilegge tutto da disco (dopo un ripristino del backup). */
    @Synchronized
    fun ricarica() {
        caricato = false
        _verifiche.value = emptyList()
        riservati.clear()
        carica()
    }

    private fun leggiIndiceSicuro(): List<Verifica> {
        val copia = File(fileIndice.path + ".bak")
        for (f in listOf(fileIndice, copia)) {
            if (!f.isFile) continue
            if (f.length() > MAX_INDICE_BYTE) {
                if (f == fileIndice) f.renameTo(File(fileIndice.path + ".corrotto"))
                continue
            }
            try {
                return FormatoVerifiche.leggi(f.readText())
            } catch (e: Exception) {
                if (f == fileIndice) f.renameTo(File(fileIndice.path + ".corrotto"))
            }
        }
        return emptyList()
    }

    private fun scriviIndice(lista: List<Verifica>) {
        radice.mkdirs()
        if (fileIndice.isFile) runCatching { fileIndice.copyTo(File(fileIndice.path + ".bak"), overwrite = true) }
        scriviAtomico(fileIndice, FormatoVerifiche.scrivi(lista).toByteArray())
    }

    /**
     * Salva una verifica nuova o modificata. Se [verifica] ha un id gia' presente la sostituisce
     * mantenendo la data di creazione; altrimenti ne crea una nuova.
     * Lancia [IOException] se la scrittura non riesce: in quel caso nessun dato cambia.
     */
    @Synchronized
    fun salva(verifica: Verifica): Verifica {
        val titolo = verifica.titolo.trim()
        val materia = verifica.materia.trim()
        require(titolo.isNotEmpty()) { "Il titolo è obbligatorio" }
        require(materia.isNotEmpty()) { "La materia è obbligatoria" }
        val allegati = verifica.allegati.filter { FormatoVerifiche.idSicuro(it.id) && FormatoVerifiche.fileValido(it.file) }
            .distinctBy { it.id }
        val attuale = _verifiche.value.firstOrNull { it.id == verifica.id }
        val ora = System.currentTimeMillis()
        val nuova = verifica.copy(
            id = verifica.id.takeIf { FormatoVerifiche.idSicuro(it) } ?: nuovoId(),
            titolo = titolo,
            materia = materia,
            descrizione = verifica.descrizione.trim(),
            allegati = allegati,
            creata = attuale?.creata ?: verifica.creata.takeIf { it > 0L } ?: ora,
            modificata = ora,
        )
        val lista = (_verifiche.value.filter { it.id != nuova.id } + nuova).sortedWith(FormatoVerifiche.ordineArchivio)
        scriviIndice(lista)
        _verifiche.value = lista
        // Solo dopo la scrittura dell'indice si tolgono i file non piu' usati.
        runCatching { pulisciOrfani() }
        return nuova
    }

    /** Elimina una verifica e, dopo aver scritto l'indice, gli allegati che nessuno usa piu'. */
    @Synchronized
    fun elimina(id: String) {
        val attuale = _verifiche.value
        if (attuale.none { it.id == id }) return
        val lista = attuale.filter { it.id != id }
        scriviIndice(lista)
        _verifiche.value = lista
        runCatching { pulisciOrfani() }
    }

    @Synchronized
    fun perId(id: String): Verifica? = _verifiche.value.firstOrNull { it.id == id }

    fun file(allegato: Allegato): File = FormatoVerifiche.percorreFile(radice, allegato.file)

    fun esiste(allegato: Allegato): Boolean = file(allegato).let { it.isFile && it.length() > 0 }

    /** Blocca la cancellazione come orfani degli allegati di una bozza aperta. */
    @Synchronized
    fun riserva(relativi: Collection<String>) {
        riservati.clear()
        relativi.filter { FormatoVerifiche.fileValido(it) }.forEach { riservati += it }
    }

    @Synchronized
    fun liberaRiserve() {
        riservati.clear()
    }

    /**
     * Importa un file come allegato: lo copia in una cartella temporanea, riconosce il formato dal
     * contenuto, calcola l'impronta e lo sposta in [cartellaAllegati]. Se lo stesso contenuto c'e'
     * gia', riusa il file esistente (nessun duplicato). Lo stream non viene chiuso.
     *
     * @throws IOException se il formato non e' ammesso, il file e' troppo grande o la scrittura fallisce
     */
    @Synchronized
    fun importa(nomeOriginale: String?, input: InputStream): Allegato {
        val tmpDir = File(radice, "tmp").also { it.mkdirs() }
        val tmp = File(tmpDir, "import-${nuovoId()}.tmp")
        try {
            var totale = 0L
            val digest = MessageDigest.getInstance("SHA-256")
            val intestazione = ByteArray(16)
            var lettiIntestazione = 0
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (lettiIntestazione < intestazione.size) {
                        val quanti = minOf(n, intestazione.size - lettiIntestazione)
                        System.arraycopy(buf, 0, intestazione, lettiIntestazione, quanti)
                        lettiIntestazione += quanti
                    }
                    totale += n
                    if (totale > MAX_ALLEGATO_BYTE) throw IOException("Il file è troppo grande (limite 100 MB).")
                    digest.update(buf, 0, n)
                    out.write(buf, 0, n)
                }
                out.flush()
                out.fd.sync()
            }
            if (totale == 0L) throw IOException("Il file è vuoto.")
            val tipo = FormatoVerifiche.tipoDaContenuto(intestazione, lettiIntestazione)
                ?: throw IOException("Formato non supportato: allega un PDF o un'immagine JPEG, PNG o WebP.")
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            val relativo = "allegati/$sha.${tipo.estensione}"
            val dest = File(radice, relativo)
            val esiste = dest.isFile && dest.length() == totale
            if (!esiste) {
                cartellaAllegati.mkdirs()
                if (!tmp.renameTo(dest)) {
                    // Altri filesystem o file gia' presente: si sposta con una copia atomica.
                    FileInputStream(tmp).use { i -> scriviAtomico(dest, i.readBytes()) }
                }
            }
            return Allegato(
                id = nuovoId(),
                nome = FormatoVerifiche.nomePulito(nomeOriginale, tipo),
                tipo = tipo,
                file = relativo,
                dimensione = totale,
            )
        } finally {
            tmp.delete()
        }
    }

    private fun pulisciTemporanei() {
        File(radice, "tmp").listFiles()?.forEach { if (it.isFile) it.delete() }
        cartellaAllegati.listFiles()?.forEach { if (it.name.endsWith(".tmp")) it.delete() }
    }

    /** Cancella i file di allegati che nessuna verifica usa e che nessuna bozza ha riservato. */
    @Synchronized
    fun pulisciOrfani() {
        val usati = HashSet<String>()
        _verifiche.value.forEach { v -> v.allegati.forEach { usati += File(it.file).name } }
        usati += riservati.map { File(it).name }
        cartellaAllegati.listFiles()?.forEach { f ->
            if (f.isFile && f.name !in usati) f.delete()
        }
    }

    companion object {
        /** Un allegato non puo' superare 100 MB. */
        const val MAX_ALLEGATO_BYTE = 100L * 1024 * 1024
        private const val MAX_INDICE_BYTE = 16L shl 20

        fun nuovoId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

        /** Cartella delle verifiche dentro l'archivio di Virgola. */
        fun cartella(radiceArchivio: File): File = File(radiceArchivio, "verifiche")
    }
}
