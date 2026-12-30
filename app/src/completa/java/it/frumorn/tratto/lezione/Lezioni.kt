package it.frumorn.tratto.lezione

import android.content.Context

/** La sezione Lezioni c'e' solo nella versione completa (usa la rete); nella libera vale false. */
object Lezioni {
    const val DISPONIBILE = true

    /** L'id della lezione da cui e' nata la nota [notaId] (per «Rivedi la lezione» nell'editor), o null. */
    suspend fun trovaPerNota(contesto: android.content.Context, archivio: it.frumorn.tratto.data.Archivio, notaId: String): String? =
        ArchivioLezioni(contesto, archivio.radice).idPerNota(notaId)

    /** Il lettore del pulsante «Riascolta la lezione» nella nota. */
    fun riascolto(contesto: android.content.Context, archivio: it.frumorn.tratto.data.Archivio) = Riascolto(contesto, archivio)

    /**
     * Chiede aiuto su una selezione (un esercizio fotografato o ritagliato): la risposta arriva come
     * testo semplice, senza lezione né voce. [domanda] dice cosa chiedere (un suggerimento o la soluzione).
     */
    suspend fun aiuto(contesto: Context, immagine: String, domanda: String): String {
        val indirizzo = PreferenzeLezioni.di(contesto).indirizzo
        if (indirizzo.isBlank()) throw IllegalStateException("Imposta l'indirizzo del server in Impostazioni › Lezioni.")
        val parti = ArrayList<String>()
        ClienteLezioni.flusso(indirizzo, domanda, "", immagine, false).collect { e ->
            if (e is Evento.NuovoPasso) {
                val testo = (listOf(e.passo.dire) + e.passo.blocchi.flatMap { it.segmenti })
                    .filter { it.isNotBlank() }.joinToString(" ")
                if (testo.isNotBlank()) parti += testo
            }
        }
        return parti.joinToString("\n\n").trim().ifBlank { "Non ho ricevuto risposta dal server." }
    }
}
