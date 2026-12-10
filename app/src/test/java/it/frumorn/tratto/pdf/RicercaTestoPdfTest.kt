package it.frumorn.tratto.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RicercaTestoPdfTest {
    @Test fun cercaSenzaDistinguereMaiuscole() {
        val risultato = RicercaTestoPdf.analizzaTesto(4, "La Forza è con te. La forza resta.", "FORZA")
        assertEquals(4, risultato?.pagina)
        assertEquals(2, risultato?.occorrenze)
        assertEquals("La Forza è con te. La forza resta.", risultato?.estratto)
    }

    @Test fun normalizzaGliSpaziPrimaDiCercare() {
        val risultato = RicercaTestoPdf.analizzaTesto(2, "Il moto\n\nrettilineo uniforme", "moto rettilineo")
        assertEquals(1, risultato?.occorrenze)
        assertEquals("Il moto rettilineo uniforme", risultato?.estratto)
    }

    @Test fun nonRestituiscePagineSenzaCorrispondenze() {
        assertNull(RicercaTestoPdf.analizzaTesto(0, "Testo della pagina", "vettore"))
    }
}
