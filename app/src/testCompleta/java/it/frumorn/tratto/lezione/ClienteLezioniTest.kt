package it.frumorn.tratto.lezione

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Il server delle lezioni si raggiunge solo in https, con o senza schema scritto. */
class ClienteLezioniTest {
    @Test
    fun normalizzaAggiungeHttps() {
        assertEquals("https://nas.esempio:8430", ClienteLezioni.normalizza("nas.esempio:8430/"))
        assertEquals("https://nas.esempio", ClienteLezioni.normalizza("  https://nas.esempio/  "))
        // Un http esplicito resta com'e': non va corretto in silenzio, va rifiutato.
        assertEquals("http://nas.esempio", ClienteLezioni.normalizza("http://nas.esempio/"))
    }

    @Test
    fun soloHttpsEValido() {
        assertTrue(ClienteLezioni.indirizzoValido("nas.esempio:8430"))
        assertTrue(ClienteLezioni.indirizzoValido("https://nas.esempio:8430"))
        assertFalse(ClienteLezioni.indirizzoValido("http://nas.esempio:8430"))
        assertFalse(ClienteLezioni.indirizzoValido("http://192.168.1.207:8430"))
        assertFalse(ClienteLezioni.indirizzoValido("https://nas.esempio:8430/api"))
        assertFalse(ClienteLezioni.indirizzoValido("https://utente:pass@nas.esempio:8430"))
        assertFalse(ClienteLezioni.indirizzoValido(""))
        assertFalse(ClienteLezioni.indirizzoValido("https://"))
    }

    @Test
    fun chiediRifiutaHttpSenzaAprireLaConnessione() = runBlocking {
        val e = runCatching { ClienteLezioni.chiedi("http://127.0.0.1:1", "q", "") }.exceptionOrNull()
        assertTrue("serviva un errore di rete: $e", e is IOException)
        assertTrue(e!!.message!!, "https" in e.message!!)
    }
}
