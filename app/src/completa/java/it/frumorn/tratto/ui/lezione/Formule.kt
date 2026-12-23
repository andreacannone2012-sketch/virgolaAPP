package it.frumorn.tratto.ui.lezione

/** Un tratto di testo di una formula; [apice] se va scritto in alto. */
internal data class Pezzo(val testo: String, val apice: Boolean = false)

// Esponente: {…}, (…) oppure un numero o una lettera, anche col segno (10^-34).
private val Esponente = Regex("""\^(?:\{([^}]*)\}|\(([-−+]?[0-9a-zA-Z]+)\)|([-−+]?[0-9a-zA-Z]+))""")
private val Per = Regex("""(?<=\d) ?\* ?(?=\d)""")

/** Rende "6.63 * 10^-34" come "6.63 × 10" con -34 in apice. */
internal fun pezziFormula(s: String): List<Pezzo> {
    val testo = Per.replace(s, " × ")
    val pezzi = mutableListOf<Pezzo>()
    var ultimo = 0
    for (m in Esponente.findAll(testo)) {
        if (m.range.first > ultimo) pezzi += Pezzo(testo.substring(ultimo, m.range.first))
        val esponente = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
        pezzi += Pezzo(esponente.replace('-', '−'), apice = true)
        ultimo = m.range.last + 1
    }
    if (ultimo < testo.length) pezzi += Pezzo(testo.substring(ultimo))
    return pezzi
}
