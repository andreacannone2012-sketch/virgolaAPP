package it.frumorn.tratto.lezione

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Quello che arriva dal server mentre la lezione si scrive. */
sealed interface Evento {
    data class Titolo(val titolo: String) : Evento
    data class NuovoPasso(val passo: Passo) : Evento
    data class Fine(val titolo: String, val spunti: List<String>) : Evento
}

/** Parla con il server delle lezioni (quello sul NAS): /api/lesson e /api/health. */
object ClienteLezioni {
    fun normalizza(indirizzo: String): String {
        val s = indirizzo.trim().trimEnd('/')
        return if (s.startsWith("http://") || s.startsWith("https://")) s else "http://$s"
    }

    suspend fun chiedi(indirizzo: String, domanda: String, argomentoPrecedente: String): Lezione =
        withContext(Dispatchers.IO) {
            val conn = URL(normalizza(indirizzo) + "/api/lesson").openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 100_000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val corpo = JSONObject().put("q", domanda).put("ctx", argomentoPrecedente).toString()
                conn.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
                val codice = conn.responseCode
                val testo = (if (codice in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (codice !in 200..299) throw IOException(erroreDa(testo, codice))
                Lezione.daJson(testo, domanda)
            } finally {
                conn.disconnect()
            }
        }

    /**
     * La lezione a flusso: un evento per ogni passo, appena e' pronto. Con [immagine] (data URL JPEG) il server
     * spiega l'esercizio fotografato; con [aggiungi] chiede 2-4 passi da aggiungere a una lezione gia' in corso.
     */
    fun flusso(indirizzo: String, domanda: String, argomento: String, immagine: String?, aggiungi: Boolean, modo: String = "", cronologia: List<ScambioLezione> = emptyList()): Flow<Evento> = flow {
        val conn = URL(normalizza(indirizzo) + "/api/lesson-stream").openConnection() as HttpURLConnection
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
            if (cronologia.isNotEmpty()) corpo.put("history", org.json.JSONArray().also { a ->
                cronologia.takeLast(12).forEach { m -> a.put(JSONObject().put("role", m.ruolo).put("text", m.testo)) }
            })
            if (immagine != null) corpo.put("image", immagine)
            conn.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }
            val codice = conn.responseCode
            if (codice !in 200..299) {
                throw IOException(erroreDa(conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty(), codice))
            }
            var finito = false
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { lettore ->
                while (true) {
                    val riga = lettore.readLine() ?: break
                    if (riga.isBlank()) continue
                    val o = JSONObject(riga)
                    when {
                        o.has("error") -> throw IOException(o.optString("error", "Errore del server"))
                        o.has("title") -> emit(Evento.Titolo(o.optString("title")))
                        o.has("step") -> Lezione.passoDa(o.getJSONObject("step"))?.let { emit(Evento.NuovoPasso(it)) }
                        o.has("done") -> {
                            val d = o.getJSONObject("done")
                            val spunti = ArrayList<String>()
                            d.optJSONArray("followups")?.let { a -> for (i in 0 until a.length()) a.optString(i, "").takeIf { it.isNotBlank() }?.let { spunti += it } }
                            finito = true
                            emit(Evento.Fine(d.optString("title"), spunti.take(3)))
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
        val conn = URL(normalizza(indirizzo) + "/api/quiz").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val corpo = JSONObject().put("titolo", l.titolo).put("testo", l.testoCompleto()).toString()
            conn.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
            val codice = conn.responseCode
            val testo = (if (codice in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (codice !in 200..299) throw IOException(erroreDa(testo, codice))
            DomandaQuiz.elencoDa(testo)
        } finally {
            conn.disconnect()
        }
    }

    /** Controllo rapido per le impostazioni: il server risponde e Gemini e' raggiungibile? */
    suspend fun prova(indirizzo: String): String = withContext(Dispatchers.IO) {
        val conn = URL(normalizza(indirizzo) + "/api/health").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 25_000
            val testo = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val o = JSONObject(testo)
            val mancanti = o.optJSONArray("modelli_configurati_mancanti")?.length() ?: 0
            buildString {
                append("Server raggiungibile. Gemini: ").append(o.optString("http_gemini", "non provato"))
                if (mancanti > 0) append(". Attenzione: ").append(mancanti).append(" modello/i non disponibile/i per la tua chiave")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun erroreDa(testo: String, codice: Int): String =
        runCatching { JSONObject(testo).optString("error", "") }.getOrDefault("").ifBlank { "Errore del server ($codice)" }
}
