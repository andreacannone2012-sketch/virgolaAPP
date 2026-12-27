package it.frumorn.tratto.ui.personaggi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PosaTest {
    @Test fun mescolaRispettaGliEstremi() {
        val a = posaDi(Chi.PUNTO, Espressione.RIPOSO)
        val b = posaDi(Chi.PUNTO, Espressione.DUBBIO)
        assertEquals(a, mescola(a, b, 0f))
        val arrivo = mescola(a, b, 1f)
        assertEquals(b.inclina, arrivo.inclina, 1e-4f)
        assertEquals(b.ciuffo, arrivo.ciuffo, 1e-4f)
        assertEquals(b.curva, arrivo.curva, 1e-4f)
    }

    @Test fun iGestiPartonoEFinisconoSullaPosa() {
        val posa = posaDi(Chi.ORECCHIA, Espressione.RIPOSO)
        for (g in Gesto.entries) {
            assertEquals(posa, conGesto(posa, g, 0f))
            assertEquals(posa, conGesto(posa, g, 1f))
            // Vicino ai bordi non deve esserci uno scatto.
            for (p in floatArrayOf(0.001f, 0.999f)) {
                val q = conGesto(posa, g, p)
                assertEquals(g.name, posa.salto, q.salto, 0.01f)
                assertEquals(g.name, posa.occhioSx, q.occhioSx, 0.05f)
                assertEquals(g.name, posa.orecchio, q.orecchio, 0.05f)
                assertEquals(g.name, posa.sguardoX, q.sguardoX, 0.05f)
            }
        }
    }

    @Test fun ilBattitoChiudeGliOcchiAMetaStrada() {
        val q = conGesto(Posa(), Gesto.BATTITO, 0.5f)
        assertEquals(0f, q.occhioSx, 1e-4f)
        assertEquals(0f, q.occhioDx, 1e-4f)
    }

    @Test fun gliOcchiNonVaganoMentreGuardanoQualcosa() {
        val vietati = setOf(Gesto.OCCHIATA_SX, Gesto.OCCHIATA_DX, Gesto.SALTELLO)
        for (e in Espressione.entries.filter { it != Espressione.RIPOSO }) {
            for (i in 0 until 100) assertTrue(e.name, prossimoGesto(e, i / 100f) !in vietati)
        }
        assertNull(prossimoGesto(Espressione.FELICE, 0.9f))
    }

    @Test fun laVoceRestaNeiLimitiESenzaCuciture() {
        for (i in 0..1000) assertTrue(sillabe(i / 1000f) in 0.04f..0.9f)
        assertEquals(sillabe(0f), sillabe(1f), 1e-3f)
    }
}
