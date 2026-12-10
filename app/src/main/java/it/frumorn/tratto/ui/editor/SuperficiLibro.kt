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
import it.frumorn.tratto.ui.libri.reader.MotorePdfLibro

/**
 * Gestisce le superfici interattive e un singolo motore PDF condiviso da tutte le pagine del libro.
 * Le viste Appunti sono editor normali: non possiedono un renderer PDF.
 */
internal class SuperficiLibro(
    context: Context,
    private val idLibro: String,
    private val archivio: Archivio,
    private val principale: EditorView,
    private val documento: () -> Documento?,
    private val configura: (EditorView, Boolean) -> Unit,
    private val paginaPdfPronta: () -> Unit,
    private val rendererDiRipiego: () -> PdfSfondo?,
) {
    private val context = context

    var vistaDestra by mutableStateOf<EditorView?>(null)
        private set
    var appuntiSinistra by mutableStateOf<EditorView?>(null)
        private set
    var appuntiDestra by mutableStateOf<EditorView?>(null)
        private set

    var motorePdf by mutableStateOf<MotorePdfLibro?>(null)
        private set

    /** Un unico renderer per tutte le pagine, senza PdfRenderer paralleli per pannello. */
    fun preparaLibro() {
        if (motorePdf == null) {
            val nuovoMotore = runCatching {
                MotorePdfLibro(archivio.filePdf(idLibro)) { risultato ->
                    if (risultato.isSuccess) {
                        paginaPdfPronta()
                    } else {
                        android.util.Log.e("VirgolaLibro", "Apertura PDF non riuscita: uso il renderer di compatibilità", risultato.exceptionOrNull())
                        motorePdf?.close()
                        motorePdf = null
                        vistaDestra?.foglio?.pdf = rendererDiRipiego()
                        paginaPdfPronta()
                    }
                }
            }.onFailure {
                android.util.Log.e("VirgolaLibro", "Impossibile inizializzare il lettore PDF: uso il renderer di compatibilità", it)
            }.getOrNull()
            motorePdf = nuovoMotore
        }

        if (vistaDestra != null) {
            vistaDestra?.foglio?.pdf = rendererDiRipiego()
            return
        }
        val doc = documento() ?: return
        val vista = EditorView(context)
        configura(vista, false)
        vista.foglio.pdf = rendererDiRipiego()
        vista.documento = doc
        vistaDestra = vista
    }

    /** Crea le superfici degli appunti collegate allo stesso documento, una per lato quando serve. */
    fun preparaAppunti(documentoAppunti: Documento, doppia: Boolean) {
        if (appuntiSinistra == null) appuntiSinistra = nuovaVistaAppunti(documentoAppunti)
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
        scollegaTutte()
        vistaDestra?.release()
        appuntiSinistra?.release()
        appuntiDestra?.release()
        motorePdf?.close()
        motorePdf = null
        vistaDestra = null
        appuntiSinistra = null
        appuntiDestra = null
    }
}
