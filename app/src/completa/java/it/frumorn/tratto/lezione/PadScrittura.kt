package it.frumorn.tratto.lezione

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Preferenze
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.editor.EditorView
import it.frumorn.tratto.editor.FoglioView

/**
 * La striscia dove si scrive a mano: la stessa superficie dell'editor ([EditorView]) su un
 * [Documento] che vive solo in memoria e non viene mai salvato. Dopo ogni invio se ne crea uno nuovo.
 */
class PadScrittura(context: Context, archivio: Archivio, preferenze: Preferenze) {
    val vista = EditorView(context)
    private val documento: Documento

    /** C'e' almeno un tratto: serve ad attivare il pulsante di invio. */
    var haScritto by mutableStateOf(false)
        private set

    init {
        val info = NotaInfo(
            id = Archivio.nuovoId(), titolo = "", cartellaId = null, creata = 0L, modificata = 0L,
            preferita = false, pagine = 1, sfondo = preferenze.sfondoPredefinito, conPdf = false,
        )
        documento = Documento(archivio, info).also { d -> d.apri(); d.pagine.forEach { d.caricaTratti(it) } }
        vista.strumenti = preferenze.strumenti()
        vista.disegnaConDita = preferenze.disegnaConDita
        vista.cancellaScarabocchio = { preferenze.cancellaScarabocchio }
        vista.documento = documento
        vista.alTratto = { haScritto = tratti().isNotEmpty() }
        vista.post { vista.preriscalda() }
        // La striscia e' bassa e larga: la pagina la riempie in larghezza, dalla prima riga in alto.
        vista.foglio.addOnLayoutChangeListener { _, l, _, r, _, vl, _, vr, _ ->
            val w = r - l
            if (w == 0 || w == vr - vl) return@addOnLayoutChangeListener
            val f = vista.foglio
            val s = w * 0.94f / FoglioView.LARGHEZZA
            val cima = -f.ty / f.scala
            f.impostaVista(s, (w - FoglioView.LARGHEZZA * s) / 2f, -cima * s)
        }
    }

    fun tratti(): List<Tratto> = documento.pagine.flatMap { p -> synchronized(p) { ArrayList(p.tratti) } }

    fun applicaColori(carta: Int, scrivania: Int, righe: Int) {
        vista.foglio.colorePagina = carta
        vista.foglio.coloreScrivania = scrivania
        vista.foglio.coloreRighe = righe
        vista.foglio.invalidate()
    }
}
