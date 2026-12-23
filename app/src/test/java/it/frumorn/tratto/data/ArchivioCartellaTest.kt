package it.frumorn.tratto.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Eliminazione di un notebook: la copertina va nel cestino e si puo' ripristinare senza perdere il disegno. */
class ArchivioCartellaTest {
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

    /** Aggiunge una voce all'indice senza scrivere pagine (nel test JVM manca JsonWriter di Android). */
    private fun nota(id: String, titolo: String, cartellaId: String?, copertina: Boolean = false): NotaInfo {
        val ora = System.currentTimeMillis()
        val info = NotaInfo(
            id = id, titolo = titolo, cartellaId = cartellaId, creata = ora, modificata = ora,
            preferita = false, pagine = 1, sfondo = Sfondo.BIANCO, conPdf = false, copertina = copertina,
        )
        archivio.aggiungiNota(info)
        return info
    }

    @Test
    fun eliminandoIlNotebookLaCopertinaVaNelCestino() {
        val cartella = archivio.nuovaCartella("Fisica", 0)
        val copertina = nota("cover", "Copertina", cartella.id, copertina = true)
        val nota = nota("nota", "Appunti", cartella.id)
        val fileCopertina = File(archivio.cartellaNota(copertina.id), "pagine/p1.tp")
        fileCopertina.parentFile?.mkdirs()
        fileCopertina.writeText("tratti")
        assertTrue(fileCopertina.isFile)

        archivio.eliminaCartella(cartella.id)

        assertTrue(archivio.cartelle.value.isEmpty())
        assertTrue(archivio.note.value.none { it.id == copertina.id })
        val inCestino = archivio.cestino.value.single { it.id == copertina.id }
        assertEquals("Copertina di Fisica", inCestino.titolo)
        assertTrue(inCestino.copertina)
        assertTrue(inCestino.eliminata > 0L)
        assertTrue("il file della copertina resta sul disco", fileCopertina.isFile)
        assertTrue("la nota del notebook resta nella libreria", archivio.note.value.any { it.id == nota.id })
        assertEquals(null, archivio.note.value.single { it.id == nota.id }.cartellaId)
    }

    @Test
    fun ripristinandoLaCopertinaOrfanaTornaComeNotaNormale() {
        val cartella = archivio.nuovaCartella("Storia", 0)
        val copertina = nota("cover", "Copertina", cartella.id, copertina = true)
        archivio.eliminaCartella(cartella.id)

        archivio.ripristina(setOf(copertina.id))

        val tornata = archivio.note.value.single { it.id == copertina.id }
        assertFalse(tornata.copertina)
        assertEquals(null, tornata.cartellaId)
        assertEquals(0L, tornata.eliminata)
        assertTrue(archivio.cestino.value.isEmpty())
    }

    @Test
    fun laCopertinaNelCestinoSiPuoEliminarePerSempre() {
        val cartella = archivio.nuovaCartella("Arte", 0)
        val copertina = nota("cover", "Copertina", cartella.id, copertina = true)
        val fileCopertina = File(archivio.cartellaNota(copertina.id), "pagine/p1.tp")
        fileCopertina.parentFile?.mkdirs()
        fileCopertina.writeText("tratti")
        archivio.eliminaCartella(cartella.id)

        archivio.elimina(setOf(copertina.id))

        assertTrue(archivio.note.value.none { it.id == copertina.id })
        assertTrue(archivio.cestino.value.isEmpty())
        assertFalse(archivio.cartellaNota(copertina.id).exists())
    }
}
