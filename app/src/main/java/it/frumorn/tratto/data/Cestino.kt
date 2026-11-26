package it.frumorn.tratto.data

/** Regole del cestino: una nota eliminata resta recuperabile per [GIORNI] giorni, poi si cancella davvero. */
object Cestino {
    const val GIORNI = 30
    private const val MS_AL_GIORNO = 24L * 60 * 60 * 1000

    /** Vero se la nota, messa nel cestino a [eliminata], a [ora] e' li' da piu' di [GIORNI] giorni. */
    fun scaduta(eliminata: Long, ora: Long): Boolean = eliminata > 0 && ora - eliminata >= GIORNI * MS_AL_GIORNO

    /** Giorni che restano prima della cancellazione definitiva (almeno 1 finche' la nota c'e'). */
    fun giorniRimasti(eliminata: Long, ora: Long): Int {
        val resto = GIORNI * MS_AL_GIORNO - (ora - eliminata)
        return ((resto + MS_AL_GIORNO - 1) / MS_AL_GIORNO).toInt().coerceIn(1, GIORNI)
    }
}
