package it.frumorn.tratto.scrittura

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Tratto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

/**
 * Trascrizione della scrittura a mano con ML Kit Digital Ink Recognition, tutta sul dispositivo.
 *
 * Il modello italiano ("it", circa 14 MB da scaricare) arriva da Google al primo uso con
 * [scaricaModello]; dopo si lavora senza rete. ML Kit non si inizializza piu' all'avvio dell'app
 * (il suo ContentProvider e' tolto nel manifest): lo si fa qui, al primo uso, fuori dal main thread.
 *
 * Solo nella versione completa: quella libera ha un Trascrittore con la stessa interfaccia che
 * non riconosce niente (ML Kit non e' software libero).
 */
object Trascrittore {
    const val LINGUA = "it"

    /** Il riconoscimento della scrittura c'e' in questa versione dell'app: la UI mostra le sue voci. */
    const val DISPONIBILE = true

    /** Stato del modello di riconoscimento. ML Kit non da' la percentuale del download. */
    sealed interface StatoModello {
        data object Assente : StatoModello
        data object InDownload : StatoModello
        data object Pronto : StatoModello
        data class Errore(val messaggio: String) : StatoModello
    }

    private val _stato = MutableStateFlow<StatoModello>(StatoModello.Assente)
    val stato: StateFlow<StatoModello> = _stato.asStateFlow()

    /** Il download continua anche se chi l'ha chiesto esce dalla schermata. */
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var scaricamento: Deferred<Boolean>? = null
    private val mutex = Mutex()

    @Volatile private var inizializzato = false
    private var riconoscitore: DigitalInkRecognizer? = null

    private val modello: DigitalInkRecognitionModel by lazy {
        val id = DigitalInkRecognitionModelIdentifier.fromLanguageTag(LINGUA) ?: DigitalInkRecognitionModelIdentifier.IT
        DigitalInkRecognitionModel.builder(id).build()
    }

    private suspend fun inizializza(context: Context) {
        if (inizializzato) return
        withContext(Dispatchers.IO) {
            synchronized(this@Trascrittore) {
                if (!inizializzato) {
                    MlKit.initialize(context.applicationContext)
                    inizializzato = true
                }
            }
        }
    }

    /** Vero se il modello italiano e' gia' sul dispositivo. Aggiorna [stato]. */
    suspend fun modelloPronto(context: Context): Boolean {
        inizializza(context)
        val pronto = RemoteModelManager.getInstance().isModelDownloaded(modello).attendi() == true
        _stato.value = when {
            pronto -> StatoModello.Pronto
            _stato.value == StatoModello.Pronto -> StatoModello.Assente
            else -> _stato.value
        }
        return pronto
    }

    /**
     * Scarica il modello italiano se manca e aspetta la fine; con [soloWifi] il download parte solo
     * sotto Wi-Fi (fino ad allora resta in attesa). Gli errori finiscono in [stato] come
     * [StatoModello.Errore]; restituisce vero se alla fine il modello e' pronto.
     */
    suspend fun scaricaModello(context: Context, soloWifi: Boolean = false): Boolean {
        inizializza(context)
        val lavoro = synchronized(this) {
            scaricamento?.takeIf { it.isActive } ?: ambito.async { scarica(soloWifi) }.also { scaricamento = it }
        }
        return lavoro.await()
    }

    private suspend fun scarica(soloWifi: Boolean): Boolean {
        val gestore = RemoteModelManager.getInstance()
        return try {
            if (gestore.isModelDownloaded(modello).attendi() == true) {
                _stato.value = StatoModello.Pronto
                return true
            }
            _stato.value = StatoModello.InDownload
            val condizioni = DownloadConditions.Builder().apply { if (soloWifi) requireWifi() }.build()
            gestore.download(modello, condizioni).attendi()
            _stato.value = StatoModello.Pronto
            true
        } catch (_: CancellationException) {
            // Solo se ML Kit annulla il download: questo ambito non viene mai cancellato.
            _stato.value = StatoModello.Assente
            false
        } catch (e: Exception) {
            _stato.value = StatoModello.Errore(e.message?.let { "Download del modello non riuscito: $it" } ?: "Download del modello non riuscito")
            false
        }
    }

    /**
     * Trascrive [tratti] (unita' di pagina) e restituisce il testo del candidato migliore, con le
     * righe separate da "\n". Le righe si riconoscono una alla volta, ognuna con il testo della
     * precedente come contesto. I tratti dell'evidenziatore si ignorano.
     *
     * @throws IllegalStateException se il modello non e' stato scaricato (vedi [scaricaModello]).
     */
    suspend fun trascrivi(context: Context, tratti: List<Tratto>): String =
        trascriviCandidati(context, tratti).joinToString("\n") { it.firstOrNull().orEmpty() }

    /**
     * Come [trascrivi], ma per ogni riga restituisce i candidati di ML Kit dal piu' probabile (al
     * massimo [MAX_CANDIDATI]), cosi' l'utente puo' scegliere la lettura giusta.
     *
     * @throws IllegalStateException se il modello non e' stato scaricato (vedi [scaricaModello]).
     */
    suspend fun trascriviCandidati(context: Context, tratti: List<Tratto>): List<List<String>> {
        val scritti = tratti.filter { it.penna != Penna.EVIDENZIATORE && it.quanti > 0 }
        if (scritti.isEmpty()) return emptyList()
        inizializza(context)
        return mutex.withLock {
            if (!modelloPronto(context)) throw IllegalStateException("Il modello per la scrittura in italiano non e' ancora scaricato")
            val client = client()
            val righe = Righe.dividi(scritti)
            // L'area di scrittura dice al modello quanto e' grande la scrittura rispetto alla riga
            // (serve a distinguere "o" da "O"): si usa la distanza tipica tra le righe, o con una
            // riga sola tre volte l'altezza delle minuscole, come su un quaderno a righe.
            val interlinea = if (righe.size > 1) {
                Righe.mediana(righe.zipWithNext { a, b -> b.centro - a.centro })
            } else 3f * BellaScrittura.altezzaXStimata(scritti)
            val testi = ArrayList<List<String>>()
            var precedente = ""
            for (riga in righe) {
                val altezza = max(riga.altezza, interlinea)
                val contesto = RecognitionContext.builder()
                    // Il testo prima dell'inchiostro; lo spazio finale dice che la riga nuova inizia una parola.
                    .setPreContext(if (precedente.isEmpty()) "" else "$precedente ".takeLast(20))
                    .setWritingArea(WritingArea(riga.larghezza.coerceAtLeast(1f), altezza.coerceAtLeast(1f)))
                    .build()
                val risultato = client.recognize(inchiostro(riga.tratti, riga.sinistra, riga.alto - (altezza - riga.altezza) / 2f), contesto).attendi()
                val candidati = risultato.candidates
                    .map { it.text.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .take(MAX_CANDIDATI)
                    .ifEmpty { listOf("") }
                testi += candidati
                if (candidati.first().isNotEmpty()) precedente = candidati.first()
            }
            testi
        }
    }

    /**
     * Riconosce una riga (una parola o una frase intera) scelta con il doppio tocco. I tratti
     * arrivano nell'ordine di scrittura e formano una sola area di scrittura: le parole restano
     * unite in un testo continuo, senza righe aggiunte dal raggruppamento. Il risultato viene
     * normalizzato con [Raggruppamento.normalizzaRiga].
     * Il percorso del lazo continua a usare [trascrivi]/[trascriviCandidati].
     */
    suspend fun trascriviRiga(context: Context, tratti: List<Tratto>): String {
        val scritti = tratti.filter { it.penna != Penna.EVIDENZIATORE && it.quanti > 0 }
        if (scritti.isEmpty()) return ""
        inizializza(context)
        return mutex.withLock {
            if (!modelloPronto(context)) throw IllegalStateException("Il modello per la scrittura in italiano non e' ancora scaricato")
            val scatole = scritti.mapNotNull { Righe.scatola(it) }
            if (scatole.isEmpty()) return@withLock ""
            val sinistra = scatole.minOf { it.sinistra }
            val alto = scatole.minOf { it.alto }
            val larghezza = scatole.maxOf { it.destra } - sinistra
            val altezzaTratti = scatole.maxOf { it.basso } - alto
            val interlinea = 3f * BellaScrittura.altezzaXStimata(scritti)
            val altezza = max(altezzaTratti, interlinea)
            val contesto = RecognitionContext.builder()
                .setPreContext("")
                .setWritingArea(WritingArea(larghezza.coerceAtLeast(1f), altezza.coerceAtLeast(1f)))
                .build()
            val risultato = client().recognize(
                inchiostro(scritti, sinistra, alto - (altezza - altezzaTratti) / 2f),
                contesto,
            ).attendi()
            Raggruppamento.normalizzaRiga(risultato.candidates.map { it.text }.firstOrNull { it.isNotBlank() }.orEmpty())
        }
    }

    /** Quante letture alternative si mostrano per ogni riga. */
    private const val MAX_CANDIDATI = 5

    /**
     * Riconosce [tratti] come una sola riga, nell'ordine dato, e restituisce tutti i candidati
     * di ML Kit dal piu' probabile (serve alle note matematiche, che scelgono il primo candidato
     * che e' una formula valida). [preContesto] e' il testo scritto subito prima; [altezzaRiga]
     * l'altezza della riga su cui si scrive (0: quella dei tratti). Restituisce una lista vuota
     * se il modello non e' ancora scaricato: qui non si scarica niente.
     */
    suspend fun candidati(context: Context, tratti: List<Tratto>, preContesto: String = "", altezzaRiga: Float = 0f): List<String> {
        val scritti = tratti.filter { it.penna != Penna.EVIDENZIATORE && it.quanti > 0 }
        if (scritti.isEmpty()) return emptyList()
        inizializza(context)
        return mutex.withLock {
            if (!modelloPronto(context)) return@withLock emptyList()
            val scatole = scritti.mapNotNull { Righe.scatola(it) }
            val sinistra = scatole.minOf { it.sinistra }
            val alto = scatole.minOf { it.alto }
            val larghezza = scatole.maxOf { it.destra } - sinistra
            val altezzaTratti = scatole.maxOf { it.basso } - alto
            val altezza = max(altezzaTratti, altezzaRiga)
            val contesto = RecognitionContext.builder()
                .setPreContext(preContesto.takeLast(20))
                .setWritingArea(WritingArea(larghezza.coerceAtLeast(1f), altezza.coerceAtLeast(1f)))
                .build()
            val risultato = client().recognize(inchiostro(scritti, sinistra, alto - (altezza - altezzaTratti) / 2f), contesto).attendi()
            risultato.candidates.map { it.text }
        }
    }

    private fun client(): DigitalInkRecognizer =
        riconoscitore ?: DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(modello).build()).also { riconoscitore = it }

    /** Libera il riconoscitore (memoria nativa del modello); si ricrea da solo al prossimo uso. */
    suspend fun chiudi() = mutex.withLock {
        riconoscitore?.close()
        riconoscitore = null
    }

    /**
     * Tratti come Ink di ML Kit, con ([sinistra], [alto]) nell'origine dell'area di scrittura. I
     * tempi dei nostri tratti ripartono da 0 per ogni tratto: li si mette in fila con una pausa
     * di penna alzata.
     */
    private fun inchiostro(tratti: List<Tratto>, sinistra: Float, alto: Float): Ink {
        val ink = Ink.builder()
        var inizio = 0L
        for (t in tratti) {
            val tratto = Ink.Stroke.builder()
            val p = t.punti
            var ultimo = inizio
            for (i in 0 until t.quanti) {
                val o = i * Tratto.CAMPI
                ultimo = max(ultimo, inizio + p[o + 5].toLong())
                tratto.addPoint(Ink.Point.create(p[o] - sinistra, p[o + 1] - alto, ultimo))
            }
            ink.addStroke(tratto.build())
            inizio = ultimo + PAUSA_MS
        }
        return ink.build()
    }

    private const val PAUSA_MS = 120L

    /** Attende un Task di Play Services senza passare dal main thread. */
    private suspend fun <T> Task<T>.attendi(): T = suspendCancellableCoroutine { cont ->
        addOnCompleteListener({ it.run() }) { t ->
            when {
                t.isSuccessful -> cont.resume(t.result)
                t.isCanceled -> cont.cancel()
                else -> cont.resumeWithException(t.exception ?: IllegalStateException("Operazione di ML Kit non riuscita"))
            }
        }
    }
}
