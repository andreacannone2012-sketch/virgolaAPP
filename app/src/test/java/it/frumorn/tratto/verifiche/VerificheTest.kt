package it.frumorn.tratto.verifiche

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.Immagine
import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Tratto
import it.frumorn.tratto.ui.libreria.notaInLibreria
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.time.LocalDate

class VerificheTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var radice: File
    private lateinit var archivio: ArchivioVerifiche

    @Before
    fun prepara() {
        radice = File(tmp.root, "tratto/verifiche")
        archivio = ArchivioVerifiche(radice).also { it.carica() }
    }

    private fun pdf(testo: String = "contenuto") = ("%PDF-1.4\n$testo\n%%EOF").toByteArray()
    private fun png(extra: String = "") = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + extra.toByteArray()
    private fun jpeg(extra: String = "") = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + extra.toByteArray()
    private fun webp(extra: String = "") = "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + "WEBP".toByteArray() + extra.toByteArray()

    private fun importa(bytes: ByteArray, nome: String): Allegato =
        archivio.importa(nome, ByteArrayInputStream(bytes))

    private fun nuova(
        titolo: String = "Tema di storia",
        materia: String = "Storia",
        data: LocalDate = LocalDate.of(2026, 3, 12),
        descrizione: String = "Capitolo 3",
        documenti: Map<RuoloDocumento, Allegato> = emptyMap(),
        altri: List<Allegato> = emptyList(),
        durataMinuti: Int = 0,
    ): Verifica = archivio.salva(
        Verifica(id = "", titolo = titolo, materia = materia, data = data, descrizione = descrizione, documenti = documenti, altri = altri, durataMinuti = durataMinuti),
    )

    private fun nuovaConAllegati(allegati: List<Allegato>): Verifica =
        nuova(
            documenti = if (allegati.isEmpty()) emptyMap() else mapOf(RuoloDocumento.ORIGINALE to allegati.first()),
            altri = allegati.drop(1),
        )

    @Test
    fun creazioneConsultazioneModificaEliminazione() {
        val v = nuova()
        assertEquals("Tema di storia", v.titolo)
        assertEquals("Storia", v.materia)
        assertEquals(LocalDate.of(2026, 3, 12), v.data)
        assertEquals(1, archivio.verifiche.value.size)
        assertNotNull(archivio.perId(v.id))

        val modificata = archivio.salva(v.copy(titolo = "Tema di storia (rivisto)", descrizione = "Capitolo 4"))
        assertEquals(v.id, modificata.id)
        assertEquals(v.creata, modificata.creata)
        assertEquals("Tema di storia (rivisto)", archivio.perId(v.id)!!.titolo)
        assertEquals("Capitolo 4", archivio.perId(v.id)!!.descrizione)

        archivio.elimina(v.id)
        assertTrue(archivio.verifiche.value.isEmpty())
        assertNull(archivio.perId(v.id))
    }

    @Test
    fun iDatiSopravvivonoAlRiavvio() {
        val a = importa(pdf(), "tema.pdf")
        val v = nuovaConAllegati(listOf(a))

        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        val tornata = riavviato.perId(v.id)
        assertNotNull(tornata)
        assertEquals("Tema di storia", tornata!!.titolo)
        assertEquals(listOf("tema.pdf"), tornata.allegati.map { it.nome })
        assertTrue(riavviato.esiste(tornata.allegati.single()))
        assertTrue(pdf() contentEquals riavviato.file(tornata.allegati.single()).readBytes())
    }

    @Test
    fun ordinamentoPerDataPiuRecentePrima() {
        val vecchia = nuova(titolo = "Vecchia", data = LocalDate.of(2025, 1, 10))
        val futura = nuova(titolo = "Futura", data = LocalDate.of(2027, 6, 1))
        val media = nuova(titolo = "Media", data = LocalDate.of(2026, 2, 2))

        assertEquals(listOf(futura.id, media.id, vecchia.id), archivio.verifiche.value.map { it.id })
        // Dopo un riavvio l'ordine e' lo stesso.
        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        assertEquals(listOf(futura.id, media.id, vecchia.id), riavviato.verifiche.value.map { it.id })
    }

    @Test
    fun titoloEMateriaSonoObbligatori() {
        try {
            archivio.salva(Verifica("", " ", "Storia", LocalDate.now()))
            fail("serviva un errore")
        } catch (_: IllegalArgumentException) {
        }
        try {
            archivio.salva(Verifica("", "Titolo", " ", LocalDate.now()))
            fail("serviva un errore")
        } catch (_: IllegalArgumentException) {
        }
        assertTrue(archivio.verifiche.value.isEmpty())
    }

    // ------------------------------------------------------------ allegati

    @Test
    fun riconosceFormatiDalContenuto() {
        val pdfA = importa(pdf(), "tema.pdf")
        val pngA = importa(png("uno"), "foto.png")
        val jpgA = importa(jpeg("due"), "foto.jpg")
        val webpA = importa(webp("tre"), "foto.webp")
        assertEquals(TipoAllegato.PDF, pdfA.tipo)
        assertEquals(TipoAllegato.PNG, pngA.tipo)
        assertEquals(TipoAllegato.JPEG, jpgA.tipo)
        assertEquals(TipoAllegato.WEBP, webpA.tipo)
        assertTrue(pdfA.file.endsWith(".pdf"))
        assertTrue(pngA.file.endsWith(".png"))
        assertTrue(jpgA.file.endsWith(".jpg"))
        assertTrue(webpA.file.endsWith(".webp"))
        // Un nome falso non inganna: un PNG chiamato "x.pdf" resta un PNG.
        val falso = importa(png("quattro"), "x.pdf")
        assertEquals(TipoAllegato.PNG, falso.tipo)
        assertEquals("x.png", falso.nome)
    }

    @Test
    fun formatNonSupportatiEFileVuotiSiRifiutano() {
        for (bytes in listOf("ciao".toByteArray(), byteArrayOf(), "%PDF".toByteArray())) {
            try {
                importa(bytes, "x.bin")
                fail("serviva un errore")
            } catch (_: IOException) {
            }
        }
        assertTrue(File(radice, "allegati").listFiles().isNullOrEmpty())
        assertTrue(File(radice, "tmp").listFiles().isNullOrEmpty())
    }

    @Test
    fun piuAllegatiSullaStessaVerificaConPersistenza() {
        val a1 = importa(pdf("uno"), "tema.pdf")
        val a2 = importa(png("due"), "esercizio.png")
        val a3 = importa(jpeg("tre"), "lavagna.jpg")
        val v = nuovaConAllegati(listOf(a1, a2, a3))

        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        val tornata = riavviato.perId(v.id)!!
        assertEquals(3, tornata.allegati.size)
        for (a in tornata.allegati) assertTrue(riavviato.esiste(a))
    }

    @Test
    fun stessoContenutoNonDuplicaIlFile() {
        val a = importa(pdf("uguale"), "primo.pdf")
        val b = importa(pdf("uguale"), "secondo.pdf")
        assertEquals(a.file, b.file)
        assertEquals(1, File(radice, "allegati").listFiles()!!.size)
        assertEquals("secondo.pdf", b.nome)
    }

    @Test
    fun rimuovereUnAllegatoCancellaIlFileSoloSeNessunoLoUsa() {
        val condiviso = importa(pdf("condiviso"), "condiviso.pdf")
        val solo = importa(png("solo"), "solo.png")
        val v1 = nuovaConAllegati(listOf(condiviso, solo))
        val v2 = nuova(titolo = "Due", documenti = mapOf(RuoloDocumento.ORIGINALE to condiviso.copy(id = "altroid")))

        // Da v1 si toglie l'allegato condiviso e quello esclusivo.
        archivio.salva(v1.copy(documenti = emptyMap(), altri = emptyList()))
        assertTrue("il file esclusivo va tolto", solo.file.let { !File(radice, it).exists() })
        assertTrue("il file usato da un'altra verifica resta", condiviso.file.let { File(radice, it).isFile })

        // Eliminando anche v2 il file condiviso non serve piu'.
        archivio.elimina(v2.id)
        assertFalse(File(radice, condiviso.file).exists())
    }

    @Test
    fun eliminareLaVerificaToglieINonPiuUsati() {
        val a = importa(pdf(), "tema.pdf")
        val v = nuovaConAllegati(listOf(a))
        val file = archivio.file(a)
        assertTrue(file.isFile)

        archivio.elimina(v.id)
        assertFalse(file.exists())
        assertTrue(archivio.verifiche.value.isEmpty())
    }

    @Test
    fun allegatoMancanteNonBloccaLApertura() {
        val a = importa(pdf(), "tema.pdf")
        val v = nuovaConAllegati(listOf(a))
        archivio.file(a).delete()

        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        val tornata = riavviato.perId(v.id)!!
        assertEquals(1, tornata.allegati.size)
        assertFalse(riavviato.esiste(tornata.allegati.single()))
    }

    @Test
    fun indiceCorrottoSiRecuperaDallaCopia() {
        val v = nuova()
        val indice = File(radice, FormatoVerifiche.NOME_FILE)
        // La copia .bak contiene la versione precedente (vuota); una seconda modifica fa si' che .bak abbia la verifica.
        archivio.salva(v.copy(descrizione = "aggiornata"))
        assertTrue(File(indice.path + ".bak").isFile)
        indice.writeText("{rotto")
        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        assertEquals(v.id, riavviato.verifiche.value.single().id)
        assertTrue(File(indice.path + ".corrotto").isFile)
    }

    @Test
    fun importazioneInterrottaNonLasciaFileUsati() {
        // Un temp e un file orfano rimasti da un'interruzione.
        File(radice, "tmp").mkdirs()
        val temp = File(radice, "tmp/import-interrotto.tmp").apply { writeText("a meta'") }
        File(radice, "allegati").mkdirs()
        val orfano = File(radice, "allegati/" + "0".repeat(64) + ".pdf").apply { writeText("%PDF-1.4 orfano") }

        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        assertFalse(temp.exists())
        assertFalse(orfano.exists())
        assertTrue(riavviato.verifiche.value.isEmpty())
    }

    @Test
    fun erroreDiScritturaNonPerdeIDatiPrecedenti() {
        val v = nuova()
        val contenutoPrima = File(radice, FormatoVerifiche.NOME_FILE).readText()
        // La cartella dell'archivio diventa un file: nessuna scrittura puo' riuscire.
        val salvata = File(tmp.root, "salvata")
        assertTrue(radice.renameTo(salvata))
        radice.writeText("bloccato")
        try {
            archivio.salva(v.copy(titolo = "Non salvata"))
            fail("serviva un errore di scrittura")
        } catch (_: IOException) {
        }
        assertEquals("Tema di storia", archivio.perId(v.id)!!.titolo)
        radice.delete()
        assertTrue(salvata.renameTo(radice))
        assertEquals(contenutoPrima, File(radice, FormatoVerifiche.NOME_FILE).readText())
    }

    @Test
    fun laRiservaProteggeGliAllegatiDiUnaBozza() {
        val bozza = importa(pdf("bozza"), "bozza.pdf")
        archivio.riserva(listOf(bozza.file))
        val a = importa(png("altro"), "altro.png")
        val v = nuovaConAllegati(listOf(a))
        archivio.elimina(v.id)
        assertTrue("l'allegato della bozza non va cancellato", File(radice, bozza.file).isFile)
        archivio.riserva(emptyList())
        archivio.pulisciOrfani()
        assertFalse(File(radice, bozza.file).exists())
    }

    @Test
    fun formatoRifiutaVersioniFuture() {
        val json = """{"versione":99,"verifiche":[]}"""
        try {
            FormatoVerifiche.leggi(json)
            fail("serviva un errore")
        } catch (_: IOException) {
        }
    }

    @Test
    fun dateNonValideSiScartanoInLettura() {
        val json = """{"versione":1,"verifiche":[
            {"id":"buona","titolo":"Ok","materia":"Storia","data":"2026-03-12","allegati":[]},
            {"id":"rotta","titolo":"No","materia":"Storia","data":"2026-13-99","allegati":[]},
            {"id":"../fuori","titolo":"No","materia":"Storia","data":"2026-03-12","allegati":[]}
        ]}"""
        val lette = FormatoVerifiche.leggi(json)
        assertEquals(listOf("buona"), lette.map { it.id })
    }

    // ------------------------------------------------------------ tre documenti

    @Test
    fun creazioneConTreDocumenti() {
        val originale = importa(pdf("originale"), "verifica.pdf")
        val correzione = importa(pdf("correzione"), "corretta.pdf")
        val bianca = importa(png("bianca"), "bianca.png")
        val v = nuova(
            documenti = mapOf(
                RuoloDocumento.ORIGINALE to originale,
                RuoloDocumento.CORREZIONE to correzione,
                RuoloDocumento.BIANCA to bianca,
            ),
        )

        assertEquals(originale.id, v.documento(RuoloDocumento.ORIGINALE)?.id)
        assertEquals(correzione.id, v.documento(RuoloDocumento.CORREZIONE)?.id)
        assertEquals(bianca.id, v.documento(RuoloDocumento.BIANCA)?.id)
        assertEquals(3, v.allegati.size)

        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        val tornata = riavviato.perId(v.id)!!
        assertEquals(3, tornata.documenti.size)
        for (ruolo in RuoloDocumento.entries) {
            val a = tornata.documento(ruolo)
            assertNotNull("manca $ruolo", a)
            assertTrue(riavviato.esiste(a!!))
        }
    }

    @Test
    fun aggiuntaCorrezioneSuccessiva() {
        val originale = importa(pdf("originale"), "verifica.pdf")
        val v = nuova(documenti = mapOf(RuoloDocumento.ORIGINALE to originale))

        val correzione = importa(pdf("correzione"), "corretta.pdf")
        val aggiornata = archivio.salva(v.copy(documenti = v.documenti + (RuoloDocumento.CORREZIONE to correzione)))

        assertEquals(originale.id, aggiornata.documento(RuoloDocumento.ORIGINALE)?.id)
        assertEquals(correzione.id, aggiornata.documento(RuoloDocumento.CORREZIONE)?.id)
        assertNull(aggiornata.documento(RuoloDocumento.BIANCA))
        assertTrue(archivio.esiste(originale))
        assertTrue(archivio.esiste(correzione))
    }

    @Test
    fun sostituzioneDocumento() {
        val originale = importa(pdf("originale"), "verifica.pdf")
        val correzione = importa(pdf("correzione vecchia"), "corretta.pdf")
        val bianca = importa(png("bianca"), "bianca.png")
        val v = nuova(
            documenti = mapOf(
                RuoloDocumento.ORIGINALE to originale,
                RuoloDocumento.CORREZIONE to correzione,
                RuoloDocumento.BIANCA to bianca,
            ),
        )

        val correzioneNuova = importa(pdf("correzione nuova"), "corretta2.pdf")
        val aggiornata = archivio.salva(v.copy(documenti = v.documenti + (RuoloDocumento.CORREZIONE to correzioneNuova)))

        assertEquals(correzioneNuova.id, aggiornata.documento(RuoloDocumento.CORREZIONE)?.id)
        assertEquals(originale.id, aggiornata.documento(RuoloDocumento.ORIGINALE)?.id)
        assertEquals(bianca.id, aggiornata.documento(RuoloDocumento.BIANCA)?.id)
        assertTrue("il vecchio file non serve più", !File(radice, correzione.file).exists())
        assertTrue(archivio.esiste(correzioneNuova))

        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        assertEquals(correzioneNuova.id, riavviato.perId(v.id)!!.documento(RuoloDocumento.CORREZIONE)?.id)
    }

    @Test
    fun vecchioFormatoAllegatiDiventaOriginale() {
        val json = """{"versione":1,"verifiche":[{"id":"vecchia","titolo":"Tema","materia":"Storia","data":"2026-03-12","allegati":[
            {"id":"a1","nome":"primo.pdf","tipo":"pdf","file":"allegati/${"a".repeat(64)}.pdf","dimensione":10},
            {"id":"a2","nome":"secondo.png","tipo":"png","file":"allegati/${"b".repeat(64)}.png","dimensione":20}
        ]}]}"""
        val v = FormatoVerifiche.leggi(json).single()
        assertEquals("primo.pdf", v.documento(RuoloDocumento.ORIGINALE)?.nome)
        assertNull(v.documento(RuoloDocumento.CORREZIONE))
        assertEquals(listOf("secondo.png"), v.altri.map { it.nome })
    }

    // ------------------------------------------------------------ tentativi

    @Test
    fun avvioConclusioneEInterruzioneDelTentativo() {
        val originale = importa(pdf("originale"), "verifica.pdf")
        val bianca = importa(png("bianca"), "bianca.png")
        val v = nuova(
            documenti = mapOf(
                RuoloDocumento.ORIGINALE to originale,
                RuoloDocumento.BIANCA to bianca,
            ),
        )
        assertNull(v.statoEsercitazione())

        // Ogni avvio crea un tentativo indipendente, anche se ce n'e' gia' uno in corso.
        val t1 = archivio.avviaTentativo(v.id, nota = "nota1", ora = 1_000L)
        assertNotNull(t1)
        assertEquals(StatoTentativo.IN_CORSO, t1!!.stato)
        assertEquals("nota1", t1.nota)
        val t2 = archivio.avviaTentativo(v.id, nota = "nota2", ora = 2_000L)!!
        assertNotEquals(t1.id, t2.id)
        assertEquals(listOf(t1.id, t2.id), archivio.perId(v.id)!!.tentativi.map { it.id })

        // Conclusione regolare del primo: il secondo resta in corso e indipendente.
        assertTrue(archivio.chiudiTentativo(v.id, t1.id, StatoTentativo.COMPLETATO, ora = 61_000L))
        val dopoConclusione = archivio.perId(v.id)!!
        assertEquals(StatoTentativo.COMPLETATO, dopoConclusione.tentativi[0].stato)
        assertEquals(60_000L, dopoConclusione.tentativi[0].tempoTrascorso(999_000L))
        assertNotNull(dopoConclusione.tentativi[0].concluso)
        assertEquals(StatoTentativo.IN_CORSO, dopoConclusione.tentativi[1].stato)
        assertFalse("un tentativo già chiuso non si richiude", archivio.chiudiTentativo(v.id, t1.id, StatoTentativo.NON_VERIFICATO))

        // Secondo tentativo interrotto: si chiude come non verificato e resta in cronologia.
        assertTrue(archivio.chiudiTentativo(v.id, t2.id, StatoTentativo.NON_VERIFICATO, ora = 70_000L))
        val dopoInterruzione = archivio.perId(v.id)!!
        assertEquals(listOf(t1.id, t2.id), dopoInterruzione.tentativi.map { it.id })
        assertEquals(listOf(StatoTentativo.COMPLETATO, StatoTentativo.NON_VERIFICATO), dopoInterruzione.tentativi.map { it.stato })

        // Dopo un riavvio la cronologia resta.
        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        val tornata = riavviato.perId(v.id)!!
        assertEquals(listOf(t1.id, t2.id), tornata.tentativi.map { it.id })
        assertEquals(listOf(StatoTentativo.COMPLETATO, StatoTentativo.NON_VERIFICATO), tornata.tentativi.map { it.stato })
        assertEquals(listOf("nota1", "nota2"), tornata.tentativi.map { it.nota })
    }

    @Test
    fun tentativoInCorsoSiRecuperaDopoUnRiavvio() {
        val bianca = importa(png("bianca"), "bianca.png")
        val v = nuova(documenti = mapOf(RuoloDocumento.BIANCA to bianca), durataMinuti = 60)
        val t = archivio.avviaTentativo(v.id, nota = "nota1", ora = 10_000L)!!
        assertEquals(StatoTentativo.IN_CORSO, archivio.perId(v.id)!!.statoEsercitazione())
        assertEquals(60, t.limiteMinuti)

        // Simula la chiusura del processo con il tentativo ancora aperto: resta in corso e si riprende.
        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        val tornato = riavviato.perId(v.id)!!.tentativi.single()
        assertEquals(t.id, tornato.id)
        assertEquals(StatoTentativo.IN_CORSO, tornato.stato)
        assertEquals(70_000L, tornato.tempoTrascorso(80_000L))
        assertEquals(60 * 60_000L - 70_000L, tornato.tempoRimanente(80_000L))

        // Uscita esplicita: diventa non verificato e il cronometro si ferma.
        assertTrue(riavviato.chiudiTentativo(v.id, t.id, StatoTentativo.NON_VERIFICATO, ora = 90_000L))
        val chiuso = riavviato.perId(v.id)!!.tentativi.single()
        assertEquals(StatoTentativo.NON_VERIFICATO, chiuso.stato)
        assertEquals(80_000L, chiuso.tempoTrascorso(500_000L))
        assertEquals(0L, chiuso.avvioCronometro)
        assertEquals(90_000L, chiuso.concluso)
    }

    @Test
    fun tentativoRichiedeLaVersioneBianca() {
        val originale = importa(pdf("originale"), "verifica.pdf")
        val v = nuova(documenti = mapOf(RuoloDocumento.ORIGINALE to originale))
        assertNull(archivio.avviaTentativo(v.id))
        assertNull(archivio.avviaTentativo("non-esiste"))
        assertTrue(archivio.verifiche.value.single().tentativi.isEmpty())
        assertFalse(archivio.chiudiTentativo(v.id, "nessuno", StatoTentativo.COMPLETATO))
        val bianca = importa(png("bianca"), "bianca.png")
        val conBianca = archivio.salva(v.copy(documenti = v.documenti + (RuoloDocumento.BIANCA to bianca)))
        val t = archivio.avviaTentativo(conBianca.id)!!
        assertFalse("IN_CORSO non è uno stato di chiusura", archivio.chiudiTentativo(conBianca.id, t.id, StatoTentativo.IN_CORSO))
        assertEquals(StatoTentativo.IN_CORSO, archivio.perId(conBianca.id)!!.statoEsercitazione())
    }

    @Test
    fun laNotaDelTentativoUsaLaVersioneBiancaEDERestaIndipendente() {
        val base = File(tmp.root, "tratto").apply { mkdirs() }
        val archivio = Archivio(base, File(tmp.root, "cache").apply { mkdirs() }).also { it.caricaIndice() }
        val sorgente = File(tmp.root, "bianca.pdf").apply { writeBytes(pdf("bianca")) }

        val n1 = archivio.notaTentativo("Tentativo 1", "v1", "t1", listOf(1000f to 1414f, 1000f to 1414f), pdf = sorgente)
        val n2 = archivio.notaTentativo("Tentativo 2", "v1", "t2", listOf(1000f to 1414f), pdf = sorgente)

        assertEquals(2, n1.pagine)
        assertEquals(1, n2.pagine)
        assertTrue(n1.conPdf)
        assertEquals("v1", n1.verificaId)
        assertEquals("t1", n1.tentativoId)
        assertFalse("la nota del tentativo non compare nella libreria", notaInLibreria(n1))
        assertTrue(pdf("bianca") contentEquals archivio.filePdf(n1.id).readBytes())

        // I tratti di un tentativo non toccano l'altro tentativo ne' il documento di partenza.
        val tratto = Tratto(1L, Penna.PENNA, 0xFF000000.toInt(), 3f, floatArrayOf(10f, 10f, 0.5f, 0f, 0f, 0f))
        val p1 = archivio.pagine(n1.id).first()
        archivio.salvaTratti(n1.id, p1.id, listOf(tratto))
        assertTrue(archivio.pagine(n2.id).all { archivio.tratti(n2.id, it.id).isEmpty() })
        assertTrue(pdf("bianca") contentEquals sorgente.readBytes())

        // Dopo un riavvio il lavoro del tentativo si rilegge uguale.
        val riavviato = Archivio(base, File(tmp.root, "cache2").apply { mkdirs() }).also { it.caricaIndice() }
        assertEquals(1, riavviato.tratti(n1.id, p1.id).size)
        assertEquals("t1", riavviato.note.value.first { it.id == n1.id }.tentativoId)

        // La versione bianca come immagine diventa una pagina con l'immagine sotto i tratti.
        val foto = File(tmp.root, "bianca.png").apply { writeBytes(png("foto")) }
        val n3 = archivio.notaTentativo("Tentativo 3", "v1", "t3", listOf(800f to 1200f), immagine = foto, estensioneImmagine = "png")
        assertEquals(1, n3.pagine)
        val pagina3 = archivio.pagine(n3.id).single()
        val oggetto = archivio.oggetti(n3.id, pagina3.id).single()
        assertTrue(oggetto is Immagine)
        assertTrue(archivio.fileImmagine(n3.id, (oggetto as Immagine).file).isFile)

        // Eliminando la verifica si eliminano anche le Note dei suoi tentativi.
        archivio.eliminaNoteVerifica("v1")
        assertTrue(archivio.note.value.none { it.verificaId == "v1" })
    }

    // ------------------------------------------------------------ bozza del modulo

    @Test
    fun bozzaDelModuloSiSalvaERecupera() {
        val documento = importa(pdf("bozza"), "bozza.pdf")
        archivio.salvaBozza(
            BozzaVerifica(
                perId = null,
                titolo = "Verifica in sospeso",
                materia = "Fisica",
                data = LocalDate.of(2026, 5, 4),
                descrizione = "Capitolo 2",
                documenti = mapOf(RuoloDocumento.BIANCA to documento),
            ),
        )

        // Riavvio: la bozza si ritrova con il suo allegato ancora al suo posto.
        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        val b = riavviato.bozza()
        assertNotNull(b)
        assertEquals("Verifica in sospeso", b!!.titolo)
        assertEquals("Fisica", b.materia)
        assertEquals(LocalDate.of(2026, 5, 4), b.data)
        assertEquals("Capitolo 2", b.descrizione)
        assertNull(b.perId)
        assertEquals(documento.id, b.documenti[RuoloDocumento.BIANCA]?.id)
        assertTrue("l'allegato della bozza sopravvive alla pulizia degli orfani", riavviato.esiste(documento))

        // La bozza è una sola: quella nuova sostituisce la vecchia.
        val secondo = importa(png("nuovo"), "nuovo.png")
        riavviato.salvaBozza(BozzaVerifica(perId = null, titolo = "Altra", materia = "Storia", data = null, descrizione = "", altri = listOf(secondo)))
        assertEquals("Altra", riavviato.bozza()?.titolo)
        assertEquals(secondo.id, riavviato.bozza()?.altri?.single()?.id)

        // Cancellarla la toglie anche da disco e libera gli allegati non usati.
        riavviato.cancellaBozza()
        assertNull(riavviato.bozza())
        assertFalse(File(radice, FormatoVerifiche.NOME_BOZZA).exists())
        val riavviato2 = ArchivioVerifiche(radice).also { it.carica() }
        assertNull(riavviato2.bozza())
        assertFalse(File(radice, secondo.file).exists())
    }

    @Test
    fun bozzaDiModificaSiRiconosceDaPerId() {
        val v = nuova(titolo = "Originale")
        archivio.salvaBozza(BozzaVerifica(perId = v.id, titolo = "Modificata", materia = "Storia", data = v.data, descrizione = "bozza"))
        val riavviato = ArchivioVerifiche(radice).also { it.carica() }
        assertEquals(v.id, riavviato.bozza()?.perId)
        assertEquals("Modificata", riavviato.bozza()?.titolo)
        // La verifica salvata non cambia finché la bozza non viene salvata.
        assertEquals("Originale", riavviato.perId(v.id)!!.titolo)
    }
}
