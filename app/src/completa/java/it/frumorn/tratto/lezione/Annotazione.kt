package it.frumorn.tratto.lezione

import org.json.JSONArray
import org.json.JSONObject

/**
 * Un tratto di penna scritto sopra la lavagna. E' ancorato a un blocco ([blocco] = posizione nell'elenco di tutti
 * i blocchi della lezione): [punti] sono coppie x, y con x in 0..1 sulla larghezza e y in frazioni dell'altezza del
 * blocco. Cosi' il tratto resta al suo posto se cambia lo schermo e si porta uguale nella nota del notebook.
 */
class Annotazione(val blocco: Int, val colore: Int, val evidenziatore: Boolean, val punti: FloatArray) {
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
