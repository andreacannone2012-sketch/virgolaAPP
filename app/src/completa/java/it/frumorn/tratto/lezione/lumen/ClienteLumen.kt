package it.frumorn.tratto.lezione.lumen

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Trasporto REST + WebSocket per Lumen Learn.
 *
 * Non effettua riconnessioni automatiche: dopo una disconnessione il chiamante decide
 * se riprendere la sessione, così non vengono duplicati start_session o ACK.
 */
class ClienteLumen(
    private val http: OkHttpClient = clientPredefinito,
) {
    private val websocketClient = http.newBuilder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    interface Ascoltatore {
        fun connesso()
        fun messaggio(messaggio: MessaggioLumen)
        fun errore(errore: Throwable)
        fun chiuso(codice: Int, motivo: String)
    }

    fun apriSessione(
        indirizzo: String,
        ascoltatore: Ascoltatore,
        learnerId: String? = null,
    ): Connessione {
        val url = urlWebSocket(indirizzo)
        val builder = Request.Builder().url(url)
        // Il runtime usa questo cookie per associare le evidenze allo stesso studente tra riconnessioni.
        if (learnerId != null && learnerId.matches(Regex("[a-fA-F0-9]{32}"))) {
            builder.addHeader("Cookie", "lumen_learner=$learnerId")
        }
        val richiesta = builder.build()
        val socket = websocketClient.newWebSocket(richiesta, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                ascoltatore.connesso()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    ascoltatore.messaggio(ParserLumen.leggi(text))
                } catch (e: Exception) {
                    ascoltatore.errore(IOException("Messaggio Lumen non valido", e))
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                ascoltatore.errore(t)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                ascoltatore.chiuso(code, reason)
            }
        })
        return Connessione(socket)
    }

    inner class Connessione internal constructor(private val socket: WebSocket) {
        fun invia(comando: ComandoLumen): Boolean = socket.send(comando.json().toString())
        fun chiudi() { socket.close(1000, "Sessione terminata") }
        fun interrompi() { socket.cancel() }
    }

    /** Risolve gli URL /live relativi senza perdere un eventuale prefisso del reverse proxy. */
    fun urlAsset(indirizzo: String, percorso: String): String {
        if (percorso.startsWith("https://") || percorso.startsWith("http://")) return percorso
        val base = urlHttp(indirizzo).trimEnd('/') + "/"
        return java.net.URI(base).resolve(percorso.removePrefix("/")).toString()
    }

    suspend fun elencoCorsi(indirizzo: String): JSONObject =
        getJson(indirizzo, "/api/v1/courses")

    suspend fun corso(indirizzo: String, corsoId: String): JSONObject =
        getJson(indirizzo, "/api/v1/courses/${segmento(corsoId)}")

    suspend fun sessione(indirizzo: String, corsoId: String, sessioneId: String): JSONObject =
        getJson(
            indirizzo,
            "/api/v1/courses/${segmento(corsoId)}/sessions/${segmento(sessioneId)}",
        )

    suspend fun esercizi(indirizzo: String, corsoId: String, sessioneId: String): JSONObject =
        getJson(
            indirizzo,
            "/api/v1/courses/${segmento(corsoId)}/sessions/${segmento(sessioneId)}/exercises",
        )

    private suspend fun getJson(indirizzo: String, percorso: String): JSONObject =
        withContext(Dispatchers.IO) {
            val url = urlHttp(indirizzo) + percorso
            val richiesta = Request.Builder().url(url).get().build()
            http.newCall(richiesta).execute().use { risposta ->
                val body = risposta.body?.string().orEmpty()
                if (!risposta.isSuccessful) {
                    throw IOException(erroreServer(body, risposta.code))
                }
                try {
                    JSONObject(body)
                } catch (e: Exception) {
                    throw IOException("Il server Lumen ha restituito JSON non valido", e)
                }
            }
        }

    private fun erroreServer(body: String, codice: Int): String =
        runCatching {
            val detail = JSONObject(body).optString("detail").ifBlank {
                JSONObject(body).optString("message")
            }
            detail.ifBlank { "Errore Lumen ($codice)" }
        }.getOrDefault("Errore Lumen ($codice)")

    private fun segmento(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    companion object {
        private val clientPredefinito = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()

        fun urlHttp(indirizzo: String): String {
            val base = indirizzo.trim().trimEnd('/')
            val conSchema = when {
                base.startsWith("https://") || base.startsWith("http://") -> base
                base.startsWith("wss://") -> "https://" + base.removePrefix("wss://")
                base.startsWith("ws://") -> "http://" + base.removePrefix("ws://")
                else -> "http://$base"
            }
            return conSchema.trimEnd('/')
        }

        fun urlWebSocket(indirizzo: String): String {
            val httpUrl = urlHttp(indirizzo)
            val wsUrl = when {
                httpUrl.startsWith("https://") -> "wss://" + httpUrl.removePrefix("https://")
                httpUrl.startsWith("http://") -> "ws://" + httpUrl.removePrefix("http://")
                else -> httpUrl
            }
            return wsUrl.trimEnd('/') + "/api/v1/whiteboard/ws"
        }
    }
}
