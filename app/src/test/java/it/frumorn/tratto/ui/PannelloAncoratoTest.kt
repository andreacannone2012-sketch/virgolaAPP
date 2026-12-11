package it.frumorn.tratto.ui

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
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
}
