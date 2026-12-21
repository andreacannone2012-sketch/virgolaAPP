package it.frumorn.tratto.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CronologiaLibroTest {
    @Test fun fuoriDalLibroNessunaEtichetta() {
        assertNull(etichettaCronologia(libro = false, appuntiPresenti = true, ultimoSuAppunti = true))
    }

    @Test fun senzaAppuntiNessunaEtichetta() {
        assertNull(etichettaCronologia(libro = true, appuntiPresenti = false, ultimoSuAppunti = false))
    }

    @Test fun conAppuntiMostraIlBersaglio() {
        assertEquals("Appunti", etichettaCronologia(libro = true, appuntiPresenti = true, ultimoSuAppunti = true))
        assertEquals("Pagina", etichettaCronologia(libro = true, appuntiPresenti = true, ultimoSuAppunti = false))
    }
}
