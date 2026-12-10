package it.frumorn.tratto.ui.libri.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatoLetturaLibroTest {
    @Test fun conservaStatoInCoordinateIndipendentiDalloSchermo() {
        val stato = StatoLetturaLibro(
            pagina = 17,
            zoomRelativo = 2.4f,
            centroX = 0.3f,
            centroY = 0.7f,
            pannelloAppuntiAperto = true,
            larghezzaPannelloDp = 390f,
            paginaAppuntiSelezionata = 17,
        ).normalizzato(numeroPagine = 30, numeroPagineAppunti = 30)

        assertEquals(17, stato.pagina)
        assertEquals(2.4f, stato.zoomRelativo, 0.001f)
        assertEquals(0.3f, stato.centroX, 0.001f)
        assertEquals(0.7f, stato.centroY, 0.001f)
        assertEquals(true, stato.pannelloAppuntiAperto)
        assertEquals(390f, stato.larghezzaPannelloDp, 0.001f)
        assertEquals(17, stato.paginaAppuntiSelezionata)
    }

    @Test fun limitaLoStatoAiDatiCheEsistono() {
        val stato = StatoLetturaLibro(
            pagina = 90,
            zoomRelativo = 20f,
            centroX = -2f,
            centroY = 3f,
            larghezzaPannelloDp = 900f,
            paginaAppuntiSelezionata = 50,
        ).normalizzato(numeroPagine = 8, numeroPagineAppunti = 3)

        assertEquals(7, stato.pagina)
        assertEquals(6f, stato.zoomRelativo, 0.001f)
        assertEquals(0f, stato.centroX, 0.001f)
        assertEquals(1f, stato.centroY, 0.001f)
        assertEquals(560f, stato.larghezzaPannelloDp, 0.001f)
        assertEquals(2, stato.paginaAppuntiSelezionata)
    }

    @Test fun nonMantieneLaPaginaAppuntiSeIlDocumentoNonEsiste() {
        val stato = StatoLetturaLibro(paginaAppuntiSelezionata = 3)
            .normalizzato(numeroPagine = 1, numeroPagineAppunti = 0)
        assertNull(stato.paginaAppuntiSelezionata)
    }
}
