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

/** La lavagna infinita e' una nota come le altre nell'indice: il suo contrassegno sopravvive al salvataggio. */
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

    @Test
    fun aggiungereUnaLezioneConservaITestiEITrattiGiaPresenti() {
        val lava = archivio.nuovaNota(Sfondo.PUNTINI, null, lavagna = true)
        val pagina = archivio.pagine(lava.id).first()
        val testo = Testo("t1", 10f, 20f, 300f, TestoRicco.semplice("Appunti miei"))
        val riquadro = Riquadro("r1", 50f, 60f, 400f, 120f, riempimento = 0x18FFCA26, bordo = 0xFF26231B.toInt())
        val tratto = Tratto(7L, Penna.PENNA, 0xFF112233.toInt(), 3f, floatArrayOf(1f, 2f, 0.5f, 0f, 0f, 0f, 30f, 40f, 0.5f, 0f, 0f, 8f))
        archivio.salvaOggetti(lava.id, pagina.id, listOf(testo, riquadro))
        archivio.salvaTratti(lava.id, pagina.id, listOf(tratto))

        // Come fa il trasferimento: legge, aggiunge in coda e riscrive.
        val nuoviOggetti = archivio.oggetti(lava.id, pagina.id) + Testo("t2", 500f, 20f, 300f, TestoRicco(listOf(Paragrafo(listOf(Frammento("Lezione", carattere = Carattere.CAVEAT))))))
        val nuoviTratti = archivio.tratti(lava.id, pagina.id) + Tratto(8L, Penna.STILOGRAFICA, 0xFF000000.toInt(), 2f, floatArrayOf(5f, 5f, 0.5f, 0f, 0f, 0f, 50f, 50f, 0.5f, 0f, 0f, 8f))
        archivio.salvaOggetti(lava.id, pagina.id, nuoviOggetti)
        archivio.salvaTratti(lava.id, pagina.id, nuoviTratti)

        val letti = archivio.oggetti(lava.id, pagina.id)
        assertEquals(listOf("t1", "r1", "t2"), letti.map { it.id })
        assertEquals("Appunti miei", (letti[0] as Testo).contenuto.testoSemplice)
        assertEquals(riquadro, letti[1])
        assertEquals(Carattere.CAVEAT, (letti[2] as Testo).contenuto.paragrafi[0].frammenti[0].carattere)
        val trattiLetti = archivio.tratti(lava.id, pagina.id)
        assertEquals(listOf(7L, 8L), trattiLetti.map { it.id })
        assertEquals(30f, trattiLetti[0].punti[6], 0.001f)
    }

    @Test
    fun iSegnalibriSiSalvanoERileggono() {
        val lava = archivio.nuovaNota(Sfondo.PUNTINI, null, lavagna = true)
        val elenco = listOf(Segnalibro("s1", "Idee", 120f, -340f), Segnalibro("s2", "Progetto", 5000.5f, 2000f))
        archivio.salvaSegnalibri(lava.id, elenco)

        assertEquals(elenco, archivio.segnalibri(lava.id))
    }

    @Test
    fun unaNotaSenzaSegnalibriNonNeHa() {
        val nota = archivio.nuovaNota(Sfondo.RIGHE, null, "Normale")
        assertTrue(archivio.segnalibri(nota.id).isEmpty())
        assertTrue(archivio.segnalibri("inesistente").isEmpty())
    }

    @Test
    fun iSegnalibriRovinatiSiScartano() {
        val testo = """{"versione":1,"segnalibri":[{"id":"buono","nome":"Idee","x":10,"y":20},{"id":"../cattivo","nome":"No","x":1,"y":2},{"id":"vuoto","nome":"  ","x":1,"y":2},{"id":"nonum","nome":"X"}]}"""
        val letti = Archivio.leggiSegnalibri(testo)
        assertEquals(listOf(Segnalibro("buono", "Idee", 10f, 20f)), letti)
    }
}
