package it.frumorn.tratto.lezione

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Chi legge ad alta voce. [parla] torna quando la lettura e' finita; per interromperla basta
 * cancellare la coroutine che la sta eseguendo.
 */
interface Voce {
    suspend fun parla(testo: String, velocita: Float)
    fun pausa()
    fun riprendi()
    fun chiudi() {}
}

/** Ripiego finche' la voce neurale non e' scaricata: il TextToSpeech di Android (un po' robotico). */
class VoceAndroid(context: Context) : Voce {
    private val pronto = CompletableDeferred<Boolean>()
    private val tts = TextToSpeech(context.applicationContext) { stato -> pronto.complete(stato == TextToSpeech.SUCCESS) }
    @Volatile private var inPausa = false

    /** Perche' la voce di Android non ha parlato, se non l'ha fatto. */
    @Volatile var problema: String? = null
        private set

    override suspend fun parla(testo: String, velocita: Float) {
        if (!pronto.await()) {
            problema = "Il tablet non ha nessun motore di sintesi vocale di Android. Scarica la voce neurale in Impostazioni › Lezioni."
            return
        }
        val lingua = tts.setLanguage(Locale.ITALIAN)
        if (lingua == TextToSpeech.LANG_MISSING_DATA || lingua == TextToSpeech.LANG_NOT_SUPPORTED) {
            problema = "La voce di Android non ha l'italiano installato."
            return
        }
        problema = null
        tts.setSpeechRate(velocita)
        var n = 0
        while (true) {
            // In pausa prima della frase non si parla: si aspetta la ripresa (o l'annullamento).
            while (inPausa) delay(100)
            val fine = CompletableDeferred<Unit>()
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { fine.complete(Unit) }
                override fun onStop(utteranceId: String?, interrupted: Boolean) { fine.complete(Unit) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { problema = "La voce di Android ha dato errore."; fine.complete(Unit) }
            })
            if (tts.speak(testo, TextToSpeech.QUEUE_FLUSH, null, "lezione-${n++}") != TextToSpeech.SUCCESS) {
                problema = "La voce di Android non riesce a leggere questa frase."
                return
            }
            try {
                fine.await()
            } catch (e: CancellationException) {
                tts.stop()
                throw e
            }
            if (!inPausa) return
            // In pausa la frase si ferma; alla ripresa riparte dall'inizio della frase.
            while (inPausa) delay(100)
        }
    }

    override fun pausa() { inPausa = true; tts.stop() }
    override fun riprendi() { inPausa = false }
    override fun chiudi() { tts.shutdown() }
}
