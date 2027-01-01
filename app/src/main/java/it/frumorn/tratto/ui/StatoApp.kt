package it.frumorn.tratto.ui

import android.content.Context
import android.util.Log
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Preferenze
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.editor.Anteprima
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.editor.VistaPaginaSalvata
import it.frumorn.tratto.ink.Pennelli
import it.frumorn.tratto.scrittura.Trascrittore
import it.frumorn.tratto.pdf.CopertinaPdf
import it.frumorn.tratto.pdf.PdfSfondo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.Job
import java.io.File
import java.util.concurrent.ConcurrentHashMap

sealed interface Schermata {
    data object Libreria : Schermata
    /** [origine] e' la chiave dell'elemento da cui parte l'animazione di apertura. */
    data class Editor(val id: String, val origine: String) : Schermata
    data object Impostazioni : Schermata
    /** Le lezioni con l'AI: solo nella versione completa (nella libera la schermata e' vuota). */
    data object Lezione : Schermata
    /** L'archivio delle verifiche: sezione della libreria come Lezioni e Impostazioni. */
    data object Verifiche : Schermata
    /** Dettaglio di una verifica. */
    data class VerificaDettaglio(val id: String) : Schermata
    /** Creazione ([id] null) o modifica di una verifica. */
    data class VerificaModifica(val id: String?) : Schermata
    /** Guida illustrata della sezione Verifiche. */
    data object VerificaGuida : Schermata
}

sealed interface Filtro {
    data object Tutte : Filtro
    data object Preferite : Filtro
    data object Libri : Filtro
    data object Cestino : Filtro
    data class InCartella(val id: String) : Filtro
}

/** Una esercitazione aperta nell'editor delle Note: verifica, tentativo e Nota del tentativo. */
data class ContestoVerifica(val verificaId: String, val tentativoId: String, val notaId: String)

/** [immagine] e' un data URL JPEG. */
class RichiestaLezione(val immagine: String)

data class RipresaLibro(val id: String, val pagina: Int, val vista: VistaPaginaSalvata?)

/** Stato di tutta l'app: schermata corrente, filtri della libreria e operazioni sulle note. */
class StatoApp(private val context: Context, val archivio: Archivio, val preferenze: Preferenze) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /**
     * Scope per i salvataggi di note e appunti: non si ferma con [chiudi], cosi' l'ultima
     * scrittura non viene cancellata se Android chiude l'activity prima che finisca.
     */
    val scopeSalvataggi = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Vero dopo un salvataggio non riuscito: la UI mostra un avviso con «Riprova». */
    var erroreSalvataggio by mutableStateOf(false)
        private set
    private var azioneRiprovaSalvataggio: (() -> Unit)? = null

    fun salvataggioFallito(riprova: () -> Unit) {
        azioneRiprovaSalvataggio = riprova
        erroreSalvataggio = true
    }

    fun salvataggioRiuscito() {
        erroreSalvataggio = false
        azioneRiprovaSalvataggio = null
    }

    /** «Riprova» dall'avviso: azzera l'avviso e rilancia l'ultimo salvataggio fallito. */
    fun riprovaSalvataggio() {
        val azione = azioneRiprovaSalvataggio
        erroreSalvataggio = false
        azione?.invoke()
    }

    private val azioniAllaChiusura = mutableListOf<() -> Unit>()

    /** Registra un'azione da eseguire quando l'activity finisce (es. chiudere una sessione condivisa tra sezioni). */
    fun registraAllaChiusura(azione: () -> Unit) {
        azioniAllaChiusura += azione
    }

    var schermata by mutableStateOf<Schermata>(Schermata.Libreria)
    /** Vero mentre e' aperto un quiz: la schermata del quiz sta a tutto schermo, senza l'intestazione della libreria. */
    var quizAperto by mutableStateOf(false)
    /** Un'immagine da far spiegare alla sezione Lezioni (arriva dalla selezione col lazo nell'editor). */
    var richiestaLezione by mutableStateOf<RichiestaLezione?>(null)
    /** L'id di una lezione da riaprire appena si entra nella sezione Lezioni (arriva dal menu di una nota nata da una lezione). */
    var lezioneDaAprire by mutableStateOf<String?>(null)
    /** Pagina del libro da mostrare in modalita' libro appena si apre la nota-libro (arriva da «Vai al libro» negli appunti). */
    var libroApriPagina by mutableStateOf<Int?>(null)
    var libroApriVista by mutableStateOf<VistaPaginaSalvata?>(null)
    /** Libro/pagina/vista da riprendere quando si torna dall'editor separato dei suoi appunti. */
    var libroDaRiprendere by mutableStateOf<RipresaLibro?>(null)
    var filtro by mutableStateOf<Filtro>(Filtro.Tutte)
    var ricerca by mutableStateOf("")
    /** Ricerca nella sezione Verifiche: separata dalla ricerca delle note. */
    var ricercaVerifiche by mutableStateOf("")
    /** Contesto dell'esercitazione aperta nell'editor, o null se si sta scrivendo una nota normale. */
    var verificaInCorso by mutableStateOf<ContestoVerifica?>(null)
    /** Vero quando l'utente prova a uscire dall'esercitazione: la UI mostra l'avviso. */
    var confermaUscitaVerifica by mutableStateOf(false)
    var indiceCaricato by mutableStateOf(false)
        private set
    /** Cresce quando cambia il testo cercabile di una nota: la libreria rifa' la ricerca. */
    var versioneTestiRicerca by mutableIntStateOf(0)
        private set

    /** Testo cercabile di ogni nota, in minuscolo: scrittura a mano trascritta e caselle di testo. */
    val testiRicerca = mutableStateMapOf<String, String>()
    /** Vero se l'ultima indicizzazione ha letto anche la scrittura a mano (modello OCR pronto). */
    var ocrPronto by mutableStateOf(false)
        private set
    private var indicizzando = false
    private var indicizzaDiNuovo = false
    private var primaIndicizzazione = true

    /**
     * Tiene aggiornato [testiRicerca] in sottofondo. La scrittura a mano si legge solo se il modello e' gia'
     * scaricato (non scarica niente da solo); le caselle di testo si indicizzano sempre. Rilegge solo le note
     * cambiate dall'ultima volta, e rifa' quelle indicizzate senza modello quando il modello arriva.
     */
    fun indicizza() {
        if (indicizzando) { indicizzaDiNuovo = true; return }
        indicizzando = true
        scope.launch {
            try {
                if (primaIndicizzazione) { primaIndicizzazione = false; delay(3000) }
                val ocr = withContext(Dispatchers.IO) {
                    val ocr = Trascrittore.DISPONIBILE && runCatching { Trascrittore.modelloPronto(context) }.getOrDefault(false)
                    for (n in archivio.note.value.toList()) {
                        val stamp = "${n.modificata}:${if (ocr) 1 else 0}"
                        val salvato = archivio.leggiRicerca(n.id)
                        if (salvato != null && salvato.first == stamp) {
                            if (testiRicerca[n.id] != salvato.second) {
                                testiRicerca[n.id] = salvato.second
                                versioneTestiRicerca++
                            }
                            continue
                        }
                        val parti = ArrayList<String>()
                        runCatching {
                            if (ocr) for (p in archivio.pagine(n.id)) {
                                val tratti = archivio.tratti(n.id, p.id)
                                if (tratti.isNotEmpty()) parti += Trascrittore.trascrivi(context, tratti)
                            }
                        }
                        parti += archivio.testoNota(n.id)
                        val testo = parti.joinToString("\n").lowercase().trim()
                        archivio.salvaRicerca(n.id, stamp, testo)
                        if (testiRicerca[n.id] != testo) {
                            testiRicerca[n.id] = testo
                            versioneTestiRicerca++
                        }
                    }
                    ocr
                }
                ocrPronto = ocr
            } finally {
                indicizzando = false
                if (indicizzaDiNuovo) {
                    indicizzaDiNuovo = false
                    indicizza()
                }
            }
        }
    }

    /** Tratti copiati con il lazo, incollabili in qualsiasi nota. */
    var appunti: List<Tratto> = emptyList()

    /**
     * Immagini e caselle di testo copiate con il lazo insieme ai tratti. Per le immagini c'e' anche il
     * file: incollando in un'altra nota lo si ricopia li'.
     */
    var appuntiOggetti: List<Pair<it.frumorn.tratto.data.Oggetto, File?>> = emptyList()

    /** Archivio delle verifiche, nella stessa cartella delle note (e quindi nello stesso backup). */
    val verifiche = it.frumorn.tratto.verifiche.ArchivioVerifiche(
        it.frumorn.tratto.verifiche.ArchivioVerifiche.cartella(archivio.radice),
    )

    init {
        Pennelli.sensibilita = preferenze.sensibilita
    }

    private var caricamentoIndice: Job? = null

    /** Un solo caricamento alla volta: MainActivity e la prima schermata possono chiederlo quasi insieme. */
    fun caricaIndice() {
        if (caricamentoIndice?.isActive == true) return
        caricamentoIndice = scope.launch {
            withContext(Dispatchers.IO) {
                archivio.caricaIndice()
                archivio.svuotaScaduti()
                verifiche.carica()
            }
            indiceCaricato = true
            rigeneraAnteprimeMancanti()
        }
    }

    /** Job iniziale: mette in coda tutte le note, non soltanto un campione delle prime dieci. */
    private var jobAnteprime: Job? = null
    private val anteprimeInCorso = ConcurrentHashMap.newKeySet<String>()
    /** Al massimo due anteprime insieme: ogni nota resta serializzata dal set [anteprimeInCorso]. */
    private val semaforoAnteprime = Semaphore(2)
    private val revisioniAnteprime = mutableStateMapOf<String, Int>()
    private val erroriAnteprima = mutableStateMapOf<String, String>()

    /** Versione della miniatura di una singola nota: le altre schede non devono ricaricarsi. */
    fun revisioneAnteprima(id: String): Int = revisioniAnteprime[id] ?: 0

    /** Messaggio dell'ultimo tentativo fallito, osservabile da Compose. */
    fun erroreAnteprima(id: String): String? = erroriAnteprima[id]

    /** Avvisa Compose soltanto dopo aver scritto e verificato il file. */
    fun segnalaAnteprimaAggiornata(id: String) {
        erroriAnteprima.remove(id)
        revisioniAnteprime[id] = (revisioneAnteprima(id) + 1)
    }

    /** Dopo un ripristino o un aggiornamento in blocco: ogni scheda ricarica la sua anteprima. */
    fun invalidaAnteprime() {
        for (n in archivio.note.value) revisioniAnteprime[n.id] = revisioneAnteprima(n.id) + 1
    }

    /** Un errore non lascia la scheda in caricamento per sempre: l'utente può riprovare. */
    fun riprovaAnteprima(nota: NotaInfo) {
        erroriAnteprima.remove(nota.id)
        richiediAnteprima(nota)
    }

    /**
     * Un solo produttore per nota. La generazione avviene su disco e viene verificata prima di
     * notificare la libreria. Per i PDF esiste anche una copertina di riserva indipendente dal
     * renderer asincrono usato dall'editor.
     */
    fun richiediAnteprima(nota: NotaInfo) {
        if (!anteprimeInCorso.add(nota.id)) return
        erroriAnteprima.remove(nota.id)
        scope.launch(Dispatchers.IO) {
            var pronta = false
            try {
                repeat(2) { tentativo ->
                    if (pronta) return@repeat
                    semaforoAnteprime.withPermit {
                        val file = archivio.fileAnteprima(nota.id)
                        if (Anteprima.valida(file)) {
                            pronta = true
                        } else {
                            file.delete()
                            val documento = Documento(archivio, nota).also { it.apri() }
                            val filePdf = archivio.filePdf(nota.id)
                            val renderer = if (filePdf.isFile) runCatching { PdfSfondo(filePdf, {}) }.getOrNull() else null
                            try {
                                pronta = runCatching { Anteprima.crea(archivio, documento, renderer) }
                                    .onFailure { Log.e("Anteprima", "Generazione non riuscita per ${nota.id}", it) }
                                    .getOrDefault(false)
                            } finally {
                                renderer?.close()
                            }
                            // La copertina PDF semplice è solo un fallback visivo: non equivale
                            // all'anteprima completa con tratti/oggetti. Manteniamo il tentativo come fallito
                            // finché anteprima.webp non è stata prodotta correttamente.
                            if (!pronta && (nota.conPdf || nota.inLibri)) {
                                CopertinaPdf.crea(archivio, nota.id)
                            }
                        }
                    }
                    if (!pronta && tentativo == 0) delay(700)
                }
            } catch (e: Exception) {
                Log.e("Anteprima", "Errore preparando la copertina di ${nota.id}", e)
            } finally {
                anteprimeInCorso.remove(nota.id)
                withContext(Dispatchers.Main.immediate) {
                    if (pronta) {
                        segnalaAnteprimaAggiornata(nota.id)
                    } else {
                        erroriAnteprima[nota.id] = "Non sono riuscito a generare l'anteprima. Riprova."
                    }
                }
            }
        }
    }

    /**
     * Riempimento di fondo limitato: la UI richiede immediatamente le copertine visibili;
     * qui si recupera solo un piccolo lotto di note recenti. Le altre vengono generate quando
     * entrano nel viewport, evitando centinaia di coroutine concorrenti all'avvio.
     */
    private fun rigeneraAnteprimeMancanti() {
        jobAnteprime?.cancel()
        jobAnteprime = scope.launch {
            delay(900)
            val lotto = withContext(Dispatchers.IO) {
                archivio.note.value
                    .sortedByDescending { it.modificata }
                    .filter { !Anteprima.valida(archivio.fileAnteprima(it.id)) }
                    .take(12)
            }
            lotto.forEach { nota ->
                richiediAnteprima(nota)
                delay(100)
            }
        }
    }

    fun apri(info: NotaInfo, origine: String = "nota-${info.id}") {
        libroDaRiprendere = null
        libroApriVista = null
        schermata = Schermata.Editor(info.id, origine)
    }

    /** Indietro dagli appunti riapre il libro alla stessa pagina, zoom e porzione visibile. */
    fun indietroEditor() {
        val ritorno = libroDaRiprendere
        libroDaRiprendere = null
        val info = ritorno?.let { archivio.note.value.firstOrNull { it.id == ritorno.id } }
        if (ritorno != null && info != null) {
            libroApriPagina = ritorno.pagina
            libroApriVista = ritorno.vista
            schermata = Schermata.Editor(info.id, "libro-${info.id}")
        } else {
            libroApriVista = null
            schermata = Schermata.Libreria
        }
    }

    /**
     * Avvia un nuovo tentativo: crea la Nota del tentativo dalla versione bianca (come Nota di
     * Virgola, con il documento di partenza) e la apre nell'editor delle Note.
     * Ritorna l'errore da mostrare, o null se il tentativo e' partito.
     */
    suspend fun avviaTentativoVerifica(verificaId: String): String? {
        val esito = withContext(Dispatchers.IO) {
            runCatching {
                val v = verifiche.perId(verificaId) ?: error("Verifica non trovata.")
                val bianca = v.documento(it.frumorn.tratto.verifiche.RuoloDocumento.BIANCA)
                    ?: error("Aggiungi prima la versione bianca.")
                if (!verifiche.esiste(bianca)) error("Il file della versione bianca non è disponibile.")
                val file = verifiche.file(bianca)
                val tid = it.frumorn.tratto.verifiche.ArchivioVerifiche.nuovoId()
                val notaId = it.frumorn.tratto.data.Archivio.nuovoId()
                val titolo = "Verifica · ${v.titolo}"
                val nota: NotaInfo
                if (bianca.tipo == it.frumorn.tratto.verifiche.TipoAllegato.PDF) {
                    val pagine = PdfSfondo.dimensioni(file)
                    if (pagine.isEmpty()) error("Il PDF della versione bianca non ha pagine.")
                    nota = archivio.notaTentativo(
                        titolo = titolo, verificaId = v.id, tentativoId = tid,
                        pagine = pagine, pdf = file, id = notaId,
                    )
                } else {
                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(file.path, opts)
                    if (opts.outWidth <= 0 || opts.outHeight <= 0) error("Non riesco a leggere l'immagine della versione bianca.")
                    val ext = when (bianca.tipo) {
                        it.frumorn.tratto.verifiche.TipoAllegato.JPEG -> "jpg"
                        it.frumorn.tratto.verifiche.TipoAllegato.WEBP -> "webp"
                        else -> "png"
                    }
                    nota = archivio.notaTentativo(
                        titolo = titolo, verificaId = v.id, tentativoId = tid,
                        pagine = listOf(opts.outWidth.toFloat() to opts.outHeight.toFloat()),
                        immagine = file, estensioneImmagine = ext, id = notaId,
                    )
                }
                val t = verifiche.avviaTentativo(v.id, nota = nota.id, id = tid)
                if (t == null) {
                    archivio.elimina(setOf(nota.id))
                    error("Non riesco ad avviare il tentativo: riprova.")
                }
                Triple(v.id, t.id, nota.id)
            }
        }
        esito.onFailure { return it.message ?: "Non riesco ad avviare il tentativo: riprova." }
        val (vid, tid, nid) = esito.getOrThrow()
        verificaInCorso = ContestoVerifica(vid, tid, nid)
        confermaUscitaVerifica = false
        schermata = Schermata.Editor(nid, "verifica-$tid")
        return null
    }

    /** Apre il lavoro di un tentativo (in corso da riprendere, oppure concluso da consultare) nell'editor. */
    fun apriTentativo(verificaId: String, tentativoId: String, notaId: String) {
        if (!it.frumorn.tratto.data.Archivio.idSicuro(notaId)) return
        verificaInCorso = ContestoVerifica(verificaId, tentativoId, notaId)
        confermaUscitaVerifica = false
        schermata = Schermata.Editor(notaId, "verifica-$tentativoId")
    }

    /** Chiude il contesto dell'esercitazione e torna al dettaglio della verifica. */
    suspend fun chiudiContestoVerifica(statoTentativo: it.frumorn.tratto.verifiche.StatoTentativo): Boolean {
        val c = verificaInCorso ?: return false
        val ok = withContext(Dispatchers.IO) {
            runCatching { verifiche.chiudiTentativo(c.verificaId, c.tentativoId, statoTentativo) }.getOrDefault(false)
        }
        if (!ok) return false
        verificaInCorso = null
        confermaUscitaVerifica = false
        schermata = Schermata.VerificaDettaglio(c.verificaId)
        return true
    }

    /** Crea una nota vuota e la apre subito. */
    fun nuovaNota(origine: String = "nuova", sfondo: Sfondo? = null) {
        scope.launch {
            val cartella = (filtro as? Filtro.InCartella)?.id
            val info = withContext(Dispatchers.IO) {
                archivio.caricaIndice()
                // Un notebook ha il suo modello di pagina; altrimenti quello predefinito dell'app.
                val s = sfondo ?: archivio.cartelle.value.find { it.id == cartella }?.sfondo ?: preferenze.sfondoPredefinito
                archivio.nuovaNota(s, cartella)
            }
            indiceCaricato = true
            schermata = Schermata.Editor(info.id, origine)
        }
    }

    /** Crea una lavagna infinita vuota e la apre subito. */
    fun nuovaLavagna(origine: String = "nuova") {
        scope.launch {
            val cartella = (filtro as? Filtro.InCartella)?.id
            val info = withContext(Dispatchers.IO) {
                archivio.caricaIndice()
                archivio.nuovaNota(Sfondo.PUNTINI, cartella, lavagna = true)
            }
            indiceCaricato = true
            schermata = Schermata.Editor(info.id, origine)
        }
    }

    /** Importa un PDF come nota annotabile. */
    fun importaPdf(uri: Uri) {
        scope.launch {
            Toast.makeText(context, "Importo il PDF…", Toast.LENGTH_SHORT).show()
            val risultato = withContext(Dispatchers.IO) {
                runCatching {
                    archivio.caricaIndice()
                    // Nome unico per ogni import: due PDF ricevuti ravvicinati non devono pestarsi i piedi.
                    val tmp = File.createTempFile("import-", ".pdf", context.cacheDir)
                    try {
                        copiaPdfLimitata(uri, tmp)
                        val pagine = PdfSfondo.dimensioni(tmp)
                        require(pagine.isNotEmpty()) { "Il PDF non ha pagine" }
                        val titolo = titoloDa(nomeFile(uri))
                        archivio.notaDaPdf(titolo, { dest -> if (!tmp.renameTo(dest)) tmp.copyTo(dest, overwrite = true) }, pagine)
                    } finally {
                        tmp.delete()
                    }
                }
            }
            risultato.onSuccess {
                // Un PDF importato entra solo nella sezione Libri: non eredita il notebook corrente.
                filtro = Filtro.Libri
                schermata = Schermata.Editor(it.id, "nuova")
            }
                .onFailure {
                    android.util.Log.w("Importa", "PDF non importato", it)
                    Toast.makeText(context, "Non riesco ad aprire il PDF: potrebbe essere danneggiato, protetto da password o troppo pesante.", Toast.LENGTH_LONG).show()
                }
        }
    }

    /**
     * Copia il PDF in [dest] e controlla che sia davvero un PDF: il tipo MIME lo dichiara chi invia, quindi non basta.
     * Si ferma oltre [LIMITE_PDF_BYTE] per non riempire il disco con un file enorme.
     */
    private fun copiaPdfLimitata(uri: Uri, dest: File) {
        val input = context.contentResolver.openInputStream(uri) ?: error("Il sistema non fornisce il file")
        input.use { i ->
            dest.outputStream().use { o ->
                val buffer = ByteArray(64 * 1024)
                var totale = 0L
                while (true) {
                    val letti = i.read(buffer)
                    if (letti < 0) break
                    totale += letti
                    require(totale <= LIMITE_PDF_BYTE) { "PDF troppo grande" }
                    o.write(buffer, 0, letti)
                }
            }
        }
        val intestazione = ByteArray(5)
        val letti = dest.inputStream().use { it.read(intestazione) }
        require(letti == 5 && intestazione.contentEquals(INTESTAZIONE_PDF)) { "Non è un PDF" }
    }

    private fun titoloDa(nome: String?): String {
        val pulito = nome?.replace(REGEX_ESTENSIONE_PDF, "")?.trim()
        return if (pulito.isNullOrEmpty()) "PDF" else pulito
    }

    private fun nomeFile(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    fun inBackground(azione: () -> Unit) {
        scope.launch(Dispatchers.IO) { azione() }
    }

    /** "Elimina" mette nel cestino; per sempre si cancella da dentro il cestino. */
    fun elimina(ids: Set<String>) = inBackground { archivio.nelCestino(ids) }
    fun ripristina(ids: Set<String>) = inBackground { archivio.ripristina(ids) }
    fun eliminaPerSempre(ids: Set<String>) = inBackground { archivio.elimina(ids); ids.forEach { preferenze.dimenticaNota(it) } }
    fun svuotaCestino() = inBackground { val ids = archivio.cestino.value.map { it.id }; archivio.svuotaCestino(); ids.forEach { preferenze.dimenticaNota(it) } }
    fun preferita(id: String, si: Boolean) = inBackground { archivio.preferita(id, si) }
    fun inLibri(ids: Set<String>, si: Boolean) = inBackground { ids.forEach { archivio.inLibri(it, si) } }
    fun sposta(ids: Set<String>, cartella: String?) = inBackground { ids.forEach { archivio.sposta(it, cartella) } }
    fun rinomina(id: String, titolo: String) = inBackground { archivio.rinomina(id, titolo) }

    /** Crea il notebook e apre subito la sua copertina: una nota su cui scrivere e disegnare, che la libreria mostra come copertina. */
    fun nuovaCartella(nome: String, sfondo: Sfondo? = null) {
        scope.launch {
            val copertina = withContext(Dispatchers.IO) {
                archivio.caricaIndice()
                // Un solo colore di marca per i notebook: Giallo Virgola.
                val c = archivio.nuovaCartella(nome, 0xFFFFCA26.toInt(), sfondo)
                archivio.nuovaNota(Sfondo.BIANCO, c.id, "Copertina", copertina = true)
            }
            indiceCaricato = true
            schermata = Schermata.Editor(copertina.id, "nuova")
        }
    }

    /** Riapre la copertina di un notebook (e la crea se non c'e', per i notebook fatti prima delle copertine). */
    fun modificaCopertina(cartellaId: String) {
        scope.launch {
            val copertina = withContext(Dispatchers.IO) {
                archivio.caricaIndice()
                archivio.usaCopertinaDisegnata(cartellaId, true)
                archivio.copertinaDi(cartellaId) ?: archivio.nuovaNota(Sfondo.BIANCO, cartellaId, "Copertina", copertina = true)
            }
            schermata = Schermata.Editor(copertina.id, "nuova")
        }
    }
    fun eliminaCartella(id: String) {
        if ((filtro as? Filtro.InCartella)?.id == id) filtro = Filtro.Tutte
        inBackground { archivio.eliminaCartella(id) }
    }

    /** Esporta tutte le note del notebook in un solo PDF e apre la condivisione. */
    fun esportaNotebook(c: it.frumorn.tratto.data.Cartella) {
        scope.launch {
            runCatching { it.frumorn.tratto.ui.esporta.Esporta.condividiNotebook(context, archivio, c) }
                .onFailure {
                    android.util.Log.e("Esporta", "Esportazione del notebook non riuscita", it)
                    Toast.makeText(context, "Esportazione non riuscita. Controlla lo spazio libero e riprova.", Toast.LENGTH_LONG).show()
                }
        }
    }

    fun impostaSensibilita(v: Float) {
        preferenze.impostaSensibilita(v)
        Pennelli.sensibilita = v
    }

    /**
     * Ferma i lavori in sottofondo di questa sessione (anteprime, indicizzazione, salvataggi di ricerca).
     * Da chiamare quando l'activity finisce: lo scope prima non veniva mai cancellato.
     */
    fun chiudi() {
        jobAnteprime?.cancel()
        scope.cancel()
        val azioni = azioniAllaChiusura.toList()
        azioniAllaChiusura.clear()
        azioni.forEach { runCatching { it() } }
    }

    private companion object {
        /** Un PDF importato non puo' superare questa dimensione (200 MB). */
        const val LIMITE_PDF_BYTE = 200L * 1024 * 1024
        val INTESTAZIONE_PDF = "%PDF-".toByteArray(Charsets.US_ASCII)
        val REGEX_ESTENSIONE_PDF = Regex("\\.pdf$", RegexOption.IGNORE_CASE)
    }
}
