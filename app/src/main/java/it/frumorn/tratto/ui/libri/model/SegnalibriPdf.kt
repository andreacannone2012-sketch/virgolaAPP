package it.frumorn.tratto.ui.libri.model

/**
 * Segnalibro del lettore PDF: identifica una pagina di uno specifico documento.
 *
 * [indice] e' la posizione della pagina nel documento della nota (quella che il lettore mostra),
 * [pdfPagina] e' la destinazione effettiva nel file PDF. Il nome e' quello scelto dall'utente;
 * se manca, l'interfaccia mostra il nome predefinito.
 *
 * I segnalibri della Lavagna infinita sono un altro modello: li' il segnalibro e' un punto nello
 * spazio, qui e' una pagina di un documento preciso.
 */
data class SegnalibroPdf(
    val documento: String,
    val indice: Int,
    val pdfPagina: Int,
    val nome: String,
) {
    val id: String get() = "$documento#$pdfPagina"
}

/** Dove il lettore conserva i segnalibri PDF. La UI non conosce il formato su disco. */
interface DepositoSegnalibriPdf {
    fun pagineSegnate(documento: String): Set<Int>
    fun salvaPagineSegnate(documento: String, pagine: Set<Int>)
    fun etichette(documento: String): Map<Int, String>
    fun salvaEtichetta(documento: String, indice: Int, nome: String)
    fun destinazioni(documento: String): Map<Int, Int>
    fun salvaDestinazione(documento: String, indice: Int, pdfPagina: Int)
    fun rimuoviDestinazione(documento: String, indice: Int)
}

/**
 * Logica pura dei segnalibri PDF (si prova sulla JVM). Ogni operazione conserva nello stesso
 * momento pagina, nome e destinazione effettiva nel documento.
 */
class StatoSegnalibriPdf(
    val documento: String,
    private val deposito: DepositoSegnalibriPdf,
) {
    var pagine: Set<Int> = deposito.pagineSegnate(documento)
        private set
    var etichette: Map<Int, String> = deposito.etichette(documento)
        private set
    private var destinazioni: Map<Int, Int> = deposito.destinazioni(documento)

    /** I segnalibri in ordine di pagina, con la destinazione effettiva nel PDF. */
    fun elenco(pdfDi: (Int) -> Int = { -1 }): List<SegnalibroPdf> {
        val ordinate = pagine.sorted()
        return ordinate.mapIndexed { posizione, indice ->
            SegnalibroPdf(
                documento = documento,
                indice = indice,
                pdfPagina = destinazioni[indice] ?: pdfDi(indice),
                nome = etichette[indice] ?: nomePredefinito(posizione + 1),
            )
        }
    }

    fun etichetta(indice: Int): String? = etichette[indice]

    /** Destinazione effettiva nel PDF per la pagina [indice], se registrata. */
    fun destinazione(indice: Int): Int? = destinazioni[indice]

    /**
     * Crea il segnalibro per la pagina [indice] (o aggiorna nome e destinazione se esiste gia').
     * Il nome vuoto diventa quello predefinito, come nella Lavagna infinita.
     */
    fun crea(indice: Int, pdfPagina: Int, nome: String, numeroPagine: Int): Boolean {
        if (indice !in 0 until numeroPagine) return false
        val pulito = nome.trim().take(NOME_MAX)
        val finale = pulito.ifEmpty { nomePredefinito(pagine.size + 1) }
        pagine = pagine + indice
        etichette = etichette + (indice to finale)
        if (pdfPagina >= 0) destinazioni = destinazioni + (indice to pdfPagina)
        deposito.salvaPagineSegnate(documento, pagine)
        deposito.salvaEtichetta(documento, indice, finale)
        if (pdfPagina >= 0) deposito.salvaDestinazione(documento, indice, pdfPagina)
        return true
    }

    /** Cambia il nome del segnalibro esistente; un nome vuoto non e' valido. */
    fun rinomina(indice: Int, nome: String): Boolean {
        if (indice !in pagine) return false
        val pulito = nome.trim().take(NOME_MAX)
        if (pulito.isEmpty()) return false
        etichette = etichette + (indice to pulito)
        deposito.salvaEtichetta(documento, indice, pulito)
        return true
    }

    /** Imposta o toglie l'etichetta (vuota = si torna al nome mostrato di serie). */
    fun impostaEtichetta(indice: Int, nome: String): Boolean {
        if (indice !in pagine) return false
        val pulito = nome.trim().take(NOME_MAX)
        etichette = if (pulito.isEmpty()) etichette - indice else etichette + (indice to pulito)
        deposito.salvaEtichetta(documento, indice, pulito)
        return true
    }

    fun elimina(indice: Int) {
        if (indice !in pagine) return
        pagine = pagine - indice
        etichette = etichette - indice
        destinazioni = destinazioni - indice
        deposito.salvaPagineSegnate(documento, pagine)
        deposito.salvaEtichetta(documento, indice, "")
        deposito.rimuoviDestinazione(documento, indice)
    }

    /**
     * Segna o toglie le pagine visibili (pulsante nella barra del libro). Se le segna, registra
     * anche la destinazione PDF della prima pagina visibile.
     */
    fun alterna(visibili: List<Int>, numeroPagine: Int, pdfPagina: Int = -1) {
        val valide = visibili.filter { it in 0 until numeroPagine }
        if (valide.isEmpty()) return
        if (valide.any { it in pagine }) {
            valide.forEach { elimina(it) }
        } else {
            crea(valide.first(), pdfPagina, "", numeroPagine)
        }
    }

    companion object {
        const val NOME_MAX = 60

        fun nomePredefinito(numero: Int): String = "Segnalibro $numero"

        /**
         * Pagina della nota da aprire per un segnalibro: si segue la destinazione PDF effettiva,
         * cosi' il collegamento resta giusto anche se le pagine del documento sono state spostate.
         */
        fun indicePerDestinazione(segnalibro: SegnalibroPdf, pdfDellePagine: List<Int>): Int =
            pdfDellePagine.indexOf(segnalibro.pdfPagina).takeIf { it >= 0 } ?: segnalibro.indice
    }
}
