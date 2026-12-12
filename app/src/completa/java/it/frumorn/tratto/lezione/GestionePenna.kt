package it.frumorn.tratto.lezione

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * La penna sopra la lavagna: tratto o evidenziatore, colore, annulla e cancella.
 * Ogni cambio di tratti chiama [suCambio], che li salva con la lezione.
 */
class GestionePenna(private val suCambio: (List<Annotazione>) -> Unit) {
    var penna by mutableStateOf(false)
        private set
    var colorePenna by mutableIntStateOf(0xFFD32F2F.toInt())
        private set
    var evidenziatore by mutableStateOf(false)
        private set
    val annotazioni = mutableStateListOf<Annotazione>()

    fun alterna() { penna = !penna }
    fun alternaPennaSpenta() { penna = false }
    fun scegliColore(c: Int) { colorePenna = c; evidenziatore = false }
    fun alternaEvidenziatore() { evidenziatore = !evidenziatore }

    fun aggiungi(a: Annotazione) { annotazioni += a; suCambio(annotazioni.toList()) }
    fun annulla() { if (annotazioni.isNotEmpty()) { annotazioni.removeAt(annotazioni.lastIndex); suCambio(annotazioni.toList()) } }
    fun cancella() { if (annotazioni.isNotEmpty()) { annotazioni.clear(); suCambio(annotazioni.toList()) } }

    fun carica(tratti: List<Annotazione>) { annotazioni.clear(); annotazioni.addAll(tratti) }

    /** Spegne la penna e svuota i tratti: per una lezione nuova o appena aperta. */
    fun azzera() {
        penna = false
        annotazioni.clear()
    }
}
