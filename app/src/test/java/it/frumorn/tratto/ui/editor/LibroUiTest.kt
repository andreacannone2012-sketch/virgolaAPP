package it.frumorn.tratto.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    @Test fun erroreVisibileSoloSeLaPaginaFallitaEUnaDiQuelleVisibili() {
        val pdfDellePagine = listOf(0, 1, 2, 3)
        assertTrue(pdfFallitoVisibile(listOf(1), pdfDellePagine, setOf(1)))
        assertTrue(pdfFallitoVisibile(listOf(1, 2), pdfDellePagine, setOf(2)))
        assertFalse(pdfFallitoVisibile(listOf(1, 2), pdfDellePagine, setOf(0)))
        assertFalse(pdfFallitoVisibile(listOf(0), pdfDellePagine, emptySet()))
    }

    @Test fun paginaSenzaPdfNonSegnalaErrori() {
        assertFalse(pdfFallitoVisibile(listOf(0), listOf(-1), setOf(-1)))
    }
}
