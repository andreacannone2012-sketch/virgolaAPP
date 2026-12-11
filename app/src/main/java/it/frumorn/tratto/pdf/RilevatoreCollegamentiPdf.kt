package it.frumorn.tratto.pdf

import android.content.Context
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.QRCodeMultiReader
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import it.frumorn.tratto.data.Foglio
import it.frumorn.tratto.ui.libri.reader.MotorePdfLibro
import java.io.Closeable
import java.io.File
import java.util.LinkedHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Trova gli URL scritti nel contenuto testuale del PDF e i QR presenti come immagini.
 *
 * Tutta l'elaborazione avviene localmente: PDFBox legge i caratteri e le loro coordinate,
 * ZXing decodifica una rasterizzazione della sola pagina toccata. Il risultato viene messo in cache
 * per pagina; nessuna scansione parte durante lo scorrimento normale del libro.
 */
class RilevatoreCollegamentiPdf(
    context: Context,
    private val file: File,
) : Closeable {

    data class Rilevamento(
        val contenuto: String,
        val uriWeb: Uri?,
        val area: RectF,
        val codiceQr: Boolean,
    )

    private data class CarattereConArea(val valore: Char, val area: RectF?)
    private data class CachePagina(
        val altezzaLogica: Float,
        val testo: List<Rilevamento>,
        var qr: List<Rilevamento>? = null,
    )

    private val appContext = context.applicationContext
    private val chiuso = AtomicBoolean(false)
    private val coda = Executors.newSingleThreadExecutor { task ->
        Thread(task, "virgola-pdf-link").apply { priority = Thread.NORM_PRIORITY - 1 }
    }
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LinkedHashMap<Int, CachePagina>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, CachePagina>?): Boolean =
            size > MAX_PAGINE_IN_CACHE
    }

    /**
     * Cerca il collegamento sotto il tocco. Prima controlla il testo (economico), poi i QR
     * rasterizzando solo quella pagina. La callback viene sempre consegnata sul thread principale.
     */
    fun cerca(
        paginaPdf: Int,
        xLogico: Float,
        yLogico: Float,
        altezzaLogica: Float,
        callback: (Rilevamento?) -> Unit,
    ) {
        if (chiuso.get()) return
        try {
            coda.execute {
                val trovato = runCatching {
                    val pagina = cache[paginaPdf]?.takeIf { kotlin.math.abs(it.altezzaLogica - altezzaLogica) < 0.5f }
                        ?: caricaPagina(paginaPdf, altezzaLogica).also { cache[paginaPdf] = it }

                    // Se il tocco cade su un URL testuale non serve rasterizzare né decodificare la pagina.
                    pagina.testo.firstOrNull { it.area.contains(xLogico, yLogico) } ?: run {
                        val codici = pagina.qr ?: leggiQr(paginaPdf, altezzaLogica).also { pagina.qr = it }
                        codici.firstOrNull { it.area.contains(xLogico, yLogico) }
                    }
                }.onFailure {
                    Log.w(TAG, "Riconoscimento link/QR non riuscito nella pagina $paginaPdf", it)
                }.getOrNull()

                main.post { if (!chiuso.get()) callback(trovato) }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // La sessione del libro è stata chiusa mentre il tocco veniva accodato.
        }
    }

    private fun caricaPagina(indice: Int, altezzaLogica: Float): CachePagina =
        CachePagina(altezzaLogica, leggiUrl(indice, altezzaLogica))

    private fun leggiUrl(indice: Int, altezzaLogica: Float): List<Rilevamento> {
        if (!file.isFile || !file.canRead()) return emptyList()
        if (!PDFBoxResourceLoader.isReady()) PDFBoxResourceLoader.init(appContext)

        return PDDocument.load(file, MemoryUsageSetting.setupTempFileOnly()).use { documento ->
            if (indice !in 0 until documento.numberOfPages) return@use emptyList()
            val pagina = documento.getPage(indice)
            val riquadro = pagina.cropBox
            val ruotata = Math.floorMod(pagina.rotation, 360) in listOf(90, 270)
            val larghezzaPunti = (if (ruotata) riquadro.height else riquadro.width).coerceAtLeast(1f)
            val altezzaPunti = (if (ruotata) riquadro.width else riquadro.height).coerceAtLeast(1f)
            val scalaX = Foglio.LARGHEZZA / larghezzaPunti
            val scalaY = altezzaLogica / altezzaPunti

            val stripper = object : PDFTextStripper() {
                val trovati = ArrayList<Rilevamento>()

                override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                    val caratteri = costruisciRiga(textPositions, scalaX, scalaY)
                    if (caratteri.isEmpty()) return
                    val testo = buildString(caratteri.size) { caratteri.forEach { append(it.valore) } }

                    URL_PATTERN.findAll(testo).forEach { match ->
                        val grezzo = testo.substring(match.range.first, match.range.last + 1).trimEnd(*PUNTEGGIATURA_FINALE.toCharArray())
                        val uri = normalizzaUrl(grezzo) ?: return@forEach
                        val aree = caratteri.subList(match.range.first, match.range.last + 1).mapNotNull { it.area }
                        if (aree.isEmpty()) return@forEach
                        val area = RectF(aree.first())
                        for (altraArea in aree.drop(1)) area.union(altraArea)
                        // Un piccolo margine rende il link più facile da toccare con il dito senza
                        // farlo invadere tutta la riga vicina.
                        area.inset(-4f, -3f)
                        trovati += Rilevamento(grezzo, uri, area, codiceQr = false)
                    }
                }
            }.apply {
                setSortByPosition(true)
                setStartPage(indice + 1)
                setEndPage(indice + 1)
                setSuppressDuplicateOverlappingText(true)
            }

            stripper.getText(documento)
            eliminaDuplicati(stripper.trovati)
        }
    }

    private fun costruisciRiga(
        posizioni: List<TextPosition>,
        scalaX: Float,
        scalaY: Float,
    ): List<CarattereConArea> {
        val risultato = ArrayList<CarattereConArea>()
        var precedente: TextPosition? = null

        for (posizione in posizioni) {
            val unicode = posizione.unicode ?: continue
            if (unicode.isEmpty()) continue

            precedente?.let { prima ->
                val spazio = posizione.x - (prima.x + prima.width)
                val soglia = max(1.25f, prima.widthOfSpace * 0.35f)
                if (spazio > soglia) risultato += CarattereConArea(' ', null)
            }

            val area = RectF(
                posizione.x * scalaX,
                posizione.y * scalaY,
                (posizione.x + max(posizione.width, 0.5f)) * scalaX,
                (posizione.y + max(posizione.height, 0.5f)) * scalaY,
            )
            unicode.forEach { carattere ->
                risultato += CarattereConArea(carattere, if (carattere.isWhitespace()) null else RectF(area))
            }
            precedente = posizione
        }
        return risultato
    }

    private fun leggiQr(indice: Int, altezzaLogica: Float): List<Rilevamento> {
        val bitmap = MotorePdfLibro.renderizzaDiretta(file, indice, LARGHEZZA_QR) ?: return emptyList()
        return try {
            val pixel = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixel, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val luminanza = RGBLuminanceSource(bitmap.width, bitmap.height, pixel)
            val immagine = BinaryBitmap(HybridBinarizer(luminanza))
            val risultati = runCatching {
                QRCodeMultiReader().decodeMultiple(
                    immagine,
                    mapOf(DecodeHintType.TRY_HARDER to true),
                ).toList()
            }.getOrNull().orEmpty()

            risultati.mapNotNull { risultato ->
                val contenuto = risultato.text?.trim().orEmpty()
                if (contenuto.isEmpty()) return@mapNotNull null
                val punti = risultato.resultPoints.orEmpty()
                if (punti.isEmpty()) return@mapNotNull null

                val left = punti.minOf { it.x }.coerceIn(0f, bitmap.width.toFloat())
                val top = punti.minOf { it.y }.coerceIn(0f, bitmap.height.toFloat())
                val right = punti.maxOf { it.x }.coerceIn(0f, bitmap.width.toFloat())
                val bottom = punti.maxOf { it.y }.coerceIn(0f, bitmap.height.toFloat())

                // I ResultPoint di ZXing descrivono i centri dei finder pattern, non il bordo completo:
                // allarghiamo il rettangolo di un margine proporzionale alla distanza tra i punti.
                val margine = max(24f, max(right - left, bottom - top) * 0.22f)
                val area = RectF(
                    (left - margine).coerceAtLeast(0f) * Foglio.LARGHEZZA / bitmap.width,
                    (top - margine).coerceAtLeast(0f) * altezzaLogica / bitmap.height,
                    (right + margine).coerceAtMost(bitmap.width.toFloat()) * Foglio.LARGHEZZA / bitmap.width,
                    (bottom + margine).coerceAtMost(bitmap.height.toFloat()) * altezzaLogica / bitmap.height,
                )
                Rilevamento(contenuto, normalizzaUrl(contenuto), area, codiceQr = true)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun eliminaDuplicati(voci: List<Rilevamento>): List<Rilevamento> {
        val risultato = ArrayList<Rilevamento>()
        for (voce in voci) {
            if (risultato.none { it.uriWeb == voce.uriWeb && it.area == voce.area }) risultato += voce
        }
        return risultato
    }

    private fun normalizzaUrl(valore: String): Uri? {
        val pulito = valore.trim().trimEnd(*PUNTEGGIATURA_FINALE.toCharArray())
        if (pulito.isEmpty() || pulito.any(Char::isWhitespace)) return null
        val pronto = when {
            pulito.startsWith("https://", true) || pulito.startsWith("http://", true) -> pulito
            pulito.startsWith("www.", true) -> "https://$pulito"
            DOMAIN_PATTERN.matches(pulito.substringBefore('/')) -> "https://$pulito"
            else -> return null
        }
        return runCatching { Uri.parse(pronto) }.getOrNull()?.takeIf {
            (it.scheme.equals("https", true) || it.scheme.equals("http", true)) &&
                !it.host.isNullOrBlank() &&
                it.userInfo == null
        }
    }

    override fun close() {
        if (!chiuso.compareAndSet(false, true)) return
        cache.clear()
        coda.shutdownNow()
    }

    companion object {
        private const val TAG = "VirgolaPdfLink"
        private const val LARGHEZZA_QR = 1600
        private const val MAX_PAGINE_IN_CACHE = 48
        private const val PUNTEGGIATURA_FINALE = ".,;:!?)]}>"
        private val URL_PATTERN = Regex(
            """(?i)(?:https?://|www\.)[^\s<>"']+|(?<![@\w])(?:[a-z0-9](?:[a-z0-9-]{0,62}[a-z0-9])?\.)+[a-z]{2,}(?::\d+)?(?:/[^\s<>"']*)?""",
        )
        private val DOMAIN_PATTERN = Regex(
            """(?i)(?:[a-z0-9](?:[a-z0-9-]{0,62}[a-z0-9])?\.)+[a-z]{2,}(?::\d+)?""",
        )
    }
}
