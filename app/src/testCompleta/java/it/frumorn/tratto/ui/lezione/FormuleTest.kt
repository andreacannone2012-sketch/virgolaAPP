package it.frumorn.tratto.ui.lezione

import org.junit.Assert.assertEquals
import org.junit.Test

class FormuleTest {
    @Test fun esponenteNegativoEPer() {
        assertEquals(
            listOf(Pezzo("6.63 × 10"), Pezzo("−34", apice = true), Pezzo(" J s")),
            pezziFormula("6.63 * 10^-34 J s"),
        )
    }

    @Test fun ilMenoDopoLesponenteRestaNellaRiga() {
        assertEquals(listOf(Pezzo("x"), Pezzo("2", apice = true), Pezzo("-1")), pezziFormula("x^2-1"))
    }

    @Test fun graffeEAsteriscoNonNumerico() {
        assertEquals(listOf(Pezzo("a*b e"), Pezzo("n+1", apice = true)), pezziFormula("a*b e^{n+1}"))
    }
}
