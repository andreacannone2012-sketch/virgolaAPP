package it.frumorn.tratto.editor

import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.data.Tratto
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regole pure della lavagna infinita: area del contenuto e spostamento dei tratti. */
class LavagnaTest {
    @Test
    fun senzaContenutoLAreaEUnaPaginaA4() {
        val area = Lavagna.areaContenuto(emptyList(), emptyList())
        assertEquals(0f, area[0], 0.01f)
        assertEquals(0f, area[1], 0.01f)
        assertEquals(Lavagna.LARGHEZZA_MINIMA, area[2], 0.01f)
        assertEquals(Lavagna.ALTEZZA_MINIMA, area[3], 0.01f)
    }

    @Test
    fun lAreaContieneIlContenutoConUnMargine() {
        val tratto = floatArrayOf(-400f, -250f, -300f, -150f)
        val oggetto = floatArrayOf(1200f, 900f, 1500f, 1100f)
        val area = Lavagna.areaContenuto(listOf(tratto), listOf(oggetto))
        assertTrue(area[0] <= -400f - Lavagna.MARGINE + 0.01f)
        assertTrue(area[1] <= -250f - Lavagna.MARGINE + 0.01f)
        assertTrue(area[2] >= 1500f + Lavagna.MARGINE - 0.01f)
        assertTrue(area[3] >= 1100f + Lavagna.MARGINE - 0.01f)
    }

    @Test
    fun conLeProporzioniLArespettaLaPaginaEContieneTutto() {
        // Contenuto largo e basso: l'area si allunga in altezza, restando centrata.
        val riquadro = floatArrayOf(0f, 0f, 3000f, 200f)
        val area = Lavagna.areaContenuto(emptyList(), listOf(riquadro), proporzioni = true)
        val rapporto = (area[2] - area[0]) / (area[3] - area[1])
        assertEquals(Lavagna.RAPPORTO, rapporto, 0.001f)
        assertTrue(area[0] <= 0f && area[2] >= 3000f)
        assertTrue(area[1] <= 0f && area[3] >= 200f)
        assertTrue((area[2] - area[0]) >= Lavagna.LARGHEZZA_MINIMA - 0.01f)
        assertTrue((area[3] - area[1]) >= Lavagna.ALTEZZA_MINIMA - 0.01f)
    }

    @Test
    fun spostareUnTrattoMuoveSoloLeCoordinateDeiPunti() {
        val punti = floatArrayOf(10f, 20f, 0.5f, 0.1f, 0.2f, 5f, -30f, 40f, 0.7f, 0.3f, 0.4f, 9f)
        val t = Tratto(7L, Penna.PENNA, 0xFF112233.toInt(), 3f, punti)
        val mosso = Lavagna.trattoSpostato(t, 100f, -50f)
        assertEquals(t.id, mosso.id)
        assertEquals(t.penna, mosso.penna)
        assertEquals(t.colore, mosso.colore)
        assertEquals(t.spessore, mosso.spessore, 0f)
        assertEquals(110f, mosso.punti[0], 0.001f)
        assertEquals(-30f, mosso.punti[1], 0.001f)
        assertEquals(0.5f, mosso.punti[2], 0.001f)
        assertEquals(70f, mosso.punti[6], 0.001f)
        assertEquals(-10f, mosso.punti[7], 0.001f)
        // L'originale non cambia.
        assertEquals(10f, t.punti[0], 0.001f)
        assertEquals(20f, t.punti[1], 0.001f)
    }

    @Test
    fun conContenutoSoloInBassoASinistraLAreaNonTornaAllaPagina() {
        val tratto = floatArrayOf(-900f, -700f, -800f, -600f)
        val area = Lavagna.areaContenuto(listOf(tratto), emptyList())
        assertEquals(-900f - Lavagna.MARGINE, area[0], 0.01f)
        assertEquals(-700f - Lavagna.MARGINE, area[1], 0.01f)
        assertEquals(-800f + Lavagna.MARGINE, area[2], 0.01f)
        assertEquals(-600f + Lavagna.MARGINE, area[3], 0.01f)
    }

    @Test
    fun unContenutoPiccoloNonScendeSottoUnaPaginaA4() {
        val area = Lavagna.areaContenuto(emptyList(), listOf(floatArrayOf(10f, 10f, 10f, 10f)), proporzioni = true)
        val rapporto = (area[2] - area[0]) / (area[3] - area[1])
        assertEquals(Lavagna.RAPPORTO, rapporto, 0.001f)
        assertTrue(area[2] - area[0] >= Lavagna.LARGHEZZA_MINIMA - 0.01f)
        assertTrue(area[3] - area[1] >= Lavagna.ALTEZZA_MINIMA - 0.01f)
        assertTrue(area[0] <= 10f && area[2] >= 10f)
        assertTrue(area[1] <= 10f && area[3] >= 10f)
    }

    @Test
    fun unContenutoAltoConLeProporzioniRestaCentrato() {
        val riquadro = floatArrayOf(0f, 0f, 100f, 5000f)
        val area = Lavagna.areaContenuto(emptyList(), listOf(riquadro), proporzioni = true)
        assertEquals(Lavagna.RAPPORTO, (area[2] - area[0]) / (area[3] - area[1]), 0.001f)
        assertTrue(area[0] <= 0f && area[2] >= 100f)
        assertTrue(area[1] <= 0f && area[3] >= 5000f)
        assertEquals(50f, (area[0] + area[2]) / 2f, 0.01f)
    }

    @Test
    fun vincolaSoloLeNoteNormali() {
        // Note normali: un testo o un'immagine restano dentro la pagina.
        assertEquals(40f, Lavagna.vincola(false, -100f, 40f, 900f), 0.001f)
        assertEquals(900f, Lavagna.vincola(false, 5000f, 40f, 900f), 0.001f)
        assertEquals(500f, Lavagna.vincola(false, 500f, 40f, 900f), 0.001f)
        // Lavagna: il punto resta dov'e', anche fuori dalla pagina A4.
        assertEquals(-100f, Lavagna.vincola(true, -100f, 40f, 900f), 0.001f)
        assertEquals(5000f, Lavagna.vincola(true, 5000f, 40f, 900f), 0.001f)
    }

    @Test
    fun iComandiPaginaValgonoSoloNelleNoteNormali() {
        assertTrue(Lavagna.comandiPagina(libro = false, lavagna = false))
        assertFalse(Lavagna.comandiPagina(libro = true, lavagna = false))
        assertFalse(Lavagna.comandiPagina(libro = false, lavagna = true))
        assertFalse(Lavagna.comandiPagina(libro = true, lavagna = true))
    }

    @Test
    fun lePagineA4SenzaContenutoSonoUnaSola() {
        val pagine = Lavagna.pagineA4(emptyList(), emptyList())
        assertEquals(1, pagine.size)
        assertArrayEquals(floatArrayOf(0f, 0f, Lavagna.LARGHEZZA_MINIMA, Lavagna.ALTEZZA_MINIMA), pagine[0], 0.01f)
    }

    @Test
    fun ilContenutoPiccoloStaInUnaPaginaCentrato() {
        val riquadro = floatArrayOf(5000f, 6000f, 5100f, 6100f)
        val pagine = Lavagna.pagineA4(emptyList(), listOf(riquadro))
        assertEquals(1, pagine.size)
        val p = pagine[0]
        assertEquals(Lavagna.LARGHEZZA_MINIMA, p[2] - p[0], 0.01f)
        assertEquals(Lavagna.ALTEZZA_MINIMA, p[3] - p[1], 0.01f)
        // Il contenuto e' al centro della pagina.
        assertEquals(5000f - (Lavagna.LARGHEZZA_MINIMA - 100f) / 2f, p[0], 0.01f)
        assertEquals(6000f - (Lavagna.ALTEZZA_MINIMA - 100f) / 2f, p[1], 0.01f)
        assertTrue(p[0] <= 5000f && p[2] >= 5100f && p[1] <= 6000f && p[3] >= 6100f)
    }

    @Test
    fun unContenutoLargoSiDivideInPiuPagineSenzaPerderne() {
        val riquadro = floatArrayOf(0f, 0f, 2500f, 100f)
        val pagine = Lavagna.pagineA4(emptyList(), listOf(riquadro))
        assertEquals(3, pagine.size) // tre colonne, una riga
        for (p in pagine) {
            assertEquals(Lavagna.LARGHEZZA_MINIMA, p[2] - p[0], 0.01f)
            assertEquals(Lavagna.ALTEZZA_MINIMA, p[3] - p[1], 0.01f)
        }
        // Le pagine si affiancano da sinistra a destra e il contenuto e' dentro la loro unione.
        assertEquals(0f, pagine[0][0], 0.01f)
        assertEquals(1000f, pagine[1][0], 0.01f)
        assertEquals(2000f, pagine[2][0], 0.01f)
        assertEquals(3000f, pagine[2][2], 0.01f)
        assertTrue(pagine[0][1] <= 0f && pagine[0][3] >= 100f)
    }

    @Test
    fun unContenutoGrandeSiDivideInGriglia() {
        val riquadro = floatArrayOf(-100f, -100f, 2900f, 2900f)
        val pagine = Lavagna.pagineA4(emptyList(), listOf(riquadro))
        assertEquals(9, pagine.size) // 3 colonne x 3 righe
        assertEquals(-100f, pagine.first()[0], 0.01f)
        assertEquals(-100f, pagine.first()[1], 0.01f)
        assertEquals(2900f, pagine.last()[2], 0.01f)
        assertTrue(pagine.last()[3] >= 2900f)
    }

    @Test
    fun dueRiquadriSiIntersecanoSoloSeSiToccano() {
        val a = floatArrayOf(0f, 0f, 100f, 100f)
        assertTrue(Lavagna.interseca(a, floatArrayOf(50f, 50f, 150f, 150f)))
        assertTrue(Lavagna.interseca(a, floatArrayOf(100f, 0f, 200f, 100f)))
        assertFalse(Lavagna.interseca(a, floatArrayOf(101f, 0f, 200f, 100f)))
        assertFalse(Lavagna.interseca(a, floatArrayOf(0f, 101f, 100f, 200f)))
    }

    @Test
    fun laLavagnaAccettaSoloGliSfondiSemplici() {
        assertEquals(4, Lavagna.SFONDI.size)
        assertEquals(Sfondo.PUNTINI, Lavagna.sfondoValido(Sfondo.PUNTINI))
        assertEquals(Sfondo.RIGHE, Lavagna.sfondoValido(Sfondo.RIGHE))
        assertEquals(Sfondo.QUADRETTI, Lavagna.sfondoValido(Sfondo.QUADRETTI))
        assertEquals(Sfondo.BIANCO, Lavagna.sfondoValido(Sfondo.BIANCO))
        // I modelli di pagina non valgono sulla lavagna: si torna ai puntini.
        assertEquals(Sfondo.PUNTINI, Lavagna.sfondoValido(Sfondo.CORNELL))
        assertEquals(Sfondo.PUNTINI, Lavagna.sfondoValido(Sfondo.AGENDA))
        assertEquals(Sfondo.PUNTINI, Lavagna.sfondoValido(Sfondo.PLANNER))
    }

    @Test
    fun laMiniMappaTieneLeProporzioniECentraNelRiquadro() {
        val m = Lavagna.miniMappa(0f, 0f, 1000f, 1414f, 100f, 100f, 5f)
        val scala = m[0]; val offX = m[1]; val offY = m[2]
        assertEquals(90f / 1414f, scala, 0.0001f)
        assertEquals((100f - 1000f * scala) / 2f, offX, 0.001f)
        assertEquals(5f, offY, 0.001f)
        // Gli angoli del contenuto finiscono dentro il riquadro.
        assertTrue(offX >= 5f - 0.001f && offY >= 5f - 0.001f)
        assertTrue(offX + 1000f * scala <= 95f + 0.001f && offY + 1414f * scala <= 95f + 0.001f)
        // Il centro del riquadro e' il centro del contenuto.
        val centro = Lavagna.puntoMiniMappa(50f, 50f, 0f, 0f, 1000f, 1414f, 100f, 100f, 5f)
        assertEquals(500f, centro[0], 0.5f)
        assertEquals(707f, centro[1], 0.5f)
        // L'angolo in alto a sinistra del disegno e' l'angolo in alto a sinistra del contenuto.
        val angolo = Lavagna.puntoMiniMappa(offX, offY, 0f, 0f, 1000f, 1414f, 100f, 100f, 5f)
        assertEquals(0f, angolo[0], 0.01f)
        assertEquals(0f, angolo[1], 0.01f)
    }

    @Test
    fun senzaContenutoIlNuovoParteDalMargine() {
        val pos = Lavagna.posizionaNuovoContenuto(emptyList(), 860f, 600f)
        assertEquals(80f, pos[0], 0.01f)
        assertEquals(80f, pos[1], 0.01f)
    }

    @Test
    fun ilNuovoContenutoNonCopreQuelloEsistenteERestaVicino() {
        val existente = floatArrayOf(0f, 0f, 1000f, 1414f)
        val pos = Lavagna.posizionaNuovoContenuto(listOf(existente), 860f, 600f)
        val nuovo = floatArrayOf(pos[0], pos[1], pos[0] + 860f, pos[1] + 600f)
        assertFalse(Lavagna.interseca(existente, nuovo))
        // Sta subito accanto: la distanza dal bordo e' lo spazio richiesto, non chilometri.
        val dx = maxOf(0f, nuovo[0] - existente[2], existente[0] - nuovo[2])
        val dy = maxOf(0f, nuovo[1] - existente[3], existente[1] - nuovo[3])
        assertEquals(140f, maxOf(dx, dy), 0.01f)
    }

    @Test
    fun ilNuovoContenutoSceglieIlLatoCheAllargaMeno() {
        // Contenuto molto largo e basso: a destra si aggiunge poco in altezza; in basso allargherebbe troppo.
        val orizzontale = floatArrayOf(0f, 0f, 6000f, 300f)
        val pos = Lavagna.posizionaNuovoContenuto(listOf(orizzontale), 860f, 600f)
        assertEquals(6140f, pos[0], 0.01f)
        assertEquals(0f, pos[1], 0.01f)
        // Contenuto quasi quadrato e alto: in basso l'area cresce meno che a destra.
        val quadrato = floatArrayOf(0f, 0f, 1000f, 1414f)
        val sotto = Lavagna.posizionaNuovoContenuto(listOf(quadrato), 860f, 600f)
        assertEquals(0f, sotto[0], 0.01f)
        assertEquals(1554f, sotto[1], 0.01f)
    }

    @Test
    fun ilNuovoContenutoFunzionaConCoordinateNegative() {
        val esistenti = listOf(
            floatArrayOf(-2500f, -1800f, -1500f, -900f),
            floatArrayOf(-1400f, -1200f, -600f, -700f),
        )
        val pos = Lavagna.posizionaNuovoContenuto(esistenti, 860f, 600f)
        val nuovo = floatArrayOf(pos[0], pos[1], pos[0] + 860f, pos[1] + 600f)
        for (r in esistenti) assertFalse(Lavagna.interseca(r, nuovo))
        // Vicino all'area occupata, non a coordinate enormi.
        assertTrue(pos[0] > -3500f && pos[0] < 500f)
        assertTrue(pos[1] > -2500f && pos[1] < 500f)
        val u = Lavagna.areaOccupata(esistenti)!!
        val dx = maxOf(0f, nuovo[0] - u[2], u[0] - nuovo[2])
        val dy = maxOf(0f, nuovo[1] - u[3], u[1] - nuovo[3])
        assertEquals(140f, maxOf(dx, dy), 0.01f)
    }

    @Test
    fun laScalaDellaLezioneSegueIlTestoEsistente() {
        // Senza testo esistente resta la scala naturale.
        assertEquals(1f, Lavagna.scalaPerTestiEsistenti(emptyList(), 31f), 0.0001f)
        // Testo normale 14 pt in unita' di tela: la lezione si adatta per avere la stessa misura.
        val unita = 14f * (1000f / 595.28f)
        assertEquals(unita / 31f, Lavagna.scalaPerTestiEsistenti(listOf(unita), 31f), 0.001f)
        // Un titolo isolato non conta: si usa la mediana e la scala resta nei limiti.
        assertEquals(0.7f, Lavagna.scalaPerTestiEsistenti(listOf(5f), 31f), 0.001f)
        assertEquals(2f, Lavagna.scalaPerTestiEsistenti(listOf(500f), 31f), 0.001f)
        assertEquals(30f / 31f, Lavagna.scalaPerTestiEsistenti(listOf(20f, 30f, 31f), 31f), 0.001f)
    }

    @Test
    fun lAreaOccupataComprendeTuttiIRiquadri() {
        assertTrue(Lavagna.areaOccupata(emptyList()) == null)
        val a = Lavagna.areaOccupata(listOf(floatArrayOf(-10f, -20f, 5f, 6f), floatArrayOf(100f, -5f, 120f, 40f)))!!
        assertEquals(-10f, a[0], 0.001f)
        assertEquals(-20f, a[1], 0.001f)
        assertEquals(120f, a[2], 0.001f)
        assertEquals(40f, a[3], 0.001f)
    }

    @Test
    fun laScatolaDiUnTrattoComprendeLoSpessore() {
        val t = Tratto(1L, Penna.PENNA, 0, 4f, floatArrayOf(100f, 200f, 0.5f, 0f, 0f, 0f, 300f, 400f, 0.5f, 0f, 0f, 0f))
        val s = Lavagna.scatola(t)
        assertEquals(100f - 4f * 1.6f, s[0], 0.001f)
        assertEquals(200f - 4f * 1.6f, s[1], 0.001f)
        assertEquals(300f + 4f * 1.6f, s[2], 0.001f)
        assertEquals(400f + 4f * 1.6f, s[3], 0.001f)
    }
}
