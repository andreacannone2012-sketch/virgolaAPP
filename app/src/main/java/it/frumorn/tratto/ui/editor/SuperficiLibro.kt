package it.frumorn.tratto.ui.editor

import android.content.Context
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.editor.EditorView
import it.frumorn.tratto.editor.StatoStrumenti
import it.frumorn.tratto.pdf.PdfSfondo

/**
 * Gestisce soltanto le superfici grafiche del lettore: le due pagine PDF e le due superfici
 * degli appunti. Non possiede il documento né decide quale pagina leggere.
 */
internal class SuperficiLibro(
    context: Context,
    private val idLibro: String,
    private val archivio: Archivio,
    private val principale: EditorView,
    private val documento: () -> Documento?,
    private val configura: (EditorView, Boolean) -> Unit,
    private val paginaPdfPronta: () -> Unit,
) {
    private val context = context

    var vistaDestra by mutableStateOf<EditorView?>(null)
        private set
    var appuntiSinistra by mutableStateOf<EditorView?>(null)
        private set
    var appuntiDestra by mutableStateOf<EditorView?>(null)
        private set

    private var rendererDestra: PdfSfondo? = null

    /** All'ingresso nel lettore prepara la seconda superficie, pronta per il layout a doppia pagina. */
    fun preparaLibro() {
        if (vistaDestra != null) return
        val doc = documento() ?: return
        val vista = EditorView(context)
        val renderer = runCatching {
            PdfSfondo(archivio.filePdf(idLibro)) {
                vista.post {
                    paginaPdfPronta()
                    vista.foglio.postInvalidate()
                }
            }
        }.getOrNull() ?: return

        rendererDestra = renderer
        vista.foglio.pdf = renderer
        configura(vista, false)
        vista.documento = doc
        vistaDestra = vista
    }

    /** Crea le superfici degli appunti collegate allo stesso documento, una per lato quando serve. */
    fun preparaAppunti(documentoAppunti: Documento, doppia: Boolean) {
        if (appuntiSinistra == null) {
            appuntiSinistra = nuovaVistaAppunti(documentoAppunti)
        }
        if (doppia) preparaAppuntiDestra(documentoAppunti)
    }

    fun preparaAppuntiDestra(documentoAppunti: Documento) {
        if (appuntiDestra == null) appuntiDestra = nuovaVistaAppunti(documentoAppunti)
    }

    private fun nuovaVistaAppunti(doc: Documento): EditorView =
        EditorView(context).also {
            configura(it, true)
            it.documento = doc
        }

    /** Ricollega le superfici effettivamente visibili, eliminando prima ogni vecchio collegamento. */
    fun collegaVisteAttive(appuntiSx: Boolean, appuntiDx: Boolean, doppiaPagina: Boolean) {
        scollegaTutte()
        if (!doppiaPagina) return
        val sinistra = if (appuntiSx) appuntiSinistra ?: principale else principale
        val destra = if (appuntiDx) appuntiDestra ?: vistaDestra else vistaDestra
        collega(sinistra, destra)
    }

    fun collegaLibro() = collega(principale, vistaDestra)

    fun scollegaTutte() {
        listOf(principale, vistaDestra, appuntiSinistra, appuntiDestra).forEach {
            it?.foglio?.compagno = null
            it?.vistaCompagna = null
        }
    }

    private fun collega(sinistra: EditorView?, destra: EditorView?) {
        sinistra?.foglio?.compagno = destra?.foglio
        destra?.foglio?.compagno = sinistra?.foglio
        sinistra?.vistaCompagna = destra
        destra?.vistaCompagna = sinistra
    }

    fun visteAttive(appuntiSx: Boolean, appuntiDx: Boolean): Pair<EditorView?, EditorView?> {
        val sinistra = if (appuntiSx) appuntiSinistra ?: principale else principale
        val destra = if (appuntiDx) appuntiDestra ?: vistaDestra else vistaDestra
        return sinistra to destra
    }

    fun copiaColori() {
        listOfNotNull(vistaDestra, appuntiSinistra, appuntiDestra).forEach(::copiaColori)
    }

    private fun copiaColori(vista: EditorView) {
        vista.foglio.colorePagina = principale.foglio.colorePagina
        vista.foglio.coloreScrivania = principale.foglio.coloreScrivania
        vista.foglio.coloreRighe = principale.foglio.coloreRighe
        vista.foglio.coloreAccento = principale.foglio.coloreAccento
        vista.foglio.invalidate()
    }

    fun impostaSpazioSopra(px: Float) {
        listOfNotNull(vistaDestra, appuntiSinistra, appuntiDestra).forEach {
            it.foglio.spazioSopra = px
        }
    }

    fun impostaMaschera(rettangoli: List<RectF>) {
        listOfNotNull(vistaDestra, appuntiSinistra, appuntiDestra).forEach {
            it.impostaMaschera(rettangoli)
        }
    }

    fun impostaDita(attivo: Boolean) {
        listOfNotNull(vistaDestra, appuntiSinistra, appuntiDestra).forEach {
            it.disegnaConDita = attivo
        }
    }

    fun impostaStrumenti(strumenti: StatoStrumenti) {
        listOfNotNull(vistaDestra, appuntiSinistra, appuntiDestra).forEach {
            it.strumenti = strumenti
        }
    }

    fun ridisegnaTutte() {
        listOfNotNull(vistaDestra, appuntiSinistra, appuntiDestra).forEach {
            it.ridisegna()
        }
    }

    fun chiudi() {
        rendererDestra?.close()
        rendererDestra = null
        scollegaTutte()
    }
}
