package it.frumorn.tratto.ui

import android.content.Context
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
import kotlinx.coroutines.Job
import java.io.File

sealed interface Schermata {
    data object Libreria : Schermata
    /** [origine] e' la chiave dell'elemento da cui parte l'animazione di apertura. */
    data class Editor(val id: String, val origine: String) : Schermata
    data object Impostazioni : Schermata
    /** Le lezioni con l'AI: solo nella versione completa (nella libera la schermata e' vuota). */
    data object Lezione : Schermata
}

sealed interface Filtro {
    data object Tutte : Filtro
    data object Preferite : Filtro
    data object Libri : Filtro
    data object Cestino : Filtro
    data class InCartella(val id: String) : Filtro
}

/** [immagine] e' un data URL JPEG. */
class RichiestaLezione(val immagine: String)

data class RipresaLibro(val id: String, val pagina: Int, val vista: VistaPaginaSalvata?)

/** Stato di tutta l'app: schermata corrente, filtri della libreria e operazioni sulle note. */
class StatoApp(private val context: Context, val archivio: Archivio, val preferenze: Preferenze) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var schermata by mutableStateOf<Schermata>(Schermata.Libreria)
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
    var indiceCaricato by mutableStateOf(false)
        private set
    /** Cresce quando cambia una copertina: la libreria ricarica le immagini. */
    var versioneAnteprime by mutableIntStateOf(0)

    /** Testo cercabile di ogni nota, in minuscolo: scrittura a mano trascritta e caselle di testo. */
    val testiRicerca = mutableStateMapOf<String, String>()
    private var indicizzando = false
    private var primaIndicizzazione = true

    /**
     * Tiene aggiornato [testiRicerca] in sottofondo. La scrittura a mano si legge solo se il modello e' gia'
     * scaricato (non scarica niente da solo); le caselle di testo si indicizzano sempre. Rilegge solo le note
     * cambiate dall'ultima volta, e rifa' quelle indicizzate senza modello quando il modello arriva.
     */
    fun indicizza() {
        if (indicizzando) return
        indicizzando = true
        scope.launch {
            try {
                if (primaIndicizzazione) { primaIndicizzazione = false; delay(3000) }
                withContext(Dispatchers.IO) {
                    val ocr = Trascrittore.DISPONIBILE && runCatching { Trascrittore.modelloPronto(context) }.getOrDefault(false)
                    for (n in archivio.note.value.toList()) {
                        val stamp = "${n.modificata}:${if (ocr) 1 else 0}"
                        val salvato = archivio.leggiRicerca(n.id)
                        if (salvato != null && salvato.first == stamp) { testiRicerca[n.id] = salvato.second; continue }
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
                        testiRicerca[n.id] = testo
                    }
                }
            } finally {
                indicizzando = false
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

    init {
        Pennelli.sensibilita = preferenze.sensibilita
    }

    fun caricaIndice() {
        scope.launch {
            withContext(Dispatchers.IO) { archivio.caricaIndice(); archivio.svuotaScaduti() }
            indiceCaricato = true
            rigeneraAnteprimeMancanti()
        }
    }

    /** Job per la rigenerazione delle anteprime, per poterlo annullare. */
    private var jobAnteprime: Job? = null

    /** 
     * Crea in sottofondo le copertine che mancano (note importate o ripristinate da un backup).
     * Ottimizzato per ridurre il carico e migliorare la reattività dell'app.
     */
    private fun rigeneraAnteprimeMancanti() {
        jobAnteprime?.cancel() // Annulla lavoro precedente se l'utente chiude la libreria
        jobAnteprime = scope.launch {
            var fatte = 0
            withContext(Dispatchers.IO) {
                // Delay ridotto per una risposta più veloce, ma sufficiente per il primo fotogramma
                delay(500)
                
                // Priorità 1: tutte le copertine dei PDF nei Libri. Non c'e' un limite a cinque:
                // quelle oltre il limite restavano senza immagine fino a un'altra modifica della nota.
                for (n in archivio.note.value.filter {
                    it.inLibri &&
                        (!archivio.fileAnteprima(it.id).let { f -> f.exists() && f.length() > 0L }) &&
                        !CopertinaPdf.esiste(archivio, it.id)
                }) {
                    val riuscita = runCatching {
                        val d = Documento(archivio, n).also { it.apri() }
                        val filePdf = archivio.filePdf(n.id)
                        val pdf = if (filePdf.exists()) PdfSfondo(filePdf) {} else null
                        try { Anteprima.crea(archivio, d, pdf) } finally { pdf?.close() }
                        archivio.fileAnteprima(n.id).let { it.exists() && it.length() > 0L }
                    }.getOrDefault(false)
                    if (riuscita || CopertinaPdf.crea(archivio, n.id)) fatte++
                }

                // Priorità 2: le copertine disegnate dei notebook. Sono escluse dal normale limite
                // delle anteprime recenti, altrimenti alcuni notebook restavano senza copertina.
                for (n in archivio.note.value.filter {
                    it.copertina && !it.inLibri &&
                        !archivio.fileAnteprima(it.id).let { f -> f.exists() && f.length() > 0L }
                }) {
                    val riuscita = runCatching {
                        val d = Documento(archivio, n).also { it.apri() }
                        Anteprima.crea(archivio, d, null)
                        archivio.fileAnteprima(n.id).let { it.exists() && it.length() > 0L }
                    }.getOrDefault(false)
                    if (riuscita) fatte++
                }

                // Poi: altre anteprime mancanti (massimo 10), ordinate per data di modifica più recente.
                // Le copertine dei notebook sono già state gestite separatamente.
                for (n in archivio.note.value
                    .filter {
                        !it.inLibri && !it.copertina &&
                            !archivio.fileAnteprima(it.id).let { f -> f.exists() && f.length() > 0L }
                    }
                    .sortedByDescending { it.modificata }
                    .take(10)) {
                    // Con timeout per non bloccare troppo: 5 secondi massimo per nota.
                    // Si conta solo ciò che è davvero riuscito: un timeout o un errore non fa cambiare le miniature.
                    val riuscita = runCatching {
                        withTimeoutOrNull(5_000) {
                            val d = Documento(archivio, n).also { it.apri() }
                            val f = archivio.filePdf(n.id)
                            val pdf = if (f.exists()) PdfSfondo(f) {} else null
                            pdf.use { sfondo ->
                                Anteprima.crea(archivio, d, sfondo)
                            }
                            true
                        }
                    }.getOrNull() == true
                    if (riuscita) fatte++
                }
            }
            if (fatte > 0) versioneAnteprime++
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
    fun nuovaCartella(nome: String, colore: Int, sfondo: Sfondo? = null) {
        scope.launch {
            val copertina = withContext(Dispatchers.IO) {
                archivio.caricaIndice()
                val c = archivio.nuovaCartella(nome, colore, sfondo)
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
    }

    private companion object {
        /** Un PDF importato non puo' superare questa dimensione (200 MB). */
        const val LIMITE_PDF_BYTE = 200L * 1024 * 1024
        val INTESTAZIONE_PDF = "%PDF-".toByteArray(Charsets.US_ASCII)
        val REGEX_ESTENSIONE_PDF = Regex("\\.pdf$", RegexOption.IGNORE_CASE)
    }
}
