package it.frumorn.tratto.lezione

import org.json.JSONArray
import org.json.JSONObject

/**
 * Un tratto di penna scritto sopra la lavagna della lezione.
 *
 * Due modi, per non perdere i tratti gia' salvati:
 *  - [blocco] >= 0: il tratto e' ancorato a un blocco, con x in 0..1 sulla larghezza e y in
 *    frazioni dell'altezza del blocco (formato delle prime versioni);
 *  - [blocco] = -1: il tratto e' un vettore libero sulla lavagna infinita, con x e y in dp dello
 *    spazio della lavagna. E' il formato nuovo.
 */
class Annotazione(val blocco: Int, val colore: Int, val evidenziatore: Boolean, val punti: FloatArray) {
    val libera: Boolean get() = blocco < 0

    override fun equals(other: Any?): Boolean =
        other is Annotazione && blocco == other.blocco && colore == other.colore &&
            evidenziatore == other.evidenziatore && punti.contentEquals(other.punti)

    override fun hashCode(): Int {
        var r = blocco
        r = 31 * r + colore
        r = 31 * r + evidenziatore.hashCode()
        r = 31 * r + punti.contentHashCode()
        return r
    }

    fun toJson(): JSONObject = JSONObject().put("b", blocco).put("c", colore).put("h", evidenziatore)
        .put("p", JSONArray().also { a -> punti.forEach { a.put(it.toDouble()) } })

    companion object {
        fun daJson(o: JSONObject): Annotazione? {
            val a = o.optJSONArray("p") ?: return null
            if (a.length() < 4) return null
            val p = FloatArray(a.length() - a.length() % 2) { a.optDouble(it).toFloat() }
            return Annotazione(o.optInt("b"), o.optInt("c"), o.optBoolean("h"), p)
        }
    }
}
