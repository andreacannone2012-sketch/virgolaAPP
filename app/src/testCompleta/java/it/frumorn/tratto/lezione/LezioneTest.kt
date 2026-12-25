package it.frumorn.tratto.lezione

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LezioneTest {
    private val risposta = """
        {"title":"I Monomi","steps":[
          {"say":"Un monomio ha un solo termine.","draw":[
            {"t":"title","text":"I Monomi"},
            {"t":"text","text":"3x^2","note":"Monomio","c":"pu"}]},
          {"say":"Ora i box.","draw":[{"t":"box","text":"Grado: 3","arrow":true},{"t":"hl","text":""}]}],
         "followups":["a","b","c","d"]}
    """.trimIndent()

    @Test fun leggeLaRispostaDelServer() {
        val l = Lezione.daJson(risposta, "i monomi")
        assertEquals("I Monomi", l.titolo)
        assertEquals("i monomi", l.domanda)
        assertEquals(2, l.passi.size)
        // Il blocco con testo vuoto viene scartato.
        assertEquals(1, l.passi[1].blocchi.size)
        val b = l.passi[0].blocchi[1]
        assertEquals("Monomio", b.nota)
        assertEquals("pu", b.colore)
        assertEquals(4 + 7, b.lunghezza)
        assertNull(l.passi[0].blocchi[0].nota)
        assertEquals(3, l.spunti.size)
    }

    @Test fun andataERitorno() {
        val l = Lezione.daJson(risposta, "x")
        assertEquals(l, Lezione.daJson(l.toJson()))
    }

    @Test fun trovaIlJsonTraTestoDiContorno() {
        val l = Lezione.daJson("""ecco: {"steps":[{"say":"ciao","draw":[]}]} fine""")
        assertEquals("Lezione", l.titolo)
    }

    @Test(expected = JSONException::class) fun rifiutaUnaLezioneVuota() {
        Lezione.daJson("""{"title":"x","steps":[]}""")
    }

    @Test fun idNonValidoDiventaUnIdNuovo() {
        val l = Lezione.daJson("""{"id":"../fuori","title":"T","steps":[{"say":"ciao","draw":[]}],"note":["../x","buona"]}""")
        org.junit.Assert.assertTrue(l.id, Lezione.idValido(l.id))
        assertEquals(listOf("buona"), l.note)
    }

    @Test fun idValidoResta() {
        val l = Lezione.daJson("""{"id":"lezione_1-a","title":"T","steps":[{"say":"ciao","draw":[]}]}""")
        assertEquals("lezione_1-a", l.id)
        org.junit.Assert.assertTrue(Lezione.idValido(l.id))
    }

    private val ricca = """
        {"title":"Cellula","steps":[{"say":"ok","draw":[
          {"t":"def","text":"Nucleo","body":"Contiene il DNA.","ex":"Nelle cellule umane ce n'e' uno."},
          {"t":"ex","body":"Il globulo rosso non ha nucleo."},
          {"t":"map","text":"Cellula","nodes":[
            {"text":"Nucleo","rel":"contiene","sub":[{"text":"DNA","rel":"custodisce"}]},
            {"text":"Membrana","rel":"racchiusa da"}]},
          {"t":"list","text":"Riepilogo","items":["uno","due",""]}]}]}
    """.trimIndent()

    @Test fun leggeDefinizioniEsempiMappeEElenchi() {
        val b = Lezione.daJson(ricca).passi[0].blocchi
        assertEquals(4, b.size)
        assertEquals("Nucleo", b[0].testo)
        assertEquals("Contiene il DNA.", b[0].corpo)
        assertEquals("Il globulo rosso non ha nucleo.", b[1].corpo)
        assertEquals(2, b[2].nodi.size)
        assertEquals("custodisce", b[2].nodi[0].figli[0].legame)
        assertEquals(listOf("uno", "due"), b[3].voci)
    }

    @Test fun lunghezzaESegmentiDeiBlocchiComposti() {
        val b = Lezione.daJson(ricca).passi[0].blocchi
        assertEquals(b[3].segmenti.sumOf { it.length }, b[3].lunghezza)
        // centro + (legame, testo) per ogni nodo, sotto-nodi compresi
        assertEquals(1 + 4 + 2, b[2].segmenti.size)
    }

    @Test fun andataERitornoConMappe() {
        val l = Lezione.daJson(ricca, "x")
        assertEquals(l, Lezione.daJson(l.toJson()))
    }

    @Test fun andataERitornoConAnnotazioni() {
        val l = Lezione.daJson(
            """{"id":"lezione_1","title":"T","steps":[{"say":"ciao","draw":[{"t":"text","text":"x"}]}],
                "ann":[{"b":0,"c":-65536,"h":false,"p":[0.1,0.2,0.3,0.4]}]}""",
        )
        assertEquals(l.annotazioni, Lezione.daJson(l.toJson()).annotazioni)
        assertEquals(l, Lezione.daJson(l.toJson()))
    }

    @Test fun laNotaDiUnTitoloNonAllungaLaScrittura() {
        val b = Lezione.daJson(
            """{"steps":[{"say":"x","draw":[{"t":"title","text":"abc","note":"nota"}]}]}""",
        ).passi[0].blocchi[0]
        assertEquals("nota", b.nota)
        assertEquals(3, b.lunghezza)
    }
}

class QuizETestoTest {
    @Test fun leggeIlQuizEScartaLeDomandeMalformate() {
        val q = DomandaQuiz.elencoDa(
            """{"questions":[
                {"q":"Quanto fa 2+2?","options":["3","4","5","6"],"answer":1,"why":"Perche si"},
                {"q":"Rotta","options":["solo una"],"answer":0},
                {"q":"Indice fuori","options":["a","b"],"answer":5},
                {"q":"Ok","options":["a","b","c"],"answer":2,"why":"x"}]}""",
        )
        assertEquals(2, q.size)
        assertEquals(1, q[0].giusta)
        assertEquals("c", q[1].opzioni[q[1].giusta])
    }

    @Test fun testoCompletoRaccoglieFraseEBlocchi() {
        val l = Lezione.daJson(
            """{"title":"T","steps":[{"say":"Ciao.","draw":[{"t":"def","text":"Grado","body":"somma degli esponenti"}]}]}""",
        )
        val t = l.testoCompleto()
        assertEquals(true, "Ciao." in t && "Grado" in t && "somma degli esponenti" in t)
    }
}
