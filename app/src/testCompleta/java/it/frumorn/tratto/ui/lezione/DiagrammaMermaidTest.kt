package it.frumorn.tratto.ui.lezione

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagrammaMermaidTest {
    @Test
    fun leggeNodiCollegamentiEtichetteEDecisioni() {
        val diagramma = ParserDiagrammaMermaid.parse(
            """
            flowchart TD
              A[Inizio] --> B{Condizione?}
              B -->|Sì| C[Continua]
              B -->|No| D(Fine)
            """.trimIndent(),
        )

        assertEquals("TD", diagramma.direzione)
        assertEquals(listOf("A", "B", "C", "D"), diagramma.nodi.map { it.id })
        assertEquals("Inizio", diagramma.nodi.first().etichetta)
        assertEquals(FormaNodo.DECISIONE, diagramma.nodi.first { it.id == "B" }.forma)
        assertEquals(FormaNodo.TONDO, diagramma.nodi.first { it.id == "D" }.forma)
        assertEquals(3, diagramma.collegamenti.size)
        assertEquals("Sì", diagramma.collegamenti.first { it.da == "B" && it.a == "C" }.etichetta)
    }

    @Test
    fun riconosceDirezioneOrizzontale() {
        val diagramma = ParserDiagrammaMermaid.parse("graph LR\nA[Uno] --> B[Due]")
        assertEquals("LR", diagramma.direzione)
        assertTrue(diagramma.collegamenti.any { it.da == "A" && it.a == "B" })
    }

    @Test
    fun diagrammaVuotoNonCreaNodi() {
        assertTrue(ParserDiagrammaMermaid.parse("flowchart TD").nodi.isEmpty())
    }
}
