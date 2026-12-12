package it.frumorn.tratto.lezione

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.editor.Anteprima
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.ui.StatoApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** I tre modi di imparare: cambiano il comportamento del tutor, non soltanto l'etichetta della schermata. */
enum class ModalitaTutor(val titolo: String, val descrizione: String, val istruzione: String) {
    ARGOMENTO(
        "Argomento",
        "Capisci un concetto con spiegazioni, esempi e disegni.",
        "Agisci come un tutor paziente. Spiega il concetto passo dopo passo, con un linguaggio chiaro, esempi concreti e disegni utili. Fermati sui passaggi importanti e verifica che il ragionamento sia comprensibile.",
    ),
    COMPITI(
        "Compiti",
        "Risolvi un esercizio ragionando, senza saltare i passaggi.",
        "Agisci come un tutor socratico. Non dare subito la soluzione completa. Individua il primo passaggio utile, proponi un indizio o una domanda alla volta e lascia allo studente il tempo di ragionare. Se sbaglia, correggilo con gentilezza e spiega perché.",
    ),
    ESAME(
        "Esame",
        "Organizza il ripasso e allenati sui punti più difficili.",
        "Agisci come un insegnante che prepara una verifica. Organizza i concetti in ordine, evidenzia definizioni e collegamenti, segnala gli errori tipici e proponi domande per verificare la comprensione. Non inventare contenuti che non sono presenti nei materiali forniti.",
    ),
}

enum class RuoloMessaggio { UTENTE, TUTOR }

data class MessaggioTutor(
    val id: String,
    val ruolo: RuoloMessaggio,
    val testo: String,
)

/**
 * Sessione del tutor conversazionale. La conversazione e la lavagna sono due viste dello stesso flusso:
 * ogni Passo ricevuto aggiorna entrambe, e i messaggi successivi vengono inviati come continuazione
 * della lezione esistente.
 */
class SessioneTutor(private val contesto: Context, private val stato: StatoApp) {
    private val app = contesto.applicationContext
    private val preferenze = PreferenzeLezioni.di(app)
    private val archivio = ArchivioLezioni(app, stato.archivio.radice)
    private val mutexArchivio = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var voceNeurale: VoceNeurale? = if (VoceNeurale.pronta(app)) VoceNeurale(app) else null
    private var voceAndroid: VoceAndroid? = null
    private val codaVoce = Channel<String>(Channel.UNLIMITED)
    private var lavoroVoce: Job? = avviaCodaVoce()
    private var voceCorrente: Job? = null
    private var richiesta: Job? = null
    private var generazioneRichiesta = 0L

    var modalita by mutableStateOf(ModalitaTutor.ARGOMENTO)
        private set
    var lezione by mutableStateOf<Lezione?>(null)
        private set
    val passi = mutableStateListOf<Passo>()
    val messaggi = mutableStateListOf<MessaggioTutor>()
    var salvate by mutableStateOf<List<Lezione>>(emptyList())
        private set
    var spunti by mutableStateOf<List<String>>(emptyList())
        private set
    var inCaricamento by mutableStateOf(false)
        private set
    var errore by mutableStateOf<String?>(null)
        private set
    var info by mutableStateOf<String?>(null)
        private set
    var audioAttivo by mutableStateOf(!preferenze.muto)
        private set
    var quiz by mutableStateOf<StatoQuiz?>(null)
        private set
    var quizInCaricamento by mutableStateOf(false)
        private set
    var notaCreata by mutableStateOf<NotaInfo?>(null)
        private set
    var inSalvataggioNota by mutableStateOf(false)
        private set

    private suspend fun parla(frase: String) {
        val neurale = voceNeurale
        if (neurale == null) {
            (voceAndroid ?: VoceAndroid(app).also { voceAndroid = it }).parla(frase, 1f)
            return
        }
        try {
            neurale.parla(frase, preferenze.velocita)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            runCatching { neurale.chiudi() }
            voceNeurale = null
            (voceAndroid ?: VoceAndroid(app).also { voceAndroid = it }).parla(frase, 1f)
        }
    }

    private fun avviaCodaVoce(): Job = scope.launch {
        for (frase in codaVoce) {
            if (!audioAttivo || frase.isBlank()) continue
            val job = launch { runCatching { parla(frase) } }
            voceCorrente = job
            try {
                job.join()
            } finally {
                if (voceCorrente === job) voceCorrente = null
            }
        }
    }

    private fun fermaVoceInCoda() {
        voceCorrente?.cancel()
        voceCorrente = null
        while (codaVoce.tryReceive().isSuccess) { }
    }

    private fun conversazioneSalvata(): List<ScambioLezione> = messaggi.map { messaggio ->
        ScambioLezione(
            ruolo = if (messaggio.ruolo == RuoloMessaggio.UTENTE) "user" else "assistant",
            testo = messaggio.testo,
        )
    }

    private suspend fun salvaLezione(lezione: Lezione) {
        mutexArchivio.withLock {
            withContext(Dispatchers.IO) { archivio.salva(lezione) }
        }
    }

    private fun annullaRichiestaConSalvataggio() {
        val parziale = lezione
        generazioneRichiesta++
        richiesta?.cancel()
        inCaricamento = false
        if (parziale != null && parziale.passi.isNotEmpty()) {
            scope.launch {
                runCatching { salvaLezione(parziale) }
                ricaricaElenco()
            }
        }
    }

    /** Avvia una nuova sessione da una domanda, una foto o entrambe. */
    fun inizia(modo: ModalitaTutor, domanda: String, foto: Uri? = null) {
        annullaRichiestaConSalvataggio()
        fermaVoceInCoda()
        modalita = modo
        lezione = null
        passi.clear()
        messaggi.clear()
        spunti = emptyList()
        quiz = null
        notaCreata = null
        errore = null
        info = null
        invia(domanda, foto, nuova = true)
    }

    /** Avvia una sessione partendo da un'immagine già preparata (per esempio un ritaglio del lazo). */
    fun iniziaConImmagine(modo: ModalitaTutor, domanda: String, immagineDataUrl: String) {
        annullaRichiestaConSalvataggio()
        fermaVoceInCoda()
        modalita = modo
        lezione = null
        passi.clear()
        messaggi.clear()
        spunti = emptyList()
        quiz = null
        notaCreata = null
        errore = null
        info = null
        invia(domanda, null, nuova = true, immaginePronta = immagineDataUrl)
    }

    /** Aggiunge un intervento alla conversazione corrente. */
    fun invia(domanda: String, foto: Uri? = null) = invia(domanda, foto, nuova = false)

    private fun invia(domanda: String, foto: Uri?, nuova: Boolean, immaginePronta: String? = null) {
        if (inCaricamento) return
        val testo = domanda.trim()
        if (testo.isEmpty() && foto == null) return
        val indirizzo = preferenze.indirizzo
        if (indirizzo.isBlank()) {
            errore = "Configura l'indirizzo del server in Impostazioni › Lezioni."
            return
        }

        val base = if (nuova) null else lezione
        if (!nuova && base == null) return
        quiz = null
        errore = null
        info = null
        spunti = emptyList()
        messaggi += MessaggioTutor(
            id = System.nanoTime().toString(),
            ruolo = RuoloMessaggio.UTENTE,
            testo = testo.ifBlank { "Puoi spiegarmi questa foto?" } + if (foto != null || immaginePronta != null) "\nFoto allegata" else "",
        )
        if (base != null) lezione = base.copy(conversazione = conversazioneSalvata())
        inCaricamento = true
        val numeroRichiesta = ++generazioneRichiesta

        richiesta = scope.launch {
            try {
                val immagine = immaginePronta ?: foto?.let { withContext(Dispatchers.IO) { ImmagineEsercizio.daUri(app, it) } }
                val istruzione = if (base == null) {
                    "${modalita.istruzione}\n\nRichiesta dello studente: ${testo.ifBlank { "Spiega l'esercizio mostrato nella foto." }}"
                } else {
                    "${modalita.istruzione}\n\nContinua la sessione rispettando il percorso scelto. Richiesta dello studente: $testo"
                }
                val contestoPrecedente = buildString {
                    base?.testoCompleto()?.takeIf { it.isNotBlank() }?.let { append(it).append("\n\n") }
                    messaggi.dropLast(1).takeLast(8).forEach { m ->
                        append(if (m.ruolo == RuoloMessaggio.UTENTE) "Studente: " else "Tutor: ")
                        append(m.testo).append('\n')
                    }
                }.take(12_000)

                var titolo = base?.titolo.orEmpty()
                var spuntiFinali = emptyList<String>()
                val nuoviPassi = ArrayList<Passo>()
                ClienteLezioni.flusso(
                    indirizzo = indirizzo,
                    domanda = istruzione,
                    argomento = contestoPrecedente,
                    immagine = immagine,
                    aggiungi = base != null,
                ).collect { evento ->
                    when (evento) {
                        is Evento.Titolo -> {
                            if (evento.titolo.isNotBlank()) titolo = evento.titolo
                        }
                        is Evento.NuovoPasso -> {
                            nuoviPassi += evento.passo
                            passi += evento.passo
                            val testoTutor = evento.passo.dire.ifBlank {
                                evento.passo.blocchi.flatMap { it.segmenti }.filter { it.isNotBlank() }.joinToString(" ")
                            }
                            if (testoTutor.isNotBlank()) {
                                messaggi += MessaggioTutor(System.nanoTime().toString(), RuoloMessaggio.TUTOR, testoTutor)
                                if (audioAttivo) codaVoce.trySend(testoTutor)
                            }
                            lezione = Lezione(
                                id = base?.id ?: lezione?.id ?: Lezione.nuovoId(),
                                titolo = titolo.ifBlank { "Lezione" },
                                domanda = base?.domanda ?: testo.ifBlank { "Spiegazione da foto" },
                                creata = base?.creata ?: System.currentTimeMillis(),
                                passi = (base?.passi.orEmpty() + nuoviPassi).toList(),
                                spunti = spuntiFinali,
                                note = base?.note.orEmpty(),
                                annotazioni = base?.annotazioni.orEmpty(),
                                conversazione = conversazioneSalvata(),
                            )
                        }
                        is Evento.Fine -> {
                            if (evento.titolo.isNotBlank()) titolo = evento.titolo
                            spuntiFinali = evento.spunti
                        }
                    }
                }

                val precedente = base
                val tutti = precedente?.passi.orEmpty() + nuoviPassi
                if (tutti.isEmpty()) throw IllegalStateException("Il tutor non ha restituito una spiegazione.")
                val finale = Lezione(
                    id = precedente?.id ?: lezione?.id ?: Lezione.nuovoId(),
                    titolo = titolo.ifBlank { "Lezione" },
                    domanda = precedente?.domanda ?: testo.ifBlank { "Spiegazione da foto" },
                    creata = precedente?.creata ?: System.currentTimeMillis(),
                    passi = tutti,
                    spunti = spuntiFinali,
                    note = precedente?.note.orEmpty(),
                    annotazioni = precedente?.annotazioni.orEmpty(),
                    conversazione = conversazioneSalvata(),
                )
                lezione = finale
                spunti = finale.spunti
                salvaLezione(finale)
                ricaricaElenco()
            } catch (e: CancellationException) {
                val parziale = lezione
                if (numeroRichiesta == generazioneRichiesta && parziale != null && parziale.passi.isNotEmpty()) {
                    withContext(NonCancellable) { runCatching { salvaLezione(parziale) } }
                }
                throw e
            } catch (e: Throwable) {
                if (numeroRichiesta == generazioneRichiesta) {
                    errore = e.message ?: "Non sono riuscito a completare la spiegazione."
                    val parziale = lezione
                    if (parziale != null && parziale.passi.isNotEmpty()) {
                        runCatching { salvaLezione(parziale) }
                        ricaricaElenco()
                    }
                }
            } finally {
                if (numeroRichiesta == generazioneRichiesta) inCaricamento = false
            }
        }
    }

    fun interrompi() {
        annullaRichiestaConSalvataggio()
        fermaVoceInCoda()
    }

    fun alternaAudio() {
        audioAttivo = !audioAttivo
        preferenze.impostaMuto(!audioAttivo)
        if (!audioAttivo) fermaVoceInCoda()
    }

    fun ricaricaElenco() {
        scope.launch { salvate = archivio.elenco() }
    }

    fun apriPerId(id: String) {
        scope.launch {
            val trovata = archivio.leggi(id)
            if (trovata == null) {
                errore = "Questa lezione non è più disponibile."
                return@launch
            }
            apri(trovata)
        }
    }

    fun apri(l: Lezione) {
        annullaRichiestaConSalvataggio()
        fermaVoceInCoda()
        lezione = l
        passi.clear()
        passi.addAll(l.passi)
        messaggi.clear()
        if (l.conversazione.isNotEmpty()) {
            l.conversazione.forEachIndexed { index, messaggio ->
                val ruolo = if (messaggio.ruolo == "user") RuoloMessaggio.UTENTE else RuoloMessaggio.TUTOR
                messaggi += MessaggioTutor("storico-$index", ruolo, messaggio.testo)
            }
        } else {
            if (l.domanda.isNotBlank()) messaggi += MessaggioTutor(System.nanoTime().toString(), RuoloMessaggio.UTENTE, l.domanda)
            l.passi.forEach { p ->
                val t = p.dire.ifBlank { p.blocchi.flatMap { it.segmenti }.filter { it.isNotBlank() }.joinToString(" ") }
                if (t.isNotBlank()) messaggi += MessaggioTutor(System.nanoTime().toString(), RuoloMessaggio.TUTOR, t)
            }
        }
        spunti = l.spunti
        errore = null
        quiz = null
        notaCreata = null
    }

    fun elimina(l: Lezione) {
        scope.launch {
            archivio.elimina(l.id)
            if (lezione?.id == l.id) {
                lezione = null
                passi.clear()
                messaggi.clear()
            }
            ricaricaElenco()
        }
    }

    fun avviaQuiz() {
        val l = lezione ?: return
        if (quizInCaricamento || inCaricamento) return
        val indirizzo = preferenze.indirizzo
        if (indirizzo.isBlank()) {
            errore = "Configura l'indirizzo del server in Impostazioni › Lezioni."
            return
        }
        quizInCaricamento = true
        errore = null
        scope.launch {
            runCatching { ClienteLezioni.quiz(indirizzo, l) }
                .onSuccess { quiz = StatoQuiz(it) }
                .onFailure { e -> errore = "Non sono riuscito a preparare il quiz: ${e.message ?: e.javaClass.simpleName}" }
            quizInCaricamento = false
        }
    }

    fun rispondiQuiz(indice: Int) {
        val q = quiz ?: return
        if (q.scelta != null || q.finito || indice !in q.domande[q.indice].opzioni.indices) return
        q.scelta = indice
        if (indice == q.domande[q.indice].giusta) q.punti++
    }

    fun avantiQuiz() {
        quiz?.let {
            if (it.indice < it.domande.lastIndex) {
                it.indice++
                it.scelta = null
            } else {
                it.indice++
                it.scelta = null
            }
        }
    }

    fun chiudiQuiz() { quiz = null }

    /** Trasforma la lavagna in una nota vera della libreria, riutilizzando l'esportatore esistente. */
    fun creaNota() {
        val l = lezione ?: return
        if (inSalvataggioNota) return
        inSalvataggioNota = true
        errore = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val info = LezioneInNota.crea(app, stato.archivio, l, null)
                    runCatching {
                        Documento(stato.archivio, info).also { it.apri() }.let { Anteprima.crea(stato.archivio, it, null) }
                    }
                    val aggiornata = l.copy(note = (l.note + info.id).distinct())
                    salvaLezione(aggiornata)
                    info to aggiornata
                }
            }.onSuccess { (info, aggiornata) ->
                lezione = aggiornata
                notaCreata = info
                stato.versioneAnteprime++
            }.onFailure { e ->
                errore = "Non sono riuscito a creare gli appunti: ${e.message ?: e.javaClass.simpleName}"
            }
            inSalvataggioNota = false
        }
    }

    fun apriNotaCreata() { notaCreata?.let { stato.apri(it) } }

    /** Esporta la lavagna in un PDF A4, senza passare dal renderer dei libri. */
    fun esportaPdf(uri: Uri) {
        val l = lezione ?: return
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val uscita = app.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Non posso scrivere il file.")
                    uscita.use { LezioneInNota.esportaPdf(app, l, it) }
                }
            }.onSuccess { info = "PDF salvato." }
                .onFailure { e -> errore = "Esportazione non riuscita: ${e.message ?: e.javaClass.simpleName}" }
        }
    }

    fun chiudi() {
        richiesta?.cancel()
        fermaVoceInCoda()
        codaVoce.close()
        lavoroVoce?.cancel()
        runCatching { voceNeurale?.chiudi() }
        runCatching { voceAndroid?.chiudi() }
        scope.cancel()
    }
}
