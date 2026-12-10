package it.frumorn.tratto.ui.libri.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.LruCache
import java.io.Closeable
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil

/** Dimensioni intrinseche di una pagina PDF, espresse nei punti restituiti da PdfRenderer. */
data class DimensionePaginaPdf(
    val larghezzaPunti: Int,
    val altezzaPunti: Int,
)

/** Esito di una richiesta di rasterizzazione. La bitmap appartiene al motore: il chiamante non deve riciclarla. */
sealed interface PaginaPdfRenderizzata {
    data class Pronta(
        val indice: Int,
        val larghezzaRender: Int,
        val bitmap: Bitmap,
    ) : PaginaPdfRenderizzata

    data class Fallita(
        val indice: Int,
        val errore: Throwable,
    ) : PaginaPdfRenderizzata
}

/**
 * Motore PDF autonomo del lettore Libri.
 *
 * - Una sola coda seriale possiede PdfRenderer: nessuna chiamata concorrente al renderer.
 * - Apertura, lettura dimensioni e rendering avvengono fuori dal thread UI.
 * - Le richieste uguali vengono unite e le bitmap sono conservate in una cache LRU con budget.
 * - Il PDF viene trattato come immutabile durante la sessione: se cambia sul disco, il motore segnala errore.
 * - Le callback sono consegnate sul main thread.
 *
 * Questo motore non conosce Documento, EditorView, Appunti o Compose.
 */
class MotorePdfLibro(
    private val file: File,
    private val alPronto: (Result<List<DimensionePaginaPdf>>) -> Unit,
) : Closeable {

    private data class Chiave(
        val pagina: Int,
        val larghezza: Int,
        val ultimaModifica: Long,
        val dimensioneFile: Long,
    )

    private val firmaModifica = file.lastModified()
    private val firmaDimensione = file.length()
    private val chiuso = AtomicBoolean(false)
    private val lock = Any()
    private val coda = Executors.newSingleThreadExecutor { task ->
        Thread(task, "virgola-libro-pdf").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    private val main = Handler(Looper.getMainLooper())

    // Questi due oggetti vengono creati, usati e chiusi esclusivamente sulla coda seriale.
    private var descrittore: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    private val cache = object : LruCache<Chiave, Bitmap>(BUDGET_CACHE) {
        override fun sizeOf(key: Chiave, value: Bitmap): Int = value.allocationByteCount
    }

    private val richieste = HashMap<Chiave, MutableList<(PaginaPdfRenderizzata) -> Unit>>()

    // Il conteggio è disponibile appena PdfRenderer viene aperto; le dimensioni non vanno
    // precalcolate per tutte le pagine (un PDF scolastico può contenerne centinaia).
    @Volatile
    private var pagineAperte: Int = 0

    @Volatile
    var dimensioni: List<DimensionePaginaPdf> = emptyList()
        private set

    @Volatile
    var pronto: Boolean = false
        private set

    val numeroPagine: Int get() = pagineAperte

    init {
        coda.execute {
            val risultato = runCatching {
                check(!chiuso.get()) { "Motore PDF già chiuso" }
                check(file.isFile && file.canRead()) { "PDF non leggibile: ${file.name}" }
                check(file.lastModified() == firmaModifica && file.length() == firmaDimensione) {
                    "Il PDF è cambiato durante l'apertura"
                }
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                descrittore = fd
                val pdf = PdfRenderer(fd)
                renderer = pdf
                check(pdf.pageCount > 0) { "Il PDF non contiene pagine" }
                pagineAperte = pdf.pageCount
                // Nessuna scansione eager: la prima pagina può essere renderizzata subito.
                emptyList<DimensionePaginaPdf>()
            }
            if (risultato.isSuccess) {
                dimensioni = risultato.getOrThrow()
                pronto = true
            } else {
                runCatching { renderer?.close() }
                renderer = null
                runCatching { descrittore?.close() }
                descrittore = null
                pagineAperte = 0
            }
            main.post {
                if (!chiuso.get()) alPronto(risultato)
            }
        }
    }

    /**
     * Richiede una pagina alla larghezza desiderata. Le larghezze sono arrotondate a multipli di 64
     * per evitare cache frammentate durante piccoli ridimensionamenti del pannello.
     */
    fun richiediPagina(
        indice: Int,
        larghezzaPx: Int,
        callback: (PaginaPdfRenderizzata) -> Unit,
    ) {
        if (chiuso.get()) {
            consegna(callback, PaginaPdfRenderizzata.Fallita(indice, IllegalStateException("Motore PDF chiuso")))
            return
        }

        val larghezza = larghezzaCache(larghezzaPx)
        val chiave = Chiave(indice, larghezza, firmaModifica, firmaDimensione)

        synchronized(lock) {
            cache.get(chiave)?.let { bitmap ->
                consegna(callback, PaginaPdfRenderizzata.Pronta(indice, larghezza, bitmap))
                return
            }
            val inAttesa = richieste[chiave]
            if (inAttesa != null) {
                inAttesa += callback
                return
            }
            richieste[chiave] = mutableListOf(callback)
        }

        try {
            coda.execute {
                val risultato = runCatching { renderizza(indice, larghezza) }
                val callbackInAttesa = synchronized(lock) {
                    richieste.remove(chiave).orEmpty()
                }
                val esito = risultato.fold(
                    onSuccess = { bitmap ->
                        synchronized(lock) { cache.put(chiave, bitmap) }
                        PaginaPdfRenderizzata.Pronta(indice, larghezza, bitmap)
                    },
                    onFailure = { errore -> PaginaPdfRenderizzata.Fallita(indice, errore) },
                )
                if (!chiuso.get()) callbackInAttesa.forEach { consegna(it, esito) }
            }
        } catch (errore: RejectedExecutionException) {
            val callbackInAttesa = synchronized(lock) { richieste.remove(chiave).orEmpty() }
            callbackInAttesa.forEach { consegna(it, PaginaPdfRenderizzata.Fallita(indice, errore)) }
        }
    }

    private fun renderizza(indice: Int, larghezza: Int): Bitmap {
        check(!chiuso.get()) { "Motore PDF chiuso" }
        check(file.lastModified() == firmaModifica && file.length() == firmaDimensione) {
            "Il PDF è stato modificato durante la lettura"
        }
        val pdf = renderer ?: error("Renderer PDF non inizializzato")
        require(indice in 0 until pdf.pageCount) { "Pagina PDF fuori intervallo: $indice" }

        return pdf.openPage(indice).use { pagina -> renderizzaPagina(pagina, larghezza) }
    }

    private fun consegna(
        callback: (PaginaPdfRenderizzata) -> Unit,
        risultato: PaginaPdfRenderizzata,
    ) {
        main.post {
            if (!chiuso.get()) callback(risultato)
        }
    }

    override fun close() {
        if (!chiuso.compareAndSet(false, true)) return
        try {
            coda.execute {
                synchronized(lock) { richieste.clear() }
                cache.evictAll()
                runCatching { renderer?.close() }
                renderer = null
                runCatching { descrittore?.close() }
                descrittore = null
                pronto = false
                dimensioni = emptyList()
                pagineAperte = 0
            }
        } catch (_: RejectedExecutionException) {
            // La coda è già terminata: non rimangono risorse possedute da questa istanza.
        } finally {
            coda.shutdown()
        }
    }

    companion object {
        /**
         * Stessa routine del lettore, usata dalle copertine e dalle miniature quando non esiste
         * una sessione di lettura aperta. Il renderer temporaneo viene chiuso sempre.
         */
        internal fun renderizzaDiretta(file: File, numeroPagina: Int, larghezzaRichiesta: Int): Bitmap? =
            runCatching {
                if (!file.isFile || !file.canRead()) return null
                val larghezza = larghezzaCache(larghezzaRichiesta)
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { pdf ->
                        require(numeroPagina in 0 until pdf.pageCount) { "Pagina PDF fuori intervallo: $numeroPagina" }
                        pdf.openPage(numeroPagina).use { pagina -> renderizzaPagina(pagina, larghezza) }
                    }
                }
            }.onFailure {
                android.util.Log.w("VirgolaLibro", "Rendering diretto non riuscito: ${file.name}", it)
            }.getOrNull()

        private fun renderizzaPagina(pagina: PdfRenderer.Page, larghezza: Int): Bitmap {
            val altezza = ceil(larghezza.toDouble() * pagina.height / pagina.width).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(larghezza, altezza, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.WHITE)
                pagina.render(bitmap, Rect(0, 0, larghezza, altezza), null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return bitmap
            } catch (errore: Throwable) {
                bitmap.recycle()
                throw errore
            }
        }

        private const val MIN_CACHE_BYTES = 16 * 1024 * 1024
        private const val MAX_CACHE_BYTES = 96 * 1024 * 1024
        private val BUDGET_CACHE = (Runtime.getRuntime().maxMemory() / 10)
            .coerceIn(MIN_CACHE_BYTES.toLong(), MAX_CACHE_BYTES.toLong())
            .toInt()

        private fun larghezzaCache(richiesta: Int): Int {
            val sicura = richiesta.coerceIn(64, 4096)
            return (((sicura + 63) / 64) * 64).coerceAtMost(4096)
        }
    }
}
