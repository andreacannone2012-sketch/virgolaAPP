package it.frumorn.tratto.ui.editor

import android.content.Context
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
    private val preparaRipiego: (alPronto: (PdfSfondo?) -> Unit) -> Unit,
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

    /** Vero se né il motore principale né il renderer di ripiego sono riusciti ad aprire il PDF. */
    var erroreDocumento by mutableStateOf(false)
        private set

    /** Pagine del PDF (indice PDF) che il motore non è riuscito a disegnare. */
    var pagineFallite by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** Cambia a ogni «Riprova»: le superfici azzerano le pagine fallite e richiedono di nuovo il disegno. */
    var tentativiRendering by mutableIntStateOf(0)
        private set

    private var motoreAvviato = false
    private var ripiegoRichiesto = false
    private var sfondoRipiego: PdfSfondo? = null
    private var generazione = 0

    /** Un unico renderer per tutte le pagine, senza PdfRenderer paralleli per pannello. */
    fun preparaLibro() {
        if (!motoreAvviato) {
            motoreAvviato = true
            val gen = generazione
            val nuovoMotore = runCatching {
                MotorePdfLibro(archivio.filePdf(idLibro)) { risultato ->
                    if (gen != generazione) return@MotorePdfLibro
                    if (risultato.isSuccess) {
                        erroreDocumento = false
                        paginaPdfPronta()
                    } else {
                        android.util.Log.e("VirgolaLibro", "Apertura PDF non riuscita: uso il renderer di compatibilità", risultato.exceptionOrNull())
                        motorePdf?.close()
                        motorePdf = null
                        collegaRipiego(gen)
                    }
                }
            }.onFailure {
                android.util.Log.e("VirgolaLibro", "Impossibile inizializzare il lettore PDF: uso il renderer di compatibilità", it)
            }.getOrNull()
            motorePdf = nuovoMotore
            if (nuovoMotore == null) collegaRipiego(gen)
        } else if (motorePdf == null) {
            collegaRipiego(generazione)
        }

        if (vistaDestra != null) {
            sfondoRipiego?.let { applicaRipiego(it, vistaDestra!!) }
            return
        }
        val doc = documento() ?: return
        val vista = EditorView(context)
        configura(vista, false)
        sfondoRipiego?.let { applicaRipiego(it, vista) }
        vista.documento = doc
        vistaDestra = vista
    }

    /** Chiede il renderer di ripiego solo quando il motore principale non è disponibile. */
    private fun collegaRipiego(gen: Int) {
        if (ripiegoRichiesto || gen != generazione) return
        ripiegoRichiesto = true
        preparaRipiego { sfondo ->
            if (gen != generazione) return@preparaRipiego
            if (sfondo == null) {
                ripiegoRichiesto = false
                // Anche il renderer di ripiego non è disponibile: l'utente deve vedere l'errore, non una rotella infinita.
                erroreDocumento = true
                return@preparaRipiego
            }
            erroreDocumento = false
            sfondoRipiego = sfondo
            applicaRipiego(sfondo, principale)
            vistaDestra?.let { applicaRipiego(sfondo, it) }
            paginaPdfPronta()
        }
    }

    /** Segnala una pagina che il motore non è riuscito a disegnare (indice PDF). */
    fun segnalaErrorePagina(pdfPagina: Int) {
        pagineFallite = pagineFallite + pdfPagina
    }

    /**
     * Retry richiesto dall'utente: azzera gli errori di pagina e fa ridisegnare le superfici.
     * Se il motore principale non è disponibile si riparte da zero, riprovando prima il motore.
     */
    fun riprovaRendering() {
        pagineFallite = emptySet()
        tentativiRendering++
        if (motorePdf == null) {
            erroreDocumento = false
            if (motoreAvviato) {
                generazione++
                motoreAvviato = false
                ripiegoRichiesto = false
                sfondoRipiego = null
            }
            preparaLibro()
        } else {
            erroreDocumento = false
        }
    }

    private fun applicaRipiego(sfondo: PdfSfondo, vista: EditorView) {
        vista.foglio.pdf = sfondo
        // Il foglio può aver già disegnato la pagina senza PDF: la cache va rifatta.
        vista.foglio.rifaiCache()
        vista.foglio.invalidate()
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
        generazione++
        motoreAvviato = false
        ripiegoRichiesto = false
        sfondoRipiego = null
        erroreDocumento = false
        pagineFallite = emptySet()
        scollegaTutte()
        // Il PdfSfondo di ripiego può essere condiviso con la vista principale:
        // staccarlo evita che release() lo chiuda mentre il foglio lo usa ancora.
        vistaDestra?.foglio?.pdf = null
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
