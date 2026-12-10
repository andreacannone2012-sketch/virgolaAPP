package it.frumorn.tratto.ui.libri.model

/**
 * Preferenza salvata per un singolo libro.
 * AUTOMATICO lascia decidere al LayoutEngine usando lo spazio realmente assegnato al lettore.
 */
enum class PreferenzaLayoutLibro {
    AUTOMATICO,
    PAGINA_SINGOLA,
    DOPPIA_PAGINA,
}

enum class ModalitaPagineLibro {
    SINGOLA,
    DOPPIA,
}

/** Risultato immutabile della disposizione delle pagine visibili. Gli indici sono zero-based. */
data class SpreadLibro(
    val primaPagina: Int,
    val pagine: List<Int>,
    val copertina: Boolean,
)

/**
 * Policy pura: non dipende da Compose, Android o dall'orientamento del dispositivo.
 *
 * La larghezza passata è quella già disponibile al lettore, quindi è misurata DOPO aver riservato
 * lo spazio del pannello Appunti. Il pannello non viene sottratto una seconda volta.
 */
object LayoutLibro {
    const val LARGHEZZA_MINIMA_PAGINA_DP = 320
    const val SPAZIO_DORSO_DP = 20

    fun risolvi(
        preferenza: PreferenzaLayoutLibro,
        larghezzaDisponibileDp: Float,
        larghezzaMinimaPaginaDp: Float = LARGHEZZA_MINIMA_PAGINA_DP.toFloat(),
        spazioDorsoDp: Float = SPAZIO_DORSO_DP.toFloat(),
    ): ModalitaPagineLibro = when (preferenza) {
        PreferenzaLayoutLibro.PAGINA_SINGOLA -> ModalitaPagineLibro.SINGOLA
        PreferenzaLayoutLibro.DOPPIA_PAGINA -> ModalitaPagineLibro.DOPPIA
        PreferenzaLayoutLibro.AUTOMATICO -> {
            val necessaria = larghezzaMinimaPaginaDp * 2f + spazioDorsoDp
            if (larghezzaDisponibileDp >= necessaria) ModalitaPagineLibro.DOPPIA
            else ModalitaPagineLibro.SINGOLA
        }
    }

    /**
     * Copertina (indice 0) sempre singola. Dalla pagina 1 gli spread sono (1,2), (3,4), ...
     * Una pagina finale senza compagna resta singola, senza creare indici fuori dal documento.
     */
    fun spread(paginaCorrente: Int, numeroPagine: Int, modalita: ModalitaPagineLibro): SpreadLibro {
        if (numeroPagine <= 0) return SpreadLibro(0, emptyList(), copertina = false)

        val pagina = paginaCorrente.coerceIn(0, numeroPagine - 1)
        if (modalita == ModalitaPagineLibro.SINGOLA || pagina == 0) {
            return SpreadLibro(pagina, listOf(pagina), copertina = pagina == 0)
        }

        val prima = 1 + ((pagina - 1) / 2) * 2
        val visibili = buildList {
            if (prima in 0 until numeroPagine) add(prima)
            if (prima + 1 in 0 until numeroPagine) add(prima + 1)
        }
        return SpreadLibro(prima, visibili, copertina = false)
    }

    fun paginaSuccessiva(
        paginaCorrente: Int,
        numeroPagine: Int,
        modalita: ModalitaPagineLibro,
    ): Int {
        if (numeroPagine <= 0) return 0
        val corrente = paginaCorrente.coerceIn(0, numeroPagine - 1)
        if (modalita == ModalitaPagineLibro.SINGOLA) return (corrente + 1).coerceAtMost(numeroPagine - 1)

        val spread = spread(corrente, numeroPagine, modalita)
        val prossima = if (spread.copertina) 1 else spread.primaPagina + 2
        return prossima.coerceAtMost(numeroPagine - 1)
    }

    fun paginaPrecedente(
        paginaCorrente: Int,
        numeroPagine: Int,
        modalita: ModalitaPagineLibro,
    ): Int {
        if (numeroPagine <= 0) return 0
        val corrente = paginaCorrente.coerceIn(0, numeroPagine - 1)
        if (modalita == ModalitaPagineLibro.SINGOLA) return (corrente - 1).coerceAtLeast(0)

        val spread = spread(corrente, numeroPagine, modalita)
        val precedente = when {
            spread.copertina -> 0
            spread.primaPagina == 1 -> 0
            else -> spread.primaPagina - 2
        }
        return precedente.coerceIn(0, numeroPagine - 1)
    }
}
