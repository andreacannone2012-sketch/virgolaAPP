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
 *   files/tratto/verifiche/bozza.json          bozza del modulo in compilazione (max una)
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
    private val fileBozza get() = File(radice, FormatoVerifiche.NOME_BOZZA)
    private val cartellaAllegati get() = File(radice, "allegati")

    private val _verifiche = MutableStateFlow<List<Verifica>>(emptyList())
    val verifiche: StateFlow<List<Verifica>> = _verifiche.asStateFlow()

    @Volatile private var caricato = false

    /** Allegati importati per una bozza di modulo non ancora salvata: non vanno cancellati come orfani. */
    private val riservati = HashSet<String>()

    /** Allegati citati dalla bozza salvata (per sopravvivere alla chiusura dell'app). */
    private val riservatiBozza = HashSet<String>()

    private var bozzaCorrente: BozzaVerifica? = null

    @Synchronized
    fun carica() {
        if (caricato) return
        caricato = true
        val lette = leggiIndiceSicuro()
        // Un tentativo "in corso" dopo la chiusura dell'app resta in corso: al riavvio si puo'
        // riprendere con il lavoro e il cronometro. Solo un'uscita esplicita lo chiude.
        val normalizzate = lette.map { v ->
            v.copy(tentativi = v.tentativi.map { t ->
                if (t.stato == StatoTentativo.IN_CORSO && t.avvioCronometro <= 0L) t.copy(avvioCronometro = System.currentTimeMillis()) else t
            })
        }
        _verifiche.value = normalizzate.sortedWith(FormatoVerifiche.ordineArchivio)
        caricaBozza()
        pulisciTemporanei()
        pulisciOrfani()
    }

    /** Rilegge tutto da disco (dopo un ripristino del backup). */
    @Synchronized
    fun ricarica() {
        caricato = false
        _verifiche.value = emptyList()
        riservati.clear()
        riservatiBozza.clear()
        bozzaCorrente = null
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

    private fun caricaBozza() {
        bozzaCorrente = null
        riservatiBozza.clear()
        val f = fileBozza
        if (!f.isFile || f.length() > MAX_INDICE_BYTE) return
        val b = runCatching { FormatoVerifiche.leggiBozza(f.readText()) }.getOrNull() ?: return
        bozzaCorrente = b
        b.documenti.values.forEach { riservatiBozza += it.file }
        b.altri.forEach { riservatiBozza += it.file }
    }

    /** Normalizza documenti e allegati di una verifica: solo voci valide, senza id doppi. */
    private fun documentiPuliti(documenti: Map<RuoloDocumento, Allegato>, altri: List<Allegato>): Pair<Map<RuoloDocumento, Allegato>, List<Allegato>> {
        val visti = HashSet<String>()
        val docs = LinkedHashMap<RuoloDocumento, Allegato>()
        for (ruolo in RuoloDocumento.entries) {
            val a = documenti[ruolo] ?: continue
            if (FormatoVerifiche.idSicuro(a.id) && FormatoVerifiche.fileValido(a.file) &&
                FormatoVerifiche.estensioneCoerente(a.tipo, a.file) && visti.add(a.id)
            ) docs[ruolo] = a
        }
        val puliti = altri.filter {
            FormatoVerifiche.idSicuro(it.id) && FormatoVerifiche.fileValido(it.file) &&
                FormatoVerifiche.estensioneCoerente(it.tipo, it.file) && visti.add(it.id)
        }.distinctBy { it.id }
        return docs to puliti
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
        val (docs, altri) = documentiPuliti(verifica.documenti, verifica.altri)
        val vistiT = HashSet<String>()
        val tentativi = verifica.tentativi.filter {
            FormatoVerifiche.idSicuro(it.id) && it.iniziato > 0L && vistiT.add(it.id)
        }.sortedBy { it.iniziato }
        val attuale = _verifiche.value.firstOrNull { it.id == verifica.id }
        val ora = System.currentTimeMillis()
        val nuova = verifica.copy(
            id = verifica.id.takeIf { FormatoVerifiche.idSicuro(it) } ?: nuovoId(),
            titolo = titolo,
            materia = materia,
            descrizione = verifica.descrizione.trim(),
            documenti = docs,
            altri = altri,
            tentativi = tentativi,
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

    // ------------------------------------------------------------ tentativi

    /** Il tentativo [tentativoId] della verifica, se esiste. */
    @Synchronized
    fun tentativo(verificaId: String, tentativoId: String): Tentativo? =
        perId(verificaId)?.tentativi?.firstOrNull { it.id == tentativoId }

    /**
     * Avvia sempre un nuovo tentativo indipendente sulla versione bianca.
     * [nota] e' l'id della Nota di Virgola che contiene il lavoro.
     * Ritorna null se la verifica non esiste o non ha la versione bianca.
     */
    @Synchronized
    fun avviaTentativo(verificaId: String, nota: String = "", ora: Long = System.currentTimeMillis(), id: String = nuovoId()): Tentativo? {
        val v = perId(verificaId) ?: return null
        if (v.documento(RuoloDocumento.BIANCA) == null) return null
        if (!FormatoVerifiche.idSicuro(id) || v.tentativi.any { it.id == id }) return null
        val t = Tentativo(
            id = id,
            iniziato = ora,
            stato = StatoTentativo.IN_CORSO,
            nota = nota.takeIf { FormatoVerifiche.idSicuro(it) } ?: "",
            limiteMinuti = v.durataMinuti.coerceAtLeast(0),
            trascorso = 0L,
            avvioCronometro = ora,
        )
        salva(v.copy(tentativi = v.tentativi + t))
        return t
    }

    /**
     * Chiude un tentativo in corso come [stato] (COMPLETATO o NON_VERIFICATO).
     * Il cronometro si ferma e il tempo trascorso resta salvato.
     * Ritorna false se il tentativo non esiste o non e' piu' in corso.
     */
    @Synchronized
    fun chiudiTentativo(verificaId: String, tentativoId: String, stato: StatoTentativo, ora: Long = System.currentTimeMillis()): Boolean {
        if (stato == StatoTentativo.IN_CORSO) return false
        val v = perId(verificaId) ?: return false
        var trovato = false
        val nuovi = v.tentativi.map {
            if (it.id == tentativoId && it.stato == StatoTentativo.IN_CORSO) {
                trovato = true
                it.copy(
                    stato = stato,
                    concluso = ora,
                    trascorso = it.tempoTrascorso(ora),
                    avvioCronometro = 0L,
                )
            } else it
        }
        if (!trovato) return false
        salva(v.copy(tentativi = nuovi))
        return true
    }

    /**
     * Riprende un tentativo ancora IN_CORSO (per esempio dopo la chiusura dell'app):
     * il cronometro riparte da dove era rimasto.
     */
    @Synchronized
    fun riprendiTentativo(verificaId: String, tentativoId: String, ora: Long = System.currentTimeMillis()): Boolean {
        val v = perId(verificaId) ?: return false
        var trovato = false
        val nuovi = v.tentativi.map {
            if (it.id == tentativoId && it.stato == StatoTentativo.IN_CORSO) {
                trovato = true
                if (it.avvioCronometro <= 0L) it.copy(avvioCronometro = ora) else it
            } else it
        }
        if (!trovato) return false
        salva(v.copy(tentativi = nuovi))
        return true
    }

    // ------------------------------------------------------------ bozza

    /** Bozza salvata del modulo di verifica, se c'e'. */
    @Synchronized
    fun bozza(): BozzaVerifica? = bozzaCorrente

    /** Salva la bozza del modulo (e protegge i suoi allegati dalla pulizia degli orfani). */
    @Synchronized
    fun salvaBozza(b: BozzaVerifica) {
        val (docs, altri) = documentiPuliti(b.documenti, b.altri)
        val pulita = b.copy(documenti = docs, altri = altri, aggiornata = System.currentTimeMillis())
        radice.mkdirs()
        scriviAtomico(fileBozza, FormatoVerifiche.scriviBozza(pulita).toByteArray())
        bozzaCorrente = pulita
        riservatiBozza.clear()
        pulita.documenti.values.forEach { riservatiBozza += it.file }
        pulita.altri.forEach { riservatiBozza += it.file }
    }

    /** Cancella la bozza salvata (dopo il salvataggio o lo scarto esplicito). */
    @Synchronized
    fun cancellaBozza() {
        bozzaCorrente = null
        riservatiBozza.clear()
        if (fileBozza.isFile) fileBozza.delete()
        runCatching { pulisciOrfani() }
    }

    fun file(allegato: Allegato): File = FormatoVerifiche.percorreFile(radice, allegato.file)

    fun esiste(allegato: Allegato): Boolean = file(allegato).let { it.isFile && it.length() > 0 }

    /** Blocca la cancellazione come orfani degli allegati di una bozza aperta nel modulo. */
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
        usati += riservatiBozza.map { File(it).name }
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
