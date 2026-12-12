package it.frumorn.tratto.lezione

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ReceiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Un blocco della lavagna e quanti caratteri ne sono gia' stati scritti. */
class BloccoVisibile(val blocco: Blocco) {
    var scritti by mutableIntStateOf(0)
}

/**
 * Scrive i passi sulla lavagna, un carattere alla volta, mentre la voce legge la frase:
 * pausa, salto e velocita' sono qui, non nella sessione.
 */
class RiproduzionePassi(
    private val voce: VoceLezione,
    private val scope: CoroutineScope,
    private val velocitaDi: () -> Float,
    private val mutoDi: () -> Boolean,
) {
    val visibili = mutableStateListOf<BloccoVisibile>()
    var inEsecuzione by mutableStateOf(false)
        private set
    var inPausa by mutableStateOf(false)
        private set
    /** L'ultimo passo letto: e' quello che "Non ho capito" fa rispiegare. */
    var passoCorrente: Passo? = null
        private set

    private var lavoro: Job? = null
    private var voceJob: Job? = null
    @Volatile private var saltare = false

    /** Legge i passi man mano che arrivano; [aFineLezione] e' chiamato quando la lavagna e' completa. */
    fun avvia(canale: ReceiveChannel<Passo>, aFineLezione: () -> Unit) {
        inEsecuzione = true
        inPausa = false
        lavoro = scope.launch {
            for (p in canale) {
                passoCorrente = p
                saltare = false
                voceJob = launch {
                    if (!mutoDi() && p.dire.isNotBlank()) voce.parla(p.dire, velocitaDi())
                }
                val scrittura = launch {
                    for (b in p.blocchi) {
                        val v = BloccoVisibile(b)
                        visibili.add(v)
                        for (i in 1..b.lunghezza) {
                            if (saltare) { v.scritti = b.lunghezza; break }
                            while (inPausa) delay(100)
                            v.scritti = i
                            delay(
                                (if (b.tipo == TipoBlocco.TITOLO) 55L else if (b.composto) 16L else 42L)
                                    .scaled(),
                            )
                        }
                        if (!saltare) delay(250L.scaled())
                    }
                }
                voceJob?.join()
                scrittura.join()
            }
            inEsecuzione = false
            aFineLezione()
        }
    }

    /** Completa subito il passo che si sta scrivendo e passa al successivo. */
    fun salta() {
        if (!inEsecuzione) return
        saltare = true
        inPausa = false
        voceJob?.cancel()
    }

    /** Ferma la frase in corso (quando si silenzia la lezione). */
    fun fermaVoce() { voceJob?.cancel() }

    fun alternaPausa() {
        if (!inEsecuzione) return
        inPausa = !inPausa
        if (inPausa) voce.pausa() else voce.riprendi()
    }

    fun interrompi() {
        lavoro?.cancel()
        lavoro = null
        inEsecuzione = false
        inPausa = false
    }

    fun dimenticaPasso() { passoCorrente = null }

    private fun Long.scaled(): Long = (this / velocitaDi()).toLong().coerceAtLeast(5L)
}
