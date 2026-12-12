package it.frumorn.tratto.lezione.lumen

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Gestisce il ciclo di vita di una sessione Lumen.
 *
 * L'avvio viene inviato solo dopo connection_established. Gli ACK restano espliciti:
 * il chiamante li invia quando audio o rendering sono realmente terminati.
 * Non esegue riconnessioni automatiche per evitare sessioni duplicate.
 */
class SessioneLumen(
    private val cliente: ClienteLumen = ClienteLumen(),
) {
    interface Ascoltatore {
        fun messaggio(messaggio: MessaggioLumen)
        fun errore(errore: Throwable)
        fun chiuso(codice: Int, motivo: String)
    }

    private val socket = AtomicReference<ClienteLumen.Connessione?>(null)
    private val pronto = AtomicBoolean(false)
    private val avvioInviato = AtomicBoolean(false)
    @Volatile private var comandoAvvio: ComandoLumen.Avvia? = null

    fun avvia(
        indirizzo: String,
        corsoId: String,
        sessioneId: String,
        ascoltatore: Ascoltatore,
        daPasso: Int? = null,
        velocita: Float = 1f,
        livello: String? = null,
        learnerId: String? = null,
    ) {
        check(socket.get() == null) { "Una sessione Lumen è già collegata" }
        pronto.set(false)
        avvioInviato.set(false)
        comandoAvvio = ComandoLumen.Avvia(corsoId, sessioneId, daPasso, velocita, livello)

        val connessione = cliente.apriSessione(
            indirizzo = indirizzo,
            learnerId = learnerId,
            ascoltatore = object : ClienteLumen.Ascoltatore {
                override fun connesso() = Unit

                override fun messaggio(messaggio: MessaggioLumen) {
                    if (messaggio is MessaggioLumen.Connessione) {
                        pronto.set(true)
                        inviaAvvioSePronto()
                    }
                    ascoltatore.messaggio(messaggio)
                }

                override fun errore(errore: Throwable) {
                    ascoltatore.errore(errore)
                }

                override fun chiuso(codice: Int, motivo: String) {
                    socket.set(null)
                    pronto.set(false)
                    ascoltatore.chiuso(codice, motivo)
                }
            },
        )
        socket.set(connessione)
        inviaAvvioSePronto()
    }

    private fun inviaAvvioSePronto() {
        val connessione = socket.get() ?: return
        val avvio = comandoAvvio ?: return
        if (pronto.get() && avvioInviato.compareAndSet(false, true)) {
            if (!connessione.invia(avvio)) {
                avvioInviato.set(false)
            }
        }
    }

    fun confermaAzione(stepId: Int): Boolean =
        invia(ComandoLumen.ConfermaPasso(stepId))

    fun rispondi(stepId: Int, indice: Int? = null, testo: String? = null): Boolean =
        invia(ComandoLumen.Rispondi(stepId, indice, testo))

    fun interrompi(stepId: Int?, offsetMs: Int = 0): Boolean =
        invia(ComandoLumen.IniziaInterruzione(stepId, offsetMs))

    fun domandaInterruzione(testo: String): Boolean =
        invia(ComandoLumen.DomandaInterruzione(testo))

    fun riprendiDopoInterruzione(): Boolean =
        invia(ComandoLumen.RiprendiInterruzione)

    fun impostaVelocita(valore: Float): Boolean =
        invia(ComandoLumen.Velocita(valore.coerceIn(0.5f, 2f)))

    fun pausa(): Boolean = invia(ComandoLumen.Pausa)
    fun riprendi(): Boolean = invia(ComandoLumen.Riprendi)
    fun salta(stepId: Int): Boolean = invia(ComandoLumen.SaltaPasso(stepId))
    fun ping(timestamp: Double? = null): Boolean = invia(ComandoLumen.Ping(timestamp))

    private fun invia(comando: ComandoLumen): Boolean =
        socket.get()?.invia(comando) ?: false

    fun chiudi() {
        socket.getAndSet(null)?.chiudi()
        pronto.set(false)
        comandoAvvio = null
        avvioInviato.set(false)
    }

    fun interrompiConnessione() {
        socket.getAndSet(null)?.interrompi()
        pronto.set(false)
        comandoAvvio = null
        avvioInviato.set(false)
    }
}
