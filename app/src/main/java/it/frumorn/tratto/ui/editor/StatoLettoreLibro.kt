package it.frumorn.tratto.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.Preferenze

/**
 * Stato persistente e navigazione del lettore PDF.
 *
 * Non contiene View o renderer: gestisce soltanto pagina, preferenza di layout, segnalibri,
 * salti e numerazione stampata. LettoreLibro coordina questo stato con le superfici grafiche.
 */
internal class StatoLettoreLibro(
    private val idLibro: String,
    private val preferenze: Preferenze,
) {
    var pagina by mutableIntStateOf(preferenze.paginaLibro(idLibro).coerceAtLeast(0))
        private set

    /** null = automatico (orientamento), true = doppia, false = singola. */
    var doppiaPagina by mutableStateOf(preferenze.doppiaPaginaLibro(idLibro))
        private set

    var segnalibri by mutableStateOf(preferenze.segnalibri(idLibro))
        private set

    var etichetteSegnalibri by mutableStateOf(preferenze.etichetteSegnalibri(idLibro))
        private set

    fun etichettaSegnalibro(pagina: Int): String? = etichetteSegnalibri[pagina]

    fun impostaEtichettaSegnalibro(pagina: Int, valore: String) {
        if (pagina !in segnalibri) return
        preferenze.salvaEtichettaSegnalibro(idLibro, pagina, valore)
        etichetteSegnalibri = preferenze.etichetteSegnalibri(idLibro)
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

    fun alternaSegnalibro(pagine: List<Int>, numeroPagine: Int) {
        val valide = pagine.filter { it in 0 until numeroPagine }
        if (valide.isEmpty()) return
        if (valide.any { it in segnalibri }) {
            segnalibri = segnalibri - valide.toSet()
            etichetteSegnalibri = etichetteSegnalibri - valide.toSet()
            valide.forEach { preferenze.salvaEtichettaSegnalibro(idLibro, it, "") }
        } else {
            segnalibri = segnalibri + valide.first()
        }
        preferenze.salvaSegnalibri(idLibro, segnalibri)
    }

    fun togliSegnalibro(p: Int) {
        segnalibri = segnalibri - p
        etichetteSegnalibri = etichetteSegnalibri - p
        preferenze.salvaEtichettaSegnalibro(idLibro, p, "")
        preferenze.salvaSegnalibri(idLibro, segnalibri)
    }
}
