package it.frumorn.tratto.lezione

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Quello che arriva dal server mentre la lezione si scrive. */
sealed interface Evento {
    data class Titolo(val titolo: String) : Evento
    data class NuovoPasso(val passo: Passo) : Evento
    data class Fine(val titolo: String, val spunti: List<String>) : Evento
}

/** Parla con il server delle lezioni (quello sul NAS): /api/lesson e /api/health. Solo https. */
object ClienteLezioni {
    /** Risposta JSON intera (lezione, quiz, salute del server). */
    private const val MAX_RISPOSTA = 2 shl 20
    /** Corpo di un errore: serve per il messaggio, non a scaricare il server. */
    private const val MAX_ERRORE = 64 shl 10
    /** Una riga del flusso (un passo della lezione). */
    private const val MAX_RIGA = 512 shl 10
    /** Un flusso senza fine non deve riempire la memoria della lavagna. */
    private const val MAX_EVENTI = 500

    /**
     * Aggiunge https:// se manca lo schema. Un indirizzo http:// resta com'e' e viene rifiutato
     * da [indirizzoValido] e dalle richieste: domande e immagini non viaggiano in chiaro.
     */
    fun normalizza(indirizzo: String): String {
        val s = indirizzo.trim()
        val conSchema = if (s.startsWith("http://") || s.startsWith("https://")) s else "https://$s"
        val senzaBarra = conSchema.trimEnd('/')
        // "https://" da solo non deve diventare "https:".
        return if (senzaBarra.endsWith(":")) conSchema else senzaBarra
    }

    /** True solo per un indirizzo https con un host. */
    fun indirizzoValido(indirizzo: String): Boolean = runCatching {
        val u = URL(normalizza(indirizzo))
        val percorsoVuoto = u.path.isNullOrEmpty() || u.path == "/"
        u.protocol == "https" && !u.host.isNullOrBlank() && u.userInfo == null &&
            u.query == null && u.ref == null && percorsoVuoto && u.port in -1..65535
    }.getOrDefault(false)

    private fun controlla(indirizzo: String): URL {
        if (!indirizzoValido(indirizzo)) {
            throw IOException("Il server delle lezioni deve usare https (es. https://…). Le domande e le immagini non vengono inviate in chiaro.")
        }
        return URL(normalizza(indirizzo))
    }

    private fun apri(indirizzo: String, percorso: String): HttpURLConnection {
        val base = controlla(indirizzo).toString().trimEnd('/')
        val conn = URL(base + percorso).openConnection() as HttpURLConnection
        // I reindirizzamenti automatici potrebbero portare la richiesta (con domanda e immagine) su http.
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 10_000
        return conn
    }

    private fun controllaRedirect(conn: HttpURLConnection, codice: Int) {
        if (codice in 300..399) throw IOException("Il server ha reindirizzato la richiesta: aggiorna l'indirizzo del server.")
    }

    /** Legge uno stream con un tetto di byte: un server impazzito non deve esaurire la memoria. */
    private fun leggiLimitato(stream: InputStream?, max: Int): String {
        if (stream == null) return ""
        stream.use { entrata ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            while (true) {
                val n = entrata.read(buf)
                if (n < 0) break
                if (out.size() + n > max) throw IOException("La risposta del server è troppo grande.")
                out.write(buf, 0, n)
            }
            return out.toByteArray().toString(Charsets.UTF_8)
        }
    }

    /** Una riga del flusso, con un tetto di caratteri (readLine non ha limiti). Null a fine flusso. */
    private fun leggiRiga(lettore: java.io.BufferedReader): String? {
        val riga = StringBuilder()
        while (true) {
            val c = lettore.read()
            if (c < 0) return if (riga.isEmpty()) null else riga.toString()
            if (c == '\n'.code) return riga.toString()
            if (c == '\r'.code) continue
            if (riga.length >= MAX_RIGA) throw IOException("La risposta del server è troppo grande.")
            riga.append(c.toChar())
        }
    }

    suspend fun chiedi(indirizzo: String, domanda: String, argomentoPrecedente: String): Lezione =
        withContext(Dispatchers.IO) {
            val conn = apri(indirizzo, "/api/lesson")
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 100_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val corpo = JSONObject().put("q", domanda).put("ctx", argomentoPrecedente).toString()
                conn.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
                val codice = conn.responseCode
                controllaRedirect(conn, codice)
                if (codice !in 200..299) throw IOException(erroreDa(leggiLimitato(conn.errorStream, MAX_ERRORE), codice))
                Lezione.daJson(leggiLimitato(conn.inputStream, MAX_RISPOSTA), domanda)
            } finally {
                conn.disconnect()
            }
        }

    /**
     * La lezione a flusso: un evento per ogni passo, appena e' pronto. Con [immagine] (data URL JPEG) il server
     * spiega l'esercizio fotografato; con [aggiungi] chiede 2-4 passi da aggiungere a una lezione gia' in corso.
     */
    fun flusso(indirizzo: String, domanda: String, argomento: String, immagine: String?, aggiungi: Boolean, modo: String = ""): Flow<Evento> = flow {
        val conn = apri(indirizzo, "/api/lesson-stream")
        // Annullando la richiesta la connessione si chiude subito: la lettura bloccata sulla riga successiva si sblocca.
        val alAnnullo = currentCoroutineContext()[Job]?.invokeOnCompletion { conn.disconnect() }
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 100_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val corpo = JSONObject().put("q", domanda).put("ctx", argomento).put("append", aggiungi)
            if (modo.isNotEmpty()) corpo.put("modo", modo)
            if (immagine != null) corpo.put("image", immagine)
            conn.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }
            val codice = conn.responseCode
            controllaRedirect(conn, codice)
            if (codice !in 200..299) {
                throw IOException(erroreDa(leggiLimitato(conn.errorStream, MAX_ERRORE), codice))
            }
            var finito = false
            var eventi = 0
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { lettore ->
                while (true) {
                    val riga = leggiRiga(lettore) ?: break
                    if (riga.isBlank()) continue
                    if (++eventi > MAX_EVENTI) throw IOException("La risposta del server è troppo lunga.")
                    val o = runCatching { JSONObject(riga) }.getOrElse { throw IOException("Risposta del server non valida.", it) }
                    when {
                        o.has("error") -> throw IOException(o.optString("error", "Errore del server").take(500))
                        o.has("title") -> emit(Evento.Titolo(o.optString("title").take(500)))
                        o.has("step") -> o.optJSONObject("step")?.let { Lezione.passoDa(it) }?.let { emit(Evento.NuovoPasso(it)) }
                        o.has("done") -> o.optJSONObject("done")?.let { d ->
                            val spunti = ArrayList<String>()
                            d.optJSONArray("followups")?.let { a ->
                                for (i in 0 until a.length()) a.optString(i, "").takeIf { it.isNotBlank() }?.let { spunti += it.take(500) }
                            }
                            finito = true
                            emit(Evento.Fine(d.optString("title").take(500), spunti.take(3)))
                        }
                    }
                }
            }
            if (!finito) throw IOException("Il server ha interrotto la risposta")
        } finally {
            alAnnullo?.dispose()
            conn.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    /** Un quiz di ripasso sulla lezione. */
    suspend fun quiz(indirizzo: String, l: Lezione): List<DomandaQuiz> = withContext(Dispatchers.IO) {
        val conn = apri(indirizzo, "/api/quiz")
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val corpo = JSONObject().put("titolo", l.titolo).put("testo", l.testoCompleto()).toString()
            conn.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
            val codice = conn.responseCode
            controllaRedirect(conn, codice)
            if (codice !in 200..299) throw IOException(erroreDa(leggiLimitato(conn.errorStream, MAX_ERRORE), codice))
            DomandaQuiz.elencoDa(leggiLimitato(conn.inputStream, MAX_RISPOSTA))
        } finally {
            conn.disconnect()
        }
    }

    /** Controllo rapido per le impostazioni: il server risponde e Gemini e' raggiungibile? */
    suspend fun prova(indirizzo: String): String = withContext(Dispatchers.IO) {
        val conn = apri(indirizzo, "/api/health")
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 25_000
            val codice = conn.responseCode
            controllaRedirect(conn, codice)
            if (codice !in 200..299) throw IOException(erroreDa(leggiLimitato(conn.errorStream, MAX_ERRORE), codice))
            val o = JSONObject(leggiLimitato(conn.inputStream, MAX_ERRORE))
            val mancanti = o.optJSONArray("modelli_configurati_mancanti")?.length() ?: 0
            buildString {
                append("Server raggiungibile. Gemini: ").append(o.optString("http_gemini", "non provato").take(200))
                if (mancanti > 0) append(". Attenzione: ").append(mancanti).append(" modello/i non disponibile/i per la tua chiave")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun erroreDa(testo: String, codice: Int): String =
        runCatching { JSONObject(testo).optString("error", "") }.getOrDefault("").ifBlank { "Errore del server ($codice)" }.take(500)
}
