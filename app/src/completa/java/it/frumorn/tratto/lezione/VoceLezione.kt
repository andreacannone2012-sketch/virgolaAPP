package it.frumorn.tratto.lezione

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException

/**
 * La voce della lezione: usa quella neurale se e' installata, altrimenti quella di Android,
 * e se la neurale si rompe in corsa passa al ripiego segnalandolo sulla lavagna.
 */
class VoceLezione(private val app: Context) {
    var parlando by mutableStateOf(false)
        private set
    /** Se la voce non parte, qui c'e' il motivo: la lavagna lo mostra invece di restare muta. */
    var avviso by mutableStateOf<String?>(null)
        private set

    private var neurale: VoceNeurale? = null
    private var android: VoceAndroid? = null
    private var attiva: Voce? = null

    val neuraleInstallata: Boolean get() = VoceNeurale.pronta(app)

    private fun scegli(): Voce {
        val v: Voce = if (VoceNeurale.pronta(app)) {
            neurale ?: VoceNeurale(app).also { neurale = it }
        } else {
            android ?: VoceAndroid(app).also { android = it }
        }
        attiva = v
        return v
    }

    fun pausa() { attiva?.pausa() }
    fun riprendi() { attiva?.riprendi() }
    fun azzeraAvviso() { avviso = null }

    /** Legge una frase e torna quando l'ha finita: un problema della voce non ferma la lezione. */
    suspend fun parla(testo: String, velocita: Float) {
        var voce = scegli()
        parlando = true
        try {
            try {
                voce.parla(testo, velocita)
                segnala(voce)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // La voce neurale e' rotta: si annota il motivo e si ripiega su quella di Android.
                if (voce !is VoceNeurale) throw t
                VoceNeurale.ultimoErrore = "${t.javaClass.simpleName}: ${t.message}"
                voce = android ?: VoceAndroid(app).also { android = it }
                attiva = voce
                avviso = "La voce neurale non parte (${VoceNeurale.ultimoErrore}). Uso quella di Android."
                voce.parla(testo, velocita)
                segnala(voce)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            avviso = "La voce non riesce a parlare: ${t.javaClass.simpleName}: ${t.message}"
        } finally {
            parlando = false
        }
    }

    /** Dopo una frase: se la voce ha avuto un problema, lo si annota per mostrarlo. */
    private fun segnala(v: Voce) {
        val problema = when (v) {
            is VoceNeurale -> VoceNeurale.ultimoErrore?.let { "La voce neurale ha un problema: $it" }
            is VoceAndroid -> v.problema
            else -> null
        }
        if (problema != null) avviso = problema
    }

    fun chiudi() {
        neurale?.chiudi()
        android?.chiudi()
    }
}
