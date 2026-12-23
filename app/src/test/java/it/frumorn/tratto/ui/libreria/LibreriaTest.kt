package it.frumorn.tratto.ui.libreria

import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.data.Sfondo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibreriaTest {
    private fun nota(id: String, libroId: String? = null, copertina: Boolean = false) = NotaInfo(
        id = id, titolo = "Nota", cartellaId = null, creata = 1L, modificata = 2L,
        preferita = false, pagine = 1, sfondo = Sfondo.BIANCO, conPdf = false,
        copertina = copertina, libroId = libroId,
    )

    @Test
    fun leNoteCollegateAgliAppuntiNonCompaionoInLibreria() {
        assertTrue(notaInLibreria(nota("n")))
        assertFalse(notaInLibreria(nota("appunti", libroId = "libro")))
        assertFalse(notaInLibreria(nota("cover", copertina = true)))
    }

    @Test
    fun laChiaveAnteprimaDipendeSoloDallaNota() {
        val a = nota("a")
        val b = nota("b")
        val prima = chiaveAnteprima(a, revisione = 0)
        assertEquals(prima, chiaveAnteprima(a, revisione = 0))
        assertNotEquals(prima, chiaveAnteprima(b, revisione = 0))
        assertNotEquals(prima, chiaveAnteprima(a, revisione = 1))
        assertNotEquals(prima, chiaveAnteprima(a.copy(modificata = 3L), revisione = 0))
    }
}
