package it.frumorn.tratto.lezione.lumen

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolloLumenTest {
    @Test
    fun leggeNarrazioneEAudioConAllineamento() {
        val speak = ParserLumen.leggi("""{"type":"speak","step_id":4,"spoken_text":"Ciao"}""")
        assertEquals(MessaggioLumen.Azione(AzioneLumen.Narrazione(4, "Ciao")), speak)

        val audio = ParserLumen.leggi(
            """{"type":"tts_segment","step_id":4,"audio_url":"/live/a.mp3","duration_ms":1800,"speed":1.1,"marks":[[0,0],[4,900]]}"""
        ) as MessaggioLumen.Azione
        val segmento = audio.valore as AzioneLumen.SegmentoVoce
        assertEquals(4, segmento.stepId)
        assertEquals("/live/a.mp3", segmento.url)
        assertEquals(2, segmento.allineamento.size)
        assertEquals(PuntoAllineamento(4, 900), segmento.allineamento[1])
    }

    @Test
    fun leggeSchedeDomandeEDecorazioni() {
        val board = ParserLumen.leggi(
            """{"type":"board","step_id":2,"board_uid":7,"title":"Definizione","board_content":"## Testo","layout":"newcol","reveal_gate_step":3,"page_id":"p2"}"""
        ) as MessaggioLumen.Azione
        val scheda = board.valore as AzioneLumen.Scheda
        assertEquals(7, scheda.uid)
        assertEquals(3, scheda.gate)
        assertEquals("## Testo", scheda.markdown)

        val ask = ParserLumen.leggi(
            """{"type":"ask","step_id":5,"mode":"choice","question":"Quanto fa?","options":[{"text":"2","misconception":"somma errata"},{"text":"4"}],"correct_index":1}"""
        ) as MessaggioLumen.Azione
        val domanda = ask.valore as AzioneLumen.Domanda
        assertEquals(2, domanda.opzioni.size)
        assertEquals("somma errata", domanda.opzioni[0].erroreComune)
        assertEquals(1, domanda.indiceCorretto)

        val decoration = ParserLumen.leggi(
            """{"type":"highlight","step_id":6,"target_board_uid":7,"snippet":"importante","at_ms":300}"""
        ) as MessaggioLumen.Azione
        assertEquals("highlight", (decoration.valore as AzioneLumen.Decorazione).tipo)
    }

    @Test
    fun iMessaggiFuturiNonFannoFallireIlParser() {
        val result = ParserLumen.leggi("""{"type":"new_protocol_feature","step_id":9}""")
        assertTrue(result is MessaggioLumen.NonSupportato)
    }

    @Test
    fun serializzaComandiSecondoIlProtocolloServer() {
        val start = ComandoLumen.Avvia("corso", "lezione", daPasso = 12).json()
        assertEquals("start_session", start.getString("type"))
        assertEquals("corso", start.getString("course_id"))
        assertEquals(12, start.getInt("from_step_id"))

        val ack = ComandoLumen.ConfermaPasso(8).json()
        assertEquals("action_step_complete", ack.getString("type"))
        assertEquals(8, ack.getInt("step_id"))

        val answer = ComandoLumen.Rispondi(3, indice = 1).json()
        assertEquals(1, answer.getInt("answer_index"))
        assertFalse(answer.has("answer_text"))
    }

    @Test
    fun parseSessionReadyEConnessione() {
        val ready = ParserLumen.leggi(
            """{"type":"session_ready","course_id":"c","session_id":"s","title":"Titolo","total_steps":6,"resume_step_id":2}"""
        ) as MessaggioLumen.SessionePronta
        assertEquals("c", ready.corsoId)
        assertEquals(2, ready.riprendiDa)
        assertEquals(6, ready.passiTotali)

        val connected = ParserLumen.leggi(
            JSONObject().put("type", "connection_established").put("llm_available", true).put("tts_engine", "edge")
        ) as MessaggioLumen.Connessione
        assertTrue(connected.llmDisponibile)
        assertEquals("edge", connected.motoreVoce)
    }

    @Test
    fun costruisceUrlHttpEWebSocketAncheConHostVpn() {
        assertEquals("http://zima.local", ClienteLumen.urlHttp("zima.local"))
        assertEquals("https://nas.example.test/base", ClienteLumen.urlHttp("https://nas.example.test/base/"))
        assertEquals("ws://192.168.1.207:8000/api/v1/whiteboard/ws",
            ClienteLumen.urlWebSocket("192.168.1.207:8000"))
        assertEquals("wss://nas.example.test/lumen/api/v1/whiteboard/ws",
            ClienteLumen.urlWebSocket("https://nas.example.test/lumen"))
        assertEquals("wss://nas.example.test/api/v1/whiteboard/ws",
            ClienteLumen.urlWebSocket("wss://nas.example.test"))
    }

    @Test
    fun risolveAudioRelativoConPrefissoDelReverseProxy() {
        assertEquals(
            "https://nas.example.test/lumen/live/step-1.mp3",
            ClienteLumen.urlAsset("https://nas.example.test/lumen", "/live/step-1.mp3"),
        )
        assertEquals(
            "https://cdn.example.test/audio.mp3",
            ClienteLumen.urlAsset("https://nas.example.test/lumen", "https://cdn.example.test/audio.mp3"),
        )
    }

    @Test
    fun distingueLeAzioniCheRichiedonoAckDalRuntime() {
        val audio = ParserLumen.leggi(
            """{"type":"tts_segment","step_id":1,"duration_ms":1000}"""
        ) as MessaggioLumen.Azione
        val speak = ParserLumen.leggi(
            """{"type":"speak","step_id":1,"spoken_text":"Inizio"}"""
        ) as MessaggioLumen.Azione
        assertTrue(audio.valore.richiedeConferma)
        assertFalse(speak.valore.richiedeConferma)
    }
}
