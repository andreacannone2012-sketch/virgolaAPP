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
