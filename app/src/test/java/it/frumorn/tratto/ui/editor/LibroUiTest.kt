package it.frumorn.tratto.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class LibroUiTest {
    @Test fun laCopertinaStaDaSola() = assertEquals(-1, sinistraDi(0, true))

    @Test fun poiLePagineSiAccoppiano() {
        assertEquals(1, sinistraDi(1, true))
        assertEquals(1, sinistraDi(2, true))
        assertEquals(3, sinistraDi(3, true))
        assertEquals(3, sinistraDi(4, true))
    }

    @Test fun inVerticaleUnaPaginaAllaVolta() = assertEquals(7, sinistraDi(7, false))
}
