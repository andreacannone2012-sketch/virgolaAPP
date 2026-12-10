package it.frumorn.tratto.ui.libri.reader

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.editor.EditorView

/**
 * Superficie di una singola pagina del lettore.
 *
 * Il PDF è il livello inferiore, renderizzato da MotorePdfLibro.
 * EditorView rimane soltanto il livello interattivo di annotazioni: non disegna carta o PDF.
 * Le due superfici usano la trasformazione di FoglioView per mantenere l'allineamento.
 */
class SuperficiePaginaLibro(
    context: Context,
    motore: MotorePdfLibro,
) : FrameLayout(context) {

    val annotazioni = EditorView(context)
    private val pdf = LivelloPdfLibro(context, motore)

    init {
        clipChildren = true
        clipToPadding = true

        addView(pdf, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(annotazioni, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        annotazioni.foglio.soloAnnotazioni = true
        annotazioni.foglio.disegnaPdf = false
        pdf.collega(annotazioni.foglio)

        // EditorView possiede già un callback interno per cursore, selezione e pagina corrente.
        // Lo conserviamo e aggiungiamo soltanto l'invalidazione del livello PDF.
        val movimentoEsistente = annotazioni.foglio.alMovimento
        annotazioni.foglio.alMovimento = {
            movimentoEsistente?.invoke()
            pdf.invalidate()
        }
        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> pdf.invalidate() }
    }

    fun mostra(documento: Documento, pagina: Int) {
        annotazioni.documento = documento
        annotazioni.foglio.mostraSoloPagina(pagina)
        pdf.invalidate()
    }

    /** Collega due pagine di uno spread per condividere pan e zoom. */
    fun collegaSpread(compagna: SuperficiePaginaLibro?) {
        annotazioni.foglio.compagno = compagna?.annotazioni?.foglio
        compagna?.annotazioni?.foglio?.compagno = annotazioni.foglio
        annotazioni.foglio.ridisegnaLivello()
        compagna?.annotazioni?.foglio?.ridisegnaLivello()
        pdf.invalidate()
        compagna?.pdf?.invalidate()
    }

    fun riprovaRenderingPdf() = pdf.riprovaRendering()

    fun chiudi() {
        annotazioni.release()
        pdf.liberaRiferimenti()
        annotazioni.foglio.compagno = null
    }
}
