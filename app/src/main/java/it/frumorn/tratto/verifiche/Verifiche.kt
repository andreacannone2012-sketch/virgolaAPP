package it.frumorn.tratto.verifiche

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Formati di allegato ammessi. Il tipo si riconosce dal contenuto del file, non dal nome o dal MIME dichiarato. */
enum class TipoAllegato(val chiave: String, val estensione: String, val mime: String) {
    PDF("pdf", "pdf", "application/pdf"),
    JPEG("jpeg", "jpg", "image/jpeg"),
    PNG("png", "png", "image/png"),
    WEBP("webp", "webp", "image/webp");

    val immagine: Boolean get() = this != PDF

    companion object {
        fun daChiave(s: String?): TipoAllegato? = entries.find { it.chiave == s || it.estensione == s }
    }
}

/** Un allegato di una verifica. [file] e' il percorso relativo alla cartella verifiche: "allegati/<sha>.<ext>". */
data class Allegato(
    val id: String,
    val nome: String,
    val tipo: TipoAllegato,
    val file: String,
    val dimensione: Long,
)

/** I tre documenti che una verifica puo' avere. Ognuno ha il suo ruolo e il suo posto. */
enum class RuoloDocumento(val chiave: String) {
    /** La verifica realmente svolta a scuola. */
    ORIGINALE("originale"),

    /** La versione corretta dal professore (voto, annotazioni, errori). */
    CORREZIONE("correzione"),

    /** La copia pulita, senza risposte, da rifare per esercitarsi. */
    BIANCA("bianca");

    companion object {
        fun daChiave(s: String?): RuoloDocumento? = entries.find { it.chiave == s }
    }
}

/** Stato di un tentativo di esercitazione sulla versione bianca. "Non iniziato" = nessun tentativo. */
enum class StatoTentativo(val chiave: String) {
    IN_CORSO("in_corso"),
    COMPLETATO("completato"),
    NON_VERIFICATO("non_verificato");

    companion object {
        fun daChiave(s: String?): StatoTentativo? = entries.find { it.chiave == s }
    }
}

/**
 * Un tentativo di rifare la verifica sulla versione bianca.
 * [nota] e' l'id della Nota di Virgola che contiene il lavoro dello studente.
 * [limiteMinuti] e' il tempo massimo (0 = senza limite).
 * Il cronometro e' dato da [trascorso] piu' il tempo dall'ultimo [avvioCronometro] (0 = fermo):
 * cosi' il tempo resta corretto anche se l'app viene chiusa all'improvviso.
 * [concluso] null finche' e' aperto o se l'interruzione non e' databile.
 */
data class Tentativo(
    val id: String,
    val iniziato: Long,
    val concluso: Long? = null,
    val stato: StatoTentativo,
    val nota: String = "",
    val limiteMinuti: Int = 0,
    val trascorso: Long = 0L,
    val avvioCronometro: Long = 0L,
) {
    /** Tempo di svolgimento in millisecondi all'istante [ora]. */
    fun tempoTrascorso(ora: Long = System.currentTimeMillis()): Long {
        val avviato = if (avvioCronometro > 0L) (ora - avvioCronometro).coerceAtLeast(0L) else 0L
        return (trascorso + avviato).coerceAtLeast(0L)
    }

    /** Tempo rimanente in millisecondi; null se il tentativo non ha un limite. */
    fun tempoRimanente(ora: Long = System.currentTimeMillis()): Long? =
        if (limiteMinuti <= 0) null else (limiteMinuti * 60_000L - tempoTrascorso(ora)).coerceAtLeast(0L)
}

/** Una verifica dell'archivio personale: un compito scolastico con le sue versioni e i suoi tentativi. */
data class Verifica(
    val id: String,
    val titolo: String,
    val materia: String,
    val data: LocalDate,
    val descrizione: String = "",
    val documenti: Map<RuoloDocumento, Allegato> = emptyMap(),
    /** Allegati generici delle verifiche create prima dei tre ruoli: restano visibili e non si perdono. */
    val altri: List<Allegato> = emptyList(),
    val tentativi: List<Tentativo> = emptyList(),
    val creata: Long = 0L,
    val modificata: Long = 0L,
    /** Tempo massimo di un tentativo in minuti; 0 = senza limite. */
    val durataMinuti: Int = 0,
) {
    fun documento(ruolo: RuoloDocumento): Allegato? = documenti[ruolo]

    val allegati: List<Allegato> get() = documenti.values.toList() + altri

    fun tentativoInCorso(): Tentativo? = tentativi.lastOrNull { it.stato == StatoTentativo.IN_CORSO }

    /** Ultimo stato del tentativo sulla versione bianca; null se non e' mai stato iniziato. */
    fun statoEsercitazione(): StatoTentativo? = tentativi.lastOrNull()?.stato
}

/**
 * Bozza del modulo di creazione o modifica, salvata mentre si compila.
 * [perId] null = nuova verifica; altrimenti e' l'id della verifica in modifica.
 */
data class BozzaVerifica(
    val perId: String?,
    val titolo: String,
    val materia: String,
    val data: LocalDate?,
    val descrizione: String,
    val documenti: Map<RuoloDocumento, Allegato> = emptyMap(),
    val altri: List<Allegato> = emptyList(),
    val aggiornata: Long = 0L,
    val durataMinuti: Int = 0,
)

/**
 * Formato di `files/tratto/verifiche/verifiche.json` (versione 3):
 *
 *   {"versione":2,"verifiche":[{"id":"...","titolo":"...","materia":"...","data":"2026-03-12",
 *     "descrizione":"...","creata":1,"modificata":2,
 *     "documenti":{"originale":{...},"correzione":{...},"bianca":{...}},
 *     "altri":[...],
 *     "tentativi":[{"id":"...","iniziato":1,"concluso":2,"stato":"completato"}]}]}
 *
 * Le verifiche create con la versione 1 (elenco generico `allegati`) si leggono ancora: il primo
 * allegato diventa la verifica originale, gli altri restano in `altri`. I campi sconosciuti si
 * ignorano, come negli altri formati di Virgola.
 */
object FormatoVerifiche {
    const val VERSIONE = 3
    const val NOME_FILE = "verifiche.json"
    const val NOME_BOZZA = "bozza.json"

    private val ID_SICURO = Regex("[A-Za-z0-9_-]{1,64}")
    private val FILE_ALLEGATO = Regex("allegati/[a-f0-9]{64}\\.(pdf|jpg|jpeg|png|webp)")

    fun idSicuro(id: String): Boolean = ID_SICURO.matches(id)

    fun fileValido(file: String): Boolean = FILE_ALLEGATO.matches(file)

    /** Il tipo deve corrispondere all'estensione (jpeg accetta .jpg e .jpeg). */
    fun estensioneCoerente(tipo: TipoAllegato, file: String): Boolean =
        if (tipo == TipoAllegato.JPEG) file.endsWith(".jpg") || file.endsWith(".jpeg")
        else file.endsWith("." + tipo.estensione)

    fun allegatoJson(al: Allegato): JSONObject = JSONObject()
        .put("id", al.id)
        .put("nome", al.nome)
        .put("tipo", al.tipo.chiave)
        .put("file", al.file)
        .put("dimensione", al.dimensione)

    /** Legge un allegato scartando id o percorsi non validi. */
    fun allegatoDaJson(j: JSONObject?): Allegato? {
        if (j == null) return null
        val aid = j.optString("id")
        val tipo = TipoAllegato.daChiave(j.optString("tipo")) ?: return null
        val file = j.optString("file")
        if (!idSicuro(aid) || !fileValido(file) || !estensioneCoerente(tipo, file)) return null
        return Allegato(
            id = aid,
            nome = j.optString("nome").ifBlank { "Allegato" }.take(255),
            tipo = tipo,
            file = file,
            dimensione = j.optLong("dimensione", 0L).coerceAtLeast(0L),
        )
    }

    fun scrivi(verifiche: List<Verifica>): String {
        val elenco = JSONArray()
        for (v in verifiche) {
            val o = JSONObject()
                .put("id", v.id)
                .put("titolo", v.titolo)
                .put("materia", v.materia)
                .put("data", v.data.toString())
                .put("creata", v.creata)
                .put("modificata", v.modificata)
            if (v.descrizione.isNotEmpty()) o.put("descrizione", v.descrizione)
            if (v.durataMinuti > 0) o.put("durata", v.durataMinuti)
            val docs = JSONObject()
            for (ruolo in RuoloDocumento.entries) {
                v.documenti[ruolo]?.let { docs.put(ruolo.chiave, allegatoJson(it)) }
            }
            o.put("documenti", docs)
            if (v.altri.isNotEmpty()) {
                o.put("altri", JSONArray().apply { v.altri.forEach { put(allegatoJson(it)) } })
            }
            if (v.tentativi.isNotEmpty()) {
                o.put("tentativi", JSONArray().apply {
                    v.tentativi.forEach { t ->
                        val jt = JSONObject()
                            .put("id", t.id)
                            .put("iniziato", t.iniziato)
                            .put("stato", t.stato.chiave)
                        t.concluso?.let { jt.put("concluso", it) }
                        if (t.nota.isNotEmpty()) jt.put("nota", t.nota)
                        if (t.limiteMinuti > 0) jt.put("limite", t.limiteMinuti)
                        if (t.trascorso > 0L) jt.put("trascorso", t.trascorso)
                        if (t.avvioCronometro > 0L) jt.put("avvio", t.avvioCronometro)
                        put(jt)
                    }
                })
            }
            elenco.put(o)
        }
        return JSONObject().put("versione", VERSIONE).put("verifiche", elenco).toString()
    }

    /** @throws IOException se il testo non e' JSON o viene da una versione piu' recente */
    fun leggi(testo: String): List<Verifica> {
        val radice = try { JSONObject(testo) } catch (e: JSONException) { throw IOException("Indice delle verifiche illeggibile", e) }
        if (radice.optInt("versione", 1) > VERSIONE) throw IOException("Versione delle verifiche ${radice.optInt("versione")} non supportata")
        val elenco = radice.optJSONArray("verifiche") ?: return emptyList()
        val out = ArrayList<Verifica>()
        val visti = HashSet<String>()
        for (i in 0 until elenco.length()) {
            val o = elenco.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (!idSicuro(id) || !visti.add(id)) continue
            val data = try { LocalDate.parse(o.optString("data")) } catch (_: DateTimeParseException) { continue }
            val titolo = o.optString("titolo").trim()
            val materia = o.optString("materia").trim()
            val vistiAllegati = HashSet<String>()
            val documenti = LinkedHashMap<RuoloDocumento, Allegato>()
            val altri = ArrayList<Allegato>()
            val docs = o.optJSONObject("documenti")
            if (docs != null) {
                for (ruolo in RuoloDocumento.entries) {
                    val al = allegatoDaJson(docs.optJSONObject(ruolo.chiave)) ?: continue
                    if (vistiAllegati.add(al.id)) documenti[ruolo] = al
                }
            } else {
                // Versione 1: elenco generico di allegati. Il primo diventa la verifica originale.
                val a = o.optJSONArray("allegati") ?: JSONArray()
                for (k in 0 until a.length()) {
                    val al = allegatoDaJson(a.optJSONObject(k)) ?: continue
                    if (!vistiAllegati.add(al.id)) continue
                    if (!documenti.containsKey(RuoloDocumento.ORIGINALE)) documenti[RuoloDocumento.ORIGINALE] = al
                    else altri += al
                }
            }
            val altriJson = o.optJSONArray("altri") ?: JSONArray()
            for (k in 0 until altriJson.length()) {
                val al = allegatoDaJson(altriJson.optJSONObject(k)) ?: continue
                if (vistiAllegati.add(al.id)) altri += al
            }
            val tentativi = ArrayList<Tentativo>()
            val vistiTentativi = HashSet<String>()
            val tJson = o.optJSONArray("tentativi") ?: JSONArray()
            for (k in 0 until tJson.length()) {
                val jt = tJson.optJSONObject(k) ?: continue
                val tid = jt.optString("id")
                val stato = StatoTentativo.daChiave(jt.optString("stato")) ?: continue
                val iniziato = jt.optLong("iniziato", 0L)
                if (!idSicuro(tid) || !vistiTentativi.add(tid) || iniziato <= 0L) continue
                val concluso = jt.optLong("concluso", 0L).takeIf { it > 0L }
                val nota = jt.optString("nota").takeIf { it.isNotEmpty() && idSicuro(it) } ?: ""
                val limite = jt.optInt("limite", 0).coerceAtLeast(0)
                val trascorso = jt.optLong("trascorso", 0L).coerceAtLeast(0L)
                val avvio = jt.optLong("avvio", 0L).coerceAtLeast(0L).let { if (stato == StatoTentativo.IN_CORSO) it else 0L }
                tentativi += Tentativo(
                    id = tid, iniziato = iniziato, concluso = concluso, stato = stato,
                    nota = nota, limiteMinuti = limite, trascorso = trascorso, avvioCronometro = avvio,
                )
            }
            tentativi.sortBy { it.iniziato }
            out += Verifica(
                id = id,
                titolo = titolo.ifBlank { "Senza titolo" },
                materia = materia,
                data = data,
                descrizione = o.optString("descrizione"),
                documenti = documenti,
                altri = altri,
                tentativi = tentativi,
                creata = o.optLong("creata", 0L).coerceAtLeast(0L),
                modificata = o.optLong("modificata", 0L).coerceAtLeast(0L),
                durataMinuti = o.optInt("durata", 0).coerceAtLeast(0),
            )
        }
        return out.sortedWith(ordineArchivio)
    }

    /** Dal piu' recente: prima per data della verifica, a parita' per ultima modifica. */
    val ordineArchivio: Comparator<Verifica> =
        compareByDescending<Verifica> { it.data }.thenByDescending { it.modificata }.thenBy { it.titolo.lowercase() }

    // ------------------------------------------------------------ bozza

    fun scriviBozza(b: BozzaVerifica): String {
        val o = JSONObject()
            .put("titolo", b.titolo)
            .put("materia", b.materia)
            .put("descrizione", b.descrizione)
            .put("aggiornata", b.aggiornata)
        if (b.durataMinuti > 0) o.put("durata", b.durataMinuti)
        b.perId?.let { o.put("perId", it) }
        b.data?.let { o.put("data", it.toString()) }
        val docs = JSONObject()
        for (ruolo in RuoloDocumento.entries) b.documenti[ruolo]?.let { docs.put(ruolo.chiave, allegatoJson(it)) }
        o.put("documenti", docs)
        o.put("altri", JSONArray().apply { b.altri.forEach { put(allegatoJson(it)) } })
        return o.toString()
    }

    fun leggiBozza(testo: String): BozzaVerifica? {
        val o = try { JSONObject(testo) } catch (_: JSONException) { return null }
        val documenti = LinkedHashMap<RuoloDocumento, Allegato>()
        val docs = o.optJSONObject("documenti")
        if (docs != null) {
            for (ruolo in RuoloDocumento.entries) {
                allegatoDaJson(docs.optJSONObject(ruolo.chiave))?.let { documenti[ruolo] = it }
            }
        }
        val altri = ArrayList<Allegato>()
        val a = o.optJSONArray("altri") ?: JSONArray()
        for (k in 0 until a.length()) {
            allegatoDaJson(a.optJSONObject(k))?.let { altri += it }
        }
        val data = try { o.optString("data").takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) } } catch (_: DateTimeParseException) { null }
        return BozzaVerifica(
            perId = o.optString("perId").takeIf { it.isNotEmpty() && !o.isNull("perId") && idSicuro(it) },
            titolo = o.optString("titolo"),
            materia = o.optString("materia"),
            data = data,
            descrizione = o.optString("descrizione"),
            documenti = documenti,
            altri = altri,
            aggiornata = o.optLong("aggiornata", 0L),
            durataMinuti = o.optInt("durata", 0).coerceAtLeast(0),
        )
    }

    /**
     * Riconosce il tipo dal contenuto. Ritorna null se il file non e' uno dei formati ammessi.
     * [intestazione] deve contenere almeno i primi 12 byte del file.
     */
    fun tipoDaContenuto(intestazione: ByteArray, letti: Int): TipoAllegato? {
        fun iniziaCon(byte: ByteArray): Boolean {
            if (letti < byte.size) return false
            for (i in byte.indices) if (intestazione[i] != byte[i]) return false
            return true
        }
        val pdf = "%PDF-".toByteArray(Charsets.US_ASCII)
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
        return when {
            iniziaCon(pdf) -> TipoAllegato.PDF
            iniziaCon(png) -> TipoAllegato.PNG
            iniziaCon(jpeg) -> TipoAllegato.JPEG
            letti >= 12 && String(intestazione, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(intestazione, 8, 4, Charsets.US_ASCII) == "WEBP" -> TipoAllegato.WEBP
            else -> null
        }
    }

    /** Nome da mostrare: senza percorso, senza caratteri di controllo, con l'estensione giusta. */
    fun nomePulito(nomeOriginale: String?, tipo: TipoAllegato): String {
        val base = (nomeOriginale ?: "").substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\p{Cntrl}]"), " ").trim().take(200)
        val senzaEst = base.replace(Regex("\\.(pdf|jpg|jpeg|png|webp)$", RegexOption.IGNORE_CASE), "").trim()
        val nome = senzaEst.ifBlank { "Allegato" } + "." + tipo.estensione
        return nome.take(255)
    }

    fun percorreFile(dirVerifiche: File, relativo: String): File {
        require(fileValido(relativo)) { "Percorso allegato non valido: $relativo" }
        return File(dirVerifiche, relativo)
    }
}
