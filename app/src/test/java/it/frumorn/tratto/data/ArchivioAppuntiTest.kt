package it.frumorn.tratto.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Gli appunti collegati a un libro restano nel loro libro e non si gestiscono dalla libreria. */
class ArchivioAppuntiTest {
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

    private fun nota(id: String, titolo: String, libroId: String? = null) {
        val ora = System.currentTimeMillis()
        archivio.aggiungiNota(
            NotaInfo(
                id = id, titolo = titolo, cartellaId = null, creata = ora, modificata = ora,
                preferita = false, pagine = 1, sfondo = Sfondo.BIANCO, conPdf = false,
                libroId = libroId,
            ),
        )
    }

    @Test
    fun gliAppuntiCollegatiRestanoNelLoroLibro() {
        nota("libro", "Fisica")
        nota("appunti", "Appunti di Fisica", libroId = "libro")
        val cartella = archivio.nuovaCartella("Scuola", 0)

        archivio.sposta("appunti", cartella.id)
        assertNull(archivio.note.value.single { it.id == "appunti" }.cartellaId)

        archivio.nelCestino(setOf("appunti"))
        assertTrue(archivio.cestino.value.isEmpty())
        assertEquals("libro", archivio.note.value.single { it.id == "appunti" }.libroId)
    }

    @Test
    fun unaNotaNormaleSiSpostaESiEliminaAncora() {
        nota("nota", "Appunti")
        val cartella = archivio.nuovaCartella("Scuola", 0)

        archivio.sposta("nota", cartella.id)
        assertEquals(cartella.id, archivio.note.value.single { it.id == "nota" }.cartellaId)

        archivio.nelCestino(setOf("nota"))
        assertEquals("nota", archivio.cestino.value.single().id)
    }
}
