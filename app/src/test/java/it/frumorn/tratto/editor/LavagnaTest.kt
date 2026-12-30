package it.frumorn.tratto.editor

import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Tratto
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
    fun laScatolaDiUnTrattoComprendeLoSpessore() {
        val t = Tratto(1L, Penna.PENNA, 0, 4f, floatArrayOf(100f, 200f, 0.5f, 0f, 0f, 0f, 300f, 400f, 0.5f, 0f, 0f, 0f))
        val s = Lavagna.scatola(t)
        assertEquals(100f - 4f * 1.6f, s[0], 0.001f)
        assertEquals(200f - 4f * 1.6f, s[1], 0.001f)
        assertEquals(300f + 4f * 1.6f, s[2], 0.001f)
        assertEquals(400f + 4f * 1.6f, s[3], 0.001f)
    }
}
