package it.frumorn.tratto.ui.editor

import android.content.Context
import android.graphics.RectF
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.Preferenze
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.editor.EditorView
import it.frumorn.tratto.editor.StatoStrumenti
import it.frumorn.tratto.pdf.PdfSfondo
import it.frumorn.tratto.ui.libri.model.DepositoSegnalibriPdf
import it.frumorn.tratto.ui.libri.reader.MotorePdfLibro

/**
 * Confine unico della funzionalità Libri.
 *
 * Possiede lo stato di navigazione e le superfici del lettore. SessioneEditor conserva il documento
 * annotabile e delega qui pagina, layout, segnalibri e ciclo di vita delle superfici PDF.
 */
internal class LettoreLibro(
    context: Context,
    private val idLibro: String,
    archivio: Archivio,
    preferenze: Preferenze,
    vistaPrincipale: EditorView,
    documento: () -> Documento?,
    configuraVista: (EditorView, Boolean) -> Unit,
    paginaPdfPronta: () -> Unit,
    preparaRipiego: (alPronto: (PdfSfondo?) -> Unit) -> Unit,
) {
    private val depositoSegnalibri = object : DepositoSegnalibriPdf {
        override fun pagineSegnate(documento: String) = preferenze.segnalibri(documento)
        override fun salvaPagineSegnate(documento: String, pagine: Set<Int>) = preferenze.salvaSegnalibri(documento, pagine)
        override fun etichette(documento: String) = preferenze.etichetteSegnalibri(documento)
        override fun salvaEtichetta(documento: String, indice: Int, nome: String) = preferenze.salvaEtichettaSegnalibro(documento, indice, nome)
        override fun destinazioni(documento: String) = preferenze.destinazioniSegnalibri(documento)
        override fun salvaDestinazione(documento: String, indice: Int, pdfPagina: Int) = preferenze.salvaDestinazioneSegnalibro(documento, indice, pdfPagina)
        override fun rimuoviDestinazione(documento: String, indice: Int) = preferenze.rimuoviDestinazioneSegnalibro(documento, indice)
    }
    private val stato = StatoLettoreLibro(idLibro, preferenze, depositoSegnalibri)
    private val superfici = SuperficiLibro(
        context = context,
        idLibro = idLibro,
        archivio = archivio,
        principale = vistaPrincipale,
        documento = documento,
        configura = configuraVista,
        paginaPdfPronta = paginaPdfPronta,
        preparaRipiego = preparaRipiego,
    )

    private var documentoAppunti: Documento? = null
    var aperto: Boolean = false
        private set
    var doppiaPaginaAttiva: Boolean = false
        private set

    val pagina: Int get() = stato.pagina
    val doppiaPaginaPreferita: Boolean? get() = stato.doppiaPagina
    val segnalibri: Set<Int> get() = stato.segnalibri
    val etichetteSegnalibri: Map<Int, String> get() = stato.etichetteSegnalibri
    val scartoNumeri: Int get() = stato.scartoNumeri
    val saltoPrecedente: Int? get() = stato.saltoPrecedente

    val vistaDestra: EditorView? get() = superfici.vistaDestra
    val motorePdf: MotorePdfLibro? get() = superfici.motorePdf
    val erroreDocumentoPdf: Boolean get() = superfici.erroreDocumento
    val pagineFallitePdf: Set<Int> get() = superfici.pagineFallite
    val tentativiRenderingPdf: Int get() = superfici.tentativiRendering
    val appuntiSinistra: EditorView? get() = superfici.appuntiSinistra
    val appuntiDestra: EditorView? get() = superfici.appuntiDestra

    fun apri(paginaIniziale: Int, numeroPagine: Int) {
        stato.impostaPagina(paginaIniziale, numeroPagine)
        superfici.preparaLibro()
        superfici.copiaColori()
        aperto = true
        // Il collegamento tra le pagine viene creato da preparaLayout(), dopo aver letto
        // orientamento e preferenza: in modalità singola le due superfici restano scollegate.
    }

    /** Layout manuale per questo PDF, oppure automatico quando la preferenza e' null. */
    fun preparaLayout(doppia: Boolean, appuntiSx: Boolean = false, appuntiDx: Boolean = false) {
        if (!aperto) return
        if (doppia) {
            superfici.preparaLibro()
            documentoAppunti?.let { superfici.preparaAppuntiDestra(it) }
        }
        doppiaPaginaAttiva = doppia && vistaDestra != null
        superfici.collegaVisteAttive(appuntiSx, appuntiDx, doppiaPaginaAttiva)
    }

    fun impostaDoppiaPagina(doppia: Boolean, appuntiSx: Boolean = false, appuntiDx: Boolean = false) {
        stato.impostaDoppiaPagina(doppia)
        preparaLayout(doppia, appuntiSx, appuntiDx)
    }

    fun preparaAppunti(documento: Documento, appuntiSx: Boolean, appuntiDx: Boolean) {
        documentoAppunti = documento
        superfici.preparaAppunti(documento, doppiaPaginaAttiva)
        superfici.collegaVisteAttive(appuntiSx, appuntiDx, doppiaPaginaAttiva)
    }

    fun visteAttive(appuntiSx: Boolean, appuntiDx: Boolean): Pair<EditorView?, EditorView?> =
        superfici.visteAttive(appuntiSx, appuntiDx)

    fun collegaVisteAttive(appuntiSx: Boolean, appuntiDx: Boolean) =
        superfici.collegaVisteAttive(appuntiSx, appuntiDx, doppiaPaginaAttiva)

    fun impostaPagina(p: Int, numeroPagine: Int) = stato.impostaPagina(p, numeroPagine)
    fun vai(p: Int, numeroPagine: Int, daSalto: Boolean = false) = stato.vai(p, numeroPagine, daSalto)
    fun tornaDaSalto(numeroPagine: Int) = stato.tornaDaSalto(numeroPagine)
    fun annullaSalto() = stato.annullaSalto()
    fun ricordaPagina() = stato.ricorda()
    fun ricordaPagina(p: Int) = stato.ricorda(p)
    fun nomePagina(p: Int): String = stato.nomePagina(p)
    fun impostaScarto(v: Int) = stato.impostaScarto(v)
    fun vaiAStampata(n: Int, numeroPagine: Int, daSalto: Boolean = false) =
        stato.vaiAStampata(n, numeroPagine, daSalto)
    fun alternaSegnalibro(pagine: List<Int>, numeroPagine: Int, pdfPagina: Int = -1) =
        stato.alternaSegnalibro(pagine, numeroPagine, pdfPagina)
    fun aggiungiSegnalibro(pagina: Int, pdfPagina: Int, nome: String, numeroPagine: Int): Boolean =
        stato.aggiungiSegnalibro(pagina, pdfPagina, nome, numeroPagine)
    fun rinominaSegnalibro(pagina: Int, nome: String): Boolean =
        stato.rinominaSegnalibro(pagina, nome)
    fun destinazioneSegnalibro(pagina: Int): Int? = stato.destinazioneSegnalibro(pagina)
    fun togliSegnalibro(p: Int) = stato.togliSegnalibro(p)
    fun etichettaSegnalibro(p: Int): String? = stato.etichettaSegnalibro(p)
    fun impostaEtichettaSegnalibro(p: Int, valore: String) = stato.impostaEtichettaSegnalibro(p, valore)

    fun impostaDita(attivo: Boolean) = superfici.impostaDita(attivo)
    fun impostaStrumenti(strumenti: StatoStrumenti) = superfici.impostaStrumenti(strumenti)
    fun impostaSpazioSopra(px: Float) = superfici.impostaSpazioSopra(px)
    fun impostaMaschera(rettangoli: List<RectF>) = superfici.impostaMaschera(rettangoli)
    fun copiaColori() = superfici.copiaColori()
    fun ridisegna() = superfici.ridisegnaTutte()
    fun segnalaErrorePaginaPdf(pdfPagina: Int) = superfici.segnalaErrorePagina(pdfPagina)
    fun riprovaRenderingPdf() = superfici.riprovaRendering()

    fun esci() {
        aperto = false
        doppiaPaginaAttiva = false
        superfici.scollegaTutte()
    }

    /** Rilascia il renderer: il distacco delle viste viene eseguito prima, sul thread UI. */
    fun chiudi() {
        aperto = false
        doppiaPaginaAttiva = false
        superfici.chiudi()
        documentoAppunti = null
    }
}
