package it.frumorn.tratto.data

/** Sfondo di una pagina. Il nome e' parte del formato su disco: aggiungere solo in fondo. */
enum class Sfondo { BIANCO, RIGHE, QUADRETTI, PUNTINI, CORNELL, AGENDA, PLANNER }

/** Strumenti di scrittura. L'ordine dei valori e' parte del formato su disco: aggiungere solo in fondo. */
enum class Penna { STILOGRAFICA, PENNA, MATITA, EVIDENZIATORE, PENNELLO }

/** Dimensioni logiche di una pagina A4 verticale: tutte le coordinate dei tratti sono in queste unita'. */
object Foglio {
    const val LARGHEZZA = 1000f
    const val ALTEZZA = 1414f
}

data class Cartella(
    val id: String,
    val nome: String,
    val colore: Int,
    /** Sfondo delle note nuove create nel notebook; null = quello predefinito dell'app. */
    val sfondo: Sfondo? = null,
    /** Vero se per la copertina si e' scelto il disegno a mano; altrimenti la libreria ne genera una. */
    val copertinaDisegnata: Boolean = false,
)

/** Voce dell'indice: tutto quello che serve per mostrare la libreria senza aprire le note. */
data class NotaInfo(
    val id: String,
    val titolo: String,
    val cartellaId: String?,
    val creata: Long,
    val modificata: Long,
    val preferita: Boolean,
    val pagine: Int,
    val sfondo: Sfondo,
    val conPdf: Boolean,
    /** Vero per la nota che fa da copertina di un notebook: la libreria non la elenca tra le note. */
    val copertina: Boolean = false,
    /** Quando la nota e' finita nel cestino (ms); 0 = non e' nel cestino. Vedi [Cestino]. */
    val eliminata: Long = 0L,
    /** Per gli appunti di un libro: la nota-libro (PDF) a cui appartengono. */
    val libroId: String? = null,
    /** Per una nota-libro: la nota con gli appunti, una pagina per ogni pagina del libro. */
    val appuntiId: String? = null,
    /** Vero se il PDF e' stato messo tra i libri: solo questi compaiono nella sezione Libri. */
    val inLibri: Boolean = false,
    /**
     * Vero per una lavagna infinita: una sola tela senza bordi, dove ci si sposta liberamente e si
     * scrive anche fuori dalla pagina. I tratti e gli oggetti stanno tutti nella prima pagina.
     */
    val lavagna: Boolean = false,
    /** Per la Nota di un tentativo di verifica: la verifica a cui appartiene. Tiene la nota fuori dalla libreria. */
    val verificaId: String? = null,
    /** Per la Nota di un tentativo di verifica: il tentativo a cui appartiene. */
    val tentativoId: String? = null,
)

data class Pagina(
    val id: String,
    val sfondo: Sfondo,
    /** Pagina del PDF allegato da mostrare sotto i tratti, oppure -1. */
    val pdfPagina: Int = -1,
    val larghezza: Float = Foglio.LARGHEZZA,
    val altezza: Float = Foglio.ALTEZZA,
    /** Colore della carta (ARGB), 0 = quello predefinito (bianco). */
    val colore: Int = 0,
)

/** Un segnalibro della lavagna infinita: un nome legato a un punto della tela. */
data class Segnalibro(val id: String, val nome: String, val x: Float, val y: Float)

/**
 * Un tratto di penna. I punti sono in un unico array piatto per non creare migliaia di oggetti:
 * per ogni punto [x, y, pressione 0..1, inclinazione rad, orientamento rad, tempo ms].
 */
class Tratto(
    val id: Long,
    val penna: Penna,
    val colore: Int,
    val spessore: Float,
    val punti: FloatArray,
) {
    val quanti: Int get() = punti.size / CAMPI

    companion object {
        const val CAMPI = 6
    }
}
