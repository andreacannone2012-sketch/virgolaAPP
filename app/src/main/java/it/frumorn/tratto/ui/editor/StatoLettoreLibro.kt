package it.frumorn.tratto.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.Preferenze
import it.frumorn.tratto.ui.libri.model.DepositoSegnalibriPdf
import it.frumorn.tratto.ui.libri.model.StatoSegnalibriPdf

/**
 * Stato persistente e navigazione del lettore PDF.
 *
 * Non contiene View o renderer: gestisce soltanto pagina, preferenza di layout, segnalibri,
 * salti e numerazione stampata. LettoreLibro coordina questo stato con le superfici grafiche.
 * I segnalibri PDF vivono in [StatoSegnalibriPdf]: sono pagine di uno specifico documento.
 */
internal class StatoLettoreLibro(
    private val idLibro: String,
    private val preferenze: Preferenze,
    depositoSegnalibri: DepositoSegnalibriPdf,
) {
    var pagina by mutableIntStateOf(preferenze.paginaLibro(idLibro).coerceAtLeast(0))
        private set

    /** null = automatico (orientamento), true = doppia, false = singola. */
    var doppiaPagina by mutableStateOf(preferenze.doppiaPaginaLibro(idLibro))
        private set

    private val segnalibriPdf = StatoSegnalibriPdf(idLibro, depositoSegnalibri)

    var segnalibri by mutableStateOf(segnalibriPdf.pagine)
        private set

    var etichetteSegnalibri by mutableStateOf(segnalibriPdf.etichette)
        private set

    private fun aggiornaSegnalibri() {
        segnalibri = segnalibriPdf.pagine
        etichetteSegnalibri = segnalibriPdf.etichette
    }

    fun etichettaSegnalibro(pagina: Int): String? = segnalibriPdf.etichetta(pagina)

    /** Destinazione effettiva nel PDF per il segnalibro della pagina [pagina], se registrata. */
    fun destinazioneSegnalibro(pagina: Int): Int? = segnalibriPdf.destinazione(pagina)

    fun impostaEtichettaSegnalibro(pagina: Int, valore: String) {
        if (segnalibriPdf.impostaEtichetta(pagina, valore)) aggiornaSegnalibri()
    }

    /** Crea il segnalibro dalla pagina [pagina] con la destinazione PDF [pdfPagina] e il nome dato. */
    fun aggiungiSegnalibro(pagina: Int, pdfPagina: Int, nome: String, numeroPagine: Int): Boolean {
        val esito = segnalibriPdf.crea(pagina, pdfPagina, nome, numeroPagine)
        if (esito) aggiornaSegnalibri()
        return esito
    }

    fun rinominaSegnalibro(pagina: Int, nome: String): Boolean {
        val esito = segnalibriPdf.rinomina(pagina, nome)
        if (esito) aggiornaSegnalibri()
        return esito
    }

    var scartoNumeri by mutableIntStateOf(preferenze.scartoLibro(idLibro))
        private set

    var saltoPrecedente by mutableStateOf<Int?>(null)
        private set

    fun impostaPagina(valore: Int, numeroPagine: Int) {
        pagina = valore.coerceIn(0, maxOf(0, numeroPagine - 1))
    }

    fun vai(p: Int, numeroPagine: Int, daSalto: Boolean = false) {
        val destinazione = p.coerceIn(0, maxOf(0, numeroPagine - 1))
        if (daSalto && destinazione != pagina) {
            saltoPrecedente = pagina
        } else if (!daSalto && saltoPrecedente == destinazione) {
            saltoPrecedente = null
        }
        pagina = destinazione
    }

    fun tornaDaSalto(numeroPagine: Int) {
        val precedente = saltoPrecedente ?: return
        saltoPrecedente = null
        vai(precedente, numeroPagine)
    }

    fun annullaSalto() {
        saltoPrecedente = null
    }

    fun impostaDoppiaPagina(doppia: Boolean?) {
        doppiaPagina = doppia
        preferenze.impostaDoppiaPaginaLibro(idLibro, doppia)
    }

    fun ricorda(p: Int = pagina) {
        preferenze.salvaPaginaLibro(idLibro, p)
    }

    fun impostaScarto(valore: Int) {
        scartoNumeri = valore
        preferenze.salvaScartoLibro(idLibro, valore)
    }

    fun nomePagina(p: Int): String {
        val stampata = p + 1 - scartoNumeri
        return if (stampata >= 1) "$stampata" else "(${p + 1})"
    }

    fun vaiAStampata(n: Int, numeroPagine: Int, daSalto: Boolean = false) {
        vai(n - 1 + scartoNumeri, numeroPagine, daSalto)
    }

    fun alternaSegnalibro(pagine: List<Int>, numeroPagine: Int, pdfPagina: Int = -1) {
        segnalibriPdf.alterna(pagine, numeroPagine, pdfPagina)
        aggiornaSegnalibri()
    }

    fun togliSegnalibro(p: Int) {
        segnalibriPdf.elimina(p)
        aggiornaSegnalibri()
    }
}
