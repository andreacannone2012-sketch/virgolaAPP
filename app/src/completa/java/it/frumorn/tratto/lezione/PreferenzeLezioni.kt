package it.frumorn.tratto.lezione

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Impostazioni delle lezioni (a parte, cosi' la versione libera non ne sa niente). */
class PreferenzeLezioni private constructor(context: Context) {
    private val sp = context.getSharedPreferences("lezioni", Context.MODE_PRIVATE)

    var indirizzo by mutableStateOf(sp.getString("indirizzo", "") ?: "")
        private set
    fun impostaIndirizzo(v: String) { indirizzo = v; sp.edit { putString("indirizzo", v) } }

    /** Endpoint Lumen Learn sul NAS, distinto dal vecchio backend Lavagna. */
    var indirizzoLumen by mutableStateOf(sp.getString("indirizzo_lumen", "") ?: "")
        private set
    fun impostaIndirizzoLumen(v: String) {
        indirizzoLumen = v.trim().trimEnd('/')
        sp.edit { putString("indirizzo_lumen", indirizzoLumen) }
    }

    /** ID anonimo restituito da Lumen, riutilizzato nel cookie per non frammentare le evidenze. */
    var lumenLearnerId by mutableStateOf(sp.getString("lumen_learner_id", "") ?: "")
        private set
    fun impostaLumenLearnerId(v: String?) {
        lumenLearnerId = v.orEmpty()
        sp.edit { putString("lumen_learner_id", lumenLearnerId) }
    }

    var velocita by mutableFloatStateOf(sp.getFloat("velocita", 1f))
        private set
    fun impostaVelocita(v: Float) { velocita = v; sp.edit { putFloat("velocita", v) } }

    var muto by mutableStateOf(sp.getBoolean("muto", false))
        private set
    fun impostaMuto(v: Boolean) { muto = v; sp.edit { putBoolean("muto", v) } }

    companion object {
        @Volatile private var istanza: PreferenzeLezioni? = null
        fun di(context: Context): PreferenzeLezioni =
            istanza ?: synchronized(this) { istanza ?: PreferenzeLezioni(context.applicationContext).also { istanza = it } }
    }
}
