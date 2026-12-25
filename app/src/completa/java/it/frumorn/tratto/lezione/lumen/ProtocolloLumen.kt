package it.frumorn.tratto.lezione.lumen

import org.json.JSONArray
import org.json.JSONObject

/**
 * Modello del protocollo pubblico Lumen Learn.
 *
 * Non contiene logica UI né networking: permette di validare e interpretare i messaggi
 * del runtime senza legare il client Android alla web app originale.
 */
sealed interface MessaggioLumen {
    data class Connessione(
        val llmDisponibile: Boolean,
        val motoreVoce: String,
        val studenteId: String?,
    ) : MessaggioLumen

    data class SessionePronta(
        val corsoId: String,
        val sessioneId: String,
        val titolo: String,
        val obiettivo: String,
        val passiTotali: Int,
        val riprendiDa: Int?,
    ) : MessaggioLumen

    data class Stato(val stato: String, val dettaglio: String) : MessaggioLumen
    data class Livello(val livello: String, val motivo: String, val passiSaltati: List<Int>) : MessaggioLumen
    data class Azione(val valore: AzioneLumen) : MessaggioLumen
    data class InterruzionePronta(val id: String) : MessaggioLumen
    data class TestoInterruzione(val id: String, val delta: String) : MessaggioLumen
    data class AudioInterruzione(val id: String, val url: String?, val durataMs: Int, val testo: String) : MessaggioLumen
    data class InterruzioneConclusa(val id: String) : MessaggioLumen
    data class RispostaConclusa(val sessioneId: String) : MessaggioLumen
    data class Errore(val messaggio: String, val fatale: Boolean) : MessaggioLumen
    data class Pong(val timestamp: Double?) : MessaggioLumen
    data class NonSupportato(val tipo: String, val originale: JSONObject) : MessaggioLumen
}

/** Azioni didattiche inviate dal runtime. Gli ID sono conservati per gli ACK. */
sealed interface AzioneLumen {
    val stepId: Int
    /** Il runtime attende action_step_complete dopo queste azioni. */
    val richiedeConferma: Boolean
        get() = this is SegmentoVoce || this is Scheda || this is Grafico ||
            this is Illustrazione || this is WidgetGenerato || this is NuovaPagina

    data class Narrazione(override val stepId: Int, val testo: String) : AzioneLumen
    data class SegmentoVoce(
        override val stepId: Int,
        val url: String?,
        val durataMs: Int,
        val velocita: Float,
        val saltato: Boolean,
        val allineamento: List<PuntoAllineamento>,
    ) : AzioneLumen

    data class Scheda(
        override val stepId: Int,
        val uid: Int,
        val titolo: String,
        val markdown: String,
        val layout: String,
        val gate: Int?,
        val paginaId: String,
    ) : AzioneLumen

    data class Decorazione(
        override val stepId: Int,
        val tipo: String,
        val schedaUid: Int,
        val frammento: String,
        val colore: String?,
        val durantePasso: Int?,
        val offsetMs: Int,
    ) : AzioneLumen

    data class Grafico(
        override val stepId: Int,
        val uid: Int,
        val titolo: String,
        val mermaid: String,
        val layout: String,
        val gate: Int?,
    ) : AzioneLumen

    data class Domanda(
        override val stepId: Int,
        val modalita: String,
        val testo: String,
        val opzioni: List<OpzioneDomanda>,
        val indiceCorretto: Int?,
        val spiegazione: String?,
    ) : AzioneLumen

    data class NuovaColonna(override val stepId: Int) : AzioneLumen
    data class NuovaPagina(override val stepId: Int, val titolo: String, val paginaId: String) : AzioneLumen

    data class Illustrazione(
        override val stepId: Int,
        val uid: Int,
        val didascalia: String,
        val svg: String?,
        val urlImmagine: String?,
        val layout: String,
        val gate: Int?,
    ) : AzioneLumen

    data class WidgetInPreparazione(
        override val stepId: Int,
        val uid: Int,
        val anteprima: String,
        val layout: String,
    ) : AzioneLumen

    /**
     * L'HTML generato viene conservato come dato, ma NON deve essere eseguito direttamente
     * in una WebView privilegiata. Il renderer nativo può ignorarlo o usare un sandbox dedicato.
     */
    data class WidgetGenerato(
        override val stepId: Int,
        val uid: Int,
        val titolo: String,
        val html: String,
        val layout: String,
    ) : AzioneLumen

    data class WidgetFallito(override val stepId: Int, val uid: Int, val motivo: String) : AzioneLumen
    data class Riconoscimento(override val stepId: Int, val concetto: String, val descrizione: String) : AzioneLumen
    data class FinePasso(override val stepId: Int) : AzioneLumen
    data class Sconosciuta(override val stepId: Int, val tipo: String, val originale: JSONObject) : AzioneLumen
}

data class PuntoAllineamento(val indiceCarattere: Int, val inizioMs: Int)
data class OpzioneDomanda(val testo: String, val erroreComune: String?)

/** Parser tollerante: i nuovi tipi del server non devono far terminare la sessione Android. */
object ParserLumen {
    fun leggi(json: String): MessaggioLumen = leggi(JSONObject(json))

    fun leggi(o: JSONObject): MessaggioLumen {
        val tipo = o.optString("type")
        return when (tipo) {
            "connection_established" -> MessaggioLumen.Connessione(
                llmDisponibile = o.optBoolean("llm_available"),
                motoreVoce = o.optString("tts_engine", "silent"),
                studenteId = o.optNullableString("learner_id"),
            )
            "session_ready" -> MessaggioLumen.SessionePronta(
                corsoId = o.optString("course_id"),
                sessioneId = o.optString("session_id"),
                titolo = o.optString("title"),
                obiettivo = o.optString("learning_goal"),
                passiTotali = o.optInt("total_steps"),
                riprendiDa = o.optNullableInt("resume_step_id"),
            )
            "status" -> MessaggioLumen.Stato(o.optString("state"), o.optString("detail"))
            "level_update" -> MessaggioLumen.Livello(
                o.optString("level"), o.optString("reason"), o.intList("skipped_steps"),
            )
            "speak", "tts_segment", "board", "highlight", "circle", "spotlight",
            "graph", "ask", "new_column", "new_page", "illustration",
            "animation_pending", "generated_animation", "animation_failed",
            "reward_user", "done" -> MessaggioLumen.Azione(azione(o))
            "interject_ready" -> MessaggioLumen.InterruzionePronta(o.optString("interject_id"))
            "interject_text" -> MessaggioLumen.TestoInterruzione(
                o.optString("interject_id"), o.optString("delta"),
            )
            "interject_audio" -> MessaggioLumen.AudioInterruzione(
                o.optString("interject_id"), o.optNullableString("audio_url"),
                o.optInt("duration_ms"), o.optString("text"),
            )
            "interject_done" -> MessaggioLumen.InterruzioneConclusa(o.optString("interject_id"))
            "response_complete" -> MessaggioLumen.RispostaConclusa(o.optString("session_id"))
            "error" -> MessaggioLumen.Errore(o.optString("message"), o.optBoolean("fatal"))
            "pong" -> MessaggioLumen.Pong(if (o.has("t") && !o.isNull("t")) o.optDouble("t") else null)
            else -> MessaggioLumen.NonSupportato(tipo, o)
        }
    }

    private fun azione(o: JSONObject): AzioneLumen {
        val tipo = o.optString("type")
        val step = o.optInt("step_id", -1)
        return when (tipo) {
            "speak" -> AzioneLumen.Narrazione(step, o.optString("spoken_text"))
            "tts_segment" -> AzioneLumen.SegmentoVoce(
                step, o.optNullableString("audio_url"), o.optInt("duration_ms"),
                o.optDouble("speed", 1.0).toFloat(), o.optBoolean("skipped"),
                o.optJSONArray("marks").toAlignment(),
            )
            "board" -> AzioneLumen.Scheda(
                step, o.optInt("board_uid"), o.optString("title"), o.optString("board_content"),
                o.optString("layout", "follow"), o.optNullableInt("reveal_gate_step"),
                o.optString("page_id", "page-1"),
            )
            "highlight", "circle", "spotlight" -> AzioneLumen.Decorazione(
                step, tipo, o.optInt("target_board_uid"), o.optString("snippet"),
                o.optNullableString("color"), o.optNullableInt("during_step"), o.optInt("at_ms"),
            )
            "graph" -> AzioneLumen.Grafico(
                step, o.optInt("board_uid"), o.optString("title"), o.optString("mermaid"),
                o.optString("layout", "follow"), o.optNullableInt("reveal_gate_step"),
            )
            "ask" -> AzioneLumen.Domanda(
                step, o.optString("mode", "choice"), o.optString("question"),
                o.optJSONArray("options").toOpzioni(), o.optNullableInt("correct_index"),
                o.optNullableString("explanation"),
            )
            "new_column" -> AzioneLumen.NuovaColonna(step)
            "new_page" -> AzioneLumen.NuovaPagina(step, o.optString("title"), o.optString("page_id"))
            "illustration" -> AzioneLumen.Illustrazione(
                step, o.optInt("board_uid"), o.optString("caption"), o.optNullableString("svg"),
                o.optNullableString("image_url"), o.optString("layout", "follow"),
                o.optNullableInt("reveal_gate_step"),
            )
            "animation_pending" -> AzioneLumen.WidgetInPreparazione(
                step, o.optInt("board_uid"), o.optString("task_preview"), o.optString("layout", "newcol"),
            )
            "generated_animation" -> AzioneLumen.WidgetGenerato(
                step, o.optInt("board_uid"), o.optString("title"), o.optString("html"),
                o.optString("layout", "newcol"),
            )
            "animation_failed" -> AzioneLumen.WidgetFallito(
                step, o.optInt("board_uid"), o.optString("reason"),
            )
            "reward_user" -> AzioneLumen.Riconoscimento(
                step, o.optString("master_concept_title"), o.optString("master_concept_description"),
            )
            "done" -> AzioneLumen.FinePasso(step)
            else -> AzioneLumen.Sconosciuta(step, tipo, o)
        }
    }

    private fun JSONArray?.toAlignment(): List<PuntoAllineamento> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val pair = optJSONArray(i) ?: continue
                if (pair.length() >= 2) add(PuntoAllineamento(pair.optInt(0), pair.optInt(1)))
            }
        }
    }

    private fun JSONArray?.toOpzioni(): List<OpzioneDomanda> {
        if (this == null) return emptyList()
        return buildList {
            for (i in 0 until length()) {
                val item = optJSONObject(i) ?: continue
                add(OpzioneDomanda(item.optString("text"), item.optNullableString("misconception")))
            }
        }
    }

    private fun JSONObject.intList(key: String): List<Int> {
        val a = optJSONArray(key) ?: return emptyList()
        return buildList { for (i in 0 until a.length()) add(a.optInt(i)) }
    }

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optNullableInt(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)
}

/** Messaggi client → server, secondo ClientMessage in src/protocol/actions.py. */
sealed interface ComandoLumen {
    fun json(): JSONObject

    data class Avvia(
        val corsoId: String,
        val sessioneId: String,
        val daPasso: Int? = null,
        val velocitaVoce: Float = 1f,
        val livello: String? = null,
    ) : ComandoLumen {
        override fun json() = JSONObject()
            .put("type", "start_session").put("course_id", corsoId).put("session_id", sessioneId)
            .putOpt("from_step_id", daPasso).put("tts_speed", velocitaVoce).putOpt("level", livello)
    }

    data class ConfermaPasso(val stepId: Int) : ComandoLumen {
        override fun json() = JSONObject().put("type", "action_step_complete").put("step_id", stepId)
    }

    data class Rispondi(val stepId: Int, val indice: Int? = null, val testo: String? = null) : ComandoLumen {
        override fun json() = JSONObject().put("type", "question_answers").put("step_id", stepId)
            .putOpt("answer_index", indice).putOpt("answer_text", testo)
    }

    data class IniziaInterruzione(val stepId: Int?, val offsetMs: Int = 0) : ComandoLumen {
        override fun json() = JSONObject().put("type", "interject_start")
            .putOpt("step_id", stepId).put("offset_ms", offsetMs)
    }

    data class DomandaInterruzione(val testo: String) : ComandoLumen {
        override fun json() = JSONObject().put("type", "interject_question").put("text", testo)
    }

    data object RiprendiInterruzione : ComandoLumen {
        override fun json() = JSONObject().put("type", "interject_resume")
    }

    data class Velocita(val valore: Float) : ComandoLumen {
        override fun json() = JSONObject().put("type", "set_tts_config").put("speed", valore)
    }

    data object Pausa : ComandoLumen {
        override fun json() = JSONObject().put("type", "pause_session")
    }

    data object Riprendi : ComandoLumen {
        override fun json() = JSONObject().put("type", "resume_session")
    }

    data class Ping(val timestamp: Double? = null) : ComandoLumen {
        override fun json() = JSONObject().put("type", "ping").putOpt("t", timestamp)
    }

    data class SaltaPasso(val stepId: Int) : ComandoLumen {
        override fun json() = JSONObject().put("type", "skip_step").put("step_id", stepId)
    }
}
