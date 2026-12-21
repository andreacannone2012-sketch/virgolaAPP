package it.frumorn.tratto.ui.libri.reader

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import it.frumorn.tratto.editor.EditorView

/**
 * Host stabile di una pagina. L'EditorView non viene mai ricreato né spostato tra genitori
 * quando si entra/esce dalla modalità libro: cambia soltanto il livello PDF disegnato dietro.
 *
 * In modalità normale la vista funziona come il classico editor multi-pagina. In modalità libro
 * lo stesso FoglioView diventa un livello annotazioni trasparente, sopra al PDF indipendente.
 */
class SuperficiePaginaLibro(
    context: Context,
    val annotazioni: EditorView,
) : FrameLayout(context) {

    private var motore: MotorePdfLibro? = null
    private var livelloPdf: LivelloPdfLibro? = null
    private var callbackMovimentoOriginale: (() -> Unit)? = null
    private var callbackMovimentoInstallato = false
    private var alFallirePagina: (Int) -> Unit = {}
    private var ultimoTentativo = 0

    init {
        clipChildren = true
        clipToPadding = true
        addView(
            annotazioni,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
    }

    /**
     * Aggiorna la superficie senza toccare il documento o la cronologia dell'editor.
     * [mostraPdf] è false per le note e per gli Appunti.
     */
    fun configura(
        motorePdf: MotorePdfLibro?,
        mostraPdf: Boolean,
        pagina: Int,
        numeroPagine: Int,
        dorso: Int,
        tentativo: Int = 0,
        alFallirePagina: (Int) -> Unit = {},
    ) {
        this.alFallirePagina = alFallirePagina
        if (tentativo != ultimoTentativo) {
            ultimoTentativo = tentativo
            livelloPdf?.riprovaRendering()
        }
        val usaPdf = mostraPdf && motorePdf != null && pagina in 0 until numeroPagine
        if (usaPdf) collegaMotore(motorePdf!!)
        else scollegaMotore()

        annotazioni.foglio.dorso = if (pagina < 0 || pagina == TUTTE_PAGINE) 0 else dorso
        val valida = pagina == TUTTE_PAGINE || pagina in 0 until numeroPagine
        visibility = if (valida) View.VISIBLE else View.INVISIBLE

        if (pagina == TUTTE_PAGINE) {
            annotazioni.foglio.mostraTuttePagine()
        } else if (valida && annotazioni.foglio.soloPagina != pagina) {
            annotazioni.foglio.mostraSoloPagina(pagina)
        }
        livelloPdf?.invalidate()
    }

    private fun collegaMotore(nuovo: MotorePdfLibro) {
        if (motore === nuovo && livelloPdf != null) {
            annotazioni.foglio.soloAnnotazioni = true
            annotazioni.foglio.disegnaPdf = false
            livelloPdf?.collega(annotazioni.foglio)
            return
        }

        scollegaMotore()
        motore = nuovo
        annotazioni.foglio.soloAnnotazioni = true
        annotazioni.foglio.disegnaPdf = false

        val livello = LivelloPdfLibro(context, nuovo) { pdfPagina -> this.alFallirePagina(pdfPagina) }
        livello.collega(annotazioni.foglio)
        livelloPdf = livello
        addView(
            livello,
            0,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        if (!callbackMovimentoInstallato) {
            callbackMovimentoOriginale = annotazioni.foglio.alMovimento
            annotazioni.foglio.alMovimento = {
                callbackMovimentoOriginale?.invoke()
                livelloPdf?.invalidate()
            }
            callbackMovimentoInstallato = true
        }
    }

    private fun scollegaMotore() {
        livelloPdf?.let { livello ->
            removeView(livello)
            livello.liberaRiferimenti()
        }
        livelloPdf = null
        motore = null
        annotazioni.foglio.soloAnnotazioni = false
        annotazioni.foglio.disegnaPdf = true
        if (callbackMovimentoInstallato) {
            annotazioni.foglio.alMovimento = callbackMovimentoOriginale
            callbackMovimentoOriginale = null
            callbackMovimentoInstallato = false
        }
    }

    override fun onDetachedFromWindow() {
        // Non invalidare i riferimenti: Compose può staccare e riattaccare temporaneamente
        // l'host durante una transizione o una riconfigurazione della finestra.
        super.onDetachedFromWindow()
    }

    companion object {
        const val TUTTE_PAGINE = -100
    }
}
