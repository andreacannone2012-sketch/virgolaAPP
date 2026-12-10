package it.frumorn.tratto.ui.libri.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IconeLibroTest {
    @Test fun ogniAzioneHaUnaRisorsaIconaUnica() {
        val risorse = IconaAzioneLibro.entries.map { it.risorsa }
        assertEquals("Due azioni diverse stanno riutilizzando la stessa icona", risorse.size, risorse.toSet().size)
    }

    @Test fun ogniAzioneHaUnaDescrizioneAccessibile() {
        IconaAzioneLibro.entries.forEach { azione ->
            assertTrue(azione.descrizione.isNotBlank())
        }
    }
}
