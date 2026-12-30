package it.frumorn.tratto.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PannelloAncoratoTest {
    @Test
    fun apreSottoQuandoC_eSpazio() {
        val posizione = posizionePannelloAncorato(
            ancora = IntRect(400, 60, 440, 100),
            dimensioniPannello = IntSize(240, 180),
            dimensioniFinestra = IntSize(1200, 800),
            margine = 24,
            distanza = 12,
        )

        assertEquals(IntOffset(300, 112), posizione)
    }

    @Test
    fun apreSopraQuandoL_ancoraE_vicinaAlBordoInferiore() {
        val posizione = posizionePannelloAncorato(
            ancora = IntRect(500, 700, 540, 740),
            dimensioniPannello = IntSize(300, 220),
            dimensioniFinestra = IntSize(1200, 800),
            margine = 24,
            distanza = 12,
        )

        assertEquals(IntOffset(370, 468), posizione)
    }

    @Test
    fun mantieneIlPannelloDentroIlBordoOrizzontale() {
        val posizione = posizionePannelloAncorato(
            ancora = IntRect(1120, 300, 1180, 340),
            dimensioniPannello = IntSize(360, 200),
            dimensioniFinestra = IntSize(1200, 800),
            margine = 24,
            distanza = 12,
        )

        assertEquals(816, posizione.x)
        assertEquals(352, posizione.y)
    }

    @Test
    fun aProgressoCompletoNonC_eTrasformazione() {
        val t = trasformazioneEspansione(
            ancora = Rect(400f, 60f, 440f, 100f),
            posizione = IntOffset(300, 112),
            dimensioni = IntSize(240, 180),
            progresso = 1f,
        )

        assertEquals(0f, t.translationX, 0.001f)
        assertEquals(0f, t.translationY, 0.001f)
        assertEquals(1f, t.scalaX, 0.001f)
        assertEquals(1f, t.scalaY, 0.001f)
        assertEquals(1f, t.alpha, 0.001f)
    }

    @Test
    fun aProgressoZeroIlPannelloCoincideConL_ancora() {
        val ancora = Rect(400f, 60f, 440f, 100f)
        val posizione = IntOffset(300, 112)
        val dimensioni = IntSize(240, 180)
        val t = trasformazioneEspansione(ancora, posizione, dimensioni, 0f)

        val centroX = posizione.x + dimensioni.width / 2f + t.translationX
        val centroY = posizione.y + dimensioni.height / 2f + t.translationY
        assertEquals(ancora.center.x, centroX, 0.001f)
        assertEquals(ancora.center.y, centroY, 0.001f)
        assertEquals(ancora.width, dimensioni.width * t.scalaX, 0.001f)
        assertEquals(ancora.height, dimensioni.height * t.scalaY, 0.001f)
    }

    @Test
    fun duranteL_espansioneRestaDentroLoSchermo() {
        val schermo = IntSize(1200, 800)
        // Controllo vicino al bordo inferiore destro: il pannello si apre sopra e a sinistra.
        val ancora = Rect(1120f, 700f, 1180f, 760f)
        val dimensioni = IntSize(360, 220)
        val posizione = posizionePannelloAncorato(
            ancora = IntRect(1120, 700, 1180, 760),
            dimensioniPannello = dimensioni,
            dimensioniFinestra = schermo,
            margine = 24,
            distanza = 12,
        )
        for (i in 0..10) {
            val t = trasformazioneEspansione(ancora, posizione, dimensioni, i / 10f)
            val centroX = posizione.x + dimensioni.width / 2f + t.translationX
            val centroY = posizione.y + dimensioni.height / 2f + t.translationY
            val larghezza = dimensioni.width * t.scalaX
            val altezza = dimensioni.height * t.scalaY
            val sinistra = centroX - larghezza / 2f
            val destra = centroX + larghezza / 2f
            val alto = centroY - altezza / 2f
            val basso = centroY + altezza / 2f
            assertTrue("sinistra=$sinistra a $i", sinistra >= 0f)
            assertTrue("destra=$destra a $i", destra <= schermo.width.toFloat())
            assertTrue("alto=$alto a $i", alto >= 0f)
            assertTrue("basso=$basso a $i", basso <= schermo.height.toFloat())
        }
    }
}
