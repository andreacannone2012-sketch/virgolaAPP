package it.frumorn.tratto.ui.libri.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SegnalibriPdfTest {
    private class DepositoInMemoria : DepositoSegnalibriPdf {
        private val pagine = HashMap<String, Set<Int>>()

    private fun p(doc: String) = pagine[doc] ?: emptySet()
        private val etichette = HashMap<String, Map<Int, String>>()
        private val destinazioni = HashMap<String, Map<Int, Int>>()

        override fun pagineSegnate(documento: String) = pagine[documento] ?: emptySet()
        override fun salvaPagineSegnate(documento: String, pagine: Set<Int>) { this.pagine[documento] = pagine }
        override fun etichette(documento: String) = etichette[documento] ?: emptyMap()
        override fun salvaEtichetta(documento: String, indice: Int, nome: String) {
            val m = (etichette[documento] ?: emptyMap()).toMutableMap()
            if (nome.isBlank()) m.remove(indice) else m[indice] = nome
            etichette[documento] = m
        }
        override fun destinazioni(documento: String) = destinazioni[documento] ?: emptyMap()
        override fun salvaDestinazione(documento: String, indice: Int, pdfPagina: Int) {
            destinazioni[documento] = (destinazioni[documento] ?: emptyMap()) + (indice to pdfPagina)
        }
        override fun rimuoviDestinazione(documento: String, indice: Int) {
            destinazioni[documento] = (destinazioni[documento] ?: emptyMap()) - indice
        }
    }

    private fun stato(deposito: DepositoSegnalibriPdf, documento: String = "libro-A") =
        StatoSegnalibriPdf(documento, deposito)

    @Test fun strumentoSelezionabileEDeselezionabile() {
        // Lo strumento e' uno stato degli strumenti come gli altri: si attiva e si disattiva.
        val strumenti = it.frumorn.tratto.editor.StatoStrumenti()
        assertEquals(it.frumorn.tratto.editor.Strumento.PENNA, strumenti.strumento)
        val conSegnalibro = strumenti.copy(strumento = it.frumorn.tratto.editor.Strumento.SEGNALIBRO)
        assertEquals(it.frumorn.tratto.editor.Strumento.SEGNALIBRO, conSegnalibro.strumento)
        val spento = conSegnalibro.copy(strumento = it.frumorn.tratto.editor.Strumento.PENNA)
        assertEquals(it.frumorn.tratto.editor.Strumento.PENNA, spento.strumento)
    }

    @Test fun creazioneConNomeInserito() {
        val deposito = DepositoInMemoria()
        val s = stato(deposito)
        assertTrue(s.crea(indice = 3, pdfPagina = 7, nome = "Capitolo 1", numeroPagine = 20))
        assertEquals(setOf(3), s.pagine)
        assertEquals("Capitolo 1", s.etichetta(3))
        assertEquals(7, s.destinazione(3))
        val elenco = s.elenco()
        assertEquals(1, elenco.size)
        assertEquals(SegnalibroPdf("libro-A", 3, 7, "Capitolo 1"), elenco[0])
    }

    @Test fun nomeVuotoUsaIlNomeDiSerieComeLaLavagna() {
        val deposito = DepositoInMemoria()
        val s = stato(deposito)
        assertTrue(s.crea(0, 0, "", 10))
        assertTrue(s.crea(4, 4, "   ", 10))
        assertEquals("Segnalibro 1", s.etichetta(0))
        assertEquals("Segnalibro 2", s.etichetta(4))
    }

    @Test fun paginaFuoriIntervalloNonCreaSegnalibro() {
        val deposito = DepositoInMemoria()
        val s = stato(deposito)
        assertFalse(s.crea(-1, 0, "x", 5))
        assertFalse(s.crea(5, 5, "x", 5))
        assertTrue(s.pagine.isEmpty())
    }

    @Test fun rinominaModificaIlNome() {
        val deposito = DepositoInMemoria()
        val s = stato(deposito)
        s.crea(2, 2, "Vecchio", 10)
        assertTrue(s.rinomina(2, "Nuovo nome"))
        assertEquals("Nuovo nome", s.etichetta(2))
        // Un nome vuoto non cancella il segnalibro.
        assertFalse(s.rinomina(2, "  "))
        assertEquals("Nuovo nome", s.etichetta(2))
        assertFalse(s.rinomina(8, "inesistente"))
    }

    @Test fun eliminazioneTogliePaginaNomeEDestinazione() {
        val deposito = DepositoInMemoria()
        val s = stato(deposito)
        s.crea(2, 5, "Da togliere", 10)
        s.elimina(2)
        assertTrue(s.pagine.isEmpty())
        assertNull(s.etichetta(2))
        assertNull(s.destinazione(2))
        assertTrue(s.elenco().isEmpty())
    }

    @Test fun riaperturaDelDocumentoConservaISegnalibri() {
        val deposito = DepositoInMemoria()
        val primo = stato(deposito)
        primo.crea(3, 9, "Segno", 12)
        // Un nuovo lettore sullo stesso libro rilegge lo stesso deposito.
        val riaperto = stato(deposito)
        assertEquals(setOf(3), riaperto.pagine)
        assertEquals("Segno", riaperto.etichetta(3))
        assertEquals(9, riaperto.destinazione(3))
    }

    @Test fun documentiDiversiNonSiMescolano() {
        val deposito = DepositoInMemoria()
        val a = stato(deposito, "libro-A")
        val b = stato(deposito, "libro-B")
        a.crea(1, 1, "Solo A", 10)
        b.crea(2, 2, "Solo B", 10)
        assertEquals(setOf(1), a.pagine)
        assertEquals(setOf(2), b.pagine)
        assertEquals(setOf(1), stato(deposito, "libro-A").pagine)
        assertEquals("Solo B", stato(deposito, "libro-B").etichetta(2))
    }

    @Test fun navigazioneSegueLaDestinazioneEffettivaAncheSeLePagineCambianoOrdine() {
        val s = stato(DepositoInMemoria())
        s.crea(indice = 2, pdfPagina = 7, nome = "Destinazione", numeroPagine = 10)
        val segnalibro = s.elenco().single()
        // Le pagine del documento vengono riordinate: la pagina PDF 7 ora e' all'indice 0.
        assertEquals(0, StatoSegnalibriPdf.indicePerDestinazione(segnalibro, listOf(7, 1, 2)))
        // Se la destinazione non c'e' piu', si resta sull'indice salvato.
        assertEquals(2, StatoSegnalibriPdf.indicePerDestinazione(segnalibro, listOf(0, 1, 2)))
    }

    @Test fun toccoInPaginaSingolaEDoppiaIndividuaLaPaginaGiusta() {
        assertEquals(4, LayoutLibro.paginaDalTocco(false, sinistra = 0, pannelloDestro = false, paginaCorrente = 4, numeroPagine = 10))
        assertEquals(3, LayoutLibro.paginaDalTocco(true, sinistra = 3, pannelloDestro = false, paginaCorrente = 4, numeroPagine = 10))
        assertEquals(4, LayoutLibro.paginaDalTocco(true, sinistra = 3, pannelloDestro = true, paginaCorrente = 3, numeroPagine = 10))
        // Copertina da sola: il pannello vuoto a destra non produce una pagina.
        assertEquals(0, LayoutLibro.paginaDalTocco(true, sinistra = -1, pannelloDestro = false, paginaCorrente = 0, numeroPagine = 10))
        assertNull(LayoutLibro.paginaDalTocco(true, sinistra = -1, pannelloDestro = true, paginaCorrente = 0, numeroPagine = 10))
        // Ultima pagina dispari: il pannello destro non esiste.
        assertNull(LayoutLibro.paginaDalTocco(true, sinistra = 5, pannelloDestro = true, paginaCorrente = 5, numeroPagine = 6))
    }

    @Test fun segnaETogliPaginaVisibileRegistraDestinazione() {
        val deposito = DepositoInMemoria()
        val s = stato(deposito)
        s.alterna(listOf(3, 4), numeroPagine = 10, pdfPagina = 3)
        assertEquals(setOf(3), s.pagine)
        assertEquals(3, s.destinazione(3))
        // Togliendo, spariscono pagina, nome e destinazione.
        s.alterna(listOf(3, 4), numeroPagine = 10, pdfPagina = 3)
        assertTrue(s.pagine.isEmpty())
        assertNull(s.destinazione(3))
    }
}
