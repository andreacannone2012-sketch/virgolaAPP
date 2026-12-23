package it.frumorn.tratto.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.StringReader
import java.io.StringWriter
import java.util.UUID

/**
 * Archivio delle note su disco.
 *
 *   files/tratto/indice.json              elenco di note e cartelle (basta per la libreria)
 *   files/tratto/note/<id>/nota.json      pagine della nota
 *   files/tratto/note/<id>/pagine/<p>.tp  tratti di ogni pagina (FormatoPagina)
 *   files/tratto/note/<id>/pagine/<p>.oggetti.json
 *                                         immagini e caselle di testo della pagina (FormatoOggetti), se ce ne sono
 *   files/tratto/note/<id>/immagini/<i>.webp  immagini incollate o inserite, al massimo 2048 px di lato
 *   files/tratto/note/<id>/allegato.pdf   PDF importato, se c'e'
 *   files/tratto/note/<id>/anteprima.webp copertina per la libreria
 *
 * Una nota nel cestino resta dov'e' sul disco e ha solo `eliminata` nell'indice: nell'app sta in [cestino]
 * e non in [note]. Dopo [Cestino.GIORNI] giorni la toglie [svuotaScaduti].
 *
 * Tutti i metodi fanno I/O: vanno chiamati fuori dal thread principale.
 */
class Archivio(
    /** Cartella dell'archivio (files/tratto). */
    val radice: File,
    /** Cartella per i file temporanei (la cacheDir), usata dal ripristino dei backup. */
    val temporanei: File,
    scope: CoroutineScope? = null,
) {
    /** Scope per il debounce del salvataggio indici (se null, il salvataggio è sincrono). */
    private val scope = scope

    /** Job per il debounce del salvataggio indici. */
    private var salvataggioJob: Job? = null

    /** Salva l'indice su disco con debounce (2 secondi di inattività). Richiede lo scope. */
    private fun salvaIndiceDebounced() {
        if (scope == null) {
            salvaIndice()
            return
        }
        indiceModificato = true
        salvataggioJob?.cancel()
        salvataggioJob = scope.launch {
            kotlinx.coroutines.delay(2000)
            if (indiceModificato) {
                indiceModificato = false
                salvaIndice()
            }
        }
    }

    constructor(context: Context) : this(
        File(context.filesDir, "tratto"),
        context.cacheDir,
        null
    )

    constructor(context: Context, scope: CoroutineScope) : this(
        File(context.filesDir, "tratto"),
        context.cacheDir,
        scope
    )

    private val cartellaNote = File(radice, "note")
    private val fileIndice = File(radice, "indice.json")

    private val _note = MutableStateFlow<List<NotaInfo>>(emptyList())
    val note: StateFlow<List<NotaInfo>> = _note.asStateFlow()
    private val _cestino = MutableStateFlow<List<NotaInfo>>(emptyList())
    /** Note eliminate da meno di [Cestino.GIORNI] giorni, la piu' recente per prima. */
    val cestino: StateFlow<List<NotaInfo>> = _cestino.asStateFlow()
    private val _cartelle = MutableStateFlow<List<Cartella>>(emptyList())
    val cartelle: StateFlow<List<Cartella>> = _cartelle.asStateFlow()

    @Volatile private var caricato = false

    /** Flag per sapere se c'e' una modifica in codice da salvare (debounce). */
    @Volatile private var indiceModificato = false

    @Synchronized
    fun caricaIndice() {
        if (caricato) return
        caricato = true
        recuperaScambioInterrotto()
        val copia = File(fileIndice.path + ".bak")
        if (!fileIndice.exists() && !copia.exists()) return
        val (note, cartelle) = leggiIndiceSicuro()
        _cartelle.value = cartelle
        val (nelCestino, vive) = note.partition { it.eliminata > 0 }
        _note.value = vive.sortedByDescending { it.modificata }
        _cestino.value = nelCestino.sortedByDescending { it.eliminata }
        if (!fileIndice.exists()) salvaIndice()
    }

    /**
     * Legge l'indice; se e' rovinato prova la copia di sicurezza e, in ultimo, ricostruisce l'elenco dalle cartelle
     * delle note (si perdono titoli, cartelle e preferite, ma nessuna nota). Il file rovinato si conserva a parte.
     */
    private fun leggiIndiceSicuro(): Pair<List<NotaInfo>, List<Cartella>> {
        for (f in listOf(fileIndice, File(fileIndice.path + ".bak"))) {
            if (!f.exists()) continue
            try {
                return leggiIndice(f.readText())
            } catch (e: Exception) {
                android.util.Log.e("Archivio", "Indice illeggibile: ${f.name}", e)
                if (f == fileIndice) fileIndice.renameTo(File(fileIndice.path + ".corrotto"))
            }
        }
        val note = cartellaNote.listFiles()?.filter { it.isDirectory && File(it, "nota.json").exists() }?.mapNotNull { d ->
            runCatching {
                val elenco = pagine(d.name)
                val t = File(d, "nota.json").lastModified()
                NotaInfo(
                    id = d.name, titolo = "Nota recuperata", cartellaId = null, creata = t, modificata = t, preferita = false,
                    pagine = elenco.size.coerceAtLeast(1), sfondo = elenco.firstOrNull()?.sfondo ?: Sfondo.BIANCO,
                    conPdf = filePdf(d.name).exists(),
                )
            }.getOrNull()
        }.orEmpty()
        return note to emptyList()
    }

    fun cartellaNota(id: String) = File(cartellaNote, id)
    fun fileAnteprima(id: String) = File(cartellaNota(id), "anteprima.webp")
    fun filePdf(id: String) = File(cartellaNota(id), "allegato.pdf")

    /** Miniatura WebP persistente di una pagina, separata per larghezza di rendering. */
    fun fileMiniaturaPagina(notaId: String, paginaId: String, larghezza: Int): File {
        require(idSicuro(notaId) && idSicuro(paginaId)) { "Id nota/pagina non valido" }
        val px = larghezza.coerceIn(64, 1200)
        return File(cartellaNota(notaId), "miniature/$paginaId@$px.webp")
    }

    /** Invalida la miniatura della pagina cambiata e la copertina della nota (rigenerata alla chiusura). */
    private fun invalidaMiniaturaPagina(notaId: String, paginaId: String) {
        val cartella = File(cartellaNota(notaId), "miniature")
        cartella.listFiles()?.filter { it.name.startsWith("$paginaId@") }?.forEach { it.delete() }
        fileAnteprima(notaId).delete()
    }

    /** Gli id di pagina finiscono nel nome del file: quelli non sicuri (con / o ..) vengono rifiutati. */
    private fun filePagina(notaId: String, paginaId: String): File {
        require(idSicuro(paginaId)) { "Id di pagina non valido" }
        return File(cartellaNota(notaId), "pagine/$paginaId.tp")
    }

    private fun fileOggetti(notaId: String, paginaId: String): File {
        require(idSicuro(paginaId)) { "Id di pagina non valido" }
        return File(cartellaNota(notaId), "pagine/$paginaId$OGGETTI")
    }

    /** File di un'immagine della nota; [file] e' il percorso relativo salvato nell'oggetto. */
    fun fileImmagine(notaId: String, file: String) = File(cartellaNota(notaId), file)

    fun nuovaNota(sfondo: Sfondo, cartellaId: String?, titolo: String = "", copertina: Boolean = false): NotaInfo {
        val ora = System.currentTimeMillis()
        val info = NotaInfo(
            id = nuovoId(), titolo = titolo, cartellaId = cartellaId, creata = ora, modificata = ora,
            preferita = false, pagine = 1, sfondo = sfondo, conPdf = false, copertina = copertina,
        )
        salvaPagine(info.id, listOf(Pagina(nuovoId(), sfondo)))
        _note.update { listOf(info) + it }
        salvaIndiceDebounced()
        return info
    }

    /**
     * Mette nell'indice una nota preparata altrove, con il suo id: la nota rapida esiste solo in
     * memoria finche' non si scrive il primo tratto. Le pagine le salva poi il suo Documento.
     */
    fun aggiungiNota(info: NotaInfo) {
        _note.update { l -> listOf(info) + l.filter { it.id != info.id } }
        salvaIndiceDebounced()
    }

    /** Crea una nota a partire da un PDF: una pagina di Tratto per ogni pagina del PDF. */
    fun notaDaPdf(titolo: String, copiaPdf: (File) -> Unit, pagine: List<Pair<Float, Float>>): NotaInfo {
        val ora = System.currentTimeMillis()
        val id = nuovoId()
        copiaPdf(filePdf(id).also { it.parentFile?.mkdirs() })
        val elenco = pagine.mapIndexed { i, (w, h) ->
            // Larghezza fissa a 1000 unita', altezza in proporzione alla pagina del PDF (A4 se la pagina ha misure nulle: niente NaN).
            Pagina(nuovoId(), Sfondo.BIANCO, pdfPagina = i, larghezza = Foglio.LARGHEZZA, altezza = Foglio.LARGHEZZA * (if (w > 0f && h > 0f && (h / w).isFinite()) h / w else 1.414f))
        }
        salvaPagine(id, elenco)
        // I PDF sono libri: non appartengono ai notebook né alla home delle note sciolte.
        val info = NotaInfo(id, titolo, null, ora, ora, false, elenco.size, Sfondo.BIANCO, conPdf = true, inLibri = true)
        _note.update { listOf(info) + it }
        salvaIndice()
        return info
    }

    /**
     * Gli appunti di un libro (una nota da PDF): se non ci sono ancora si creano, con una pagina a righe per ogni
     * pagina del libro e della stessa altezza. I due collegamenti (libro -> appunti e appunti -> libro) stanno nell'indice.
     */
    fun appuntiDelLibro(libroId: String): NotaInfo? {
        val libro = _note.value.firstOrNull { it.id == libroId } ?: return null
        if (!libro.conPdf) return null
        libro.appuntiId?.let { id -> _note.value.firstOrNull { it.id == id && it.eliminata == 0L }?.let { return it } }
        val ora = System.currentTimeMillis()
        val id = nuovoId()
        val elenco = pagine(libroId).map { Pagina(nuovoId(), Sfondo.RIGHE, larghezza = it.larghezza, altezza = it.altezza) }
        salvaPagine(id, elenco)
        val info = NotaInfo(id, "Appunti di " + libro.titolo, null, ora, ora, false, elenco.size, Sfondo.RIGHE, conPdf = false, libroId = libroId)
        _note.update { listOf(info) + it }
        aggiorna(libroId) { it.copy(appuntiId = id) }
        return info
    }

    fun pagine(notaId: String): List<Pagina> {
        val f = File(cartellaNota(notaId), "nota.json")
        if (!f.exists()) return emptyList()
        return leggiPagine(f.readText())
    }

    fun salvaPagine(notaId: String, pagine: List<Pagina>) {
        scriviAtomico(File(cartellaNota(notaId), "nota.json"), scriviPagine(pagine).toByteArray())
        // Ordine e composizione della nota possono essere cambiati: nessuna miniatura precedente e' affidabile.
        File(cartellaNota(notaId), "miniature").deleteRecursively()
        fileAnteprima(notaId).delete()
        aggiorna(notaId) { it.copy(pagine = pagine.size) }
    }

    fun tratti(notaId: String, paginaId: String): MutableList<Tratto> {
        val f = filePagina(notaId, paginaId)
        return try {
            FormatoPagina.leggi(f)
        } catch (e: Exception) {
            // Un file di pagina rovinato non deve impedire di aprire la nota: si mette da parte e la pagina parte vuota.
            android.util.Log.e("Archivio", "Pagina illeggibile: ${f.name}", e)
            f.renameTo(File(f.path + ".corrotto"))
            mutableListOf()
        }
    }

    fun salvaTratti(notaId: String, paginaId: String, tratti: List<Tratto>) {
        FormatoPagina.scrivi(filePagina(notaId, paginaId), tratti)
        invalidaMiniaturaPagina(notaId, paginaId)
        tocca(notaId)
    }

    fun eliminaPagina(notaId: String, paginaId: String) {
        filePagina(notaId, paginaId).delete()
        fileOggetti(notaId, paginaId).delete()
        invalidaMiniaturaPagina(notaId, paginaId)
    }

    /** Cancella i file delle pagine che non fanno piu' parte della nota. */
    fun pagineOrfane(notaId: String, vive: Set<String>) {
        File(cartellaNota(notaId), "pagine").listFiles()?.forEach { f ->
            if (f.name.endsWith(".tp") && f.nameWithoutExtension !in vive) f.delete()
            if (f.name.endsWith(OGGETTI) && f.name.removeSuffix(OGGETTI) !in vive) f.delete()
        }
        val miniature = File(cartellaNota(notaId), "miniature")
        miniature.listFiles()?.forEach { f -> if (f.name.substringBefore('@') !in vive) f.delete() }
        if (miniature.listFiles()?.isEmpty() == true) miniature.delete()
    }

    /**
     * Immagini e caselle di testo di una pagina. Le note di prima degli oggetti non hanno il file:
     * la pagina ha solo tratti. Un file illeggibile si tratta come vuoto (e resta li' finche' la pagina
     * non cambia), per non bloccare l'apertura della nota.
     */
    fun oggetti(notaId: String, paginaId: String): MutableList<Oggetto> {
        val f = fileOggetti(notaId, paginaId)
        if (!f.exists()) return mutableListOf()
        return try {
            FormatoOggetti.leggi(f.readText())
        } catch (e: IOException) {
            android.util.Log.w("Archivio", "Oggetti della pagina $paginaId illeggibili", e)
            mutableListOf()
        }
    }

    /** Salva gli oggetti di una pagina; senza oggetti il file si toglie, cosi' la pagina resta come prima. */
    fun salvaOggetti(notaId: String, paginaId: String, oggetti: List<Oggetto>) {
        val f = fileOggetti(notaId, paginaId)
        if (oggetti.isEmpty()) f.delete() else scriviAtomico(f, FormatoOggetti.scrivi(oggetti).toByteArray())
        invalidaMiniaturaPagina(notaId, paginaId)
        tocca(notaId)
    }

    /**
     * Scrive una nuova immagine nella nota con [scrivi] e restituisce il percorso da mettere
     * nell'oggetto. Le immagini non si modificano mai: una copia o un ridimensionamento usano lo stesso file.
     */
    fun salvaImmagine(notaId: String, estensione: String = "webp", scrivi: (java.io.OutputStream) -> Unit): String {
        val relativo = "immagini/${nuovoId()}.$estensione"
        val f = File(cartellaNota(notaId), relativo)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.outputStream().use { out ->
            scrivi(out)
            out.flush()
            out.fd.sync()
        }
        if (!tmp.renameTo(f)) { tmp.delete(); throw IOException("Impossibile salvare l'immagine") }
        return relativo
    }

    /**
     * Cancella le immagini che nessuna pagina usa piu'. Si chiama alla chiusura della nota: finche' e'
     * aperta, "annulla" puo' riportare in vita un'immagine tolta.
     */
    fun immaginiOrfane(notaId: String) {
        val presenti = File(cartellaNota(notaId), "immagini").listFiles() ?: return
        val usate = HashSet<String>()
        File(cartellaNota(notaId), "pagine").listFiles()?.forEach { f ->
            if (f.name.endsWith(OGGETTI)) {
                oggetti(notaId, f.name.removeSuffix(OGGETTI)).forEach { o -> if (o is Immagine) usate += o.file }
            }
        }
        for (f in presenti) if ("immagini/${f.name}" !in usate) f.delete()
    }

    /**
     * Il testo di tutte le caselle di testo della nota, pagina per pagina e nell'ordine in cui sono
     * disegnate, separate da una riga vuota. Serve a chi indicizza o copia altrove il contenuto delle note.
     */
    fun testoNota(notaId: String): String =
        pagine(notaId).flatMap { p -> oggetti(notaId, p.id).filterIsInstance<Testo>() }
            .map { it.contenuto.testoSemplice.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    /** Testo cercabile della nota (scrittura a mano trascritta + caselle di testo): prima riga = chi l'ha prodotto, il resto il testo. */
    fun leggiRicerca(id: String): Pair<String, String>? {
        val f = File(cartellaNota(id), "ricerca.txt")
        if (!f.exists()) return null
        val righe = f.readText()
        val a = righe.indexOf('\n')
        return if (a < 0) null else righe.substring(0, a) to righe.substring(a + 1)
    }

    fun salvaRicerca(id: String, stamp: String, testo: String) {
        if (!cartellaNota(id).isDirectory) return
        scriviAtomico(File(cartellaNota(id), "ricerca.txt"), (stamp + "\n" + testo).toByteArray())
    }

    fun rinomina(id: String, titolo: String) = aggiorna(id) { it.copy(titolo = titolo) }
    fun preferita(id: String, si: Boolean) = aggiorna(id) { it.copy(preferita = si) }
    fun inLibri(id: String, si: Boolean) = aggiorna(id) { it.copy(inLibri = si) }

    /** Sposta una nota in un notebook. Gli appunti collegati a un libro restano nel loro libro. */
    fun sposta(id: String, cartellaId: String?) {
        if (_note.value.firstOrNull { it.id == id }?.libroId != null) return
        aggiorna(id) { it.copy(cartellaId = cartellaId) }
    }

    /** Segna la nota come modificata e la porta in cima alla libreria. */
    fun tocca(id: String) {
        val ora = System.currentTimeMillis()
        _note.update { lista ->
            val n = lista.find { it.id == id } ?: return@update lista
            listOf(n.copy(modificata = ora)) + lista.filter { it.id != id }
        }
        salvaIndiceDebounced()
    }

    /** Cancella le note per sempre (anche dal cestino). Per mandarle nel cestino c'e' [nelCestino]. */
    fun elimina(ids: Set<String>) {
        // Le note collegate (appunti di un libro, libro degli appunti) restano, ma senza il collegamento col libro che non c'e' piu'.
        fun scollega(n: NotaInfo) = n.copy(
            libroId = n.libroId?.takeIf { it !in ids },
            appuntiId = n.appuntiId?.takeIf { it !in ids },
        )
        _note.update { l -> l.filter { it.id !in ids }.map(::scollega) }
        _cestino.update { l -> l.filter { it.id !in ids }.map(::scollega) }
        salvaIndiceDebounced()
        ids.forEach { cartellaNota(it).deleteRecursively() }
    }

    /** Toglie le note dalla libreria senza cancellarle: si recuperano con [ripristina] per [Cestino.GIORNI] giorni. */
    fun nelCestino(ids: Set<String>, ora: Long = System.currentTimeMillis()) {
        // Gli appunti collegati a un libro non si eliminano dalla libreria: si gestiscono dal libro.
        val tolte = _note.value.filter { it.id in ids && !it.copertina && it.libroId == null }
        if (tolte.isEmpty()) return
        val idTolte = tolte.mapTo(HashSet()) { it.id }
        _note.update { l -> l.filter { it.id !in idTolte } }
        _cestino.update { l -> tolte.map { it.copy(eliminata = ora) } + l }
        salvaIndiceDebounced()
    }

    /** Rimette le note nella libreria. Se il loro notebook nel frattempo non c'e' piu', tornano sciolte. */
    fun ripristina(ids: Set<String>) {
        val rimesse = _cestino.value.filter { it.id in ids }
        if (rimesse.isEmpty()) return
        val cartelle = _cartelle.value.mapTo(HashSet()) { it.id }
        val tornate = rimesse.map { n ->
            val cartellaEsiste = n.cartellaId?.let { it in cartelle } == true
            if (n.copertina && !cartellaEsiste) {
                // La copertina di un notebook eliminato non ha piu' un posto dove stare:
                // torna come nota normale, cosi' il disegno resta visibile e modificabile.
                n.copy(eliminata = 0L, copertina = false, cartellaId = null)
            } else {
                n.copy(eliminata = 0L, cartellaId = n.cartellaId?.takeIf { it in cartelle })
            }
        }
        val idRimesse = rimesse.mapTo(HashSet()) { it.id }
        _cestino.update { l -> l.filter { it.id !in idRimesse } }
        _note.update { l -> (l + tornate).sortedByDescending { it.modificata } }
        salvaIndiceDebounced()
    }

    fun svuotaCestino() = elimina(_cestino.value.mapTo(HashSet()) { it.id })

    /** Cancella per sempre le note nel cestino da piu' di [Cestino.GIORNI] giorni. */
    fun svuotaScaduti(ora: Long = System.currentTimeMillis()) {
        val scadute = _cestino.value.filter { Cestino.scaduta(it.eliminata, ora) }.mapTo(HashSet()) { it.id }
        if (scadute.isNotEmpty()) elimina(scadute)
    }

    fun nuovaCartella(nome: String, colore: Int, sfondo: Sfondo? = null): Cartella {
        val c = Cartella(nuovoId(), nome, colore, sfondo)
        _cartelle.update { it + c }
        salvaIndiceDebounced()
        return c
    }

    /** Scegli se il notebook mostra la copertina disegnata a mano o quella generata. */
    fun usaCopertinaDisegnata(id: String, si: Boolean) {
        _cartelle.update { l -> l.map { if (it.id == id) it.copy(copertinaDisegnata = si) else it } }
        salvaIndiceDebounced()
    }

    fun rinominaCartella(id: String, nome: String) {
        _cartelle.update { l -> l.map { if (it.id == id) it.copy(nome = nome) else it } }
        salvaIndiceDebounced()
    }

    /** La copertina del notebook [cartellaId], se c'e'. */
    fun copertinaDi(cartellaId: String): NotaInfo? = _note.value.find { it.copertina && it.cartellaId == cartellaId }

    /** Porta il notebook in cima all'elenco (l'ordine delle cartelle e' quello dell'indice). */
    fun cartellaInAlto(id: String) {
        _cartelle.update { l -> l.find { it.id == id }?.let { c -> listOf(c) + l.filter { it.id != id } } ?: l }
        salvaIndiceDebounced()
    }

    fun eliminaCartella(id: String) {
        // La copertina ha senso solo dentro il suo notebook: si sposta nel cestino, da dove si puo' recuperare.
        val nomeCartella = _cartelle.value.find { it.id == id }?.nome
        val copertine = _note.value.filter { it.copertina && it.cartellaId == id }
        if (copertine.isNotEmpty()) {
            val idCopertine = copertine.mapTo(HashSet()) { it.id }
            val ora = System.currentTimeMillis()
            _note.update { l -> l.filter { it.id !in idCopertine } }
            _cestino.update { l ->
                copertine.map { c ->
                    c.copy(
                        titolo = if (c.titolo == "Copertina" && !nomeCartella.isNullOrBlank()) "Copertina di $nomeCartella" else c.titolo,
                        eliminata = ora,
                        cartellaId = null,
                    )
                } + l
            }
        }
        _cartelle.update { l -> l.filter { it.id != id } }
        _note.update { l -> l.map { if (it.cartellaId == id) it.copy(cartellaId = null) else it } }
        _cestino.update { l -> l.map { if (it.cartellaId == id) it.copy(cartellaId = null) else it } }
        salvaIndiceDebounced()
    }

    /** Ricarica tutto da disco (dopo un ripristino del backup). */
    @Synchronized
    fun ricarica() {
        caricato = false
        _note.value = emptyList()
        _cartelle.value = emptyList()
        _cestino.value = emptyList()
        caricaIndice()
    }

    /**
     * Il ripristino di un backup sostituisce l'archivio con due rename (vedi BackupLocale). Se l'app muore
     * proprio tra i due, "tratto" manca ma "tratto.nuovo" e' completo: lo si rimette al suo posto.
     */
    private fun recuperaScambioInterrotto() {
        if (radice.exists()) return
        val nuova = File(radice.path + ".nuovo")
        if (nuova.isDirectory) nuova.renameTo(radice)
    }

    private fun aggiorna(id: String, f: (NotaInfo) -> NotaInfo) {
        _note.update { l -> l.map { if (it.id == id) f(it) else it } }
        salvaIndiceDebounced()
    }

    /** Salva l'indice su disco sincronamente (non con debounce). */
    @Synchronized
    private fun salvaIndice() {
        // Copia di sicurezza dell'indice precedente: se il nuovo si rovina, si riparte da quella.
        if (fileIndice.exists()) runCatching { fileIndice.copyTo(File(fileIndice.path + ".bak"), overwrite = true) }
        scriviAtomico(fileIndice, scriviIndice(_note.value + _cestino.value, _cartelle.value).toByteArray())
    }

    /** Forza il salvataggio immediato dell'indice (es. prima di backup). */
    fun salvaIndiceOra() {
        salvataggioJob?.cancel()
        salvaIndice()
    }

    companion object {
        /** Suffisso dei file degli oggetti, accanto al .tp della pagina. */
        const val OGGETTI = ".oggetti.json"

        /** Id ammessi nei nomi dei file: lettere, cifre, - e _ (niente / ne' punti, quindi niente percorsi). */
        private val ID_SICURO = Regex("[A-Za-z0-9_-]{1,64}")

        fun idSicuro(id: String): Boolean = ID_SICURO.matches(id)

        fun nuovoId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

        fun scriviIndice(note: List<NotaInfo>, cartelle: List<Cartella>): String {
            val sw = StringWriter()
            JsonWriter(sw).use { w ->
                w.beginObject()
                w.name("versione").value(1)
                w.name("cartelle").beginArray()
                for (c in cartelle) {
                    w.beginObject().name("id").value(c.id).name("nome").value(c.nome).name("colore").value(c.colore.toLong())
                        .also { w -> if (c.sfondo != null) w.name("sfondo").value(c.sfondo.name) }
                        .also { w -> if (c.copertinaDisegnata) w.name("disegnata").value(true) }.endObject()
                }
                w.endArray()
                w.name("note").beginArray()
                for (n in note) {
                    w.beginObject()
                    w.name("id").value(n.id)
                    w.name("titolo").value(n.titolo)
                    if (n.cartellaId != null) w.name("cartella").value(n.cartellaId)
                    w.name("creata").value(n.creata)
                    w.name("modificata").value(n.modificata)
                    w.name("preferita").value(n.preferita)
                    w.name("pagine").value(n.pagine.toLong())
                    w.name("sfondo").value(n.sfondo.name)
                    w.name("pdf").value(n.conPdf)
                    if (n.copertina) w.name("copertina").value(true)
                    if (n.eliminata > 0) w.name("eliminata").value(n.eliminata)
                    n.libroId?.let { w.name("libro").value(it) }
                    n.appuntiId?.let { w.name("appunti").value(it) }
                    if (n.inLibri) w.name("inLibri").value(true)
                    w.endObject()
                }
                w.endArray()
                w.endObject()
            }
            return sw.toString()
        }

        fun leggiIndice(testo: String): Pair<List<NotaInfo>, List<Cartella>> {
            val note = ArrayList<NotaInfo>()
            val cartelle = ArrayList<Cartella>()
            JsonReader(StringReader(testo)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "cartelle" -> {
                            r.beginArray()
                            while (r.hasNext()) {
                                var id = ""; var nome = ""; var colore = 0; var sfondo: Sfondo? = null; var disegnata = false
                                r.beginObject()
                                while (r.hasNext()) when (r.nextName()) {
                                    "id" -> id = r.nextString()
                                    "nome" -> nome = r.nextString()
                                    "colore" -> colore = r.nextLong().toInt()
                                    "sfondo" -> sfondo = runCatching { Sfondo.valueOf(r.nextString()) }.getOrNull()
                                    "disegnata" -> disegnata = r.nextBoolean()
                                    else -> r.skipValue()
                                }
                                r.endObject()
                                cartelle += Cartella(id, nome, colore, sfondo, disegnata)
                            }
                            r.endArray()
                        }
                        "note" -> {
                            r.beginArray()
                            while (r.hasNext()) note += leggiNotaInfo(r)
                            r.endArray()
                        }
                        else -> r.skipValue()
                    }
                }
                r.endObject()
            }
            return note to cartelle
        }

        private fun leggiNotaInfo(r: JsonReader): NotaInfo {
            var id = ""; var titolo = ""; var cartella: String? = null
            var creata = 0L; var modificata = 0L; var preferita = false; var pagine = 1
            var sfondo = Sfondo.BIANCO; var pdf = false; var copertina = false; var eliminata = 0L
            var libro: String? = null; var appunti: String? = null; var inLibri = false
            r.beginObject()
            while (r.hasNext()) when (r.nextName()) {
                "id" -> id = r.nextString()
                "titolo" -> titolo = r.nextString()
                "cartella" -> if (r.peek() == JsonToken.NULL) r.nextNull() else cartella = r.nextString()
                "creata" -> creata = r.nextLong()
                "modificata" -> modificata = r.nextLong()
                "preferita" -> preferita = r.nextBoolean()
                "pagine" -> pagine = r.nextInt()
                "sfondo" -> sfondo = runCatching { Sfondo.valueOf(r.nextString()) }.getOrDefault(Sfondo.BIANCO)
                "pdf" -> pdf = r.nextBoolean()
                "copertina" -> copertina = r.nextBoolean()
                "eliminata" -> eliminata = r.nextLong()
                "libro" -> libro = r.nextString()
                "appunti" -> appunti = r.nextString()
                "inLibri" -> inLibri = r.nextBoolean()
                else -> r.skipValue()
            }
            r.endObject()
            return NotaInfo(id, titolo, cartella, creata, modificata, preferita, pagine, sfondo, pdf, copertina, eliminata, libro, appunti, inLibri)
        }

        fun scriviPagine(pagine: List<Pagina>): String {
            val sw = StringWriter()
            JsonWriter(sw).use { w ->
                w.beginObject().name("versione").value(1).name("pagine").beginArray()
                for (p in pagine) {
                    w.beginObject()
                    w.name("id").value(p.id)
                    w.name("sfondo").value(p.sfondo.name)
                    if (p.pdfPagina >= 0) w.name("pdf").value(p.pdfPagina.toLong())
                    w.name("w").value(p.larghezza.toDouble())
                    w.name("h").value(p.altezza.toDouble())
                    if (p.colore != 0) w.name("colore").value(p.colore.toLong())
                    w.endObject()
                }
                w.endArray().endObject()
            }
            return sw.toString()
        }

        /** Le pagine con un id non sicuro (un backup manomesso) vengono scartate: il loro id non deve mai finire in un percorso. */
        fun leggiPagine(testo: String): List<Pagina> {
            val out = ArrayList<Pagina>()
            JsonReader(StringReader(testo)).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    if (r.nextName() != "pagine") { r.skipValue(); continue }
                    r.beginArray()
                    while (r.hasNext()) {
                        var id = ""; var sfondo = Sfondo.BIANCO; var pdf = -1
                        var w = Foglio.LARGHEZZA; var h = Foglio.ALTEZZA; var colore = 0
                        r.beginObject()
                        while (r.hasNext()) when (r.nextName()) {
                            "id" -> id = r.nextString()
                            "sfondo" -> sfondo = runCatching { Sfondo.valueOf(r.nextString()) }.getOrDefault(Sfondo.BIANCO)
                            "pdf" -> pdf = r.nextInt()
                            "w" -> w = r.nextDouble().toFloat()
                            "h" -> h = r.nextDouble().toFloat()
                            "colore" -> colore = r.nextLong().toInt()
                            else -> r.skipValue()
                        }
                        r.endObject()
                        if (idSicuro(id)) out += Pagina(id, sfondo, pdf, w, h, colore)
                    }
                    r.endArray()
                }
                r.endObject()
            }
            return out
        }
    }
}
