package it.frumorn.tratto.verifiche

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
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
        allegati: List<Allegato> = emptyList(),
    ): Verifica = archivio.salva(
        Verifica(id = "", titolo = titolo, materia = materia, data = data, descrizione = descrizione, allegati = allegati),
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
        val v = nuova(allegati = listOf(a))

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
        val v = nuova(allegati = listOf(a1, a2, a3))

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
        val v1 = nuova(titolo = "Uno", allegati = listOf(condiviso, solo))
        val v2 = nuova(titolo = "Due", allegati = listOf(condiviso.copy(id = "altroid")))

        // Da v1 si toglie l'allegato condiviso e quello esclusivo.
        archivio.salva(v1.copy(allegati = emptyList()))
        assertTrue("il file esclusivo va tolto", solo.file.let { !File(radice, it).exists() })
        assertTrue("il file usato da un'altra verifica resta", condiviso.file.let { File(radice, it).isFile })

        // Eliminando anche v2 il file condiviso non serve piu'.
        archivio.elimina(v2.id)
        assertFalse(File(radice, condiviso.file).exists())
    }

    @Test
    fun eliminareLaVerificaToglieINonPiuUsati() {
        val a = importa(pdf(), "tema.pdf")
        val v = nuova(allegati = listOf(a))
        val file = archivio.file(a)
        assertTrue(file.isFile)

        archivio.elimina(v.id)
        assertFalse(file.exists())
        assertTrue(archivio.verifiche.value.isEmpty())
    }

    @Test
    fun allegatoMancanteNonBloccaLApertura() {
        val a = importa(pdf(), "tema.pdf")
        val v = nuova(allegati = listOf(a))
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
        val v = nuova(allegati = listOf(a))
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
}
