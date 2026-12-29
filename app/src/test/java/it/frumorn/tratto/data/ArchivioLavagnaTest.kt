package it.frumorn.tratto.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** La lavaagna infinita e' una nota come le altre nell'indice: il suo contrassegno sopravvive al salvataggio. */
class ArchivioLavagnaTest {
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
    fun laLavagnaSiCreaConIlSuoContrassegno() {
        val lavagna = archivio.nuovaNota(Sfondo.PUNTINI, null, lavagna = true)
        val nota = archivio.nuovaNota(Sfondo.RIGHE, null, "Normale")

        assertTrue(lavagna.lavagna)
        assertFalse(nota.lavagna)
        assertTrue(archivio.note.value.single { it.id == lavagna.id }.lavagna)
    }

    @Test
    fun ilContrassegnoSopravviveAllIndiceScrittoELetto() {
        val ora = System.currentTimeMillis()
        val lavagna = NotaInfo("lavagna1", "Idee", null, ora, ora, false, 1, Sfondo.PUNTINI, conPdf = false, lavagna = true)
        val nota = NotaInfo("nota1", "Appunti", null, ora, ora, false, 2, Sfondo.RIGHE, conPdf = false)

        val (lette, _) = Archivio.leggiIndice(Archivio.scriviIndice(listOf(lavagna, nota), emptyList()))

        assertTrue(lette.single { it.id == "lavagna1" }.lavagna)
        assertFalse(lette.single { it.id == "nota1" }.lavagna)
    }

    @Test
    fun unIndiceSenzaIlCampoNonELaLavagna() {
        val testo = """{"versione":1,"cartelle":[],"note":[{"id":"n1","titolo":"Vecchia","creata":1,"modificata":1,"preferita":false,"pagine":1,"sfondo":"BIANCO","pdf":false}]}"""
        val (lette, _) = Archivio.leggiIndice(testo)
        assertFalse(lette.single().lavagna)
    }
}
