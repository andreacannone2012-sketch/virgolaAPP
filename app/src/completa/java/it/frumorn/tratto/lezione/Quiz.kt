package it.frumorn.tratto.lezione

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONException
import org.json.JSONObject

/** Una domanda a risposta multipla: [giusta] e' l'indice dell'opzione corretta. */
data class DomandaQuiz(val domanda: String, val opzioni: List<String>, val giusta: Int, val perche: String) {
    companion object {
        /** Legge {"questions":[{"q","options","answer","why"}]}; scarta le domande malformate. */
        fun elencoDa(testo: String): List<DomandaQuiz> {
            val o = JSONObject(testo)
            val a = o.optJSONArray("questions") ?: throw JSONException("il quiz non contiene domande")
            val r = ArrayList<DomandaQuiz>()
            for (i in 0 until a.length()) {
                val q = a.optJSONObject(i) ?: continue
                val op = q.optJSONArray("options") ?: continue
                val opzioni = (0 until op.length()).map { op.optString(it, "") }.filter { it.isNotBlank() }
                val giusta = q.optInt("answer", -1)
                if (q.optString("q", "").isBlank() || opzioni.size < 2 || giusta !in opzioni.indices) continue
                r += DomandaQuiz(q.optString("q"), opzioni, giusta, q.optString("why", ""))
            }
            if (r.isEmpty()) throw JSONException("il quiz non contiene domande valide")
            return r
        }
    }
}

/** Dove sei arrivato nel quiz. */
class StatoQuiz(val domande: List<DomandaQuiz>) {
    var indice by mutableIntStateOf(0)
    var scelta by mutableStateOf<Int?>(null)
    var punti by mutableIntStateOf(0)
    val finito: Boolean get() = indice >= domande.size
}
