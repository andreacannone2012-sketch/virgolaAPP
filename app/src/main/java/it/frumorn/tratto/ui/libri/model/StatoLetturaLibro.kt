package it.frumorn.tratto.ui.libri.model

/**
 * Stato logico da conservare per un libro.
 *
 * Il centro è espresso in coordinate normalizzate della pagina (0..1), non in pixel. Lo zoom è
 * relativo al fit della finestra: così il ripristino resta sensato anche su un display differente.
 */
data class StatoLetturaLibro(
    val pagina: Int = 0,
    val zoomRelativo: Float = 1f,
    val centroX: Float = 0.5f,
    val centroY: Float = 0.5f,
    val pannelloAppuntiAperto: Boolean = false,
    val larghezzaPannelloDp: Float = 360f,
    val paginaAppuntiSelezionata: Int? = null,
) {
    fun normalizzato(numeroPagine: Int, numeroPagineAppunti: Int): StatoLetturaLibro {
        val ultimaPagina = (numeroPagine - 1).coerceAtLeast(0)
        val ultimaPaginaAppunti = (numeroPagineAppunti - 1).coerceAtLeast(0)
        return copy(
            pagina = pagina.coerceIn(0, ultimaPagina),
            zoomRelativo = zoomRelativo.coerceIn(1f, 6f),
            centroX = centroX.coerceIn(0f, 1f),
            centroY = centroY.coerceIn(0f, 1f),
            larghezzaPannelloDp = larghezzaPannelloDp.coerceIn(280f, 560f),
            paginaAppuntiSelezionata = paginaAppuntiSelezionata
                ?.coerceIn(0, ultimaPaginaAppunti)
                ?.takeIf { numeroPagineAppunti > 0 },
        )
    }
}
