package it.frumorn.tratto.lezione

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.Preferenze
import it.frumorn.tratto.ui.StatoApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Prove strumentate della sezione Lezioni: girano sul dispositivo o su un emulatore Android.
 * Usano un id e file di prova e li cancellano alla fine.
 */
@RunWith(AndroidJUnit4::class)
class LezioniStrumentateTest {
    private val strumenti = InstrumentationRegistry.getInstrumentation()
    private val contesto = strumenti.targetContext

    private fun <T> suMain(blocco: () -> T): T {
        var risultato: T? = null
        strumenti.runOnMainSync { risultato = blocco() }
        @Suppress("UNCHECKED_CAST")
        return risultato as T
    }

    private fun attendi(timeoutMs: Long = 15_000, condizione: () -> Boolean) {
        val fine = SystemClock.uptimeMillis() + timeoutMs
        while (!condizione()) {
            if (SystemClock.uptimeMillis() >= fine) fail("condizione non raggiunta entro $timeoutMs ms")
            SystemClock.sleep(50)
        }
    }

    private fun idProva(prefisso: String) = "$prefisso-${UUID.randomUUID().toString().take(8)}"

    private fun lezioneDiProva(
        id: String,
        passi: List<Passo>,
        annotazioni: List<Annotazione> = emptyList(),
    ) = Lezione(id, "Lezione di prova", "prova", System.currentTimeMillis(), passi, emptyList(), annotazioni = annotazioni)

    private fun nuovaSessione(): Pair<StatoApp, SessioneLezione> {
        val stato = suMain { StatoApp(contesto, Archivio(contesto), Preferenze(contesto)) }
        return stato to suMain { sessioneLezione(contesto, stato) }
    }

    private fun <T> conSessione(blocco: (StatoApp, SessioneLezione) -> T): T {
        val (stato, s) = nuovaSessione()
        return try {
            blocco(stato, s)
        } finally {
            suMain { stato.chiudi() }
        }
    }

    /** Esegue [blocco] con la voce muta, cosi' il test non dipende dal motore vocale del dispositivo. */
    private fun <T> conSessioneMuta(blocco: (SessioneLezione) -> T): T = conSessione { _, s ->
        val mutoIniziale = suMain { s.muto }
        suMain { if (!s.muto) s.alternaMuto() }
        try {
            blocco(s)
        } finally {
            suMain { if (s.muto != mutoIniziale) s.alternaMuto() }
        }
    }

    private fun passiDiProva() = listOf(
        Passo("Prima frase.", listOf(Blocco("title", "Titolo"), Blocco("text", "a".repeat(120)))),
        Passo("Seconda frase.", listOf(Blocco("text", "fine"))),
    )

    @Test
    fun pausaFermaESbloccaLaScrittura() {
        conSessioneMuta { s ->
            suMain {
                s.apri(lezioneDiProva(idProva("prova-pausa"), passiDiProva()))
                s.rileggi()
            }
            attendi { suMain { s.inEsecuzione && (s.visibili.lastOrNull()?.scritti ?: 0) > 1 } }

            suMain { s.alternaPausa() }
            assertTrue(suMain { s.inPausa })
            SystemClock.sleep(200)
            val fermo = suMain { s.visibili.sumOf { it.scritti } }
            assertTrue("la pausa deve arrivare prima della fine", fermo > 0)
            SystemClock.sleep(350)
            assertEquals("la scrittura deve restare ferma in pausa", fermo, suMain { s.visibili.sumOf { it.scritti } })

            suMain { s.alternaPausa() }
            attendi { suMain { !s.inEsecuzione } }
            assertTrue(
                "la lezione deve finire dopo la ripresa",
                suMain { !s.inPausa && s.visibili.size == 3 && s.visibili.all { it.scritti == it.blocco.lunghezza } },
            )
        }
    }

    @Test
    fun saltaPassoDuranteLaPausaNonBloccaLaLezione() {
        conSessioneMuta { s ->
            suMain {
                s.apri(lezioneDiProva(idProva("prova-salto"), passiDiProva()))
                s.rileggi()
            }
            attendi { suMain { s.inEsecuzione && (s.visibili.lastOrNull()?.scritti ?: 0) > 1 } }

            suMain {
                s.alternaPausa()
                s.saltaPasso()
            }
            attendi { suMain { !s.inEsecuzione } }
            assertTrue("dopo Salta la pausa deve essere spenta", suMain { !s.inPausa })
            assertTrue(
                "la lezione deve finire dopo Salta",
                suMain { s.visibili.size == 3 && s.visibili.all { it.scritti == it.blocco.lunghezza } },
            )
        }
    }

    @Test
    fun annotazioniSiSalvanoESiAnnullano() {
        conSessione { stato, s ->
            val id = idProva("prova-ann")
            val archivioLez = ArchivioLezioni(contesto, stato.archivio.radice)
            try {
                val prima = Annotazione(0, 0xFFD32F2F.toInt(), false, floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f))
                suMain {
                    s.apri(lezioneDiProva(id, listOf(Passo("Ciao", listOf(Blocco("text", "Testo"))))))
                    s.aggiungiAnnotazione(prima)
                }
                attendi { runBlocking { archivioLez.leggi(id)?.annotazioni == listOf(prima) } }

                suMain { s.annullaAnnotazione() }
                attendi { runBlocking { archivioLez.leggi(id)?.annotazioni?.isEmpty() == true } }

                val evidenziatore = Annotazione(0, 0xFFFFD54F.toInt(), true, floatArrayOf(0.2f, 0.3f, 0.4f, 0.5f))
                suMain { s.aggiungiAnnotazione(evidenziatore) }
                attendi { runBlocking { archivioLez.leggi(id)?.annotazioni == listOf(evidenziatore) } }
            } finally {
                runBlocking { runCatching { archivioLez.elimina(id) } }
            }
        }
    }

    @Test
    fun pdfConAnnotazioneSiApreERende() {
        val file = File.createTempFile("lezione-", ".pdf", contesto.cacheDir)
        try {
            val lezione = lezioneDiProva(
                idProva("prova-pdf"),
                listOf(
                    Passo(
                        "Una frase.",
                        listOf(Blocco("title", "Titolo"), Blocco("text", "Testo della lezione.")),
                    )
                ),
                listOf(Annotazione(0, 0xFFD32F2F.toInt(), false, floatArrayOf(0.1f, 0.2f, 0.5f, 0.6f))),
            )
            FileOutputStream(file).use { out -> LezioneInNota.esportaPdf(contesto, lezione, out) }
            val byte = file.readBytes()
            assertTrue("PDF vuoto", byte.size > 100)
            assertEquals("%PDF-", String(byte, 0, 5, Charsets.US_ASCII))

            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { pdf ->
                    assertTrue("il PDF deve avere almeno una pagina", pdf.pageCount >= 1)
                    pdf.openPage(0).use { pagina ->
                        val bitmap = Bitmap.createBitmap(pagina.width, pagina.height, Bitmap.Config.ARGB_8888)
                        try {
                            pagina.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val pixel = IntArray(bitmap.width * bitmap.height)
                            bitmap.getPixels(pixel, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                            assertTrue(
                                "l'annotazione rossa deve comparire nel PDF",
                                pixel.any { Color.red(it) > 150 && Color.green(it) < 120 && Color.blue(it) < 120 },
                            )
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        } finally {
            file.delete()
        }
    }
}
