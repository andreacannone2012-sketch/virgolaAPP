package it.frumorn.tratto.lezione

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import it.frumorn.tratto.data.Archivio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Rilegge a voce una lezione salvata senza aprire la scheda Lezioni: serve al pulsante nella nota nata dalla lezione.
 * Usa la voce neurale se e' scaricata, altrimenti quella di Android, e la velocita' scelta nelle Lezioni.
 */
class Riascolto(contesto: Context, private val archivio: Archivio) {
    private val app = contesto.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var voce: Voce? = null
    private var lavoro: Job? = null

    var inCorso by mutableStateOf(false); private set
    var inPausa by mutableStateOf(false); private set
    /** L'indice del passo che si sta leggendo, o -1. */
    var passo by mutableIntStateOf(-1); private set
    /** Perche' la voce non ha parlato, se non l'ha fatto. */
    var avviso by mutableStateOf<String?>(null); private set

    fun avvia(id: String) {
        if (inCorso) return
        inCorso = true
        inPausa = false
        avviso = null
        lavoro = scope.launch {
            try {
                val l = ArchivioLezioni(app, archivio.radice).leggi(id)
                if (l == null) { avviso = "Questa lezione non c'e' piu'."; return@launch }
                var v: Voce = if (VoceNeurale.pronta(app)) VoceNeurale(app) else VoceAndroid(app)
                voce = v
                VoceNeurale.ultimoErrore = null
                val velocita = PreferenzeLezioni.di(app).velocita
                for ((i, p) in l.passi.withIndex()) if (p.dire.isNotBlank()) {
                    passo = i
                    try {
                        v.parla(p.dire, velocita)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        if (v !is VoceNeurale) throw t
                        VoceNeurale.ultimoErrore = "${t.javaClass.simpleName}: ${t.message}"
                        v.chiudi()
                        v = VoceAndroid(app)
                        voce = v
                        v.parla(p.dire, velocita)
                    }
                }
                avviso = when (v) {
                    is VoceNeurale -> VoceNeurale.ultimoErrore?.let { "La voce neurale ha un problema: $it" }
                    is VoceAndroid -> v.problema
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                avviso = "La voce non riesce a parlare: ${t.javaClass.simpleName}: ${t.message}"
            } finally {
                voce?.chiudi()
                voce = null
                inCorso = false
                inPausa = false
                passo = -1
            }
        }
    }

    fun alternaPausa() {
        val v = voce ?: return
        if (inPausa) { v.riprendi(); inPausa = false } else { v.pausa(); inPausa = true }
    }

    /** Interrompe la lettura (anche uscendo dalla nota). */
    fun ferma() { lavoro?.cancel() }
}
