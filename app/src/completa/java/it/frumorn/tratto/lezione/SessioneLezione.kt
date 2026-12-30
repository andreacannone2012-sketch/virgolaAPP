package it.frumorn.tratto.lezione

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.scrittura.Trascrittore
import it.frumorn.tratto.ui.StatoApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.editor.Anteprima
import it.frumorn.tratto.editor.Documento

private val sessioniLezione = java.util.WeakHashMap<StatoApp, SessioneLezione>()

/**
 * Una sola sessione per app: resta viva cambiando sezione o scheda e si chiude quando l'activity finisce.
 * Cosi' una lezione in corso non si perde uscendo da Lezioni e tornando indietro.
 */
fun sessioneLezione(contesto: Context, stato: StatoApp): SessioneLezione =
    sessioniLezione.getOrPut(stato) {
        SessioneLezione(contesto, stato).also { sessione ->
            stato.registraAllaChiusura {
                sessioniLezione.remove(stato)
                sessione.chiudi()
            }
        }
    }

/** Un blocco della lavagna e quanti caratteri ne sono gia' stati scritti. */
class BloccoVisibile(val blocco: Blocco) {
    var scritti by mutableIntStateOf(0)
}

/**
 * Tutto lo stato della schermata Lezione: la domanda parte (scritta o a mano), il server risponde,
 * poi per ogni passo la voce legge una frase mentre i blocchi si scrivono sulla lavagna.
 */
class SessioneLezione(private val contesto: Context, private val stato: StatoApp) {
    private val app = contesto.applicationContext
    private val prefs = PreferenzeLezioni.di(app)
    private val archivio = ArchivioLezioni(app, stato.archivio.radice)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Vero se l'ultima vista della sezione Lezioni era l'elenco: si ricorda tornando da un'altra sezione. */
    var mostraElenco: Boolean? = null

    val visibili = mutableStateListOf<BloccoVisibile>()
    var lezione by mutableStateOf<Lezione?>(null)
        private set
    var attesa by mutableStateOf<String?>(null)
        private set
    var errore by mutableStateOf<String?>(null)
        private set
    var inEsecuzione by mutableStateOf(false)
        private set
    var inPausa by mutableStateOf(false)
        private set
    var parlando by mutableStateOf(false)
        private set
    var velocita by mutableFloatStateOf(prefs.velocita)
        private set
    var muto by mutableStateOf(prefs.muto)
        private set
    var spunti by mutableStateOf<List<String>>(emptyList())
        private set
    var salvate by mutableStateOf<List<Lezione>>(emptyList())
        private set
    var pad by mutableStateOf(creaPad())
        private set

    // ---- ripasso, aggiunte, PDF
    var quiz by mutableStateOf<StatoQuiz?>(null)
        private set
    var quizInCaricamento by mutableStateOf(false)
        private set
    /** Un messaggio breve e non d'errore (per esempio "PDF salvato"). */
    var info by mutableStateOf<String?>(null)
        private set
    /** L'ultimo passo letto: e' quello che "Non ho capito" fa rispiegare. */
    private var passoCorrente: Passo? = null

    // ---- notebook: dove mettere la lezione
    val cartelle get() = stato.archivio.cartelle
    var chiediDove by mutableStateOf(false)
        private set
    /** Rettangolo del pulsante «Metti in un notebook»: il pannello nasce da li'. */
    var ancoraChiediDove by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    var inSalvataggio by mutableStateOf(false)
        private set
    var collocata by mutableStateOf<NotaInfo?>(null)
        private set
    /** Nome del notebook dove e' stata salvata, o null se e' finita nella libreria. */
    var collocataIn by mutableStateOf<String?>(null)
        private set
    private val giaChiesto = HashSet<String>()

    /** Posizione di lettura della lavagna: resta dove l'hai lasciata uscendo e rientrando. */
    var posizioneLavagna by mutableIntStateOf(0)
        private set

    fun salvaPosizioneLavagna(id: String?, v: Int) {
        if (id != null && id == lezione?.id) posizioneLavagna = v
    }

    // ---- penna sopra la lavagna
    var penna by mutableStateOf(false)
        private set
    var colorePenna by mutableIntStateOf(0xFFD32F2F.toInt())
        private set
    var evidenziatore by mutableStateOf(false)
        private set
    val annotazioni = mutableStateListOf<Annotazione>()
    val disegnaConDita: Boolean get() = stato.preferenze.disegnaConDita

    fun alternaPenna() {
        if (penna) { penna = false; return }
        if (inEsecuzione || attesa != null) return
        penna = true
    }
    fun scegliColore(c: Int) { colorePenna = c; evidenziatore = false }
    fun alternaEvidenziatore() { evidenziatore = !evidenziatore }
    fun aggiungiAnnotazione(a: Annotazione) { annotazioni += a; salvaAnnotazioni() }
    fun annullaAnnotazione() { if (annotazioni.isNotEmpty()) { annotazioni.removeAt(annotazioni.lastIndex); salvaAnnotazioni() } }
    fun cancellaAnnotazioni() { if (annotazioni.isNotEmpty()) { annotazioni.clear(); salvaAnnotazioni() } }

    /** Ordina i salvataggi di lezione e annotazioni: una scrittura vecchia non deve finire dopo una nuova. */
    private val salvataggio = Mutex()

    private suspend fun salvaLezione(l: Lezione) {
        salvataggio.withLock {
            withContext(Dispatchers.IO) { runCatching { archivio.salvaContenuto(l) } }
        }
    }

    /** Salva i tratti con la lezione e, se la lezione e' gia' in un notebook, li aggiorna anche nella nota. */
    private fun salvaAnnotazioni() {
        val l = lezione ?: return
        val aggiornata = l.copy(annotazioni = annotazioni.toList())
        lezione = aggiornata
        val nota = collocata
        scope.launch {
            salvataggio.withLock {
                withContext(Dispatchers.IO) {
                    // Solo il file vettoriale dei tratti: il JSON della lezione non si riscrive.
                    runCatching { archivio.salvaAnnotazioni(aggiornata.id, aggiornata.annotazioni) }
                    if (nota != null) runCatching { LezioneInNota.annotaNota(stato.archivio, nota.id, aggiornata.annotazioni, aggiornata.id) }
                }
            }
            if (nota != null) stato.segnalaAnteprimaAggiornata(nota.id)
        }
    }

    /** Se la voce non parte, qui c'e' il motivo: la lavagna lo mostra invece di restare muta. */
    var avvisoVoce by mutableStateOf<String?>(null)
        private set

    @Volatile private var saltare = false
    private var lavoro: Job? = null
    private var richiesta: Job? = null
    private var voceJob: Job? = null
    /** Avanza il testo dell'attesa a fasi mentre il server prepara la risposta. */
    private var faseJob: Job? = null
    /** Vero se la pausa l'ha messa l'app (uscita dalla schermata), non l'utente. */
    private var pausaAutomatica = false
    /** Vero se annullando la richiesta in corso conviene salvare la parte gia' arrivata. */
    private var salvaParzialeAnnullo = false
    private var neurale: VoceNeurale? = null
    private var android: VoceAndroid? = null
    private var voceAttiva: Voce? = null

    private fun creaPad() = PadScrittura(contesto, stato.archivio, stato.preferenze)

    val voceNeuraleInstallata: Boolean get() = VoceNeurale.pronta(app)

    private fun scegliVoce(): Voce {
        val v: Voce = if (VoceNeurale.pronta(app)) {
            neurale ?: VoceNeurale(app).also { neurale = it }
        } else {
            android ?: VoceAndroid(app).also { android = it }
        }
        voceAttiva = v
        return v
    }

    // ---- controlli

    fun cambiaVelocita() {
        val livelli = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
        val prossima = livelli[(livelli.indexOf(velocita) + 1) % livelli.size].takeIf { velocita in livelli } ?: 1f
        velocita = prossima
        prefs.impostaVelocita(prossima)
    }

    fun alternaMuto() {
        muto = !muto
        prefs.impostaMuto(muto)
        if (muto) voceJob?.cancel()
    }

    fun alternaPausa() {
        if (!inEsecuzione) return
        pausaAutomatica = false
        inPausa = !inPausa
        if (inPausa) voceAttiva?.pausa() else voceAttiva?.riprendi()
    }

    /** Ferma la voce appena la lezione non e' visibile (altra sezione, nota, app in secondo piano). */
    fun mettiInPausa() {
        if (!inEsecuzione || inPausa) return
        inPausa = true
        pausaAutomatica = true
        voceAttiva?.pausa()
    }

    /** Tornando sulla lezione riparte da sola, ma solo se era stata fermata dall'app. */
    fun riprendiDopoPausa() {
        if (!pausaAutomatica) return
        pausaAutomatica = false
        if (inEsecuzione && inPausa) {
            inPausa = false
            voceAttiva?.riprendi()
        }
    }

    /** Annulla la richiesta in attesa: si torna alla domanda, senza perdere quello che e' gia' arrivato. */
    fun annullaAttesa() {
        if (attesa == null) return
        salvaParzialeAnnullo = true
        faseJob?.cancel()
        richiesta?.cancel()
        attesa = null
    }

    // ---- domande

    /**
     * Chiede una lezione. Il server risponde a flusso: la prima frase parte appena e' pronta il primo passo.
     * Con [immagine] spiega l'esercizio fotografato; con [aggiungi] accoda 2-4 passi piu' semplici alla lezione aperta.
     */
    fun chiedi(domanda: String, immagine: String? = null, aggiungi: Boolean = false, modo: String = "") {
        val d = domanda.trim()
        if (d.isEmpty() && immagine == null) return
        val indirizzo = prefs.indirizzo
        if (indirizzo.isBlank()) {
            attesa = null
            errore = "Imposta l'indirizzo del server in Impostazioni › Lezioni."
            return
        }
        val base = if (aggiungi) lezione else null
        if (aggiungi && base == null) { attesa = null; return }
        salvaParzialeAnnullo = true
        richiesta?.cancel()
        interrompi()
        errore = null
        info = null
        quiz = null
        spunti = emptyList()
        val primaAttesa = if (aggiungi) (ATTESE[modo] ?: "Preparo una spiegazione più semplice…") else "Preparo la lezione…"
        attesa = primaAttesa
        // Fasi visibili: dopo qualche secondo il messaggio cambia, cosi' si vede che l'attesa avanza.
        faseJob?.cancel()
        faseJob = scope.launch {
            val fasi = if (aggiungi) listOf("Rileggo la lezione…", "Sto per aggiungere i passaggi…")
            else listOf("Cerco i punti principali…", "Sto per iniziare…", "Ci vuole ancora un momento…")
            for (f in fasi) {
                delay(if (primaAttesa == "Preparo la lezione…") 7000 else 6000)
                if (attesa == null) break
                attesa = f
            }
        }
        penna = false
        if (!aggiungi) { visibili.clear(); lezione = null; collocata = null; avvisoVoce = null; annotazioni.clear() }
        val testoDomanda = d.ifEmpty { "Spiegami questo esercizio." }
        val canale = Channel<Passo>(Channel.UNLIMITED)
        val nuovi = ArrayList<Passo>()
        val id = base?.id ?: Lezione.nuovoId()
        val creata = base?.creata ?: System.currentTimeMillis()
        richiesta = scope.launch {
            var titolo = base?.titolo.orEmpty()
            var spuntiFinali = emptyList<String>()
            var avviata = false
            fun costruisci(sp: List<String>) =
                Lezione(id, titolo.ifBlank { "Lezione" }, base?.domanda ?: testoDomanda, creata, base?.passi.orEmpty() + nuovi, sp, base?.note.orEmpty(), annotazioni.toList())
            try {
                ClienteLezioni.flusso(indirizzo, testoDomanda, base?.titolo.orEmpty(), immagine, aggiungi, modo).collect { e ->
                    when (e) {
                        is Evento.Titolo -> if (!aggiungi && e.titolo.isNotBlank()) { titolo = e.titolo; lezione = costruisci(emptyList()) }
                        is Evento.NuovoPasso -> {
                            nuovi += e.passo
                            canale.trySend(e.passo)
                            if (!avviata) { avviata = true; attesa = null; avviaRiproduzione(canale) }
                        }
                        is Evento.Fine -> { if (!aggiungi && e.titolo.isNotBlank()) titolo = e.titolo; spuntiFinali = e.spunti }
                    }
                }
                if (nuovi.isEmpty()) throw IllegalStateException("La lezione e' vuota.")
                val finale = costruisci(spuntiFinali)
                lezione = finale       // prima della chiusura: chi legge i passi la usa a fine lezione
                canale.close()
                withContext(NonCancellable) { salvaLezione(finale) }
            } catch (e: CancellationException) {
                if (salvaParzialeAnnullo && nuovi.isNotEmpty()) {
                    val parziale = costruisci(emptyList())
                    withContext(NonCancellable) { salvaLezione(parziale) }
                }
                canale.close()
                throw e
            } catch (e: Throwable) {
                attesa = null
                errore = e.message ?: "Qualcosa e' andato storto."
                if (nuovi.isNotEmpty()) {
                    val parziale = costruisci(emptyList())
                    lezione = parziale
                    withContext(NonCancellable) { salvaLezione(parziale) }
                } else {
                    // Se il flusso fallisce prima del primo passo non resta una lezione vuota.
                    lezione = if (aggiungi) base else null
                    if (!aggiungi) visibili.clear()
                }
                canale.close()
            }
        }
    }

    /** "Non ho capito": rispiega l'ultimo passo in modo piu' semplice, accodandolo alla lavagna. */
    fun nonHoCapito() {
        if (inEsecuzione || attesa != null) return
        val p = passoCorrente ?: lezione?.passi?.lastOrNull() ?: return
        val testo = (listOf(p.dire) + p.blocchi.flatMap { it.segmenti }).filter { it.isNotBlank() }.joinToString(" ").take(600)
        chiedi("Non ho capito questo passaggio: «$testo». Rispiegalo in modo più semplice, con un esempio concreto.", aggiungi = true)
    }

    /** Accoda alla lezione aperta un altro tipo di spiegazione: [modo] = esempio, approfondisci, esercizio, riassunto. */
    fun approfondisci(modo: String) {
        if (inEsecuzione || attesa != null) return
        val l = lezione ?: return
        val testo = l.testoCompleto().take(2500)
        chiedi("Lezione su «${l.titolo}»: $testo", aggiungi = true, modo = modo)
    }

    /** Salta: completa subito il passo che si sta scrivendo e passa al successivo. */
    fun saltaPasso() {
        if (!inEsecuzione) return
        saltare = true
        inPausa = false
        voceJob?.cancel()
    }

    /** Condivide il testo della lezione (messaggi, mail, appunti...). */
    fun condividi() {
        val l = lezione ?: return
        val t = l.titolo + "\n\n" + l.testoCompleto()
        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, l.titolo).putExtra(Intent.EXTRA_TEXT, t)
        contesto.startActivity(Intent.createChooser(i, "Condividi la lezione").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Spiega un esercizio fotografato (o scelto dalla galleria). */
    fun chiediConFoto(uri: Uri, testo: String = "") {
        errore = null
        attesa = "Leggo la foto…"
        salvaParzialeAnnullo = true
        richiesta?.cancel()
        richiesta = scope.launch {
            try {
                val immagine = withContext(Dispatchers.IO) { ImmagineEsercizio.daUri(app, uri) }
                // La richiesta della foto e' finita: chiedi() non deve annullare questa stessa coroutine.
                richiesta = null
                chiedi(testo, immagine = immagine)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                attesa = null
                errore = e.message ?: "Non riesco a leggere la foto."
            }
        }
    }

    /** Spiega un'immagine gia' pronta (per esempio il ritaglio di un esercizio scritto a mano in una nota). */
    fun chiediConImmagine(dataUrl: String) = chiedi("", immagine = dataUrl)

    // ---- quiz di ripasso

    fun avviaQuiz() {
        val l = lezione ?: return
        if (quizInCaricamento || inEsecuzione) return
        val indirizzo = prefs.indirizzo
        if (indirizzo.isBlank()) { errore = "Imposta l'indirizzo del server in Impostazioni › Lezioni."; return }
        quizInCaricamento = true
        errore = null
        scope.launch {
            runCatching { ClienteLezioni.quiz(indirizzo, l) }
                .onSuccess { quiz = StatoQuiz(it) }
                .onFailure { e -> errore = "Non sono riuscito a preparare il quiz: ${e.message ?: e.javaClass.simpleName}" }
            quizInCaricamento = false
        }
    }

    fun rispondi(i: Int) {
        val q = quiz ?: return
        if (q.scelta != null || q.finito) return
        q.scelta = i
        if (i == q.domande[q.indice].giusta) q.punti++
    }

    fun avanti() { quiz?.let { it.indice++; it.scelta = null } }
    fun chiudiQuiz() { quiz = null }

    // ---- PDF

    fun esportaPdf(uri: Uri) {
        val l = lezione ?: return
        info = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val uscita = app.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("Non posso scrivere il file")
                    uscita.use { LezioneInNota.esportaPdf(app, l, it) }
                }
            }.onSuccess { info = "PDF salvato." }
                .onFailure { e -> errore = "Esportazione non riuscita: ${e.message ?: e.javaClass.simpleName}" }
        }
    }

    /** Legge la scrittura a mano (ML Kit, sul tablet) e ne fa la domanda. */
    fun inviaScrittura() {
        val tratti = pad.tratti()
        if (tratti.isEmpty()) return
        errore = null
        attesa = "Leggo quello che hai scritto…"
        richiesta?.cancel()
        richiesta = scope.launch {
            runCatching { Trascrittore.trascrivi(app, tratti) }
                .onSuccess { t ->
                    attesa = null
                    if (t.isBlank()) {
                        errore = "Non sono riuscito a leggere la scrittura."
                    } else {
                        pad = creaPad()
                        chiedi(t)
                    }
                }
                .onFailure { e ->
                    attesa = null
                    errore = e.message ?: "Lettura della scrittura non riuscita."
                }
        }
    }

    fun svuotaPad() { pad = creaPad() }

    // ---- riproduzione

    private fun interrompi() {
        lavoro?.cancel()
        voceJob?.cancel()
        faseJob?.cancel()
        faseJob = null
        pausaAutomatica = false
        // Se era in pausa, la voce resta altrimenti bloccata anche alla lezione successiva.
        voceAttiva?.riprendi()
        lavoro = null
        voceJob = null
        inEsecuzione = false
        inPausa = false
        parlando = false
    }

    private fun avvia(l: Lezione) {
        salvaParzialeAnnullo = false
        richiesta?.cancel()
        interrompi()
        posizioneLavagna = 0
        visibili.clear()
        spunti = emptyList()
        quiz = null
        info = null
        lezione = l
        annotazioni.clear(); annotazioni.addAll(l.annotazioni); penna = false
        avvisoVoce = null
        if (collocata?.titolo != l.titolo) collocata = null
        val c = Channel<Passo>(Channel.UNLIMITED)
        l.passi.forEach { c.trySend(it) }
        c.close()
        avviaRiproduzione(c)
    }

    /** Legge i passi man mano che arrivano: la voce dice la frase mentre i blocchi si scrivono. */
    private fun avviaRiproduzione(canale: ReceiveChannel<Passo>) {
        inEsecuzione = true
        inPausa = false
        lavoro = scope.launch {
            var voce = scegliVoce()
            voce.riprendi()
            for (p in canale) {
                passoCorrente = p
                saltare = false
                voceJob = launch {
                    if (!muto && p.dire.isNotBlank()) {
                        parlando = true
                        try {
                            try {
                                voce.parla(p.dire, velocita)
                                segnalaVoce(voce)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (t: Throwable) {
                                // La voce neurale e' rotta: si annota il motivo e si ripiega su quella di Android.
                                if (voce !is VoceNeurale) throw t
                                VoceNeurale.ultimoErrore = "${t.javaClass.simpleName}: ${t.message}"
                                voce = android ?: VoceAndroid(app).also { android = it }
                                voceAttiva = voce
                                avvisoVoce = "La voce neurale non parte (${VoceNeurale.ultimoErrore}). Uso quella di Android."
                                voce.parla(p.dire, velocita)
                                segnalaVoce(voce)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (t: Throwable) {
                            // Un errore della voce non deve fermare la lezione: si scrive e si va avanti.
                            avvisoVoce = "La voce non riesce a parlare: ${t.javaClass.simpleName}: ${t.message}"
                        } finally { parlando = false }
                    }
                }
                val scrittura = launch {
                    for (b in p.blocchi) {
                        val v = BloccoVisibile(b)
                        visibili.add(v)
                        for (i in 1..b.lunghezza) {
                            if (saltare) { v.scritti = b.lunghezza; break }
                            while (inPausa) delay(100)
                            v.scritti = i
                            delay((if (b.tipo == "title") 55L else if (b.composto) 16L else 42L).scaled())
                        }
                        if (!saltare) delay(250L.scaled())
                    }
                }
                voceJob?.join()
                scrittura.join()
            }
            inEsecuzione = false
            lezione?.let { l ->
                spunti = l.spunti
                // Finita la lezione, una volta sola per lezione, si chiede dove metterla.
                if (giaChiesto.add(l.id)) chiediDove = true
            }
        }
    }

    /** Dopo una frase: se la voce ha avuto un problema, lo si annota per mostrarlo. */
    private fun segnalaVoce(voce: Voce) {
        val problema = when (voce) {
            is VoceNeurale -> VoceNeurale.ultimoErrore?.let { "La voce neurale ha un problema: $it" }
            is VoceAndroid -> voce.problema
            else -> null
        }
        if (problema != null) avvisoVoce = problema
    }

    // ---- notebook

    fun chiediNotebook() { if (lezione != null) chiediDove = true }
    fun annullaDove() { chiediDove = false }

    /** Mette la lezione in una nota nuova del notebook [cartellaId] (null = libreria, senza notebook). */
    fun mettiIn(cartellaId: String?, nomeNotebook: String?) {
        val l = lezione ?: return
        chiediDove = false
        inSalvataggio = true
        errore = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val info = LezioneInNota.crea(app, stato.archivio, l, cartellaId)
                    // L'anteprima per la libreria, come fa l'app per ogni nota nuova.
                    runCatching { Documento(stato.archivio, info).also { it.apri() }.let { Anteprima.crea(stato.archivio, it, null) } }
                    // La lezione si ricorda della nota: dall'editor «Rivedi la lezione» la riapre.
                    val aggiornata = l.copy(note = (l.note + info.id).distinct())
                    archivio.salvaContenuto(aggiornata)
                    info to aggiornata
                }
            }.onSuccess { (info, aggiornata) ->
                if (lezione?.id == aggiornata.id) lezione = aggiornata
                collocata = info
                collocataIn = nomeNotebook
                stato.segnalaAnteprimaAggiornata(info.id)
            }.onFailure { e ->
                errore = "Non sono riuscito a mettere la lezione nel notebook: ${e.message ?: e.javaClass.simpleName}"
            }
            inSalvataggio = false
        }
    }

    /** Le lavagne infinite gia' create in cui si puo' aggiungere la lezione. */
    val lavagne get() = stato.archivio.note.value.filter { it.lavagna && it.eliminata == 0L }

    /** Aggiunge la lezione a una lavagna infinita gia' esistente, come testi e tratti vettoriali. */
    fun mettiInLavagna(nota: NotaInfo) {
        val l = lezione ?: return
        chiediDove = false
        inSalvataggio = true
        errore = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    LezioneInNota.aggiungiALavagna(app, stato.archivio, l, nota.id)
                    val aggiornata = l.copy(note = (l.note + nota.id).distinct())
                    archivio.salvaContenuto(aggiornata)
                    aggiornata to nota
                }
            }.onSuccess { (aggiornata, n) ->
                if (lezione?.id == aggiornata.id) lezione = aggiornata
                collocata = n
                collocataIn = n.titolo
                stato.segnalaAnteprimaAggiornata(n.id)
            }.onFailure { e ->
                errore = "Non sono riuscito a mettere la lezione nella lavagna: ${e.message ?: e.javaClass.simpleName}"
            }
            inSalvataggio = false
        }
    }

    /** Crea un notebook con questo nome e ci mette la lezione. */
    fun mettiInNuovo(nome: String) {
        chiediDove = false
        inSalvataggio = true
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { LezioneInNota.nuovoNotebook(stato.archivio, nome) } }
                .onSuccess { c -> inSalvataggio = false; mettiIn(c.id, c.nome) }
                .onFailure { e -> inSalvataggio = false; errore = "Non sono riuscito a creare il notebook: ${e.message}" }
        }
    }

    /** Riapre una lezione salvata (per esempio dalla nota creata da lei): mostrata tutta, senza voce; ▶ la rilegge. */
    fun apriPerId(id: String) {
        salvaParzialeAnnullo = false
        richiesta?.cancel()
        scope.launch {
            val l = archivio.leggi(id)
            if (l != null) apri(l) else errore = "Questa lezione non c'e' piu'."
        }
    }

    fun apriCollocata() { collocata?.let { stato.apri(it) } }

    private companion object {
        val ATTESE = mapOf(
            "esempio" to "Cerco un esempio…", "approfondisci" to "Approfondisco…",
            "esercizio" to "Preparo un esercizio…", "riassunto" to "Preparo il riassunto…",
        )
    }

    private fun Long.scaled(): Long = (this / velocita).toLong().coerceAtLeast(5L)

    /** Rilegge con la voce la lezione che e' sulla lavagna. */
    fun rileggi() { lezione?.let { avvia(it) } }

    // ---- lezioni salvate

    /** Mostra una lezione salvata tutta insieme, senza voce: per rileggerla. */
    fun apri(l: Lezione) {
        salvaParzialeAnnullo = false
        richiesta?.cancel()
        attesa = null
        interrompi()
        errore = null
        quiz = null
        info = null
        passoCorrente = null
        posizioneLavagna = 0
        visibili.clear()
        lezione = l
        annotazioni.clear(); annotazioni.addAll(l.annotazioni); penna = false
        collocata = null
        avvisoVoce = null
        for (p in l.passi) for (b in p.blocchi) visibili.add(BloccoVisibile(b).also { it.scritti = b.lunghezza })
        spunti = l.spunti
    }

    fun ricaricaElenco() { scope.launch { salvate = archivio.elenco() } }

    /** Lavagna vuota per una lezione nuova (senza toccare quelle salvate). */
    fun svuota() {
        salvaParzialeAnnullo = false
        richiesta?.cancel(); attesa = null; interrompi()
        errore = null; quiz = null; info = null; passoCorrente = null
        posizioneLavagna = 0
        visibili.clear(); lezione = null; collocata = null; collocataIn = null; avvisoVoce = null; spunti = emptyList()
        annotazioni.clear(); penna = false
    }

    fun elimina(l: Lezione) {
        scope.launch {
            archivio.elimina(l.id)
            if (lezione?.id == l.id) {
                salvaParzialeAnnullo = false
                richiesta?.cancel(); attesa = null; interrompi(); visibili.clear(); lezione = null; spunti = emptyList()
            }
            salvate = archivio.elenco()
        }
    }

    fun chiudi() {
        salvaParzialeAnnullo = false
        richiesta?.cancel()
        val daAttendere = listOfNotNull(lavoro, voceJob).distinct()
        interrompi()
        val voci = listOfNotNull(neurale, android).distinct()
        scope.cancel()
        if (daAttendere.none { it.isActive }) {
            voci.forEach { runCatching { it.chiudi() } }
            return
        }
        // Il motore vocale si chiude solo dopo che le coroutine in corso sono uscite.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            for (j in daAttendere) runCatching { j.join() }
            withContext(Dispatchers.Main.immediate) { voci.forEach { runCatching { it.chiudi() } } }
        }
    }
}
