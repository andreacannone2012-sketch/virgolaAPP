package it.frumorn.tratto.lezione

/** La sezione Lezioni c'e' solo nella versione completa (usa la rete); nella libera vale false. */
object Lezioni {
    const val DISPONIBILE = true

    /** L'id della lezione da cui e' nata la nota [notaId] (per «Rivedi la lezione» nell'editor), o null. */
    suspend fun trovaPerNota(contesto: android.content.Context, archivio: it.frumorn.tratto.data.Archivio, notaId: String): String? =
        ArchivioLezioni(contesto, archivio.radice).idPerNota(notaId)

    /** Il lettore del pulsante «Riascolta la lezione» nella nota. */
    fun riascolto(contesto: android.content.Context, archivio: it.frumorn.tratto.data.Archivio) = Riascolto(contesto, archivio)
}
