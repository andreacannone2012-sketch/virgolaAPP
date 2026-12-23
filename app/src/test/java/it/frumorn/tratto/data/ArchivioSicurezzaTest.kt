package it.frumorn.tratto.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Difese dell'archivio: id sicuri, nessuna scrittura fuori dalla nota, indice scritto subito. */
class ArchivioSicurezzaTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var archivio: Archivio
    private lateinit var scope: CoroutineScope

    @Before
    fun prepara() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        archivio = Archivio(File(tmp.root, "tratto"), File(tmp.root, "cache"), scope)
    }

    @After
    fun chiudi() {
        scope.cancel()
    }

    @Test
    fun idNonValidiNonToccanoFileFuoriDallArchivio() {
        val fuori = File(tmp.root, "fuori").apply { mkdirs() }
        val sentinella = File(fuori, "importante.txt").apply { writeText("ok") }
        val nota = archivio.nuovaNota(Sfondo.BIANCO, null, "Al sicuro")

        for (id in listOf("..", "../fuori", "a/b", "a\\b", "", "x".repeat(65))) {
            assertFalse(Archivio.idSicuro(id))
            assertTrue(archivio.pagine(id).isEmpty())
            try {
                archivio.cartellaNota(id)
                fail("serviva un errore per l'id $id")
            } catch (_: IllegalArgumentException) {
            }
        }

        // Con un id come ".." la cartella della nota sarebbe l'archivio intero (o la sua radice).
        archivio.elimina(setOf("..", "../fuori"))
        assertTrue(sentinella.isFile)
        assertTrue("l'archivio non va cancellato", archivio.radice.isDirectory)
        assertTrue(archivio.note.value.any { it.id == nota.id })
        assertTrue(archivio.cartellaNota(nota.id).isDirectory)
        assertFalse(File(archivio.radice, "indice.json").readText().isEmpty())
    }

    @Test
    fun immaginiConPercorsoNonValidoSiRifiutano() {
        val nota = archivio.nuovaNota(Sfondo.BIANCO, null, "Immagini")
        for (file in listOf("../nota.json", "immagini/../../x.webp", "/sdcard/x.webp", "immagini/x.exe")) {
            try {
                archivio.fileImmagine(nota.id, file)
                fail("serviva un errore per $file")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun estensioneNonAmmessaDiventaWebp() {
        val nota = archivio.nuovaNota(Sfondo.BIANCO, null, "Immagini")
        val relativo = archivio.salvaImmagine(nota.id, "../../x") { it.write(byteArrayOf(1)) }

        assertTrue(relativo, FormatoOggetti.fileValido(relativo))
        assertTrue(relativo.endsWith(".webp"))
        assertTrue(byteArrayOf(1) contentEquals archivio.fileImmagine(nota.id, relativo).readBytes())
        val immagini = File(archivio.cartellaNota(nota.id), "immagini")
        assertEquals(listOf(File(relativo).name), immagini.list()!!.toList())
    }

    @Test
    fun lIndiceSiScriveSubitoSenzaAspettare() {
        val indice = File(archivio.radice, "indice.json")
        assertFalse(indice.exists())

        archivio.nuovaNota(Sfondo.BIANCO, null, "Subito")

        assertTrue("l'indice deve essere gia' su disco", indice.isFile)
        assertFalse("niente .tmp avanzati", archivio.radice.list()!!.any { it.endsWith(".tmp") })

        // Anche rinomina e spostamento nel cestino scrivono subito.
        val nota = archivio.note.value.single()
        archivio.rinomina(nota.id, "Rinominata")
        assertEquals("Rinominata", archivio.note.value.single().titolo)
        assertTrue(indice.isFile)
    }

    @Test
    fun indiceEPagineFannoAndataERitorno() {
        val note = listOf(
            NotaInfo(
                id = "aaaa", titolo = "Titolo «x»", cartellaId = "c1", creata = 1L, modificata = 2L, preferita = true,
                pagine = 3, sfondo = Sfondo.RIGHE, conPdf = true, copertina = true, eliminata = 5L,
                libroId = "bbbb", appuntiId = "cccc", inLibri = true,
            ),
            NotaInfo("dddd", "Semplice", null, 10L, 20L, false, 1, Sfondo.BIANCO, false),
        )
        val cartelle = listOf(Cartella("c1", "Scuola", 0xFFFFCA26.toInt(), Sfondo.QUADRETTI, true))

        val (letteNote, letteCartelle) = Archivio.leggiIndice(Archivio.scriviIndice(note, cartelle))

        assertEquals(note, letteNote)
        assertEquals(cartelle, letteCartelle)
    }

    @Test
    fun pagineConIdNonValidoSiScartano() {
        val buone = listOf(Pagina("p1", Sfondo.RIGHE, 2, 1000f, 1414f, 0xFF112233.toInt()))
        assertEquals(buone, Archivio.leggiPagine(Archivio.scriviPagine(buone)))

        val rotto = """{"versione":1,"pagine":[{"id":"../fuori","sfondo":"RIGHE"},{"id":"p2","sfondo":"QUADRETTI","w":0,"h":-3}]}"""
        val lette = Archivio.leggiPagine(rotto)

        assertEquals(listOf("p2"), lette.map { it.id })
        assertEquals(Foglio.LARGHEZZA, lette[0].larghezza, 0f)
        assertEquals(Foglio.ALTEZZA, lette[0].altezza, 0f)
    }

    @Test
    fun scriviAtomicoNonLasciaTemporaneiSeFallisce() {
        val cartella = File(tmp.root, "atomico").apply { mkdirs() }
        val destinazione = File(cartella, "file.bin").apply { writeText("prima") }

        scriviAtomico(destinazione, "dopo".toByteArray())

        assertEquals("dopo", destinazione.readText())
        assertEquals(listOf("file.bin"), cartella.list()!!.toList())
    }
}
