package it.frumorn.tratto.ui.editor

import kotlin.math.abs

import it.frumorn.tratto.pdf.EsportaLibro
import it.frumorn.tratto.pdf.IndicePdf
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import android.content.Intent
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Foglio
import it.frumorn.tratto.data.VistaLibroSalvata
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.data.Segnalibro
import it.frumorn.tratto.editor.Anteprima
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.editor.EditorView
import it.frumorn.tratto.editor.StatoStrumenti
import it.frumorn.tratto.editor.FoglioView
import it.frumorn.tratto.editor.Lavagna
import it.frumorn.tratto.editor.QuadroLavagna
import it.frumorn.tratto.editor.VistaPaginaSalvata
import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.scrittura.BellaScrittura
import it.frumorn.tratto.scrittura.Stile
import it.frumorn.tratto.scrittura.Trascrittore
import it.frumorn.tratto.pdf.PdfSfondo
import it.frumorn.tratto.pdf.CopertinaPdf
import it.frumorn.tratto.pdf.RilevatoreCollegamentiPdf
import it.frumorn.tratto.pdf.RicercaTestoPdf
import it.frumorn.tratto.ui.libri.model.LayoutLibro
import it.frumorn.tratto.ui.libri.reader.MotorePdfLibro
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.RichiestaLezione
import it.frumorn.tratto.ui.RipresaLibro
import it.frumorn.tratto.ui.StatoApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Una nota aperta: tiene la vista di scrittura, gli strumenti e i salvataggi.
 * I tratti si salvano un secondo dopo l'ultima modifica e comunque alla chiusura.
 */
class SessioneEditor(private val stato: StatoApp, val id: String, private val context: Context) {
    val vista = EditorView(context)
    var documento by mutableStateOf<Documento?>(null)

    // Il lettore PDF possiede stato di navigazione, superfici e renderer; l'editor non ne gestisce più il ciclo di vita.
    var libro by mutableStateOf(false)
        private set
    private val lettoreLibro = LettoreLibro(
        context = context,
        idLibro = id,
        archivio = stato.archivio,
        preferenze = stato.preferenze,
        vistaPrincipale = vista,
        documento = { documento },
        configuraVista = { v, perAppunti -> configuraVista(v, perAppunti) },
        paginaPdfPronta = { onPaginaPdfPronta() },
        preparaRipiego = { alPronto -> preparaPdfSfondo(alPronto) },
    )
    val paginaLibro: Int get() = lettoreLibro.pagina
    val etichetteSegnalibri: Map<Int, String> get() = lettoreLibro.etichetteSegnalibri
    val preferenzaDoppiaPagina: Boolean? get() = lettoreLibro.doppiaPaginaPreferita
    private val layoutDoppioAttivo: Boolean get() = lettoreLibro.doppiaPaginaAttiva
    val vistaLibro: EditorView? get() = lettoreLibro.vistaDestra
    val motorePdfLibro: MotorePdfLibro? get() = lettoreLibro.motorePdf
    /** Errore che ha bloccato apertura del PDF in modalità libro (motore e ripiego non disponibili). */
    val erroreDocumentoPdfLibro: Boolean get() = lettoreLibro.erroreDocumentoPdf
    /** Pagine PDF che il motore del libro non è riuscito a disegnare. */
    val pagineFallitePdfLibro: Set<Int> get() = lettoreLibro.pagineFallitePdf
    val tentativiRenderingPdf: Int get() = lettoreLibro.tentativiRenderingPdf
    /** Pagina PDF che il renderer di ripiego (PdfSfondo) non è riuscito a disegnare, se nota. */
    var errorePaginaPdfSfondo by mutableStateOf<Int?>(null)
        private set
    // Appunti del libro: la nota collegata e il documento che si sta modificando.
    var infoAppunti by mutableStateOf<NotaInfo?>(null)
        private set
    private var docAppunti: Documento? = null
    val vistaAppuntiSx: EditorView? get() = lettoreLibro.appuntiSinistra
    val vistaAppuntiDx: EditorView? get() = lettoreLibro.appuntiDestra
    /** Il foglio di appunti sta sopra la pagina di sinistra / di destra e la copre. */
    var appuntiSx by mutableStateOf(false)
        private set
    var appuntiDx by mutableStateOf(false)
        private set

    /** Il pannello Appunti laterale viene creato solo quando l'utente lo apre. */
    var pannelloAppuntiAperto by mutableStateOf(stato.preferenze.pannelloAppuntiLibro(id))
        private set
    var larghezzaAppuntiDp by mutableFloatStateOf(stato.preferenze.larghezzaAppuntiLibro(id))
        private set
    private var aperturaPannelloAppunti: Job? = null
    private var salvataggioVistaLibro: Job? = null
    /** Cresce a ogni modifica degli appunti: i pallini «ha appunti» si aggiornano. */
    var versioneAppunti by mutableIntStateOf(0)
        private set
    /** Aggiorna i pannelli miniatura quando il renderer PDF completa una pagina richiesta. */
    var versioneMiniature by mutableIntStateOf(0)
        private set
    private var salvataggioAppunti: Job? = null
    /** Vero se l'ultima modifica e' negli appunti: e' il documento a cui si riferiscono annulla e ripeti. */
    private var ultimoSuAppunti by mutableStateOf(false)
        private set
    var strumenti by mutableStateOf(stato.preferenze.strumenti())
        private set
    var puoAnnullare by mutableStateOf(false)
        private set
    var puoRipetere by mutableStateOf(false)
        private set
    /** In modalita' libro con appunti presenti, «Appunti» o «Pagina»: dice cosa modificheranno Annulla e Ripeti. */
    val bersaglioCronologia: String? get() = etichettaCronologia(libro, infoAppunti != null, ultimoSuAppunti)
    var pagina by mutableIntStateOf(0)
        private set
    /** Contenuto e vista della lavagna per la mini-mappa; null se la nota non e' una lavagna. */
    var quadroLavagna by mutableStateOf<QuadroLavagna?>(null)
        private set
    /** I segnalibri della lavagna: nomi in punti della tela, ritrovabili da un elenco. */
    var segnalibriLavagna by mutableStateOf<List<Segnalibro>>(emptyList())

    /**
     * Segnalibro posizionato con lo strumento, in attesa del nome. Per la Lavagna conserva il punto
     * della tela; per il libro conserva la pagina del documento e la destinazione effettiva nel PDF.
     */
    data class BozzaSegnalibro(
        val x: Float,
        val y: Float,
        val schermoX: Float,
        val schermoY: Float,
        val libro: Boolean = false,
        val pagina: Int = -1,
        val pdfPagina: Int = -1,
    )
    var bozzaSegnalibro by mutableStateOf<BozzaSegnalibro?>(null)
        private set

    /** Vero se sulla lavagna si mostra il riquadro tratteggiato dell'area A4 di riferimento. */
    private var riquadroA4Stato by mutableStateOf(stato.preferenze.riquadroA4)
    var riquadroA4: Boolean
        get() = riquadroA4Stato
        set(v) { riquadroA4Stato = v; vista.foglio.mostraRiquadroA4 = v; stato.preferenze.impostaRiquadroA4(v) }
    var pagine by mutableIntStateOf(1)
        private set
    var selezione by mutableStateOf(false)
        private set
    var ultimoScorrimento by mutableStateOf(0L)
        private set
    var titolo by mutableStateOf("")
        private set
    var linkInAttesa by mutableStateOf<android.net.Uri?>(null)
    var contenutoQrInAttesa by mutableStateOf<String?>(null)
    /** Punto dello schermo toccato per il collegamento o il QR: il pannello nasce da li'. */
    var puntoCollegamento by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    /** Rettangolo del numero di pagina toccato: «Vai a pagina» nasce da li'. */
    var ancoraVaiPagina by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)

    /** L'oggetto (immagine o casella di testo) selezionato con un tocco, per la sua barra. */
    var oggetto by mutableStateOf<it.frumorn.tratto.data.Oggetto?>(null)
        private set
    /** Cresce a ogni cambio dell'oggetto selezionato, anche quando resta uguale (ordine di disegno). */
    var versioneOggetto by mutableIntStateOf(0)
        private set
    /** Il campo della casella di testo che si sta scrivendo, o null. */
    var campoTesto by mutableStateOf<it.frumorn.tratto.editor.CampoTesto?>(null)
        private set
    /** Il formato sotto il cursore della casella in modifica (per i pulsanti della barra del testo). */
    var formato by mutableStateOf(it.frumorn.tratto.data.Formato())
        private set
    /** Dove si e' tenuto premuto il dito (sullo schermo) per il menu incolla/inserisci, o null. */
    var menuContestuale by mutableStateOf<androidx.compose.ui.geometry.Offset?>(null)
    /** Il dito scrive come la penna (preferenza, cambiata dalla tavolozza). */
    var disegnaConDita by mutableStateOf(stato.preferenze.disegnaConDita)
        private set

    private val bloccoPdf = Any()
    private var pdf: PdfSfondo? = null
    /** Vero se la nota ha un PDF: non dipende dal renderer di sfondo, che in libro può non essere aperto. */
    @Volatile
    private var conPdf = false
    private var rilevatoreCollegamentiPdf: RilevatoreCollegamentiPdf? = null
    private var salvataggio: Job? = null
    @Volatile
    private var chiusa = false

    /** Il risultato proposto accanto a un calcolo non ancora chiuso dall'uguale. */
    val suggerimento = SuggerimentoCalcolo(context.applicationContext, stato.preferenze, stato.scope)

    init {
        vista.strumenti = strumenti
        vista.cancellaScarabocchio = { stato.preferenze.cancellaScarabocchio }
        vista.raddrizzaForme = { stato.preferenze.raddrizzaForme }
        vista.doppioTocco = { stato.preferenze.doppioTocco }
        if (Trascrittore.DISPONIBILE) vista.alDoppioTocco = { p, tratti, ids, box -> convertiInTesto(vista, p, tratti, ids, box) }
        vista.gommaFinita = {
            if (stato.preferenze.gommaUnaVolta) cambiaStrumenti(strumenti.copy(strumento = it.frumorn.tratto.editor.Strumento.PENNA))
        }
        vista.caratterePredefinito = { stato.preferenze.carattereTesto }
        vista.disegnaConDita = stato.preferenze.disegnaConDita
        // Ogni modifica (anche la gomma o il lazo) toglie il suggerimento: se serve lo ripropone il tratto nuovo.
        vista.alTratto = { suggerimento.nascondi(); aggiornaStato(); programmaSalvataggio() }
        vista.alCambioSelezione = {
            selezione = it
            // Senza selezione il pannello della trascrizione non ha piu' senso.
            if (!it && trascrizione !is Trascrizione.InCorso) trascrizione = null
        }
        vista.alCambioPagina = { pagina = it; ultimoScorrimento = System.currentTimeMillis() }
        vista.alTrattiFiniti = { p, nuovi -> if (strumenti.autoTesto) autoTratti(vista, p, nuovi) else calcola(vista, p, nuovi) }
        vista.alTiraPagina = { if (Lavagna.comandiPagina(libro = false, lavagna = lavagna)) aggiungiPagina() }
        vista.alPennaGiu = { suggerimento.nascondi(); autoLavoro?.cancel() }
        vista.alMovimento = {
            if (suggerimento.proposta != null) suggerimento.nascondi()
            programmaSalvataggioVistaLibro()
            aggiornaQuadroLavagna()
        }
        vista.alCambioOggetto = { oggetto = it; versioneOggetto++ }
        vista.alCampoTesto = { c ->
            campoTesto = c
            if (c != null) {
                c.alCambioFormato = { formato = it }
                formato = c.formato()
            }
        }
        vista.alPressioneLunga = { x, y -> menuContestuale = androidx.compose.ui.geometry.Offset(x, y) }
        vista.alToccaLink = { paginaPdf, x, y, schermoX, schermoY -> toccaCollegamentoPdf(paginaPdf, x, y, schermoX, schermoY) }
        vista.alToccaSegnalibro = { x, y -> segnalibroDaTocco(vista, x, y) }
        vista.foglio.mostraRiquadroA4 = riquadroA4
        applicaColori()
    }

    /** Accende o spegne "disegna con il dito" (un dito scrive, due scorrono e zoomano). */
    fun alternaDita() {
        val v = !disegnaConDita
        disegnaConDita = v
        vista.disegnaConDita = v
        lettoreLibro.impostaDita(v)
        stato.preferenze.impostaDita(v)
    }

    /** Oggetti della pagina: immagini, caselle di testo, appunti (vedi OggettiSessione.kt). */
    val oggetti = OggettiSessione(this, stato, context.applicationContext)

    // ---- Modalita' libro: il lettore sceglie una o due pagine in base all'orientamento o alla preferenza salvata.
    // Ogni superficie mostra una sola pagina PDF; in doppia pagina le due viste restano sincronizzate.
    /** Vero se la nota e' un PDF: solo allora si puo' leggere come libro. */
    val haPdf: Boolean get() = conPdf

    /** Vero quando il lettore e' in modalita' schermo intero immersiva (senza interfaccia fissa). */
    var schermoInteroLibro by mutableStateOf(false)
        private set
    /** Vero quando in schermo intero sono richiamati i comandi (barre e tavolozza a comparsa). */
    var controlliLibroVisibili by mutableStateOf(false)
        private set

    fun impostaSchermoInteroLibro(attivo: Boolean) {
        if (!libro) return
        schermoInteroLibro = attivo
        controlliLibroVisibili = false
    }

    fun impostaControlliLibroVisibili(visibili: Boolean) {
        if (libro && schermoInteroLibro) controlliLibroVisibili = visibili
    }

    /** Vero se la nota e' una lavagna infinita: una sola tela senza pagine. */
    val lavagna: Boolean get() = documento?.info?.lavagna == true

    val saltoPrecedenteLibro: Int? get() = lettoreLibro.saltoPrecedente

    fun vaiALibro(p: Int, daSalto: Boolean = false) {
        if (libro) ricordaPaginaOra()
        lettoreLibro.vai(p, numeroPagine, daSalto)
        // Girando pagina i fogli di appunti si richiudono: ogni pagina ha il suo.
        appuntiSx = false
        appuntiDx = false
    }

    fun tornaDaSalto() {
        ricordaPaginaOra()
        lettoreLibro.tornaDaSalto(numeroPagine)
        appuntiSx = false
        appuntiDx = false
    }

    fun annullaSalto() = lettoreLibro.annullaSalto()

    fun segnalaErrorePaginaPdf(pdfPagina: Int) = lettoreLibro.segnalaErrorePaginaPdf(pdfPagina)

    /** «Riprova» dopo un errore di rendering del PDF in modalità libro. */
    fun riprovaRenderingPdf() {
        errorePaginaPdfSfondo = null
        // Se il PDF è in mano al renderer di ripiego (il motore non si è aperto), lo si chiude:
        // il nuovo tentativo riparte dal motore e, se serve, riapre un ripiego pulito.
        if (libro && lettoreLibro.motorePdf == null) chiudiPdfSfondo()
        lettoreLibro.riprovaRenderingPdf()
    }

    /** Apre un link PDF, un URL scritto nella pagina o un QR toccato con lo strumento Mano/Link. */
    private fun toccaCollegamentoPdf(paginaPdf: Int, x: Float, y: Float, schermoX: Float, schermoY: Float) {
        // Il pannello del collegamento nasce dal punto toccato sullo schermo.
        puntoCollegamento = androidx.compose.ui.geometry.Offset(schermoX, schermoY)
        val motore = pdf
        if (motore != null) {
            usaCollegamentoPdf(motore, paginaPdf, x, y, chiudiDopo = null)
            return
        }
        if (!conPdf || chiusa) return
        if (!PdfSfondo.collegamentiDisponibili) {
            risolviCollegamentoStampato(paginaPdf, x, y)
            return
        }
        // In modalità libro il renderer di sfondo non è aperto: lo si crea solo per questo tocco
        // e lo si chiude appena il collegamento è stato letto.
        stato.scope.launch {
            var locale: PdfSfondo? = null
            var passato = false
            try {
                locale = withContext(Dispatchers.IO) {
                    runCatching { PdfSfondo(stato.archivio.filePdf(id), {}) }.getOrNull().also { locale = it }
                }
                if (chiusa) return@launch
                val sfondo = locale
                if (sfondo == null) {
                    risolviCollegamentoStampato(paginaPdf, x, y)
                } else {
                    passato = true
                    usaCollegamentoPdf(sfondo, paginaPdf, x, y, chiudiDopo = { runCatching { sfondo.close() } })
                }
            } finally {
                if (!passato) runCatching { locale?.close() }
            }
        }
    }

    private fun usaCollegamentoPdf(
        motore: PdfSfondo,
        paginaPdf: Int,
        x: Float,
        y: Float,
        chiudiDopo: (() -> Unit)?,
    ) {
        // I link incorporati nelle annotazioni del PDF sono preferiti: sono precisi e non
        // richiedono scansioni. In caso contrario si controllano URL testuali e QR localmente.
        if (!PdfSfondo.collegamentiDisponibili) {
            chiudiDopo?.invoke()
            risolviCollegamentoStampato(paginaPdf, x, y)
            return
        }
        motore.collegamento(paginaPdf, x, y) { collegamento ->
            chiudiDopo?.invoke()
            vista.post {
                if (chiusa) return@post
                when (collegamento) {
                    is PdfSfondo.Collegamento.Interno -> {
                        val destinazione = documento?.pagine?.indexOfFirst { it.pagina.pdfPagina == collegamento.pagina }
                            ?.takeIf { it >= 0 } ?: collegamento.pagina
                        if (destinazione in 0 until numeroPagine) {
                            if (libro) vaiALibro(destinazione, daSalto = true)
                            else vista.foglio.vaiAPagina(destinazione)
                            // Se la destinazione cade sulla pagina destra dello spread, usa la sua vista.
                            val vistaDestinazione = if (
                                libro && layoutDoppioAttivo &&
                                destinazione == sinistraDi(destinazione, true) + 1
                            ) vistaLibro ?: vista else vista
                            vistaDestinazione.post {
                                if (!chiusa && documento?.pagine?.getOrNull(destinazione)?.pagina?.pdfPagina == collegamento.pagina) {
                                    vistaDestinazione.foglio.vaiAllaPosizione(destinazione, collegamento.x, collegamento.y)
                                    if (libro) ricordaPagina()
                                }
                            }
                        }
                    }
                    is PdfSfondo.Collegamento.Esterno -> {
                        if (collegamento.uri.scheme.equals("http", true) || collegamento.uri.scheme.equals("https", true)) {
                            linkInAttesa = collegamento.uri
                        } else {
                            android.widget.Toast.makeText(context, "Questo tipo di collegamento non è supportato.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    null -> risolviCollegamentoStampato(paginaPdf, x, y)
                }
            }
        }
    }

    /** Cerca URL scritti nella pagina o QR senza usare il renderer di sfondo. */
    private fun risolviCollegamentoStampato(paginaPdf: Int, x: Float, y: Float) {
        val pagina = documento?.pagine?.firstOrNull { it.pagina.pdfPagina == paginaPdf }?.pagina
        val altezza = pagina?.altezza ?: (Foglio.ALTEZZA)
        val rilevatore = rilevatoreCollegamentiPdf ?: runCatching {
            RilevatoreCollegamentiPdf(context, stato.archivio.filePdf(id)).also {
                rilevatoreCollegamentiPdf = it
            }
        }.getOrNull()
        rilevatore?.cerca(paginaPdf, x, y, altezza) { trovato ->
            if (chiusa || trovato == null) return@cerca
            if (trovato.uriWeb != null) {
                linkInAttesa = trovato.uriWeb
            } else if (trovato.codiceQr) {
                contenutoQrInAttesa = trovato.contenuto
            }
        }
    }

    fun annullaLinkEsterno() { linkInAttesa = null; puntoCollegamento = null }

    fun chiudiContenutoQr() { contenutoQrInAttesa = null; puntoCollegamento = null }

    fun copiaContenutoQr() {
        val testo = contenutoQrInAttesa ?: return
        val appunti = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        appunti?.setPrimaryClip(ClipData.newPlainText("Contenuto QR", testo))
        contenutoQrInAttesa = null
        puntoCollegamento = null
        android.widget.Toast.makeText(context, "Contenuto QR copiato", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun apriLinkEsterno() {
        val uri = linkInAttesa ?: return
        linkInAttesa = null
        puntoCollegamento = null
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            android.widget.Toast.makeText(context, "Non riesco ad aprire questo collegamento.", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    /** Si ricorda l'ultima pagina letta dopo una pausa nella navigazione. */
    fun ricordaPagina() = lettoreLibro.ricordaPagina()

    /**
     * Salva subito la pagina che si sta leggendo, senza attendere il ritardo di [ricordaPagina]: se la nota si chiude
     * o si esce dal libro prima di quel ritardo, la posizione andrebbe persa e la nota si riaprirebbe dall'inizio.
     * In libro e' la pagina in primo piano; fuori dal libro e' quella della vista normale.
     */
    fun ricordaPaginaOra() {
        if (documento == null) return
        val p = if (libro) paginaLibro else vista.foglio.paginaCorrente()
        if (libro) salvaVistaLibroOra()
        lettoreLibro.ricordaPagina(p)
    }

    /** Salva lo zoom della pagina in primo piano dopo una breve pausa nel gesto. */
    private fun programmaSalvataggioVistaLibro() {
        if (!libro || chiusa) return
        salvataggioVistaLibro?.cancel()
        salvataggioVistaLibro = stato.scope.launch {
            delay(450)
            salvaVistaLibroOra()
        }
    }

    private fun vistaCheMostraLaPagina(p: Int): EditorView? = when {
        vista.foglio.soloPagina == p -> vista
        vistaLibro?.foglio?.soloPagina == p -> vistaLibro
        else -> null
    }

    private fun salvaVistaLibroOra() {
        if (!libro) return
        salvataggioVistaLibro?.cancel()
        val p = paginaLibro
        val vistaAttiva = vistaCheMostraLaPagina(p) ?: return
        val salvata = vistaAttiva.foglio.salvaVistaPagina() ?: return
        stato.preferenze.salvaVistaLibro(
            id,
            p,
            VistaLibroSalvata(salvata.zoomRelativo, salvata.centroX / FoglioView.LARGHEZZA, salvata.centroY / (documento?.pagine?.getOrNull(p)?.pagina?.altezza ?: 1f)),
        )
    }

    /** Ripristina la porzione della pagina dopo che il pannello Android è stato misurato. */
    fun ripristinaVistaLibro(p: Int) {
        if (!libro || p !in 0 until numeroPagine) return
        val salvata = stato.preferenze.vistaLibro(id, p) ?: return
        val viste = listOfNotNull(vista, vistaLibro)
        for (candidata in viste) {
            var tentativi = 0
            fun prova() {
                if (chiusa || !libro || paginaLibro != p) return
                if (candidata.width > 0 && candidata.height > 0 && candidata.foglio.soloPagina == p) {
                    val pagina = documento?.pagine?.getOrNull(p)?.pagina ?: return
                    candidata.foglio.ripristinaVistaPagina(
                        p,
                        VistaPaginaSalvata(
                            salvata.zoomRelativo,
                            salvata.centroX * FoglioView.LARGHEZZA,
                            salvata.centroY * pagina.altezza,
                        ),
                    )
                } else if (tentativi++ < 12) {
                    candidata.postOnAnimation { prova() }
                }
            }
            candidata.post { prova() }
        }
    }

    /** Con il dito si scrive: allora girare pagina con uno scorrimento non e' possibile. */
    val ditoScrive: Boolean get() = stato.preferenze.disegnaConDita

    // ---- Segnalibri e numeri di pagina stampati
    val segnalibri: Set<Int> get() = lettoreLibro.segnalibri
    /** Pagine del PDF prima della pagina «1» stampata. */
    val scartoNumeri: Int get() = lettoreLibro.scartoNumeri

    fun nomePagina(p: Int): String = lettoreLibro.nomePagina(p)
    fun impostaScarto(v: Int) = lettoreLibro.impostaScarto(v)
    fun vaiAStampata(n: Int, daSalto: Boolean = false) = lettoreLibro.vaiAStampata(n, numeroPagine, daSalto)
    fun alternaSegnalibro(pagine: List<Int>) {
        val prima = pagine.firstOrNull() ?: return
        val pdfPagina = documento?.pagine?.getOrNull(prima)?.pagina?.pdfPagina ?: -1
        lettoreLibro.alternaSegnalibro(pagine, numeroPagine, pdfPagina)
    }
    fun aggiungiSegnalibroLibro(pagina: Int, pdfPagina: Int, nome: String): Boolean =
        lettoreLibro.aggiungiSegnalibro(pagina, pdfPagina, nome, numeroPagine)
    fun rinominaSegnalibroLibro(pagina: Int, nome: String): Boolean =
        lettoreLibro.rinominaSegnalibro(pagina, nome)
    fun togliSegnalibro(p: Int) = lettoreLibro.togliSegnalibro(p)
    fun etichettaSegnalibro(p: Int): String? = lettoreLibro.etichettaSegnalibro(p)
    fun impostaEtichettaSegnalibro(p: Int, valore: String) = lettoreLibro.impostaEtichettaSegnalibro(p, valore)

    /** Porta il lettore alla pagina del segnalibro, seguendo la sua destinazione effettiva nel PDF. */
    fun vaiAlSegnalibroLibro(pagina: Int) {
        val pdf = lettoreLibro.destinazioneSegnalibro(pagina)
        val destinazione = if (pdf != null && pdf >= 0) {
            documento?.pagine?.indexOfFirst { it.pagina.pdfPagina == pdf }?.takeIf { it >= 0 } ?: pagina
        } else pagina
        if (destinazione in 0 until numeroPagine) vaiALibro(destinazione)
    }

    // ---- Indice del PDF e pagine con segni
    class Capitolo(val titolo: String, val pagina: Int, val livello: Int)

    class PaginaConSegni(val pagina: Int, val evidenziatore: Int, val penna: Int, val appunti: Boolean)

    /** I capitoli del PDF, se ne ha. Le pagine sono quelle della nota. */
    suspend fun capitoli(): List<Capitolo> = withContext(Dispatchers.IO) {
        val d = documento ?: return@withContext emptyList()
        val voci = runCatching { IndicePdf.leggi(context, stato.archivio.filePdf(id)) }.getOrDefault(emptyList())
        voci.mapNotNull { v ->
            val i = d.pagine.indexOfFirst { it.pagina.pdfPagina == v.pagina }.takeIf { it >= 0 } ?: v.pagina.takeIf { it < d.pagine.size }
            i?.let { Capitolo(v.titolo, it, v.livello) }
        }
    }

    /** Le pagine su cui hai scritto o sottolineato (nel libro o negli appunti). Il Boolean e' vero se tutte le pagine sono state lette. */
    fun pagineConSegni(): Pair<List<PaginaConSegni>, Boolean> {
        val d = documento ?: return emptyList<PaginaConSegni>() to true
        var tutte = true
        val elenco = ArrayList<PaginaConSegni>()
        for ((i, p) in d.pagine.withIndex()) {
            if (!p.caricata) { tutte = false; continue }
            val ev = p.tratti.count { it.penna == Penna.EVIDENZIATORE }
            val pe = p.tratti.size - ev
            val ap = haAppunti(i)
            if (ev + pe > 0 || ap) elenco += PaginaConSegni(i, ev, pe, ap)
        }
        return elenco to tutte
    }

    fun alternaLibro() {
        if (libro) { stato.preferenze.impostaApriComeLibro(id, false); esciDaLibro() }
        else { stato.preferenze.impostaApriComeLibro(id, true); entraInLibro() }
    }

    /**
     * L'altezza delle barre in alto (in pixel): la pagina parte sotto. Va data a tutte le viste del libro,
     * altrimenti la pagina di destra si centra su tutto lo schermo e finisce sotto la barra, piu' in alto e di misura diversa.
     */
    fun impostaSpazioSopra(px: Float) {
        vista.foglio.spazioSopra = px
        lettoreLibro.impostaSpazioSopra(px)
    }

    /** Una vista in piu': stessi strumenti e stessi salvataggi della principale. */
    private fun configuraVista(v: EditorView, perAppunti: Boolean) {
        v.strumenti = strumenti
        v.cancellaScarabocchio = { stato.preferenze.cancellaScarabocchio }
        v.raddrizzaForme = { stato.preferenze.raddrizzaForme }
        v.doppioTocco = { stato.preferenze.doppioTocco }
        v.caratterePredefinito = { stato.preferenze.carattereTesto }
        v.disegnaConDita = stato.preferenze.disegnaConDita
        v.foglio.mostraOmbraCarta = !perAppunti
        // Senza questo, quello che si scrive in questa vista non verrebbe salvato fino alla chiusura.
        v.alTratto = if (perAppunti) ({ alCambioAppunti() }) else ({ aggiornaStato(); programmaSalvataggio() })
        if (Trascrittore.DISPONIBILE) v.alDoppioTocco = { p, tratti, ids, box -> convertiInTesto(v, p, tratti, ids, box) }
        if (!perAppunti) v.alToccaLink = { paginaPdf, x, y, schermoX, schermoY -> toccaCollegamentoPdf(paginaPdf, x, y, schermoX, schermoY) }
        if (!perAppunti) v.alToccaSegnalibro = { x, y -> segnalibroDaTocco(v, x, y) }
        v.alTrattiFiniti = { p, nuovi -> if (strumenti.autoTesto) autoTratti(v, p, nuovi) else calcola(v, p, nuovi) }
        v.alPennaGiu = { suggerimento.nascondi(); autoLavoro?.cancel() }
        if (!perAppunti) v.alMovimento = { programmaSalvataggioVistaLibro() }
        v.foglio.spazioSopra = vista.foglio.spazioSopra
        copiaColori(v)
        // Lo strato dell'inchiostro a bassa latenza si prepara subito: se aspetta il primo tratto, quel tratto
        // compare in ritardo (o solo a penna alzata). Succedeva sulle viste extra del libro, mai preparate.
        v.post { v.preriscalda() }
        v.impostaMaschera(maschereBarre)
    }

    private var maschereBarre: List<android.graphics.RectF> = emptyList()

    /** Le barre coprono parte dello schermo: l'inchiostro in corso non ci disegna sopra, in tutte le viste aperte. */
    fun impostaMascheraTutte(rettangoli: List<android.graphics.RectF>) {
        // Nel libro la maschera si toglie: ritagliare l'inchiostro in corso con un percorso rende lo strato lento
        // (il tratto compare in ritardo), e li' le barre sono poche e piccole.
        val effettive = if (libro) emptyList() else rettangoli
        maschereBarre = effettive
        vista.impostaMaschera(effettive)
        lettoreLibro.impostaMaschera(effettive)
    }

    private fun entraInLibro() {
        val d = documento ?: return
        if (!conPdf) return

        val paginaIniziale = if (vista.foglio.soloPagina < 0 && vista.foglio.paginaCorrente() == 0) {
            stato.preferenze.paginaLibro(id).coerceIn(0, maxOf(0, numeroPagine - 1))
        } else {
            vista.foglio.paginaCorrente()
        }
        lettoreLibro.apri(paginaIniziale, numeroPagine)
        libro = true
        d.alCambio = {
            ultimoSuAppunti = false
            aggiornaStato()
            vista.foglio.postInvalidate()
            vistaLibro?.foglio?.postInvalidate()
        }
        preparaAppunti()
    }

    /** Aggiorna il layout del lettore e prepara le superfici necessarie. */
    fun preparaLayoutLibro(doppia: Boolean) {
        if (libro) lettoreLibro.preparaLayout(doppia, appuntiSx, appuntiDx)
    }

    fun impostaPreferenzaDoppiaPagina(doppia: Boolean) {
        lettoreLibro.impostaDoppiaPagina(doppia, appuntiSx, appuntiDx)
    }

    private fun esciDaLibro() {
        // Si salva subito la pagina letta: il salvataggio ritardato di LibroUi puo' non arrivare fare in tempo.
        ricordaPaginaOra()
        schermoInteroLibro = false
        controlliLibroVisibili = false
        if (bozzaSegnalibro?.libro == true) bozzaSegnalibro = null
        libro = false
        appuntiSx = false
        appuntiDx = false
        // Il motore del libro e la sua vista destra non servono più nel foglio normale.
        lettoreLibro.chiudi()
        errorePaginaPdfSfondo = null
        documento?.alCambio = { aggiornaStato() }
        val esistente = pdf
        if (esistente != null) {
            vista.foglio.pdf = esistente
            vista.foglio.rifaiCache()
        } else if (conPdf) {
            // Il renderer di sfondo è stato chiuso durante la lettura: lo si riapre fuori dal thread UI.
            stato.scope.launch {
                val sfondo = withContext(Dispatchers.IO) { apriPdfSfondo() }
                if (chiusa) return@launch
                if (!libro) {
                    vista.foglio.pdf = sfondo
                    vista.foglio.rifaiCache()
                    vista.foglio.invalidate()
                } else if (lettoreLibro.motorePdf != null) {
                    // Rientrato in libro mentre il foglio si preparava: il motore basta.
                    chiudiPdfSfondo()
                }
            }
        }
        vista.foglio.mostraTuttePagine()
        vista.foglio.vaiAPagina(paginaLibro)
        salvaAppuntiOra()
    }

    /** Restituisce le superfici effettivamente visibili sui due lati. */
    private fun visteAttiveLibro(): Pair<EditorView?, EditorView?> =
        lettoreLibro.visteAttive(appuntiSx, appuntiDx)

    /** Aggiorna il collegamento tra le superfici attive. */
    private fun collegaVisteAttiveLibro() =
        lettoreLibro.collegaVisteAttive(appuntiSx, appuntiDx)

    /** Segnala alle due pagine che il pinch e' gestito una sola volta dal contenitore della doppia pagina. */
    fun iniziaZoomLibroDoppia() {
        val (sx, dx) = visteAttiveLibro()
        sx?.gestisciZoomDoppiaEsterno(true)
        dx?.gestisciZoomDoppiaEsterno(true)
    }

    fun fineZoomLibroDoppia() {
        val (sx, dx) = visteAttiveLibro()
        sx?.gestisciZoomDoppiaEsterno(false)
        dx?.gestisciZoomDoppiaEsterno(false)
    }

    /**
     * Applica un solo gesto alla doppia pagina. Le coordinate x sono relative all'intera riga,
     * non al singolo pannello. fuocoX/fuocoY sono il centro precedente del pinch; lo spostamento
     * porta quel centro nella nuova posizione senza applicare due volte la traslazione.
     */
    fun zoomLibroDoppia(
        fattore: Float, fuocoX: Float, fuocoY: Float,
        spostaX: Float, spostaY: Float, larghezzaPannello: Float,
    ) {
        val (sx, dx) = visteAttiveLibro()
        val sinistraValida = sx != null && sx.visibility == View.VISIBLE && sx.foglio.soloPagina >= 0
        val destraValida = dx != null && dx.visibility == View.VISIBLE && dx.foglio.soloPagina >= 0
        val origine = when {
            sinistraValida -> sx
            destraValida -> dx
            else -> null
        } ?: return
        // La vista sinistra usa l'origine della riga; se e' vuota (copertina), si usa quella destra.
        val fuocoLocaleX = if (sinistraValida) fuocoX else fuocoX - larghezzaPannello
        origine.foglio.zoom(fattore, fuocoLocaleX, fuocoY, spostaX, spostaY)
    }

    private fun copiaColori(v: EditorView) {
        v.foglio.colorePagina = vista.foglio.colorePagina
        v.foglio.coloreScrivania = vista.foglio.coloreScrivania
        v.foglio.coloreRighe = vista.foglio.coloreRighe
        v.foglio.coloreAccento = vista.foglio.coloreAccento
        v.foglio.invalidate()
    }

    private fun copiaColoriLibro() = lettoreLibro.copiaColori()

    // ---- Appunti del libro (il foglio sopra la pagina)

    val pagineAppunti: Int get() = docAppunti?.pagine?.size ?: 0

    /** Carica gli appunti solo se esistono già: aprire un PDF non deve creare una nota aggiuntiva. */
    private fun preparaAppunti() {
        val esistente = docAppunti
        if (esistente != null) {
            // Rientrando in libro le superfici degli appunti sono state liberate: si ricollegano.
            lettoreLibro.preparaAppunti(esistente, appuntiSx, appuntiDx)
            return
        }
        stato.scope.launch {
            val coppia = withContext(Dispatchers.IO) {
                val idAppunti = stato.archivio.note.value.firstOrNull { it.id == id }?.appuntiId ?: return@withContext null
                val info = stato.archivio.note.value.firstOrNull { it.id == idAppunti } ?: return@withContext null
                info to Documento(stato.archivio, info).also { it.apri() }
            } ?: return@launch
            if (chiusa || docAppunti != null) return@launch
            val (info, d) = coppia
            docAppunti = d
            d.alCambio = { alCambioAppunti() }
            lettoreLibro.preparaAppunti(d, appuntiSx, appuntiDx)
            infoAppunti = info
            collegaVisteAttiveLibro()
        }
    }

    /** Crea gli appunti solo su richiesta, oppure riapre quelli già collegati al PDF. */
    fun apriOCreaAppunti(apri: (NotaInfo) -> Unit) {
        stato.scope.launch {
            val info = withContext(Dispatchers.IO) {
                val idAppunti = stato.archivio.note.value.firstOrNull { it.id == id }?.appuntiId
                val esistenti = idAppunti?.let { collegato -> stato.archivio.note.value.firstOrNull { it.id == collegato } }
                esistenti ?: stato.archivio.appuntiDelLibro(id)
            } ?: return@launch
            apri(info)
            stato.libroDaRiprendere = if (libro) RipresaLibro(id, paginaLibro, vista.foglio.salvaVistaPagina()) else null
        }
    }

    private fun alCambioAppunti() {
        ultimoSuAppunti = true
        versioneAppunti++
        docAppunti?.let { puoAnnullare = it.puoAnnullare; puoRipetere = it.puoRipetere }
        vistaAppuntiSx?.foglio?.postInvalidate()
        vistaAppuntiDx?.foglio?.postInvalidate()
        salvataggioAppunti?.cancel()
        salvataggioAppunti = stato.scopeSalvataggi.launch {
            delay(1000)
            val d = docAppunti ?: return@launch
            val riuscito = runCatching { d.salva() }
                .onFailure { android.util.Log.e("Editor", "Salvataggio appunti non riuscito", it) }
                .isSuccess
            if (!riuscito) withContext(Dispatchers.Main.immediate) {
                stato.salvataggioFallito { salvaAppuntiDopoErrore(d) }
            }
        }
    }

    /** Salva subito gli appunti se sono cambiati, senza aspettare il ritardo di un secondo (app in pausa). */
    private fun salvaAppuntiSubito() {
        val d = docAppunti ?: return
        if (!d.modificato) return
        salvataggioAppunti?.cancel()
        salvataggioAppunti = stato.scopeSalvataggi.launch {
            val riuscito = runCatching { d.salva() }
                .onFailure { android.util.Log.e("Editor", "Salvataggio appunti non riuscito", it) }
                .isSuccess
            if (!riuscito) withContext(Dispatchers.Main.immediate) {
                stato.salvataggioFallito { salvaAppuntiDopoErrore(d) }
            }
        }
    }

    /** Salva gli appunti e ne aggiorna la copertina (all'uscita dalla modalita' libro e alla chiusura della nota). */
    private fun salvaAppuntiOra() {
        val d = docAppunti ?: return
        salvataggioAppunti?.cancel()
        salvataggioAppunti = stato.scopeSalvataggi.launch {
            val riuscito = runCatching { d.salva() }
                .onFailure { android.util.Log.e("Editor", "Salvataggio appunti non riuscito", it) }
                .isSuccess
            if (!riuscito) {
                withContext(Dispatchers.Main.immediate) { stato.salvataggioFallito { salvaAppuntiDopoErrore(d) } }
                return@launch
            }
            val pronta = runCatching { Anteprima.crea(stato.archivio, d, null) }.getOrDefault(false)
            withContext(Dispatchers.Main.immediate) {
                stato.salvataggioRiuscito()
                if (pronta) stato.segnalaAnteprimaAggiornata(d.info.id)
            }
        }
    }

    /** Nuovo tentativo degli appunti falliti, su richiesta dell'avviso «Riprova». */
    private fun salvaAppuntiDopoErrore(d: Documento) {
        salvataggioAppunti?.cancel()
        salvataggioAppunti = stato.scopeSalvataggi.launch {
            val riuscito = runCatching { d.salva() }
                .onFailure { android.util.Log.e("Editor", "Salvataggio appunti non riuscito", it) }
                .isSuccess
            withContext(Dispatchers.Main.immediate) {
                if (riuscito) stato.salvataggioRiuscito()
                else stato.salvataggioFallito { salvaAppuntiDopoErrore(d) }
            }
        }
    }

    fun alternaAppunti(destra: Boolean) {
        if (docAppunti == null) return
        if (destra) appuntiDx = !appuntiDx else appuntiSx = !appuntiSx
        collegaVisteAttiveLibro()
    }

    /**
     * Apre o chiude il pannello laterale. La prima apertura crea gli Appunti soltanto su richiesta,
     * riutilizzando quelli già collegati al libro. Non crea una nota autonoma nella libreria.
     */
    fun apriChiudiPannelloAppunti() {
        if (pannelloAppuntiAperto) {
            pannelloAppuntiAperto = false
            stato.preferenze.salvaPannelloAppuntiLibro(id, false)
            return
        }
        docAppunti?.let { documento ->
            pannelloAppuntiAperto = true
            stato.preferenze.salvaPannelloAppuntiLibro(id, true)
            caricaPaginaAppunti(paginaLibro)
            return
        }
        if (aperturaPannelloAppunti?.isActive == true) return
        aperturaPannelloAppunti = stato.scope.launch {
            val coppia = withContext(Dispatchers.IO) {
                val info = stato.archivio.appuntiDelLibro(id) ?: return@withContext null
                val documento = Documento(stato.archivio, info).also { it.apri() }
                info to documento
            } ?: return@launch
            if (chiusa) return@launch
            val (info, documento) = coppia
            withContext(Dispatchers.IO) {
                documento.pagine.getOrNull(paginaLibro)?.let(documento::caricaTratti)
            }
            if (chiusa) return@launch
            docAppunti = documento
            documento.alCambio = { alCambioAppunti() }
            lettoreLibro.preparaAppunti(documento, appuntiSx, appuntiDx)
            infoAppunti = info
            versioneAppunti++
            pannelloAppuntiAperto = true
            stato.preferenze.salvaPannelloAppuntiLibro(id, true)
        }
    }

    fun chiudiPannelloAppunti() {
        pannelloAppuntiAperto = false
        stato.preferenze.salvaPannelloAppuntiLibro(id, false)
    }

    fun aggiornaLarghezzaAppuntiDp(valore: Float, larghezzaMassimaDp: Float) {
        val minimo = minOf(220f, larghezzaMassimaDp.coerceAtLeast(0f))
        larghezzaAppuntiDp = valore.coerceIn(minimo, larghezzaMassimaDp.coerceAtLeast(minimo))
    }

    fun salvaLarghezzaAppuntiDp() {
        stato.preferenze.salvaLarghezzaAppuntiLibro(id, larghezzaAppuntiDp)
    }

    /** I tratti di una pagina di appunti si caricano quando serve: poi il pallino «ha appunti» e' esatto. */
    fun caricaPaginaAppunti(k: Int) {
        val d = docAppunti ?: return
        val p = d.pagine.getOrNull(k) ?: return
        if (p.caricata) return
        stato.scope.launch(Dispatchers.IO) {
            d.caricaTratti(p)
            versioneAppunti++
            vistaAppuntiSx?.foglio?.postInvalidate()
            vistaAppuntiDx?.foglio?.postInvalidate()
        }
    }

    fun haAppunti(k: Int): Boolean {
        if (versioneAppunti < 0) return false   // legge lo stato: chi chiama si ridisegna a ogni modifica
        val p = docAppunti?.pagine?.getOrNull(k) ?: return false
        return p.tratti.isNotEmpty() || p.oggetti.isNotEmpty()
    }

    // ---- Esportazione: le pagine che hanno appunti, ciascuna con il suo foglio di appunti accanto

    fun esportaLibroPdf(uri: android.net.Uri) {
        val d = documento ?: return
        stato.scope.launch {
            val esito = runCatching {
                withContext(Dispatchers.IO) {
                    d.salva()
                    docAppunti?.salva()
                    val info = stato.archivio.appuntiDelLibro(id) ?: throw IllegalStateException("Gli appunti non ci sono")
                    val appunti = docAppunti ?: Documento(stato.archivio, info).also { it.apri() }
                    val indici = EsportaLibro.pagineConAppunti(d, appunti)
                    if (indici.isNotEmpty()) {
                        // In modalità libro il renderer di sfondo non è aperto: se manca, se ne usa uno
                        // temporaneo per l'esportazione e lo si chiude subito dopo.
                        val sfondoEsistente = pdf
                        var sfondoTemporaneo: PdfSfondo? = null
                        try {
                            var sfondo = sfondoEsistente
                            val servePdf = indici.any { i ->
                                (d.pagine.getOrNull(i)?.pagina?.pdfPagina ?: -1) >= 0
                            }
                            if (sfondo == null && servePdf) {
                                val temporaneo = try {
                                    PdfSfondo(stato.archivio.filePdf(id), {})
                                } catch (e: Exception) {
                                    throw EsportazionePdfException(e)
                                }
                                sfondoTemporaneo = temporaneo
                                sfondo = temporaneo
                            }
                            val pronto = sfondo
                            if (pronto != null) {
                                // Anteprima.disegna usa pdf.immagine (non bloccante): prepara le pagine da esportare
                                // sia con il renderer esistente sia con quello temporaneo.
                                for (i in indici) {
                                    val pdfPagina = d.pagine.getOrNull(i)?.pagina?.pdfPagina ?: continue
                                    if (pdfPagina < 0) continue
                                    if (pronto.immagineAttesa(pdfPagina, LARGHEZZA_ESPORTA_PX) == null) {
                                        throw EsportazionePdfException()
                                    }
                                }
                            }
                            val uscita = context.contentResolver.openOutputStream(uri) ?: throw IllegalStateException("Non posso scrivere il file")
                            uscita.use { EsportaLibro.esporta(d, appunti, pronto, indici, it) }
                        } finally {
                            sfondoTemporaneo?.close()
                        }
                    }
                    indici.size
                }
            }
            val msg = esito.fold(
                { n -> if (n == 0) "Nessuna pagina ha appunti: non c'e' niente da esportare." else "PDF salvato: $n pagine con appunti." },
                { e ->
                    android.util.Log.e("Esporta", "Esportazione del libro non riuscita", e)
                    if (e is EsportazionePdfException) "Non riesco a preparare lo sfondo PDF del libro. Esportazione non riuscita."
                    else "Esportazione non riuscita. Controlla lo spazio libero e riprova."
                },
            )
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun applicaColori(scuro: Boolean = false, carta: Int = 0xFFFFFFFF.toInt(), scrivania: Int = 0xFFD9D8CE.toInt(), righe: Int = 0xFFE0DDD2.toInt()) {
        vista.foglio.colorePagina = carta
        vista.foglio.coloreScrivania = scrivania
        vista.foglio.coloreRighe = righe
        vista.foglio.coloreAccento = 0xFFFFCA26.toInt()
        vista.foglio.invalidate()
        copiaColoriLibro()
    }

    fun apri() {
        stato.scope.launch {
            // Se la nota si apre direttamente in modalità libro, il renderer di sfondo non serve:
            // durante la lettura usa e basta MotorePdfLibro. Si crea solo se serve (foglio o ripiego).
            val daAppunti = stato.libroApriPagina
            val maybeLibro = daAppunti != null || stato.preferenze.apriComeLibro(id)
            val apriComeLibro = maybeLibro
            val doc = withContext(Dispatchers.IO) {
                stato.archivio.caricaIndice()
                val info: NotaInfo = stato.archivio.note.value.find { it.id == id } ?: return@withContext null
                Documento(stato.archivio, info).also { d ->
                    d.apri()
                    val f = stato.archivio.filePdf(id)
                    conPdf = f.isFile
                    // La Nota di un tentativo si apre sempre come foglio normale con il PDF sotto,
                    // non in modalita' libro: si scrive direttamente sulle pagine della verifica.
                    val apriComeLibroQui = if (info.verificaId != null) false else apriComeLibro
                    if (conPdf && !apriComeLibroQui) apriPdfSfondo()
                    // La prima pagina subito, cosi' il primo fotogramma e' gia' completo.
                    d.pagine.firstOrNull()?.let { d.caricaTratti(it) }
                }
            } ?: return@launch
            if (chiusa) return@launch
            titolo = doc.info.titolo
            if (!apriComeLibro || doc.info.verificaId != null) vista.foglio.pdf = pdf
            vista.documento = doc
            doc.alCambio = { aggiornaStato() }
            documento = doc
            aggiornaStato()
            segnalibriLavagna = if (doc.info.lavagna) withContext(Dispatchers.IO) { stato.archivio.segnalibri(id) } else emptyList()
            aggiornaSegnalibriLavagna()
            vista.post { vista.preriscalda() }
            // Arrivati dagli appunti con «Vai al libro»: si apre direttamente in modalita' libro, su quella pagina.
            stato.libroApriPagina = null
            val vistaDaRipristinare = stato.libroApriVista
            stato.libroApriVista = null
            // La nota si riapre dalla pagina e dalla vista che si stavano leggendo, non dall'inizio.
            val ultima = stato.preferenze.paginaLibro(id).coerceIn(0, maxOf(0, doc.pagine.size - 1))
            if (conPdf) {
                // I libri sono libri: un PDF si apre subito in modalita' libro (a meno che non lo si sia lasciato come foglio normale).
                if (daAppunti != null) {
                    entraInLibro()
                    vaiALibro(daAppunti)
                    vistaDaRipristinare?.let { salvata ->
                        vista.postOnAnimation { if (!chiusa) vista.foglio.ripristinaVistaPagina(daAppunti, salvata) }
                    }
                } else if (apriComeLibro && doc.info.verificaId == null) entraInLibro()
            }
            if (!libro && ultima > 0) stato.scope.launch {
                // Il foglio puo' posizionare la pagina solo dopo la prima misura: prima, il primo layout
                // annullava lo scorrimento e la nota si apriva dall'inizio. Si aspetta la misura (con un limite).
                var giri = 0
                while (vista.foglio.height == 0 && giri++ < 60 && !chiusa) delay(50)
                withContext(Dispatchers.Main) { if (!libro && !chiusa) vista.foglio.vaiAPagina(ultima) }
            }
            // Le altre pagine in sottofondo. Si caricano tutte e poi si ridisegna una volta sola:
            // ridisegnare a ogni pagina caricata, con centinaia di pagine, rallentava l'apertura.
            withContext(Dispatchers.IO) {
                for (p in doc.pagine) {
                    if (chiusa) break
                    if (!p.caricata) doc.caricaTratti(p)
                }
            }
            if (!chiusa) vista.post { vista.ridisegna() }
        }
    }

    /** Chiamata da LettoreLibro quando il motore PDF ha finito l'apertura (riuscita o fallita). */
    private fun onPaginaPdfPronta() {
        versioneMiniature++
        // Se il motore del libro è aperto, il renderer di sfondo non serve più: si chiude subito.
        if (libro && lettoreLibro.motorePdf != null) chiudiPdfSfondo()
        if (libro) errorePaginaPdfSfondo = null
    }

    /** Fornisce il renderer di sfondo, creandolo se manca. [alPronto] viene chiamata sul thread UI. */
    private fun preparaPdfSfondo(alPronto: (PdfSfondo?) -> Unit) {
        if (chiusa) {
            alPronto(null)
            return
        }
        val esistente = synchronized(bloccoPdf) { pdf }
        if (esistente != null) {
            alPronto(esistente)
            return
        }
        stato.scope.launch {
            var creato: PdfSfondo? = null
            var consegnato = false
            try {
                creato = withContext(Dispatchers.IO) {
                    apriPdfSfondo().also { creato = it }
                }
                if (!chiusa) {
                    consegnato = true
                    alPronto(creato)
                }
            } finally {
                if (!consegnato && chiusa) {
                    runCatching { creato?.close() }
                    synchronized(bloccoPdf) { if (pdf === creato) pdf = null }
                }
            }
        }
    }

    /** Apre il PdfSfondo se manca. Restituisce null se il PDF non esiste o non si apre. */
    private fun apriPdfSfondo(): PdfSfondo? {
        synchronized(bloccoPdf) {
            pdf?.let { return it }
            val file = stato.archivio.filePdf(id)
            if (!file.isFile) return null
            val nuovo = runCatching {
                PdfSfondo(file, {
                    if (!chiusa) vista.post {
                        if (!chiusa) {
                            versioneMiniature++
                            vista.foglio.postInvalidate()
                        }
                    }
                }) { pagina ->
                    if (!chiusa) vista.post {
                        if (!chiusa) errorePaginaPdfSfondo = pagina
                    }
                }
            }.onFailure {
                android.util.Log.e("Editor", "Apertura del PDF di sfondo non riuscita", it)
            }.getOrNull() ?: return null
            if (chiusa) {
                runCatching { nuovo.close() }
                return null
            }
            pdf = nuovo
            return nuovo
        }
    }

    /** Chiude il renderer di sfondo e lo stacca dalle viste. Da chiamare sul thread UI. */
    private fun chiudiPdfSfondo() {
        val vecchio = synchronized(bloccoPdf) { pdf.also { pdf = null } } ?: return
        errorePaginaPdfSfondo = null
        vista.foglio.pdf = null
        vistaLibro?.foglio?.pdf = null
        vista.foglio.postInvalidate()
        vistaLibro?.foglio?.postInvalidate()
        runCatching { vecchio.close() }
    }

    private fun aggiornaStato() {
        val d = documento ?: return
        puoAnnullare = d.puoAnnullare
        puoRipetere = d.puoRipetere
        pagine = d.pagine.size
        pagina = vista.foglio.paginaCorrente()
        aggiornaQuadroLavagna(forza = true)
    }

    /** Ultimo quadro mostrato alla mini-mappa: serve a saltare gli aggiornamenti inutili. */
    private var quadroLavagnaPrecedente: QuadroLavagna? = null

    /**
     * Aggiorna i dati della mini-mappa (solo per la lavagna). Durante lo scorrimento e lo zoom si
     * aggiorna solo se la porzione visibile si e' mossa davvero (almeno mezzo per cento dell'area),
     * cosi' Compose non si ricompone a ogni fotogramma per un movimento di pochi pixel.
     */
    private fun aggiornaQuadroLavagna(forza: Boolean = false) {
        if (!lavagna) { quadroLavagna = null; quadroLavagnaPrecedente = null; return }
        val q = vista.foglio.quadroLavagna()
        val v = quadroLavagnaPrecedente
        if (!forza && q != null && v != null && q.stessoContenuto(v)) {
            val larghezzaContenuto = (q.contenutoDestra - q.contenutoSinistra).coerceAtLeast(1f)
            val altezzaContenuto = (q.contenutoBasso - q.contenutoAlto).coerceAtLeast(1f)
            val sogliaX = larghezzaContenuto * 0.02f
            val sogliaY = altezzaContenuto * 0.02f
            val fermo = abs(q.vistaSinistra - v.vistaSinistra) < sogliaX &&
                abs(q.vistaAlto - v.vistaAlto) < sogliaY &&
                abs(q.vistaDestra - v.vistaDestra) < sogliaX &&
                abs(q.vistaBasso - v.vistaBasso) < sogliaY &&
                abs(q.zoom - v.zoom) < 0.005f * v.zoom.coerceAtLeast(0.001f)
            if (fermo) return
        }
        quadroLavagnaPrecedente = q
        quadroLavagna = q
    }

    /** Vero se i due quadri descrivono la stessa area di contenuto. */
    private fun QuadroLavagna.stessoContenuto(o: QuadroLavagna): Boolean =
        contenutoSinistra == o.contenutoSinistra && contenutoAlto == o.contenutoAlto &&
            contenutoDestra == o.contenutoDestra && contenutoBasso == o.contenutoBasso

    /** Inquadra tutto il contenuto della lavagna infinita. */
    fun vediTutto() {
        if (lavagna) vista.foglio.vediTutto()
    }

    /** Aumenta o riduce lo zoom della lavagna attorno al centro della parte visibile. */
    fun zooma(fattore: Float) {
        if (lavagna) vista.foglio.zooma(fattore)
    }

    /** Porta al centro della vista il punto ([x], [y]) della tela della lavagna (dalla mini-mappa). */
    fun vaiAlPunto(x: Float, y: Float) {
        if (lavagna) vista.foglio.vaiAlPunto(x, y)
    }

    /**
     * Il tocco con lo strumento Segnalibro: sulla Lavagna salva il punto della tela, nel lettore
     * PDF salva la pagina toccata (sinistra o destra in doppia pagina) e la sua destinazione PDF.
     */
    private fun segnalibroDaTocco(v: EditorView, x: Float, y: Float) {
        val posizione = IntArray(2)
        v.getLocationInWindow(posizione)
        val schermoX = posizione[0] + x
        val schermoY = posizione[1] + y
        when {
            lavagna -> {
                val p = v.foglio.puntoSchermoInTela(x, y)
                bozzaSegnalibro = BozzaSegnalibro(p[0], p[1], schermoX, schermoY)
            }
            libro && conPdf -> {
                val doppia = layoutDoppioAttivo && vistaLibro != null
                val pagina = v.foglio.soloPagina.takeIf { it >= 0 }
                    ?: LayoutLibro.paginaDalTocco(
                        doppia = doppia,
                        sinistra = sinistraDi(paginaLibro, doppia),
                        pannelloDestro = v === vistaLibro,
                        paginaCorrente = paginaLibro,
                        numeroPagine = numeroPagine,
                    ) ?: return
                val pdfPagina = documento?.pagine?.getOrNull(pagina)?.pagina?.pdfPagina ?: -1
                bozzaSegnalibro = BozzaSegnalibro(0f, 0f, schermoX, schermoY, libro = true, pagina = pagina, pdfPagina = pdfPagina)
            }
        }
    }

    /** Conferma il segnalibro appena posizionato (nome vuoto: uno di serie). */
    fun confermaBozzaSegnalibro(nome: String) {
        val b = bozzaSegnalibro ?: return
        when {
            b.libro -> {
                if (!libro) { bozzaSegnalibro = null; return }
                aggiungiSegnalibroLibro(b.pagina, b.pdfPagina, nome)
                bozzaSegnalibro = null
            }
            lavagna -> {
                val pulito = nome.trim().ifBlank { "Segnalibro ${segnalibriLavagna.size + 1}" }.take(80)
                segnalibriLavagna = segnalibriLavagna + Segnalibro(it.frumorn.tratto.data.Archivio.nuovoId(), pulito, b.x, b.y)
                bozzaSegnalibro = null
                aggiornaSegnalibriLavagna()
                salvaSegnalibri()
            }
            else -> bozzaSegnalibro = null
        }
    }

    /** Chiude il segnalibro in attesa senza crearlo. */
    fun annullaBozzaSegnalibro() { bozzaSegnalibro = null }

    /** Toglie il segnalibro [id]. */
    fun eliminaSegnalibro(id: String) {
        if (!lavagna) return
        segnalibriLavagna = segnalibriLavagna.filterNot { it.id == id }
        aggiornaSegnalibriLavagna()
        salvaSegnalibri()
    }

    /** Cambia il nome del segnalibro [id]. */
    fun rinominaSegnalibro(id: String, nome: String) {
        if (!lavagna) return
        val pulito = nome.trim().take(80)
        if (pulito.isEmpty()) return
        segnalibriLavagna = segnalibriLavagna.map { if (it.id == id) it.copy(nome = pulito) else it }
        aggiornaSegnalibriLavagna()
        salvaSegnalibri()
    }

    /** Passa i segnalibri al foglio: entrano nell'area di «Vedi tutto» e della mini-mappa. */
    private fun aggiornaSegnalibriLavagna() {
        if (vista.documento?.info?.lavagna == true) {
            vista.foglio.segnalibri = segnalibriLavagna
            aggiornaQuadroLavagna()
        } else {
            vista.foglio.segnalibri = emptyList()
        }
    }

    /** Porta la vista sul segnalibro [id]. */
    fun vaiAlSegnalibro(id: String) {
        val b = segnalibriLavagna.firstOrNull { it.id == id } ?: return
        if (lavagna) vista.foglio.vaiAlSegnalibro(b.x, b.y)
    }

    // I segnalibri cambiano di rado: si scrivono subito su disco, senza aspettare il salvataggio automatico.
    @Volatile private var versioneSegnalibri = 0
    private val bloccoSegnalibri = Any()
    private fun salvaSegnalibri() {
        val lista = segnalibriLavagna
        val nota = id
        val v = ++versioneSegnalibri
        stato.scope.launch(Dispatchers.IO) {
            synchronized(bloccoSegnalibri) {
                // Se nel frattempo c'e' una lista piu' recente, la scrive il suo salvataggio.
                if (v == versioneSegnalibri) runCatching { stato.archivio.salvaSegnalibri(nota, lista) }
            }
        }
    }

    fun cambiaStrumenti(nuovo: StatoStrumenti) {
        strumenti = nuovo
        vista.strumenti = nuovo
        lettoreLibro.impostaStrumenti(nuovo)
        stato.preferenze.salvaStrumenti(nuovo)
    }

    /** Passa dalla gomma all'ultima penna e viceversa (azione del doppio clic, se scelta). */
    fun alternaGomma() {
        val st = strumenti
        cambiaStrumenti(st.copy(strumento = if (st.strumento == it.frumorn.tratto.editor.Strumento.GOMMA) it.frumorn.tratto.editor.Strumento.PENNA else it.frumorn.tratto.editor.Strumento.GOMMA))
    }

    fun annulla() {
        suggerimento.nascondi()
        // Una casella aperta si chiude prima: "annulla" toglie poi tutto quello che ci si e' scritto.
        vista.chiudiTesto()
        if (libro && ultimoSuAppunti) {
            docAppunti?.annulla()
            vistaAppuntiSx?.ridisegna(); vistaAppuntiDx?.ridisegna()
            alCambioAppunti()
            return
        }
        documento?.annulla()
        vista.chiudiSelezione()
        vista.deselezionaOggetto()
        vista.ridisegna()
        aggiornaStato()
        programmaSalvataggio()
    }

    fun ripeti() {
        suggerimento.nascondi()
        vista.chiudiTesto()
        if (libro && ultimoSuAppunti) {
            docAppunti?.ripeti()
            vistaAppuntiSx?.ridisegna(); vistaAppuntiDx?.ridisegna()
            alCambioAppunti()
            return
        }
        documento?.ripeti()
        vista.chiudiSelezione()
        vista.deselezionaOggetto()
        vista.ridisegna()
        aggiornaStato()
        programmaSalvataggio()
    }

    fun aggiungiPagina() {
        // In modalita' libro i comandi pagina restano spenti: agirebbero sul foglio nascosto.
        // Nella lavagna infinita le pagine non esistono: la tela e' una sola.
        if (!Lavagna.comandiPagina(libro, lavagna)) return
        val d = documento ?: return
        d.aggiungiPagina(d.pagine.lastIndex)
        vista.ridisegna()
        aggiornaStato()
        vista.foglio.limita()
        scorriA(d.pagine.lastIndex)
        programmaSalvataggio()
    }

    fun eliminaPagina() {
        if (!Lavagna.comandiPagina(libro, lavagna)) return
        val d = documento ?: return
        // Selezioni e caselle aperte si riferiscono alle pagine per posizione: si chiudono prima.
        vista.chiudiTesto()
        vista.chiudiSelezione()
        vista.deselezionaOggetto()
        d.eliminaPagina(vista.foglio.paginaCorrente())
        vista.foglio.dimenticaCache()
        vista.ridisegna()
        aggiornaStato()
        programmaSalvataggio()
    }

    fun cambiaSfondoTutte(s: Sfondo) {
        // Nella lavagna si puo' cambiare lo sfondo: vale per tutta la tela.
        if (libro) return
        val d = documento ?: return
        d.cambiaSfondoTutte(s)
        vista.ridisegna()
        lettoreLibro.ridisegna()
        programmaSalvataggio()
    }

    fun cambiaColore(colore: Int) {
        if (libro) return
        val d = documento ?: return
        d.cambiaColore(vista.foglio.paginaCorrente(), colore)
        vista.ridisegna()
        programmaSalvataggio()
    }

    /** Cerca nel testo estraibile del PDF; il lavoro viene eseguito su Dispatchers.IO. */
    suspend fun cercaNelLibro(query: String, paginaDocumento: Int = paginaLibro): List<RicercaTestoPdf.Risultato> {
        require(libro) { "La ricerca è disponibile nella modalità Libro." }
        val paginaPdf = documento?.pagine?.getOrNull(paginaDocumento)?.pagina?.pdfPagina
            ?: throw IllegalArgumentException("La pagina corrente non è disponibile.")
        require(paginaPdf >= 0) { "La pagina corrente non corrisponde a una pagina del PDF." }
        return RicercaTestoPdf.cerca(context, stato.archivio.filePdf(id), query, paginaDocumento, paginaPdf)
    }

    val numeroPagine: Int get() = documento?.pagine?.size ?: 0

    /** Una pagina rimpicciolita per il pannello delle pagine. Da chiamare fuori dal thread principale. */
    fun miniatura(i: Int, larghezza: Int): Bitmap? {
        val d = documento ?: return null
        val p = d.pagine.getOrNull(i) ?: return null
        val archivio = stato.archivio
        val file = runCatching { archivio.fileMiniaturaPagina(id, p.pagina.id, larghezza) }.getOrNull() ?: return null
        synchronized(p) {
            val contenutoPulito = !p.sporca && !p.oggettiSporchi
            if (contenutoPulito && file.exists() && file.length() > 0) {
                BitmapFactory.decodeFile(file.path)?.let { return it }
                file.delete()
            }
            // Le pagine PDF vengono rasterizzate direttamente, non si attende che il renderer
            // asincrono del lettore le metta in cache: così le miniature non restano bianche
            // né arrivano in ordine casuale. Il PDF viene poi composto con tratti e oggetti.
            val sfondoDiretto = if (p.pagina.pdfPagina >= 0) {
                Anteprima.renderPdfDiretto(archivio.filePdf(id), p.pagina.pdfPagina, larghezza)
            } else null
            if (p.pagina.pdfPagina >= 0 && sfondoDiretto == null) {
                val sfondoCache = pdf?.immagineAttesa(p.pagina.pdfPagina, larghezza, timeoutMs = 5_000L)
                if (sfondoCache == null) return null
            }
            val bmp = try {
                runCatching { Anteprima.disegna(d, p, pdf, larghezza, sfondoDiretto) }.getOrNull()
            } finally {
                sfondoDiretto?.recycle()
            } ?: return null
            if (contenutoPulito) runCatching {
                file.parentFile?.mkdirs()
                // Nome univoco: due pannelli non devono scrivere sulla stessa miniatura temporanea.
                val tmp = File(file.parentFile, file.name + "-" + System.nanoTime() + ".tmp")
                try {
                    tmp.outputStream().use { out ->
                        check(bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 78, out))
                        out.flush()
                    }
                    if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
                } finally {
                    tmp.delete()
                }
            }
            return bmp
        }
    }

    private fun chiudiPerPagine() {
        vista.chiudiTesto()
        vista.chiudiSelezione()
        vista.deselezionaOggetto()
    }

    private fun dopoPagine() {
        vista.foglio.dimenticaCache()
        vista.ridisegna()
        aggiornaStato()
        vista.foglio.limita()
        programmaSalvataggio()
    }

    fun duplicaPagina(i: Int) {
        if (!Lavagna.comandiPagina(libro, lavagna)) return
        val d = documento ?: return
        chiudiPerPagine()
        d.duplicaPagina(i)
        dopoPagine()
    }

    fun spostaPagina(da: Int, a: Int) {
        if (!Lavagna.comandiPagina(libro, lavagna)) return
        val d = documento ?: return
        chiudiPerPagine()
        d.spostaPagina(da, a)
        dopoPagine()
    }

    fun eliminaPaginaNumero(i: Int) {
        if (!Lavagna.comandiPagina(libro, lavagna)) return
        val d = documento ?: return
        chiudiPerPagine()
        d.eliminaPagina(i)
        dopoPagine()
    }

    fun cambiaSfondo(s: Sfondo) {
        if (!Lavagna.comandiPagina(libro, lavagna)) return
        val d = documento ?: return
        d.cambiaSfondo(vista.foglio.paginaCorrente(), s)
        vista.ridisegna()
        programmaSalvataggio()
    }

    /**
     * Evidenzia il passo [passo] della lezione da cui e' nata la nota (posizioni in lezione-layout.json) e lo porta
     * in vista; null toglie l'evidenziazione. Le posizioni sono quelle della creazione: se si spostano i disegni a mano
     * l'evidenziazione resta dove stavano.
     */
    fun evidenziaPasso(passo: Int?) {
        val f = vista.foglio
        val d = documento
        if (passo == null || passo < 0 || d == null) { f.evidenziato = null; return }
        val voci = runCatching {
            val a = org.json.JSONArray(java.io.File(stato.archivio.cartellaNota(id), "lezione-layout.json").readText())
            (0 until a.length()).map { a.getJSONObject(it) }.filter { it.getInt("passo") == passo }
        }.getOrNull().orEmpty()
        val paginaId = voci.firstOrNull()?.getString("pagina")
        val i = if (paginaId == null) -1 else d.pagine.indexOfFirst { it.pagina.id == paginaId }
        if (paginaId == null || i < 0) { f.evidenziato = null; return }
        val qui = voci.filter { it.getString("pagina") == paginaId }
        val su = qui.minOf { it.getDouble("y") }.toFloat() - 6f
        val giu = qui.maxOf { it.getDouble("y") + it.getDouble("h") }.toFloat() + 6f
        f.evidenziato = i to android.graphics.RectF(30f, su, it.frumorn.tratto.data.Foglio.LARGHEZZA - 30f, giu)
        // Se il riquadro non si vede tutto, la pagina scorre per metterlo al centro.
        val cima = f.cimaPagina(i) + su
        val topPx = f.ty + cima * f.scala
        if (topPx < f.spazioSopra || topPx + (giu - su) * f.scala > f.height) {
            val da = f.ty
            val a = (f.height / 2f - (cima + (giu - su) / 2f) * f.scala).coerceIn(f.limiteTy)
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 420
                interpolator = android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
                addUpdateListener { f.impostaVista(f.scala, f.tx, da + (a - da) * (it.animatedValue as Float)) }
                start()
            }
        }
    }

    /** Scorre con un'animazione fino all'inizio della pagina [i]. */
    fun scorriA(i: Int) {
        val f = vista.foglio
        val da = f.ty
        val a = (-f.cimaPagina(i) * f.scala + f.spazioSopra).coerceIn(f.limiteTy)
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420
            interpolator = android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
            addUpdateListener { f.impostaVista(f.scala, f.tx, da + (a - da) * (it.animatedValue as Float)) }
            start()
        }
    }

    fun rinomina(nuovo: String) {
        titolo = nuovo
        stato.rinomina(id, nuovo.trim())
    }

    /** Pagina di partenza di «Vai a pagina»; null = chiuso. Si mostra nella schermata principale, non in una finestra a parte. */
    var vaiPagina by mutableStateOf<Int?>(null)

    /** Pannello della trascrizione: null se chiuso. */
    var trascrizione by mutableStateOf<Trascrizione?>(null)
        private set

    sealed interface Trascrizione {
        /** Il modello italiano non c'e' ancora: si chiede di scaricarlo. */
        data object ServeModello : Trascrizione
        data object InCorso : Trascrizione
        /** [alternative] sono le letture di ML Kit riga per riga (la prima e' quella in [testo]). */
        data class Pronta(val testo: String, val alternative: List<List<String>> = emptyList()) : Trascrizione
        data class Errore(val messaggio: String) : Trascrizione
    }

    private var contesto: android.content.Context = context.applicationContext

    /** Ritaglio della zona selezionata col lazo, come data URL JPEG: serve a «Spiega» e a «Chiedi». */
    private suspend fun selezioneDataUrl(): String? {
        val sel = vista.selezione ?: return null
        val d = documento ?: return null
        val p = d.pagine.getOrNull(sel.pagina) ?: return null
        return runCatching {
            withContext(Dispatchers.Default) {
                    val larghezza = 1600
                    // In modalità libro il renderer di sfondo può non esistere: la pagina si rasterizza diretta.
                    val sfondoDiretto = if (pdf == null && p.pagina.pdfPagina >= 0) {
                        Anteprima.renderPdfDiretto(stato.archivio.filePdf(id), p.pagina.pdfPagina, larghezza)
                    } else null
                    val pagina = try {
                        Anteprima.disegna(d, p, pdf, larghezza, sfondoDiretto)
                    } finally {
                        sfondoDiretto?.recycle()
                    }
                    try {
                        val k = larghezza / FoglioView.LARGHEZZA
                        val r = sel.scatola
                        val x0 = ((r.left - 30f) * k).toInt().coerceIn(0, pagina.width - 2)
                        val y0 = ((r.top - 30f) * k).toInt().coerceIn(0, pagina.height - 2)
                        val x1 = ((r.right + 30f) * k).toInt().coerceIn(x0 + 1, pagina.width)
                        val y1 = ((r.bottom + 30f) * k).toInt().coerceIn(y0 + 1, pagina.height)
                        val ritaglio = android.graphics.Bitmap.createBitmap(pagina, x0, y0, x1 - x0, y1 - y0)
                        val out = java.io.ByteArrayOutputStream()
                        ritaglio.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                        ritaglio.recycle()
                        "data:image/jpeg;base64," + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                    } finally {
                        pagina.recycle()
                    }
                }
            }.getOrNull()
        
    }

    /** Manda a "Lezioni" la zona selezionata col lazo, come immagine: un esercizio scritto a mano da far spiegare. */
    fun spiegaSelezione() {
        if (vista.selezione == null) return
        stato.scope.launch {
            val dataUrl = selezioneDataUrl() ?: return@launch
            stato.richiestaLezione = RichiestaLezione(dataUrl)
            stato.schermata = Schermata.Lezione
        }
    }

    /** «Chiedi su questa selezione»: un pannello a lato della pagina, prima il suggerimento poi la soluzione. */
    data class AiutoSelezione(
        val immagine: String,
        val suggerimento: String = "",
        val soluzione: String = "",
        val attesa: Boolean = false,
        val errore: String? = null,
    )
    var aiuto by mutableStateOf<AiutoSelezione?>(null)
        private set
    private var lavoroAiuto: Job? = null

    fun apriAiutoSelezione() {
        if (vista.selezione == null) return
        lavoroAiuto?.cancel()
        aiuto = null
        stato.scope.launch {
            val immagine = selezioneDataUrl() ?: return@launch
            aiuto = AiutoSelezione(immagine, attesa = true)
            chiediSuggerimento(immagine)
        }
    }

    private fun chiediSuggerimento(immagine: String) {
        lavoroAiuto?.cancel()
        aiuto = aiuto?.copy(attesa = true, errore = null)
        lavoroAiuto = stato.scope.launch {
            try {
                val risposta = it.frumorn.tratto.lezione.Lezioni.aiuto(
                    contesto, immagine,
                    "Questo è un esercizio da un libro. Dammi solo un suggerimento per iniziare, senza risolvere: due o tre frasi semplici.",
                )
                aiuto = aiuto?.copy(suggerimento = risposta, attesa = false)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                aiuto = aiuto?.copy(attesa = false, errore = e.message ?: "Non sono riuscito a chiedere aiuto.")
            }
        }
    }

    /** Dopo il suggerimento, a richiesta, la soluzione completa. */
    fun mostraSoluzione() {
        val a = aiuto ?: return
        lavoroAiuto?.cancel()
        aiuto = a.copy(attesa = true, errore = null)
        lavoroAiuto = stato.scope.launch {
            try {
                val risposta = it.frumorn.tratto.lezione.Lezioni.aiuto(
                    contesto, a.immagine,
                    "Questo è un esercizio da un libro. Mostra la soluzione completa passo per passo, in modo semplice.",
                )
                aiuto = aiuto?.copy(soluzione = risposta, attesa = false)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                aiuto = aiuto?.copy(attesa = false, errore = e.message ?: "Non sono riuscito a chiedere la soluzione.")
            }
        }
    }

    fun riprovaAiuto() {
        val a = aiuto ?: return
        if (a.soluzione.isNotEmpty()) mostraSoluzione() else chiediSuggerimento(a.immagine)
    }

    fun chiudiAiuto() {
        lavoroAiuto?.cancel()
        lavoroAiuto = null
        aiuto = null
    }

    fun trascrivi() {
        val tratti = vista.copiaSelezione()
        if (tratti.isEmpty()) return
        trascrizione = Trascrizione.InCorso
        stato.scope.launch {
            trascrizione = try {
                if (!Trascrittore.modelloPronto(contesto)) Trascrizione.ServeModello
                else {
                    val righe = Trascrittore.trascriviCandidati(contesto, tratti)
                    Trascrizione.Pronta(righe.joinToString("\n") { it.firstOrNull().orEmpty() }.trim(), righe)
                }
            } catch (e: Exception) {
                Trascrizione.Errore(e.message ?: "Non sono riuscito a leggere la scrittura")
            }
        }
    }

    fun scaricaModello() {
        trascrizione = Trascrizione.InCorso
        stato.scope.launch {
            if (Trascrittore.scaricaModello(contesto)) { if (vista.selezione != null) trascrivi() else chiudiTrascrizione() }
            else trascrizione = Trascrizione.Errore((Trascrittore.stato.value as? Trascrittore.StatoModello.Errore)?.messaggio ?: "Download non riuscito: controlla la connessione")
        }
    }

    fun chiudiTrascrizione() { trascrizione = null }

    /** Doppio tocco su una riga: la legge e la sostituisce con una casella di testo, senza finestre se va a buon fine. */
    private fun convertiInTesto(v: EditorView, p: it.frumorn.tratto.editor.PaginaViva, tratti: List<it.frumorn.tratto.data.Tratto>, ids: Set<Long>, box: android.graphics.RectF) {
        stato.scope.launch {
            try {
                if (!Trascrittore.modelloPronto(contesto)) { trascrizione = Trascrizione.ServeModello; return@launch }
                val testo = Trascrittore.trascriviRiga(contesto, tratti).trim()
                val casella = creaCasella(testo, tratti, box.left, box.top, box.width(), box.height()) ?: return@launch
                v.sostituisciTrattiConTesto(p, ids, casella)
            } catch (e: Exception) {
                trascrizione = Trascrizione.Errore(e.message ?: "Non sono riuscito a leggere la scrittura")
            }
        }
    }

    /**
     * Sostituisce la scrittura a mano selezionata con una casella di testo nello stesso punto, con la
     * stessa larghezza (o piu' larga se serve a non spezzare le parole), la stessa altezza di lettere
     * e lo stesso colore. Il maiuscolo/minuscolo e' quello riconosciuto da ML Kit, senza ritocchi.
     * Una sola modifica annullabile: "annulla" rimette la scrittura a mano.
     */
    fun inserisciComeTesto(testo: String) {
        val sel = vista.selezione ?: return
        val originali = vista.copiaSelezione().filter { it.penna != Penna.EVIDENZIATORE }
        val box = sel.scatola
        val casella = creaCasella(testo, originali, box.left, box.top, box.width(), box.height()) ?: return
        vista.sostituisciSelezioneConTesto(casella)
        trascrizione = null
    }

    /**
     * La casella di testo che prende il posto della scrittura [originali], che occupa il riquadro dato:
     * stessa larghezza (o piu' larga se serve a non spezzare le parole), stessa altezza di lettere e
     * stesso colore. [scegliPunti] puo' correggere la dimensione calcolata.
     */
    private fun creaCasella(
        testo: String, originali: List<it.frumorn.tratto.data.Tratto>,
        sinistra: Float, alto: Float, larghezzaBox: Float, altezzaBox: Float,
        scegliPunti: (Float) -> Float = { it },
    ): it.frumorn.tratto.data.Testo? {
        val pulito = testo.trim()
        if (pulito.isEmpty() || originali.isEmpty()) return null
        val righe = pulito.lines()
        val lettere = pulito.filter { it.isLetter() }
        val soloMaiuscole = lettere.isNotEmpty() && lettere.all { it.isUpperCase() }
        // Altezza dell'inchiostro in "em": maiuscole senza discendenti ~0,72 em, testo misto ~0,95 em;
        // tra una riga e l'altra ~1,3 em.
        val fattore = if (soloMaiuscole) 0.72f else 0.95f
        val em = altezzaBox / ((righe.size - 1) * 1.3f + fattore)
        val punti = scegliPunti(it.frumorn.tratto.data.TestoRicco.arrotondaPunti(em / it.frumorn.tratto.data.UNITA_PER_PUNTO))
        val carattere = stato.preferenze.carattereTesto
        val colore = originali.groupingBy { it.colore }.eachCount().maxByOrNull { it.value }!!.key
        // Larghezza: quella della scrittura, ma mai meno di quella che serve alla riga piu' lunga.
        val misura = android.graphics.Paint().apply {
            typeface = it.frumorn.tratto.editor.Caratteri.di(carattere, false, false)
            textSize = punti * it.frumorn.tratto.data.UNITA_PER_PUNTO
        }
        val necessaria = righe.maxOf { misura.measureText(it) } * 1.03f
        val larghezza = maxOf(larghezzaBox, necessaria, it.frumorn.tratto.data.Testo.LARGHEZZA_MIN)
        val contenuto = it.frumorn.tratto.data.TestoRicco(
            righe.map { r ->
                it.frumorn.tratto.data.Paragrafo(
                    if (r.isEmpty()) emptyList()
                    else listOf(it.frumorn.tratto.data.Frammento(r, colore = colore, punti = punti, carattere = carattere)),
                )
            },
        )
        return it.frumorn.tratto.data.Testo(
            id = it.frumorn.tratto.data.Archivio.nuovoId(), x = sinistra, y = alto, larghezza = larghezza, contenuto = contenuto,
        )
    }

    // ---------------------------------------------------------------- scrivo e diventa testo

    private var autoPagina: it.frumorn.tratto.editor.PaginaViva? = null
    private var autoVista: EditorView? = null
    private val autoIds = LinkedHashSet<Long>()
    private var autoLavoro: Job? = null
    /** Dimensione dell'ultima casella creata: le parole successive la tengono se sono simili, cosi' il testo resta regolare. */
    private var autoPunti: Float? = null

    /** Accende o spegne la modalita come uno strumento. Spegnendola, quello che e' in attesa si converte subito. */
    fun impostaAutoTesto(attivo: Boolean) {
        if (attivo && !Trascrittore.DISPONIBILE) return
        cambiaStrumenti(strumenti.copy(autoTesto = attivo))
        if (attivo) {
            stato.scope.launch {
                if (Trascrittore.modelloPronto(contesto)) return@launch
                android.widget.Toast.makeText(contesto, "Scarico il modello di lettura della scrittura (circa 14 MB)", android.widget.Toast.LENGTH_LONG).show()
                if (!Trascrittore.scaricaModello(contesto)) {
                    android.widget.Toast.makeText(contesto, "Download non riuscito: controlla la connessione", android.widget.Toast.LENGTH_LONG).show()
                    cambiaStrumenti(strumenti.copy(autoTesto = false))
                }
            }
        } else {
            autoLavoro?.cancel()
            val p = autoPagina
            val ids = autoIds.toSet()
            val v = autoVista ?: vista
            if (p != null && ids.isNotEmpty()) stato.scope.launch { convertiAuto(v, p, ids); autoIds.removeAll(ids) }
        }
    }

    /** Un tratto e' finito: dopo una pausa la scrittura appena fatta diventa testo. */
    private fun autoTratti(v: EditorView, p: it.frumorn.tratto.editor.PaginaViva, nuovi: List<it.frumorn.tratto.data.Tratto>) {
        val scritti = nuovi.filter { it.penna != Penna.EVIDENZIATORE && it.quanti > 1 }
        if (scritti.isEmpty()) return
        val vecchia = autoPagina
        val vecchiaVista = autoVista
        if ((vecchia !== p || vecchiaVista !== v) && vecchia != null && autoIds.isNotEmpty()) {
            // Si e' passati a un'altra pagina o superficie: completa la conversione sulla vista che contiene i tratti.
            val ids = autoIds.toSet()
            autoIds.clear()
            if (vecchiaVista != null) stato.scope.launch { convertiAuto(vecchiaVista, vecchia, ids) }
        }
        autoPagina = p
        autoVista = v
        autoIds += scritti.map { it.id }
        autoLavoro?.cancel()
        autoLavoro = stato.scope.launch {
            delay(ATTESA_AUTO_MS)
            val ids = autoIds.toSet()
            convertiAuto(v, p, ids)
            // Se un tratto nuovo ha annullato questo lavoro, gli id restano in attesa e si convertono insieme.
            autoIds.removeAll(ids)
        }
    }

    /** Una riga dritta e lunga (linea, sottolineatura, asta di una freccia) con il punto dove e' finita. */
    private class Riga(val xa: Float, val ya: Float, val xb: Float, val yb: Float, val quando: Long)
    // La cronologia delle righe è per pagina, non globale: libri e appunti hanno più superfici
    // attive contemporaneamente e non devono cancellarsi a vicenda il contesto di riconoscimento.
    private val autoRighePerPagina = java.util.IdentityHashMap<it.frumorn.tratto.editor.PaginaViva, ArrayList<Riga>>()
    private fun righeDi(p: it.frumorn.tratto.editor.PaginaViva): ArrayList<Riga> =
        synchronized(autoRighePerPagina) { autoRighePerPagina.getOrPut(p) { ArrayList() } }

    /** Misure di un tratto: lunghezza del percorso, lato maggiore del riquadro, percorso/corda (1 = dritto) e i due estremi. */
    private class Forma(val t: it.frumorn.tratto.data.Tratto, val lung: Float, val dim: Float, val rapporto: Float, val xa: Float, val ya: Float, val xb: Float, val yb: Float)

    private fun forma(t: it.frumorn.tratto.data.Tratto): Forma {
        val n = t.quanti
        val c = it.frumorn.tratto.data.Tratto.CAMPI
        var lung = 0f; var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until n) {
            val x = t.punti[i * c]; val y = t.punti[i * c + 1]
            if (i > 0) lung += kotlin.math.hypot(x - t.punti[(i - 1) * c], y - t.punti[(i - 1) * c + 1])
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val xa = t.punti[0]; val ya = t.punti[1]; val xb = t.punti[(n - 1) * c]; val yb = t.punti[(n - 1) * c + 1]
        val corda = kotlin.math.hypot(xb - xa, yb - ya)
        return Forma(t, lung, maxOf(maxX - minX, maxY - minY), if (corda < 1f) Float.MAX_VALUE else lung / corda, xa, ya, xb, yb)
    }

    /**
     * Toglie da [tratti] quello che non e' scrittura e va lasciato com'e': le righe dritte molto piu'
     * lunghe delle lettere (linee, sottolineature, aste di frecce) e le punte delle frecce. La lunghezza si
     * misura sulle lettere curve del gruppo (C, O), cosi' le lettere grandi fatte di aste dritte
     * (I, A, E, L) non vengono scambiate per righe.
     */
    private fun filtraScrittura(
        tratti: List<it.frumorn.tratto.data.Tratto>,
        pagina: it.frumorn.tratto.editor.PaginaViva,
    ): List<it.frumorn.tratto.data.Tratto> {
        val forme = tratti.filter { it.quanti > 1 }.map { forma(it) }
        if (forme.isEmpty()) return emptyList()
        val righeNote = righeDi(pagina)
        return synchronized(righeNote) {
            val ora = System.currentTimeMillis()
            righeNote.removeAll { ora - it.quando > 20_000L }
            val curve = forme.filter { it.rapporto >= 1.25f }
            val riferimento = if (curve.isNotEmpty()) curve.map { it.dim }.sorted().let { it[it.size / 2] } else 100f
            val righe = forme.filter { it.lung >= RIGA_LUNGA && it.rapporto < 1.25f && it.lung > 2.2f * riferimento }
            righe.forEach { righeNote += Riga(it.xa, it.ya, it.xb, it.yb, ora) }
            forme.filter { f ->
                if (f in righe) return@filter false
                if (righeNote.isNotEmpty() && f.lung < PUNTA_LUNGA && f.dim < 90f && f.rapporto < 1.7f) {
                    val n = f.t.quanti
                    val c = it.frumorn.tratto.data.Tratto.CAMPI
                    fun vicino(x: Float, y: Float): Boolean {
                        for (i in 0 until n) if (kotlin.math.hypot(f.t.punti[i * c] - x, f.t.punti[i * c + 1] - y) < 28f) return true
                        return false
                    }
                    if (righeNote.any { vicino(it.xa, it.ya) || vicino(it.xb, it.yb) }) return@filter false
                }
                true
            }.map { it.t }
        }
    }

    private suspend fun convertiAuto(v: EditorView, p: it.frumorn.tratto.editor.PaginaViva, ids: Set<Long>): Boolean {
        val d = v.documento ?: return false
        if (chiusa || d.pagine.none { it === p }) return false
        val tutti = synchronized(p) { p.tratti.filter { it.id in ids } }
        // Righe e frecce restano tratti: si converte solo quello che sembra scrittura.
        val tratti = filtraScrittura(tutti, p)
        if (tratti.isEmpty()) return false
        val idLetti = tratti.mapTo(HashSet()) { it.id }
        val testo = try {
            if (!Trascrittore.modelloPronto(contesto)) return false
            Trascrittore.trascrivi(contesto, tratti).trim()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            return false
        }
        // Solo segni (trattini, barre): era un disegno, non scrittura.
        if (testo.none { it.isLetterOrDigit() }) return false
        // Mentre si leggeva, qualcosa potrebbe essere stato cancellato: in quel caso si lascia com'e'.
        if (synchronized(p) { p.tratti.count { it.id in idLetti } } != tratti.size) return false
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (t in tratti) for (i in 0 until t.quanti) {
            val x = t.punti[i * it.frumorn.tratto.data.Tratto.CAMPI]; val y = t.punti[i * it.frumorn.tratto.data.Tratto.CAMPI + 1]
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        val casella = creaCasella(testo, tratti, minX, minY, maxX - minX, maxY - minY) { calcolati ->
            val rif = autoPunti
            val scelti = if (rif != null && kotlin.math.abs(calcolati - rif) / rif < 0.35f) rif else calcolati
            autoPunti = scelti
            scelti
        } ?: return false
        v.sostituisciTrattiConTesto(p, idLetti, casella)
        return true
    }

    /** Riscrive il testo con la "bella scrittura" al posto dei tratti selezionati, nello stesso punto. */
    fun riscrivi(testo: String, stile: Stile) {
        val originali = vista.copiaSelezione()
        val sel = vista.selezione ?: return
        if (originali.isEmpty() || testo.isBlank()) return
        stato.scope.launch {
            val nuovi = withContext(Dispatchers.Default) {
                BellaScrittura.prepara(contesto)
                val prevalente = originali.groupingBy { it.colore }.eachCount().maxByOrNull { it.value }!!.key
                val penna = originali.groupingBy { it.penna }.eachCount().maxByOrNull { it.value }!!.key
                    .let { if (it == Penna.EVIDENZIATORE) Penna.PENNA else it }
                val spessore = originali.filter { it.penna == penna }.map { it.spessore }.sorted().let { it.getOrElse(it.size / 2) { 3.2f } }
                val box = sel.scatola
                val larghezza = (FoglioView.LARGHEZZA - 40f - box.left).coerceAtLeast(box.width())
                BellaScrittura.componi(
                    testo, stile, box.left, box.top, BellaScrittura.altezzaXStimata(originali), larghezza,
                    prevalente, penna, spessore, idNuovo = { vista.nuovoId() },
                )
            }
            vista.sostituisciSelezione(nuovi)
            trascrizione = null
        }
    }

    /**
     * Note matematiche: se i tratti appena scritti completano un "=" dopo un'espressione, il
     * risultato viene scritto a mano accanto. Le chiamate partono subito e in ordine, come chiede
     * il Calcolatore (la finestra per le due barre dell'uguale si misura al momento della chiamata).
     */
    private var calcoli: kotlinx.coroutines.Job? = null

    private fun calcola(v: EditorView, p: it.frumorn.tratto.editor.PaginaViva, nuovi: List<it.frumorn.tratto.data.Tratto>) {
        // Senza riconoscimento della scrittura (versione libera) non si legge l'espressione.
        if (!Trascrittore.DISPONIBILE || !stato.preferenze.calcoliAutomatici) return
        val d = v.documento ?: return
        val tutti = synchronized(p) { ArrayList(p.tratti) }
        val stile = stato.preferenze.stileBellaScrittura
        val precedente = calcoli
        calcoli = stato.scope.launch {
            precedente?.join()
            val r = runCatching {
                withContext(Dispatchers.Default) { it.frumorn.tratto.calcolo.Calcolatore.dopoTratto(contesto, tutti, nuovi, stile) { d.nuovoIdTratto() } }
            }.getOrNull()
            if (r == null) {
                // Nessun calcolo chiuso: se ci si ferma su una formula, si propone il risultato.
                if (!chiusa) nuovi.lastOrNull()?.let { suggerimento.dopoTratto(p, it) }
                return@launch
            }
            if (chiusa || d.pagine.none { it === p }) return@launch
            suggerimento.conferma(p, r.riquadro)
            r.tratti.forEach { t -> p.stroke(t) }
            d.esegui(it.frumorn.tratto.editor.Modifica(p, emptyList(), r.tratti))
            v.ridisegna()
            if (v === vista) { aggiornaStato(); programmaSalvataggio() } else alCambioAppunti()
        }
    }

    /** Scrive a mano "= risultato" del suggerimento toccato. */
    fun scriviSuggerimento() {
        val d = documento ?: return
        val (p, tratti) = suggerimento.accetta { d.nuovoIdTratto() } ?: return
        if (tratti.isEmpty() || d.pagine.none { it === p }) return
        tratti.forEach { t -> p.stroke(t) }
        d.esegui(it.frumorn.tratto.editor.Modifica(p, emptyList(), tratti))
        vista.ridisegna()
        aggiornaStato()
        programmaSalvataggio()
    }

    fun copia() {
        stato.appunti = vista.copiaSelezione()
        val d = documento
        stato.appuntiOggetti = vista.copiaOggettiSelezione().map { o ->
            o to (o as? it.frumorn.tratto.data.Immagine)?.let { d?.fileImmagine(it.file) }
        }
    }

    fun taglia() { copia(); vista.eliminaSelezione() }

    /**
     * Condivide come immagine o, se [pdf], come PDF di una pagina A4 solo il contenuto scelto col
     * lazo: tratti e oggetti della selezione, senza il resto della lavagna.
     */
    fun condividiSelezione(context: Context, pdf: Boolean) {
        if (!lavagna) return
        val d = documento ?: return
        val s = vista.selezione ?: return
        val p = d.pagine.getOrNull(s.pagina) ?: return
        d.caricaTratti(p)
        val tratti = synchronized(p) { p.tratti.filter { it.id in s.ids } }
        val oggetti = synchronized(p) { p.oggetti.filter { it.id in s.oggetti } }
        if (tratti.isEmpty() && oggetti.isEmpty()) return
        val pagina = p.pagina
        val ctx = context.applicationContext
        val archivio = stato.archivio
        val esporta = it.frumorn.tratto.ui.esporta.Esporta
        stato.scope.launch {
            try {
                val info = archivio.note.value.find { it.id == d.info.id } ?: d.info
                if (pdf) esporta.condividiRitaglioPdf(ctx, archivio, info, pagina, tratti, oggetti)
                else esporta.condividiRitaglio(ctx, archivio, info, pagina, tratti, oggetti)
            } catch (e: Exception) {
                android.widget.Toast.makeText(ctx, "Condivisione non riuscita: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    /**
     * Incolla tratti e oggetti copiati con il lazo. Le immagini che vengono da un'altra nota si
     * ricopiano prima in questa (in sottofondo), cosi' ogni nota resta completa da sola.
     */
    fun incolla() {
        val d = documento ?: return
        val tratti = stato.appunti
        val oggetti = stato.appuntiOggetti
        if (oggetti.isEmpty()) { vista.incolla(tratti); return }
        stato.scope.launch {
            val pronti = withContext(Dispatchers.IO) {
                oggetti.mapNotNull { (o, f) ->
                    val id = it.frumorn.tratto.data.Archivio.nuovoId()
                    when (o) {
                        is it.frumorn.tratto.data.Testo -> o.copy(id = id)
                        is it.frumorn.tratto.data.Riquadro -> o.copy(id = id)
                        is it.frumorn.tratto.data.Immagine -> {
                            val sorgente = f?.takeIf { it.isFile } ?: return@mapNotNull null
                            val file = if (sorgente == d.fileImmagine(o.file)) o.file
                            else runCatching { d.salvaImmagine(sorgente.extension) { out -> sorgente.inputStream().use { it.copyTo(out) } } }.getOrNull()
                            file?.let { o.copy(id = id, file = it) }
                        }
                    }
                }
            }
            if (!chiusa) vista.incolla(tratti, pronti)
        }
    }

    val haAppunti get() = stato.appunti.isNotEmpty() || stato.appuntiOggetti.isNotEmpty()

    /** Vero se la nota e' cambiata dopo l'ultima copertina: il salvataggio automatico azzera `modificato`, questo no. */
    private var copertinaVecchia = false

    fun programmaSalvataggio() {
        copertinaVecchia = true
        salvataggio?.cancel()
        documento?.let { avviaSalvataggio(it, ritenta = true, ritardo = 1000) }
    }

    /**
     * Salva [d] fuori dallo scope dell'activity. Se la scrittura fallisce mostra l'avviso con
     * «Riprova»; con [ritenta] vero riprova da solo ogni 5 secondi.
     */
    private suspend fun salvaConAvviso(d: Documento, ritenta: Boolean) {
        while (true) {
            val riuscito = runCatching { d.salva() }
                .onFailure { android.util.Log.e("Editor", "Salvataggio non riuscito", it) }
                .isSuccess
            if (riuscito) {
                withContext(Dispatchers.Main.immediate) { stato.salvataggioRiuscito() }
                return
            }
            withContext(Dispatchers.Main.immediate) {
                stato.salvataggioFallito { avviaSalvataggio(d, ritenta = false) }
            }
            if (!ritenta) return
            delay(5000)
        }
    }

    private fun avviaSalvataggio(d: Documento, ritenta: Boolean, ritardo: Long = 0) {
        salvataggio?.cancel()
        salvataggio = stato.scopeSalvataggi.launch {
            if (ritardo > 0) delay(ritardo)
            salvaConAvviso(d, ritenta)
        }
    }

    /** Salva, aggiorna la copertina e libera le risorse. */
    fun chiudi() {
        if (chiusa) return
        // La pagina letta si salva prima di tutto: alla riapertura la nota torna qui.
        ricordaPaginaOra()
        // La casella di testo aperta si salva con il resto.
        vista.chiudiTesto()
        chiusa = true
        lettoreLibro.esci()
        salvaAppuntiOra()
        autoLavoro?.cancel()
        synchronized(autoRighePerPagina) { autoRighePerPagina.clear() }
        suggerimento.nascondi()
        salvataggio?.cancel()
        val d = documento
        val p = synchronized(bloccoPdf) { pdf.also { pdf = null } }
        // Il rilascio delle View Android deve avvenire sul thread UI e solo quando la sessione
        // termina davvero, non durante un detach temporaneo dei pannelli Compose.
        vista.release()
        lettoreLibro.chiudi()
        rilevatoreCollegamentiPdf?.close()
        rilevatoreCollegamentiPdf = null
        linkInAttesa = null
        contenutoQrInAttesa = null
        // Fuori dallo scope dell'activity: se Android la distrugge subito dopo onPause,
        // il salvataggio in corso non viene cancellato.
        salvataggio = stato.scopeSalvataggi.launch {
            var salvato = true
            if (d != null) {
                val cambiata = d.modificato
                salvato = runCatching { d.salva() }
                    .onFailure { android.util.Log.e("Editor", "Salvataggio alla chiusura non riuscito", it) }
                    .isSuccess
                // Una nota nata e chiusa senza niente dentro (una pagina vuota, senza titolo) sparisce dalla libreria.
                val vuota = d.pagine.isNotEmpty() && d.pagine.all {
                    it.caricata && it.tratti.isEmpty() && it.oggetti.isEmpty() && it.pagina.pdfPagina < 0
                } && d.info.titolo.isBlank() && !d.info.copertina && d.info.libroId == null
                if (salvato && vuota) {
                    runCatching { stato.archivio.elimina(setOf(id)) }
                    p?.close()
                    withContext(Dispatchers.Main.immediate) {
                        runCatching { stato.preferenze.dimenticaNota(id) }
                        stato.salvataggioRiuscito()
                    }
                    return@launch
                }
                // Ora che la cronologia non serve piu', le immagini tolte possono sparire dal disco.
                runCatching { stato.archivio.immaginiOrfane(id) }
                val fileAnteprima = stato.archivio.fileAnteprima(id)
                val copertinaMancante = !Anteprima.valida(fileAnteprima)
                if (cambiata || copertinaVecchia || copertinaMancante) {
                    var pronta = runCatching { Anteprima.crea(stato.archivio, d, p) }.getOrDefault(false)
                    if (!pronta && (d.info.conPdf || d.info.inLibri)) {
                        pronta = CopertinaPdf.crea(stato.archivio, id)
                    }
                }
            }
            p?.close()
            val fileAnteprima = stato.archivio.fileAnteprima(id)
            val pronta = Anteprima.valida(fileAnteprima) ||
                ((stato.archivio.note.value.firstOrNull { it.id == id }?.conPdf == true) && CopertinaPdf.esiste(stato.archivio, id))
            withContext(Dispatchers.Main.immediate) {
                if (!salvato && d != null) {
                    stato.salvataggioFallito { riprovaSalvataggioChiusura(d) }
                } else {
                    stato.salvataggioRiuscito()
                    if (pronta) stato.segnalaAnteprimaAggiornata(id)
                }
            }
        }
    }

    /** Nuovo tentativo del salvataggio fallito alla chiusura, su richiesta dell'avviso «Riprova». */
    private fun riprovaSalvataggioChiusura(d: Documento) {
        salvataggio?.cancel()
        salvataggio = stato.scopeSalvataggi.launch {
            val riuscito = runCatching { d.salva() }
                .onFailure { android.util.Log.e("Editor", "Salvataggio alla chiusura non riuscito", it) }
                .isSuccess
            withContext(Dispatchers.Main.immediate) {
                if (riuscito) stato.salvataggioRiuscito()
                else stato.salvataggioFallito { riprovaSalvataggioChiusura(d) }
            }
        }
    }

    /** Salva tutto e attende la fine: da chiamare prima di esportare. */
    suspend fun salvaEAttendi(): NotaInfo? {
        vista.chiudiTesto()
        salvataggio?.cancel()
        val d = documento ?: return null
        withContext(Dispatchers.IO) { d.salva() }
        return stato.archivio.note.value.find { it.id == id }
    }

    fun paginaCorrente() = documento?.pagine?.getOrNull(vista.foglio.paginaCorrente())?.pagina

    /** Vero se la pagina corrente non ha niente da perdere: niente tratti, niente oggetti e niente PDF sotto. */
    fun paginaVuota(): Boolean {
        val p = documento?.pagine?.getOrNull(vista.foglio.paginaCorrente()) ?: return true
        return p.caricata && p.tratti.isEmpty() && p.oggetti.isEmpty() && p.pagina.pdfPagina < 0
    }

    /** Salvataggio immediato quando l'app va in secondo piano (anche la casella di testo aperta e gli appunti). */
    fun salvaOra() {
        vista.chiudiTesto()
        // Anche la pagina letta: se il processo viene chiuso in background, la posizione non si perde.
        ricordaPaginaOra()
        // Gli appunti avevano un ritardo di un secondo: in pausa si salvano subito come il resto.
        salvaAppuntiSubito()
        salvataggio?.cancel()
        documento?.let { avviaSalvataggio(it, ritenta = false) }
    }
}

/** Etichetta del bersaglio di Annulla/Ripeti in modalita' libro, o null se non serve mostrarla. */
internal fun etichettaCronologia(libro: Boolean, appuntiPresenti: Boolean, ultimoSuAppunti: Boolean): String? =
    if (!libro || !appuntiPresenti) null else if (ultimoSuAppunti) "Appunti" else "Pagina"

/** Errore nel preparare lo sfondo PDF durante l'esportazione del libro. */
private class EsportazionePdfException(causa: Throwable? = null) :
    Exception("Sfondo PDF non disponibile per l'esportazione", causa)

/** Stessa larghezza usata da EsportaLibro per le pagine esportate. */
private const val LARGHEZZA_ESPORTA_PX = 1400

/** Pausa dopo l'ultimo tratto prima che la scrittura diventi testo (modalita "scrivi in testo"). */
private const val ATTESA_AUTO_MS = 1000L

/** Un tratto dritto piu' lungo di cosi' (in unita' di pagina, la pagina e' larga 1000) e' una riga, non una lettera. */
private const val RIGA_LUNGA = 140f

/** Un tratto piu' corto di cosi', vicino all'estremo di una riga, e' la punta di una freccia. */
private const val PUNTA_LUNGA = 110f
