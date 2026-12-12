package it.frumorn.tratto.lezione

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Un nodo della mappa concettuale: il [legame] dal nodo sopra ("si divide in"), il [testo] e i [figli]. */
data class NodoMappa(
    val testo: String,
    val legame: String = "",
    val figli: List<NodoMappa> = emptyList(),
) {
    /** Testi in ordine di scrittura: legame, testo, poi i figli. */
    internal fun segmenti(): List<String> = listOf(legame, testo) + figli.flatMap { it.segmenti() }

    internal fun toJson(): JSONObject {
        val o = JSONObject().put("text", testo)
        if (legame.isNotBlank()) o.put("rel", legame)
        if (figli.isNotEmpty()) o.put("sub", JSONArray().also { a -> figli.forEach { a.put(it.toJson()) } })
        return o
    }
}

/**
 * Un pezzo della lavagna. [tipo]:
 *  - title, text, small, box, hl: righe scritte a mano ([testo], [nota], [colore], [freccia]);
 *  - def: riquadro grande con il termine in [testo], la definizione in [corpo] e un [esempio] opzionale;
 *  - ex: riquadro con un esempio concreto in [corpo];
 *  - map: mappa concettuale, concetto centrale in [testo] e rami in [nodi];
 *  - list: elenco con titolo in [testo] e punti in [voci].
 */
data class Blocco(
    val tipo: String,
    val testo: String,
    val nota: String? = null,
    val colore: String? = null,
    val freccia: Boolean = false,
    val corpo: String? = null,
    val esempio: String? = null,
    val nodi: List<NodoMappa> = emptyList(),
    val voci: List<String> = emptyList(),
) {
    /** True per i blocchi fatti di piu' pezzi di testo (def, ex, map, list). */
    val composto: Boolean get() = tipo in TIPI_COMPOSTI

    /**
     * I testi del blocco composto nell'ordine in cui si scrivono. Chi li disegna deve consumarli
     * nello stesso ordine, cosi' [lunghezza] e i caratteri visibili coincidono.
     */
    val segmenti: List<String> by lazy {
        when (tipo) {
            "def" -> listOf(testo, corpo.orEmpty(), esempio.orEmpty())
            "ex" -> listOf(corpo.orEmpty())
            "list" -> listOf(testo) + voci
            "map" -> listOf(testo) + nodi.flatMap { it.segmenti() }
            else -> listOf(testo)
        }
    }

    val lunghezza: Int
        get() = if (composto) segmenti.sumOf { it.length } else testo.length + (nota?.length ?: 0)

    companion object {
        val TIPI_COMPOSTI = setOf("def", "ex", "map", "list")
    }
}

/** Una frase da dire ad alta voce e, nello stesso momento, i blocchi da scrivere. */
data class Passo(val dire: String, val blocchi: List<Blocco>)

/** Un messaggio della conversazione associata alla lezione. Ruoli: "user" e "assistant". */
data class ScambioLezione(val ruolo: String, val testo: String)

data class Lezione(
    val id: String,
    val titolo: String,
    val domanda: String,
    val creata: Long,
    val passi: List<Passo>,
    val spunti: List<String>,
    /** Le note del notebook create da questa lezione: da li' si puo' tornare a rivederla. */
    val note: List<String> = emptyList(),
    /** I tratti di penna scritti sopra la lavagna. */
    val annotazioni: List<Annotazione> = emptyList(),
    /** Conversazione completa: opzionale per mantenere leggibili i vecchi JSON. */
    val conversazione: List<ScambioLezione> = emptyList(),
) {
    /** Tutto il testo della lezione, per chiedere al server un quiz di ripasso. */
    fun testoCompleto(): String = passi.joinToString("\n") { p ->
        (listOf(p.dire) + p.blocchi.flatMap { it.segmenti }).filter { it.isNotBlank() }.joinToString(" ")
    }

    fun toJson(): String {
        val passiJson = JSONArray()
        for (p in passi) {
            val disegno = JSONArray()
            for (b in p.blocchi) {
                val o = JSONObject().put("t", b.tipo)
                when (b.tipo) {
                    "def" -> {
                        o.put("text", b.testo).put("body", b.corpo.orEmpty())
                        b.esempio?.let { o.put("ex", it) }
                    }
                    "ex" -> o.put("body", b.corpo.orEmpty())
                    "list" -> o.put("text", b.testo).put("items", JSONArray(b.voci))
                    "map" -> o.put("text", b.testo)
                        .put("nodes", JSONArray().also { a -> b.nodi.forEach { a.put(it.toJson()) } })
                    else -> {
                        o.put("text", b.testo)
                        b.nota?.let { o.put("note", it) }
                        b.colore?.let { o.put("c", it) }
                        if (b.freccia) o.put("arrow", true)
                    }
                }
                disegno.put(o)
            }
            passiJson.put(JSONObject().put("say", p.dire).put("draw", disegno))
        }
        return JSONObject()
            .put("id", id).put("title", titolo).put("domanda", domanda).put("creata", creata)
            .put("steps", passiJson).put("followups", JSONArray(spunti)).put("note", JSONArray(note))
            .put("ann", JSONArray().also { a -> annotazioni.forEach { a.put(it.toJson()) } })
            .put("chat", JSONArray().also { a -> conversazione.forEach { a.put(JSONObject().put("role", it.ruolo).put("text", it.testo)) } })
            .toString()
    }

    companion object {
        fun nuovoId(): String = System.currentTimeMillis().toString(36) + (0..999).random().toString(36)

        /** Un passo come lo manda il server (anche a flusso): la frase da dire e i blocchi da scrivere. */
        internal fun passoDa(p: JSONObject): Passo? {
            val blocchi = ArrayList<Blocco>()
            val disegno = p.optJSONArray("draw")
            if (disegno != null) for (j in 0 until disegno.length()) disegno.optJSONObject(j)?.let { bloccoDa(it) }?.let { blocchi += it }
            val dire = p.optString("say", "")
            return if (dire.isNotBlank() || blocchi.isNotEmpty()) Passo(dire, blocchi) else null
        }

        private fun testoDi(o: JSONObject, chiave: String): String =
            if (o.isNull(chiave)) "" else o.optString(chiave, "").trim()

        private fun nodiDa(a: JSONArray?, livello: Int = 0): List<NodoMappa> {
            if (a == null || livello > 2) return emptyList()
            val r = ArrayList<NodoMappa>()
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                val t = testoDi(o, "text")
                if (t.isEmpty()) continue
                r += NodoMappa(t, testoDi(o, "rel"), nodiDa(o.optJSONArray("sub"), livello + 1))
            }
            return r
        }

        /** Legge un blocco della risposta del server. Null se e' vuoto e non c'e' niente da scrivere. */
        private fun bloccoDa(b: JSONObject): Blocco? {
            val tipo = b.optString("t", "text")
            return when (tipo) {
                "def" -> {
                    val termine = testoDi(b, "text")
                    val corpo = testoDi(b, "body")
                    val esempio = testoDi(b, "ex")
                    if (termine.isEmpty() && corpo.isEmpty()) null
                    else Blocco(tipo, termine, corpo = corpo, esempio = esempio.ifEmpty { null })
                }
                "ex" -> {
                    val corpo = testoDi(b, "body").ifEmpty { testoDi(b, "text") }
                    if (corpo.isEmpty()) null else Blocco(tipo, "", corpo = corpo)
                }
                "list" -> {
                    val voci = ArrayList<String>()
                    b.optJSONArray("items")?.let { a ->
                        for (i in 0 until a.length()) a.optString(i, "").trim().takeIf { it.isNotEmpty() }?.let { voci += it }
                    }
                    if (voci.isEmpty()) null else Blocco(tipo, testoDi(b, "text"), voci = voci)
                }
                "map" -> {
                    val nodi = nodiDa(b.optJSONArray("nodes"))
                    val centro = testoDi(b, "text")
                    if (nodi.isEmpty() && centro.isEmpty()) null else Blocco(tipo, centro, nodi = nodi)
                }
                else -> {
                    val t = b.optString("text", "")
                    if (t.isBlank()) null
                    else Blocco(
                        tipo = tipo,
                        testo = t,
                        nota = b.optString("note", "").ifBlank { null },
                        colore = b.optString("c", "").ifBlank { null },
                        freccia = b.optBoolean("arrow", false),
                    )
                }
            }
        }

        /**
         * Legge sia la risposta del server sia una lezione salvata (che in piu' ha id, domanda, data).
         * @throws JSONException se il testo non e' JSON o manca "steps".
         */
        fun daJson(testo: String, domandaPredefinita: String = ""): Lezione {
            val inizio = testo.indexOf('{')
            val fine = testo.lastIndexOf('}')
            if (inizio < 0 || fine < inizio) throw JSONException("risposta non valida")
            val o = JSONObject(testo.substring(inizio, fine + 1))
            val passiJson = o.optJSONArray("steps") ?: throw JSONException("la risposta non contiene passi")
            val passi = ArrayList<Passo>()
            for (i in 0 until passiJson.length()) passiJson.optJSONObject(i)?.let { passoDa(it) }?.let { passi += it }
            if (passi.isEmpty()) throw JSONException("la lezione e' vuota")
            val spunti = ArrayList<String>()
            o.optJSONArray("followups")?.let { a ->
                for (i in 0 until a.length()) a.optString(i, "").takeIf { it.isNotBlank() }?.let { spunti += it }
            }
            return Lezione(
                id = o.optString("id", "").ifBlank { nuovoId() },
                titolo = o.optString("title", "").ifBlank { "Lezione" },
                domanda = o.optString("domanda", domandaPredefinita),
                creata = o.optLong("creata", System.currentTimeMillis()),
                passi = passi,
                spunti = spunti.take(3),
                note = o.optJSONArray("note")?.let { a -> (0 until a.length()).map { a.optString(it, "") }.filter { it.isNotBlank() } }.orEmpty(),
                annotazioni = o.optJSONArray("ann")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(Annotazione::daJson) } }.orEmpty(),
                conversazione = o.optJSONArray("chat")?.let { a ->
                    (0 until a.length()).mapNotNull { i ->
                        a.optJSONObject(i)?.let { msg ->
                            val ruolo = msg.optString("role", "")
                            val testo = msg.optString("text", "")
                            if (ruolo.isNotBlank() && testo.isNotBlank()) ScambioLezione(ruolo, testo) else null
                        }
                    }
                }.orEmpty(),
            )
        }
    }
}
