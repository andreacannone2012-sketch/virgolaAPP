package it.frumorn.tratto.lezione

import android.content.Context
import it.frumorn.tratto.data.scriviAtomico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class Esito { NON_LA_SO, COSI_COSI, LA_SO }

/** Una carta di ripasso ricavata da un blocco di una lezione: [fronte] e' la domanda, [retro] la risposta. */
data class Carta(val id: String, val lezione: String, val fronte: String, val retro: String, val esempio: String?)

/**
 * Ripasso a intervalli (sistema a scatole di Leitner) sulle lezioni salvate. Le carte si ricavano da sole, senza
 * server: definizioni (termine -> spiegazione), elenchi (titolo -> voci) e mappe (argomento -> rami principali).
 * Lo stato sta in `lezioni/ripasso.stato`, dentro l'albero dell'archivio: entra nel backup con le lezioni.
 */
class Ripasso(@Suppress("UNUSED_PARAMETER") contesto: Context, radice: File) {
    private val file = File(File(radice, "lezioni"), "ripasso.stato")

    private companion object {
        const val GIORNO = 86_400_000L
        /** Oltre questa dimensione il file di stato e' rovinato: si ignora invece di leggere tutto in memoria. */
        const val MAX_BYTE = 8L shl 20
        /** Giorni di attesa per scatola: dopo una risposta giusta la carta torna sempre piu' tardi. */
        val INTERVALLI = longArrayOf(0, 1, 3, 7, 16, 35)
    }

    fun carteDi(l: Lezione): List<Carta> = l.passi.flatMap { it.blocchi }.mapNotNull { b ->
        val fronte: String
        val retro: String
        when {
            b.tipo == "def" && b.testo.isNotBlank() && !b.corpo.isNullOrBlank() -> { fronte = b.testo; retro = b.corpo }
            b.tipo == "list" && b.testo.isNotBlank() && b.voci.size >= 2 -> { fronte = b.testo; retro = b.voci.joinToString("\n") { "•  $it" } }
            b.tipo == "map" && b.testo.isNotBlank() && b.nodi.isNotEmpty() -> { fronte = b.testo; retro = b.nodi.joinToString("\n") { "•  ${it.testo}" } }
            else -> return@mapNotNull null
        }
        val sigla = (b.tipo + "|" + b.testo + "|" + retro).hashCode().toUInt().toString(16)
        Carta("${l.id}:$sigla", l.titolo, fronte, retro, b.esempio?.takeIf { it.isNotBlank() && b.tipo == "def" })
    }

    @Synchronized
    private fun leggi(): MutableMap<String, Pair<Int, Long>> {
        val m = HashMap<String, Pair<Int, Long>>()
        runCatching {
            file.parentFile?.mkdirs()
            if (file.length() > MAX_BYTE) return m
            val o = JSONObject(file.readText())
            for (k in o.keys()) { val a = o.getJSONArray(k); m[k] = a.getInt(0) to a.getLong(1) }
        }
        return m
    }

    /** Le carte da ripassare ora: quelle nuove e quelle scadute, prima le piu' deboli. */
    suspend fun daRivedere(lezioni: List<Lezione>): List<Carta> = withContext(Dispatchers.IO) {
        val stato = leggi()
        val ora = System.currentTimeMillis()
        lezioni.flatMap { carteDi(it) }
            .filter { c -> stato[c.id]?.let { it.second <= ora } ?: true }
            .sortedBy { c -> stato[c.id]?.first ?: -1 }
    }

    suspend fun valuta(c: Carta, e: Esito) = withContext(Dispatchers.IO) {
        synchronized(this@Ripasso) {
            val stato = leggi()
            val ora = System.currentTimeMillis()
            val scatola = stato[c.id]?.first ?: 0
            val nuova = when (e) {
                Esito.NON_LA_SO -> 0
                Esito.COSI_COSI -> maxOf(scatola, 1)
                Esito.LA_SO -> minOf(scatola + 1, INTERVALLI.size - 1)
            }
            stato[c.id] = nuova to (if (e == Esito.NON_LA_SO) ora else ora + INTERVALLI[nuova] * GIORNO)
            val o = JSONObject()
            for ((k, v) in stato) o.put(k, JSONArray().put(v.first).put(v.second))
            // Scrittura atomica con nome temporaneo univoco: un'interruzione non lascia lo stato a meta'.
            scriviAtomico(file, o.toString().toByteArray(Charsets.UTF_8))
        }
        Unit
    }
}
