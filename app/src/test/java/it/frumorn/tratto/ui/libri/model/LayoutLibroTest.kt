package it.frumorn.tratto.ui.libri.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutLibroTest {
    @Test fun automaticoUsaLaLarghezzaResidua() {
        assertEquals(
            ModalitaPagineLibro.SINGOLA,
            LayoutLibro.risolvi(PreferenzaLayoutLibro.AUTOMATICO, larghezzaDisponibileDp = 659f),
        )
        assertEquals(
            ModalitaPagineLibro.DOPPIA,
            LayoutLibro.risolvi(PreferenzaLayoutLibro.AUTOMATICO, larghezzaDisponibileDp = 660f),
        )
    }

    @Test fun pannelloAppuntiRispettaLaLarghezzaDelLibro() {
        assertEquals(
            336f,
            LayoutLibro.larghezzaPannelloAppunti(800f, 440f),
            0.01f,
        )
        assertEquals(
            228f,
            LayoutLibro.larghezzaPannelloAppunti(600f, 440f),
            0.01f,
        )
        assertEquals(
            440f,
            LayoutLibro.larghezzaPannelloAppunti(1200f, 440f),
            0.01f,
        )
    }

    @Test fun pannelloAppuntiNonSuperaIlLimiteDisponibile() {
        assertEquals(0f, LayoutLibro.larghezzaPannelloAppunti(300f, 440f), 0.01f)
        assertEquals(294f, LayoutLibro.massimaLarghezzaPannelloAppunti(700f), 0.01f)
    }

    @Test fun preferenzaManualePrevaleSullaLarghezza() {
        assertEquals(
            ModalitaPagineLibro.DOPPIA,
            LayoutLibro.risolvi(PreferenzaLayoutLibro.DOPPIA_PAGINA, 300f),
        )
        assertEquals(
            ModalitaPagineLibro.SINGOLA,
            LayoutLibro.risolvi(PreferenzaLayoutLibro.PAGINA_SINGOLA, 1200f),
        )
    }

    @Test fun copertinaSempreSingola() {
        val spread = LayoutLibro.spread(0, 100, ModalitaPagineLibro.DOPPIA)
        assertEquals(listOf(0), spread.pagine)
        assertTrue(spread.copertina)
    }

    @Test fun pagineSuccessiveSiAccoppiano() {
        assertEquals(listOf(1, 2), LayoutLibro.spread(1, 10, ModalitaPagineLibro.DOPPIA).pagine)
        assertEquals(listOf(1, 2), LayoutLibro.spread(2, 10, ModalitaPagineLibro.DOPPIA).pagine)
        assertEquals(listOf(3, 4), LayoutLibro.spread(3, 10, ModalitaPagineLibro.DOPPIA).pagine)
        assertEquals(listOf(3, 4), LayoutLibro.spread(4, 10, ModalitaPagineLibro.DOPPIA).pagine)
    }

    @Test fun ultimaPaginaDispariNonCreaUnaPaginaFantasma() {
        assertEquals(listOf(5), LayoutLibro.spread(5, 6, ModalitaPagineLibro.DOPPIA).pagine)
    }

    @Test fun navigazioneAvanzaPerSpread() {
        assertEquals(1, LayoutLibro.paginaSuccessiva(0, 10, ModalitaPagineLibro.DOPPIA))
        assertEquals(3, LayoutLibro.paginaSuccessiva(1, 10, ModalitaPagineLibro.DOPPIA))
        assertEquals(0, LayoutLibro.paginaPrecedente(1, 10, ModalitaPagineLibro.DOPPIA))
        assertEquals(1, LayoutLibro.paginaPrecedente(3, 10, ModalitaPagineLibro.DOPPIA))
    }

    @Test fun documentoVuotoNonProduceIndici() {
        assertTrue(LayoutLibro.spread(0, 0, ModalitaPagineLibro.DOPPIA).pagine.isEmpty())
        assertEquals(0, LayoutLibro.paginaSuccessiva(0, 0, ModalitaPagineLibro.DOPPIA))
    }
}
