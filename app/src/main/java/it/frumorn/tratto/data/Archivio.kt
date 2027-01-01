package it.frumorn.tratto.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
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
    /** Conservato per compatibilità: l'indice viene scritto subito a ogni modifica. */
    @Suppress("UNUSED_PARAMETER") scope: CoroutineScope? = null,
) {
    /**
     * Scrive subito l'indice su disco. Prima c'era un ritardo di due secondi con un job in background:
     * se il processo moriva nel frattempo (o il ripristino scambiava l'archivio) si potevano perdere
     * note nuove, rinomine o spostamenti. L'indice è piccolo e le scritture avvengono gia' fuori dal
     * thread principale; la scrittura atomica lo rende sicuro anche in caso di interruzione.
     */
    @Synchronized
    private fun salvaIndiceDebounced() {
        salvaIndice()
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

    @Synchronized
    fun caricaIndice() {
        if (caricato) return
        caricato = true
        recuperaScambioInterrotto()
        val copia = File(fileIndice.path + ".bak")
        if (!fileIndice.exists() && !copia.exists()) return
        val (noteLette, cartelleLette) = leggiIndiceSicuro()
        // Un indice manomesso non deve mai far finire un id (o un percorso) dentro i nomi dei file.
        val cartelle = cartelleLette.filter { idSicuro(it.id) }.distinctBy { it.id }
        val note = noteLette.filter { idSicuro(it.id) }.distinctBy { it.id }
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
            if (f.length() > MAX_INDICE_BYTE) {
                android.util.Log.e("Archivio", "Indice troppo grande: ${f.name}")
                if (f == fileIndice) fileIndice.renameTo(File(fileIndice.path + ".corrotto"))
                continue
            }
            try {
                return leggiIndice(f.readText())
            } catch (e: Exception) {
                android.util.Log.e("Archivio", "Indice illeggibile: ${f.name}", e)
                if (f == fileIndice) fileIndice.renameTo(File(fileIndice.path + ".corrotto"))
            }
        }
        val note = cartellaNote.listFiles()?.filter { it.isDirectory && idSicuro(it.name) && File(it, "nota.json").exists() }?.mapNotNull { d ->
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

    fun cartellaNota(id: String): File {
        require(idSicuro(id)) { "Id nota non valido" }
        return File(cartellaNote, id)
    }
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
    fun fileImmagine(notaId: String, file: String): File {
        require(FormatoOggetti.fileValido(file)) { "Percorso immagine non valido: $file" }
        return File(cartellaNota(notaId), file)
    }

    @Synchronized
    fun nuovaNota(sfondo: Sfondo, cartellaId: String?, titolo: String = "", copertina: Boolean = false, lavagna: Boolean = false): NotaInfo {
        val ora = System.currentTimeMillis()
        val info = NotaInfo(
            id = nuovoId(), titolo = titolo, cartellaId = cartellaId, creata = ora, modificata = ora,
            preferita = false, pagine = 1, sfondo = sfondo, conPdf = false, copertina = copertina, lavagna = lavagna,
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
    @Synchronized
    fun aggiungiNota(info: NotaInfo) {
        require(idSicuro(info.id)) { "Id nota non valido" }
        _note.update { l -> listOf(info) + l.filter { it.id != info.id } }
        salvaIndiceDebounced()
    }

    /** Crea una nota a partire da un PDF: una pagina di Tratto per ogni pagina del PDF. */
    @Synchronized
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
     * Crea la Nota di un tentativo di verifica. E' una normale Nota di Virgola (pagine, tratti, oggetti)
     * nascosta dalla libreria perche' legata a [verificaId] e [tentativoId].
     * Se la versione bianca e' un PDF, il file si collega (hard link o copia) senza modificarlo.
     * Se e' un'immagine, l'immagine sta sulla pagina come oggetto sotto i tratti.
     * Va chiamato fuori dal thread principale.
     */
    @Synchronized
    fun notaTentativo(
        titolo: String,
        verificaId: String,
        tentativoId: String,
        pagine: List<Pair<Float, Float>>,
        pdf: File? = null,
        immagine: File? = null,
        estensioneImmagine: String = "png",
        id: String = nuovoId(),
    ): NotaInfo {
        require(idSicuro(id)) { "Id nota non valido" }
        require(verificaId.isNotEmpty() && tentativoId.isNotEmpty()) { "Tentativo non valido" }
        require(pdf != null || immagine != null) { "Documento di partenza mancante" }
        val ora = System.currentTimeMillis()
        val elenco: List<Pagina>
        var conPdf = false
        if (pdf != null) {
            val dest = filePdf(id).also { it.parentFile?.mkdirs() }
            collegaOcopia(pdf, dest)
            elenco = pagine.mapIndexed { i, (w, h) ->
                Pagina(
                    nuovoId(), Sfondo.BIANCO, pdfPagina = i,
                    larghezza = Foglio.LARGHEZZA,
                    altezza = Foglio.LARGHEZZA * (if (w > 0f && h > 0f && (h / w).isFinite()) h / w else 1.414f),
                )
            }
            conPdf = true
        } else {
            val sorgente = immagine!!
            val ext = estensioneImmagine.lowercase().takeIf { it in setOf("webp", "png", "jpg") } ?: "png"
            val relativo = "immagini/${nuovoId()}.$ext"
            val dest = File(cartellaNota(id), relativo).also { it.parentFile?.mkdirs() }
            collegaOcopia(sorgente, dest)
            val prima = pagine.firstOrNull()
            val w = Foglio.LARGHEZZA
            val h = Foglio.LARGHEZZA * (if (prima != null && prima.first > 0f && prima.second > 0f && (prima.second / prima.first).isFinite()) prima.second / prima.first else 1.414f)
            elenco = listOf(Pagina(nuovoId(), Sfondo.BIANCO, larghezza = w, altezza = h))
            // L'immagine sta sotto i tratti, a tutta pagina.
            salvaOggetti(id, elenco.first().id, listOf(Immagine(nuovoId(), relativo, 0f, 0f, w, h)))
        }
        salvaPagine(id, elenco)
        val info = NotaInfo(
            id = id, titolo = titolo.ifBlank { "Verifica" }, cartellaId = null,
            creata = ora, modificata = ora, preferita = false, pagine = elenco.size,
            sfondo = Sfondo.BIANCO, conPdf = conPdf,
            verificaId = verificaId, tentativoId = tentativoId,
        )
        _note.update { listOf(info) + it.filter { n -> n.id != id } }
        salvaIndice()
        return info
    }

    /** Collega [orig] a [dest] senza duplicare i byte se il filesystem lo permette; altrimenti copia. */
    private fun collegaOcopia(orig: File, dest: File) {
        dest.parentFile?.mkdirs()
        if (dest.exists()) dest.delete()
        val collegato = runCatching { java.nio.file.Files.createLink(dest.toPath(), orig.toPath()) }.isSuccess
        if (!collegato) {
            orig.inputStream().use { i -> scriviAtomico(dest, i.readBytes()) }
        }
    }

    /** Elimina tutte le Note dei tentativi di una verifica (e le loro cartelle). */
    @Synchronized
    fun eliminaNoteVerifica(verificaId: String) {
        val ids = (_note.value + _cestino.value).filter { it.verificaId == verificaId }.mapTo(HashSet()) { it.id }
        if (ids.isNotEmpty()) elimina(ids)
    }

    /** Note dei tentativi di una verifica, nell'ordine in cui sono state create. */
    @Synchronized
    fun noteVerifica(verificaId: String): List<NotaInfo> =
        (_note.value + _cestino.value).filter { it.verificaId == verificaId }

    /**
     * Gli appunti di un libro (una nota da PDF): se non ci sono ancora si creano, con una pagina a righe per ogni
     * pagina del libro e della stessa altezza. I due collegamenti (libro -> appunti e appunti -> libro) stanno nell'indice.
     */
    @Synchronized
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

    @Synchronized
    fun pagine(notaId: String): List<Pagina> {
        if (!idSicuro(notaId)) return emptyList()
        val f = File(cartellaNota(notaId), "nota.json")
        if (!f.exists() || f.length() > MAX_NOTA_BYTE) return emptyList()
        return leggiPagine(f.readText())
    }

    @Synchronized
    fun salvaPagine(notaId: String, pagine: List<Pagina>) {
        scriviAtomico(File(cartellaNota(notaId), "nota.json"), scriviPagine(pagine).toByteArray())
        // Ordine e composizione della nota possono essere cambiati: nessuna miniatura precedente e' affidabile.
        File(cartellaNota(notaId), "miniature").deleteRecursively()
        fileAnteprima(notaId).delete()
        aggiorna(notaId) { it.copy(pagine = pagine.size) }
    }

    /** I segnalibri della lavagna (vuoto se non ce ne sono o se il file manca). */
    @Synchronized
    fun segnalibri(notaId: String): List<Segnalibro> {
        if (!idSicuro(notaId)) return emptyList()
        val f = File(cartellaNota(notaId), SEGNALIBRI)
        if (!f.exists() || f.length() > MAX_SEGNALIBRI_BYTE) return emptyList()
        return runCatching { leggiSegnalibri(f.readText()) }.getOrDefault(emptyList())
    }

    /** Salva i segnalibri della lavagna: i cambi sono rari, quindi si scrive subito. */
    @Synchronized
    fun salvaSegnalibri(notaId: String, segnalibri: List<Segnalibro>) {
        if (!idSicuro(notaId)) return
        scriviAtomico(File(cartellaNota(notaId), SEGNALIBRI), scriviSegnalibri(segnalibri).toByteArray())
    }

    @Synchronized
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

    @Synchronized
    fun salvaTratti(notaId: String, paginaId: String, tratti: List<Tratto>) {
        FormatoPagina.scrivi(filePagina(notaId, paginaId), tratti)
        invalidaMiniaturaPagina(notaId, paginaId)
        tocca(notaId)
    }

    @Synchronized
    fun eliminaPagina(notaId: String, paginaId: String) {
        filePagina(notaId, paginaId).delete()
        fileOggetti(notaId, paginaId).delete()
        invalidaMiniaturaPagina(notaId, paginaId)
    }

    /** Cancella i file delle pagine che non fanno piu' parte della nota. */
    @Synchronized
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
     * la pagina ha solo tratti. Un file illeggibile (JSON rovinato o errore di lettura) si mette da
     * parte come per i tratti e la pagina vale come vuota, per non bloccare l'apertura della nota.
     */
    @Synchronized
    fun oggetti(notaId: String, paginaId: String): MutableList<Oggetto> =
        oggettiOParti(notaId, paginaId) ?: mutableListOf()

    /** Gli oggetti della pagina, o null se il file esiste ma non si legge (in quel caso viene messo da parte). */
    private fun oggettiOParti(notaId: String, paginaId: String): MutableList<Oggetto>? {
        val f = fileOggetti(notaId, paginaId)
        if (!f.exists()) return mutableListOf()
        return try {
            FormatoOggetti.leggi(f.readText())
        } catch (e: Exception) {
            android.util.Log.w("Archivio", "Oggetti della pagina $paginaId illeggibili", e)
            val corrotto = File(f.path + ".corrotto")
            if (!f.renameTo(corrotto)) {
                corrotto.delete()
                f.renameTo(corrotto)
            }
            null
        }
    }

    /** Salva gli oggetti di una pagina; senza oggetti il file si toglie, cosi' la pagina resta come prima. */
    @Synchronized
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
    @Synchronized
    fun salvaImmagine(notaId: String, estensione: String = "webp", scrivi: (java.io.OutputStream) -> Unit): String {
        val ext = estensione.lowercase().takeIf { it in setOf("webp", "png", "jpg") } ?: "webp"
        val relativo = "immagini/${nuovoId()}.$ext"
        val f = File(cartellaNota(notaId), relativo)
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, f.name + ".tmp")
        try {
            tmp.outputStream().use { out ->
                scrivi(out)
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(f)) throw IOException("Impossibile salvare l'immagine")
        } finally {
            tmp.delete()
        }
        return relativo
    }

    /**
     * Cancella le immagini che nessuna pagina usa piu'. Si chiama alla chiusura della nota: finche' e'
     * aperta, "annulla" puo' riportare in vita un'immagine tolta.
     */
    @Synchronized
    fun immaginiOrfane(notaId: String) {
        val presenti = File(cartellaNota(notaId), "immagini").listFiles() ?: return
        val usate = HashSet<String>()
        File(cartellaNota(notaId), "pagine").listFiles()?.forEach { f ->
            if (f.name.endsWith(OGGETTI)) {
                // Se il file degli oggetti e' illeggibile non si sa quali immagini usa: si tengono tutte.
                val oggetti = oggettiOParti(notaId, f.name.removeSuffix(OGGETTI)) ?: return
                oggetti.forEach { o -> if (o is Immagine) usate += o.file }
            }
        }
        for (f in presenti) if ("immagini/${f.name}" !in usate) f.delete()
    }

    /**
     * Il testo di tutte le caselle di testo della nota, pagina per pagina e nell'ordine in cui sono
     * disegnate, separate da una riga vuota. Serve a chi indicizza o copia altrove il contenuto delle note.
     */
    @Synchronized
    fun testoNota(notaId: String): String =
        pagine(notaId).flatMap { p -> oggetti(notaId, p.id).filterIsInstance<Testo>() }
            .map { it.contenuto.testoSemplice.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    /** Testo cercabile della nota (scrittura a mano trascritta + caselle di testo): prima riga = chi l'ha prodotto, il resto il testo. */
    @Synchronized
    fun leggiRicerca(id: String): Pair<String, String>? {
        val f = File(cartellaNota(id), "ricerca.txt")
        if (!f.exists()) return null
        val righe = f.readText()
        val a = righe.indexOf('\n')
        return if (a < 0) null else righe.substring(0, a) to righe.substring(a + 1)
    }

    @Synchronized
    fun salvaRicerca(id: String, stamp: String, testo: String) {
        if (!cartellaNota(id).isDirectory) return
        scriviAtomico(File(cartellaNota(id), "ricerca.txt"), (stamp + "\n" + testo).toByteArray())
    }

    @Synchronized
    fun rinomina(id: String, titolo: String) = aggiorna(id) { it.copy(titolo = titolo) }
    @Synchronized
    fun preferita(id: String, si: Boolean) = aggiorna(id) { it.copy(preferita = si) }
    @Synchronized
    fun inLibri(id: String, si: Boolean) = aggiorna(id) { it.copy(inLibri = si) }

    /** Sposta una nota in un notebook. Gli appunti collegati a un libro restano nel loro libro. */
    @Synchronized
    fun sposta(id: String, cartellaId: String?) {
        if (_note.value.firstOrNull { it.id == id }?.libroId != null) return
        aggiorna(id) { it.copy(cartellaId = cartellaId) }
    }

    /** Segna la nota come modificata e la porta in cima alla libreria. */
    @Synchronized
    fun tocca(id: String) {
        val ora = System.currentTimeMillis()
        _note.update { lista ->
            val n = lista.find { it.id == id } ?: return@update lista
            listOf(n.copy(modificata = ora)) + lista.filter { it.id != id }
        }
        salvaIndiceDebounced()
    }

    /** Cancella le note per sempre (anche dal cestino). Per mandarle nel cestino c'e' [nelCestino]. */
    @Synchronized
    fun elimina(ids: Set<String>) {
        val validi = ids.filter { idSicuro(it) }.toSet()
        if (validi.isEmpty()) return
        // Le note collegate (appunti di un libro, libro degli appunti) restano, ma senza il collegamento col libro che non c'e' piu'.
        fun scollega(n: NotaInfo) = n.copy(
            libroId = n.libroId?.takeIf { it !in validi },
            appuntiId = n.appuntiId?.takeIf { it !in validi },
        )
        _note.update { l -> l.filter { it.id !in validi }.map(::scollega) }
        _cestino.update { l -> l.filter { it.id !in validi }.map(::scollega) }
        salvaIndiceDebounced()
        validi.forEach { cartellaNota(it).deleteRecursively() }
    }

    /** Toglie le note dalla libreria senza cancellarle: si recuperano con [ripristina] per [Cestino.GIORNI] giorni. */
    @Synchronized
    fun nelCestino(ids: Set<String>, ora: Long = System.currentTimeMillis()) {
        // Gli appunti collegati a un libro non si eliminano dalla libreria: si gestiscono dal libro.
        val tolte = _note.value.filter { it.id in ids && !it.copertina && it.libroId == null && it.verificaId == null }
        if (tolte.isEmpty()) return
        val idTolte = tolte.mapTo(HashSet()) { it.id }
        _note.update { l -> l.filter { it.id !in idTolte } }
        _cestino.update { l -> tolte.map { it.copy(eliminata = ora) } + l }
        salvaIndiceDebounced()
    }

    /** Rimette le note nella libreria. Se il loro notebook nel frattempo non c'e' piu', tornano sciolte. */
    @Synchronized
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

    @Synchronized
    fun svuotaCestino() = elimina(_cestino.value.mapTo(HashSet()) { it.id })

    /** Cancella per sempre le note nel cestino da piu' di [Cestino.GIORNI] giorni. */
    @Synchronized
    fun svuotaScaduti(ora: Long = System.currentTimeMillis()) {
        val scadute = _cestino.value.filter { Cestino.scaduta(it.eliminata, ora) }.mapTo(HashSet()) { it.id }
        if (scadute.isNotEmpty()) elimina(scadute)
    }

    @Synchronized
    fun nuovaCartella(nome: String, colore: Int, sfondo: Sfondo? = null): Cartella {
        val c = Cartella(nuovoId(), nome, colore, sfondo)
        _cartelle.update { it + c }
        salvaIndiceDebounced()
        return c
    }

    /** Scegli se il notebook mostra la copertina disegnata a mano o quella generata. */
    @Synchronized
    fun usaCopertinaDisegnata(id: String, si: Boolean) {
        _cartelle.update { l -> l.map { if (it.id == id) it.copy(copertinaDisegnata = si) else it } }
        salvaIndiceDebounced()
    }

    @Synchronized
    fun rinominaCartella(id: String, nome: String) {
        _cartelle.update { l -> l.map { if (it.id == id) it.copy(nome = nome) else it } }
        salvaIndiceDebounced()
    }

    /** La copertina del notebook [cartellaId], se c'e'. */
    fun copertinaDi(cartellaId: String): NotaInfo? = _note.value.find { it.copertina && it.cartellaId == cartellaId }

    /** Porta il notebook in cima all'elenco (l'ordine delle cartelle e' quello dell'indice). */
    @Synchronized
    fun cartellaInAlto(id: String) {
        _cartelle.update { l -> l.find { it.id == id }?.let { c -> listOf(c) + l.filter { it.id != id } } ?: l }
        salvaIndiceDebounced()
    }

    @Synchronized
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
        val note = (_note.value + _cestino.value).filter { idSicuro(it.id) }
        val cartelle = _cartelle.value.filter { idSicuro(it.id) }
        scriviAtomico(fileIndice, scriviIndice(note, cartelle).toByteArray())
    }

    /** Salva l'indice adesso (l'indice viene comunque scritto a ogni modifica). */
    @Synchronized
    fun salvaIndiceOra() {
        salvaIndice()
    }

    companion object {
        /** Suffisso dei file degli oggetti, accanto al .tp della pagina. */
        const val OGGETTI = ".oggetti.json"

        /** File dei segnalibri della lavagna, accanto a nota.json. */
        const val SEGNALIBRI = "segnalibri.json"

        /** Id ammessi nei nomi dei file: lettere, cifre, - e _ (niente / ne' punti, quindi niente percorsi). */
        private val ID_SICURO = Regex("[A-Za-z0-9_-]{1,64}")

        /** Tetti di lettura per i JSON dell'archivio: un file rovinato o enorme non deve esaurire la memoria. */
        private const val MAX_INDICE_BYTE = 32L shl 20
        private const val MAX_NOTA_BYTE = 8L shl 20
        private const val MAX_SEGNALIBRI_BYTE = 1L shl 20

        fun idSicuro(id: String): Boolean = ID_SICURO.matches(id)

        fun nuovoId(): String = UUID.randomUUID().toString().replace("-", "").take(16)

        // L'indice e le pagine si scrivono con org.json (gia' usato da FormatoOggetti): funziona uguale su
        // Android e nei test JVM, cosi' la serializzazione dell'archivio si puo' provare davvero.

        fun scriviIndice(note: List<NotaInfo>, cartelle: List<Cartella>): String {
            val aCartelle = JSONArray()
            for (c in cartelle) {
                val o = JSONObject()
                o.put("id", c.id)
                o.put("nome", c.nome)
                o.put("colore", c.colore.toLong())
                c.sfondo?.let { o.put("sfondo", it.name) }
                if (c.copertinaDisegnata) o.put("disegnata", true)
                aCartelle.put(o)
            }
            val aNote = JSONArray()
            for (n in note) {
                val o = JSONObject()
                o.put("id", n.id)
                o.put("titolo", n.titolo)
                n.cartellaId?.let { o.put("cartella", it) }
                o.put("creata", n.creata)
                o.put("modificata", n.modificata)
                o.put("preferita", n.preferita)
                o.put("pagine", n.pagine)
                o.put("sfondo", n.sfondo.name)
                o.put("pdf", n.conPdf)
                if (n.copertina) o.put("copertina", true)
                if (n.eliminata > 0) o.put("eliminata", n.eliminata)
                n.libroId?.let { o.put("libro", it) }
                n.appuntiId?.let { o.put("appunti", it) }
                if (n.inLibri) o.put("inLibri", true)
                if (n.lavagna) o.put("lavagna", true)
                n.verificaId?.let { o.put("verifica", it) }
                n.tentativoId?.let { o.put("tentativo", it) }
                aNote.put(o)
            }
            return JSONObject().put("versione", 1).put("cartelle", aCartelle).put("note", aNote).toString()
        }

        fun leggiIndice(testo: String): Pair<List<NotaInfo>, List<Cartella>> {
            val radice = JSONObject(testo)
            val note = ArrayList<NotaInfo>()
            val cartelle = ArrayList<Cartella>()
            val aCartelle = radice.optJSONArray("cartelle")
            if (aCartelle != null) for (i in 0 until aCartelle.length()) {
                val o = aCartelle.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val nome = o.optString("nome")
                val colore = o.optLong("colore", 0L).toInt()
                val sfondo = testoDi(o, "sfondo")?.let { s -> runCatching { Sfondo.valueOf(s) }.getOrNull() }
                val disegnata = o.optBoolean("disegnata", false)
                cartelle += Cartella(id, nome, colore, sfondo, disegnata)
            }
            val aNote = radice.optJSONArray("note")
            if (aNote != null) for (i in 0 until aNote.length()) {
                val o = aNote.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val titolo = o.optString("titolo")
                val cartella = testoDi(o, "cartella")
                val creata = o.optLong("creata", 0L)
                val modificata = o.optLong("modificata", 0L)
                val preferita = o.optBoolean("preferita", false)
                val pagine = o.optInt("pagine", 1)
                val sfondo = testoDi(o, "sfondo")?.let { s -> runCatching { Sfondo.valueOf(s) }.getOrDefault(Sfondo.BIANCO) } ?: Sfondo.BIANCO
                val pdf = o.optBoolean("pdf", false)
                val copertina = o.optBoolean("copertina", false)
                val eliminata = o.optLong("eliminata", 0L)
                val libro = testoDi(o, "libro")
                val appunti = testoDi(o, "appunti")
                val inLibri = o.optBoolean("inLibri", false)
                val lavagna = o.optBoolean("lavagna", false)
                val verifica = testoDi(o, "verifica")?.takeIf { idSicuro(it) }
                val tentativo = testoDi(o, "tentativo")?.takeIf { idSicuro(it) }
                note += NotaInfo(id, titolo, cartella, creata, modificata, preferita, pagine, sfondo, pdf, copertina, eliminata, libro, appunti, inLibri, lavagna, verifica, tentativo)
            }
            return note to cartelle
        }

        /** Stringa o null: su Android optString restituisce "null" per i valori JSON null. */
        private fun testoDi(o: JSONObject, nome: String): String? =
            if (!o.has(nome) || o.isNull(nome)) null else o.optString(nome)

        fun scriviSegnalibri(segnalibri: List<Segnalibro>): String {
            val a = JSONArray()
            for (s in segnalibri) {
                a.put(JSONObject().put("id", s.id).put("nome", s.nome).put("x", s.x.toDouble()).put("y", s.y.toDouble()))
            }
            return JSONObject().put("versione", 1).put("segnalibri", a).toString()
        }

        /** Segnalibri leggibili: si scartano id non sicuri, nomi vuoti e punti non validi. */
        fun leggiSegnalibri(testo: String): List<Segnalibro> {
            val out = ArrayList<Segnalibro>()
            val a = JSONObject(testo).optJSONArray("segnalibri") ?: return out
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val nome = o.optString("nome").trim()
                val x = o.optDouble("x", Double.NaN).toFloat()
                val y = o.optDouble("y", Double.NaN).toFloat()
                if (!idSicuro(id) || nome.isEmpty() || !x.isFinite() || !y.isFinite()) continue
                out += Segnalibro(id, nome.take(80), x, y)
            }
            return out
        }

        fun scriviPagine(pagine: List<Pagina>): String {
            val a = JSONArray()
            for (p in pagine) {
                val o = JSONObject()
                o.put("id", p.id)
                o.put("sfondo", p.sfondo.name)
                if (p.pdfPagina >= 0) o.put("pdf", p.pdfPagina)
                o.put("w", p.larghezza.toDouble())
                o.put("h", p.altezza.toDouble())
                if (p.colore != 0) o.put("colore", p.colore.toLong())
                a.put(o)
            }
            return JSONObject().put("versione", 1).put("pagine", a).toString()
        }

        /** Le pagine con un id non sicuro (un backup manomesso) vengono scartate: il loro id non deve mai finire in un percorso. */
        fun leggiPagine(testo: String): List<Pagina> {
            val out = ArrayList<Pagina>()
            val a = JSONObject(testo).optJSONArray("pagine") ?: return out
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val sfondo = testoDi(o, "sfondo")?.let { s -> runCatching { Sfondo.valueOf(s) }.getOrDefault(Sfondo.BIANCO) } ?: Sfondo.BIANCO
                val pdf = o.optInt("pdf", -1)
                val w = o.optDouble("w", Foglio.LARGHEZZA.toDouble()).toFloat().takeIf { it.isFinite() && it > 0f } ?: Foglio.LARGHEZZA
                val h = o.optDouble("h", Foglio.ALTEZZA.toDouble()).toFloat().takeIf { it.isFinite() && it > 0f } ?: Foglio.ALTEZZA
                val colore = o.optLong("colore", 0L).toInt()
                if (idSicuro(id)) out += Pagina(id, sfondo, pdf, w, h, colore)
            }
            return out
        }
    }
}
