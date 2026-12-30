package it.frumorn.tratto.lezione

/** La sezione Lezioni c'e' solo nella versione completa (usa la rete); nella libera vale false. */
object Lezioni {
    const val DISPONIBILE = false

    @Suppress("UNUSED_PARAMETER")
    suspend fun trovaPerNota(contesto: android.content.Context, archivio: it.frumorn.tratto.data.Archivio, notaId: String): String? = null

    @Suppress("UNUSED_PARAMETER")
    fun riascolto(contesto: android.content.Context, archivio: it.frumorn.tratto.data.Archivio) = Riascolto()

    @Suppress("UNUSED_PARAMETER")
    suspend fun aiuto(contesto: android.content.Context, immagine: String, domanda: String): String =
        throw IllegalStateException("Non disponibile nella versione libera")
}

/** Nella versione libera non c'e' nessuna lezione: il lettore non fa nulla. */
class Riascolto {
    val inCorso: Boolean get() = false
    val inPausa: Boolean get() = false
    val passo: Int get() = -1
    val avviso: String? get() = null
    fun avvia(id: String) {}
    fun alternaPausa() {}
    fun ferma() {}
}
