package it.frumorn.tratto.lezione

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Il quiz di ripasso: chiede le domande al server e tiene il punteggio. */
class GestioneQuiz(
    private val scope: CoroutineScope,
    private val indirizzo: () -> String,
    private val lezione: () -> Lezione?,
    private val suErrore: (String) -> Unit,
) {
    var quiz by mutableStateOf<StatoQuiz?>(null)
        private set
    var inCaricamento by mutableStateOf(false)
        private set

    fun avvia() {
        val l = lezione() ?: return
        if (inCaricamento) return
        inCaricamento = true
        scope.launch {
            runCatching { ClienteLezioni.quiz(indirizzo(), l) }
                .onSuccess { quiz = StatoQuiz(it) }
                .onFailure { e -> suErrore("Non sono riuscito a preparare il quiz: ${e.message ?: e.javaClass.simpleName}") }
            inCaricamento = false
        }
    }

    fun rispondi(i: Int) {
        val q = quiz ?: return
        if (q.scelta != null || q.finito) return
        q.scelta = i
        if (i == q.domande[q.indice].giusta) q.punti++
    }

    fun avanti() { quiz?.let { it.indice++; it.scelta = null } }
    fun chiudi() { quiz = null }
}
