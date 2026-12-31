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

/** Una verifica dell'archivio personale. */
data class Verifica(
    val id: String,
    val titolo: String,
    val materia: String,
    val data: LocalDate,
    val descrizione: String = "",
    val allegati: List<Allegato> = emptyList(),
    val creata: Long = 0L,
    val modificata: Long = 0L,
)

/**
 * Formato di `files/tratto/verifiche/verifiche.json`:
 *
 *   {"versione":1,"verifiche":[{"id":"...","titolo":"...","materia":"...","data":"2026-03-12",
 *     "descrizione":"...","creata":1,"modificata":2,
 *     "allegati":[{"id":"...","nome":"tema.pdf","tipo":"pdf","file":"allegati/<sha>.pdf","dimensione":123}]}]}
 *
 * Come per gli altri formati di Virgola si usano org.json e i campi sconosciuti si ignorano:
 * una versione futura puo' aggiungerne senza rompere le letture vecchie.
 */
object FormatoVerifiche {
    const val VERSIONE = 1
    const val NOME_FILE = "verifiche.json"

    private val ID_SICURO = Regex("[A-Za-z0-9_-]{1,64}")
    private val FILE_ALLEGATO = Regex("allegati/[a-f0-9]{64}\\.(pdf|jpg|jpeg|png|webp)")

    fun idSicuro(id: String): Boolean = ID_SICURO.matches(id)

    fun fileValido(file: String): Boolean = FILE_ALLEGATO.matches(file)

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
            val a = JSONArray()
            for (al in v.allegati) {
                a.put(
                    JSONObject()
                        .put("id", al.id)
                        .put("nome", al.nome)
                        .put("tipo", al.tipo.chiave)
                        .put("file", al.file)
                        .put("dimensione", al.dimensione),
                )
            }
            o.put("allegati", a)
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
            val allegati = ArrayList<Allegato>()
            val vistiAllegati = HashSet<String>()
            val a = o.optJSONArray("allegati") ?: JSONArray()
            for (k in 0 until a.length()) {
                val j = a.optJSONObject(k) ?: continue
                val aid = j.optString("id")
                val tipo = TipoAllegato.daChiave(j.optString("tipo")) ?: continue
                val file = j.optString("file")
                if (!idSicuro(aid) || !vistiAllegati.add(aid) || !fileValido(file)) continue
                // Il tipo deve corrispondere all'estensione (jpeg accetta .jpg e .jpeg).
                val estensioneOk = if (tipo == TipoAllegato.JPEG) {
                    file.endsWith(".jpg") || file.endsWith(".jpeg")
                } else {
                    file.endsWith("." + tipo.estensione)
                }
                if (!estensioneOk) continue
                allegati += Allegato(
                    id = aid,
                    nome = j.optString("nome").ifBlank { "Allegato" }.take(255),
                    tipo = tipo,
                    file = file,
                    dimensione = j.optLong("dimensione", 0L).coerceAtLeast(0L),
                )
            }
            out += Verifica(
                id = id,
                titolo = titolo.ifBlank { "Senza titolo" },
                materia = materia,
                data = data,
                descrizione = o.optString("descrizione"),
                allegati = allegati,
                creata = o.optLong("creata", 0L).coerceAtLeast(0L),
                modificata = o.optLong("modificata", 0L).coerceAtLeast(0L),
            )
        }
        return out.sortedWith(ordineArchivio)
    }

    /** Dal piu' recente: prima per data della verifica, a parita' per ultima modifica. */
    val ordineArchivio: Comparator<Verifica> =
        compareByDescending<Verifica> { it.data }.thenByDescending { it.modificata }.thenBy { it.titolo.lowercase() }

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
