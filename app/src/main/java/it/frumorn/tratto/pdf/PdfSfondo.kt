package it.frumorn.tratto.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.LruCache
import it.frumorn.tratto.data.Foglio
import java.io.Closeable
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Disegna le pagine del PDF allegato a una nota, come sfondo sotto i tratti.
 *
 * PdfRenderer non e' thread-safe e apre una pagina alla volta: tutto passa da un unico thread.
 * Le immagini stanno in una cache per (pagina, larghezza) arrotondata a gradini, cosi' durante lo zoom
 * si riusa l'immagine piu' vicina finche' non arriva quella nitida.
 *
 * La cache e' una sola per tutta l'app, con un limite proporzionale alla memoria del dispositivo: un libro
 * aperto in piu' viste (pagina di sinistra, di destra, appunti) non moltiplica piu' la memoria usata. Le pagine
 * non piu' visibili non vengono rese: una richiesta che nessuno ridisegna da un momento e' scartata.
 */
class PdfSfondo(file: File, private val pronto: () -> Unit, private val errorePagina: (Int) -> Unit = {}) : Closeable {
    sealed interface Collegamento {
        data class Interno(val pagina: Int, val x: Float, val y: Float, val zoom: Float) : Collegamento
        data class Esterno(val uri: Uri) : Collegamento
    }
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer: PdfRenderer = try {
        PdfRenderer(fd)
    } catch (e: Exception) {
        // Se il PDF non si apre il descrittore va chiuso subito, altrimenti resta aperto fino alla GC.
        runCatching { fd.close() }
        throw e
    }
    private val esecutore = Executors.newSingleThreadExecutor { r -> Thread(r, "tratto-pdf").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val inCorso = HashSet<String>()
    /** Ultimo istante in cui una chiave mancante e' stata chiesta dal disegno: se e' passato troppo, nessuno la guarda piu'. */
    private val ultimaRichiesta = ConcurrentHashMap<String, Long>()
    private val prefisso = file.absolutePath + "@" + file.lastModified() + "/"
    @Volatile private var chiuso = false

    val pagine: Int
        get() = runCatching { if (chiuso) 0 else renderer.pageCount }.getOrDefault(0)

    private fun chiave(pagina: Int, gradino: Int) = "$prefisso$pagina/$gradino"

    /**
     * Cerca un collegamento nella pagina PDF. PdfRenderer espone i link incorporati da Android 15 (API 35);
     * tutte le operazioni sul renderer restano serializzate sul suo executor dedicato.
     */
    fun collegamento(pagina: Int, x: Float, y: Float, pronto: (Collegamento?) -> Unit) {
        if (!collegamentiDisponibili || chiuso || pagina !in 0 until pagine) {
            pronto(null)
            return
        }
        runCatching {
            esecutore.execute {
                val risultato = runCatching { cercaCollegamento(pagina, x, y) }.getOrNull()
                if (!chiuso) runCatching { pronto(risultato) }
            }
        }
    }

    @android.annotation.TargetApi(35)
    private fun cercaCollegamento(pagina: Int, x: Float, y: Float): Collegamento? =
        renderer.openPage(pagina).use { p ->
            // Le pagine dell'editor sono larghe 1000 unita'; PdfRenderer espone le coordinate in punti PDF.
            val puntiPerUnita = p.width.toFloat() / Foglio.LARGHEZZA
            val xPunti = x * puntiPerUnita
            val yPunti = y * puntiPerUnita
            val interno = p.gotoLinks.firstOrNull { link -> link.bounds.any { it.contains(xPunti, yPunti) } }
            if (interno != null) {
                val d = interno.destination
                if (d.pageNumber !in 0 until renderer.pageCount) return@use null
                // Le destinazioni Android sono in punti PDF (origine in alto a sinistra); il foglio usa 1000 unita' di larghezza.
                val (xDoc, yDoc) = renderer.openPage(d.pageNumber).use { destinazione ->
                    val unitaPerPunto = Foglio.LARGHEZZA / destinazione.width.toFloat()
                    d.xCoordinate * unitaPerPunto to d.yCoordinate * unitaPerPunto
                }
                return@use Collegamento.Interno(d.pageNumber, xDoc, yDoc, d.zoom)
            }
            p.linkContents.firstOrNull { link -> link.bounds.any { it.contains(xPunti, yPunti) } }
                ?.let { Collegamento.Esterno(it.uri) }
        }

    /** Attende un rendering destinato a miniature/anteprime (da chiamare solo su thread di lavoro). */
    fun immagineAttesa(pagina: Int, larghezzaPx: Int, timeoutMs: Long = 4000L): Bitmap? {
        val scadenza = SystemClock.uptimeMillis() + timeoutMs.coerceAtLeast(0L)
        while (!chiuso && SystemClock.uptimeMillis() <= scadenza && !Thread.currentThread().isInterrupted) {
            immagine(pagina, larghezzaPx)?.let { return it }
            try { Thread.sleep(24L) } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }
        }
        return if (!chiuso) immagine(pagina, larghezzaPx) else null
    }

    /** Restituisce subito l'immagine migliore disponibile e, se serve, ne chiede una piu' nitida. */
    fun immagine(pagina: Int, larghezzaPx: Int): Bitmap? {
        if (chiuso) return null
        val gradino = gradino(larghezzaPx)
        val esatta = chiave(pagina, gradino)
        cache.get(esatta)?.let { return it }
        ultimaRichiesta[esatta] = SystemClock.uptimeMillis()
        richiedi(pagina, gradino, esatta)
        // Nel frattempo la piu' nitida gia' pronta per questa pagina (senza copiare la cache a ogni fotogramma).
        for (i in GRADINI.indices.reversed()) {
            val g = GRADINI[i]
            if (g == gradino) continue
            cache.get(chiave(pagina, g))?.let { return it }
        }
        return null
    }

    private fun richiedi(pagina: Int, larghezza: Int, chiave: String) {
        if (chiuso) return
        synchronized(inCorso) { if (!inCorso.add(chiave)) return }
        val avviato = runCatching {
            esecutore.execute {
                try {
                    if (chiuso) return@execute
                    // Durante uno zoom o uno scorrimento veloce si accodano molte scale che non servono piu'.
                    // Chi ha chiesto la pagina non ha ancora ricevuto nulla: si avvisa la vista perche' ridisegni e richieda di nuovo,
                    // altrimenti la pagina resterebbe bianca finche' l'utente non tocca lo schermo.
                    val chiesta = ultimaRichiesta[chiave] ?: return@execute
                    if (SystemClock.uptimeMillis() - chiesta > SCADENZA_RICHIESTA_MS) {
                        if (!chiuso) runCatching { pronto() }
                        return@execute
                    }
                    val bmp = renderer.openPage(pagina).use { p ->
                        val h = (larghezza.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                        Bitmap.createBitmap(larghezza, h, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(Color.WHITE)
                            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                    if (!chiuso) cache.put(chiave, bmp)
                    ultimaRichiesta.remove(chiave)
                    if (!chiuso) runCatching { pronto() }
                } catch (_: Exception) {
                    // La pagina non si riesce a disegnare: chi mostra il PDF può spiegarlo invece di attendere all'infinito.
                    if (!chiuso) runCatching { errorePagina(pagina) }
                } finally {
                    synchronized(inCorso) { inCorso.remove(chiave) }
                }
            }
        }.isSuccess
        if (!avviato) {
            // Il renderer e' stato chiuso mentre si chiedeva l'immagine: nessun crash, si riprova alla riapertura.
            synchronized(inCorso) { inCorso.remove(chiave) }
            ultimaRichiesta.remove(chiave)
        }
    }

    /** Chiude renderer e descrittore una volta sola, anche se chiamata da piu' thread insieme. */
    @Synchronized
    override fun close() {
        if (chiuso) return
        chiuso = true
        // Le immagini di questo PDF non servono piu': si liberano subito invece di aspettare che la cache le scarti.
        cache.snapshot().keys.filter { it.startsWith(prefisso) }.forEach { cache.remove(it) }
        ultimaRichiesta.clear()
        synchronized(inCorso) { inCorso.clear() }
        // La chiusura vera avviene sull'executor dopo le richieste gia' in coda (che vedono "chiuso" e escono subito).
        val chiudi = Runnable {
            runCatching { renderer.close() }
            runCatching { fd.close() }
        }
        val inviata = runCatching { esecutore.execute(chiudi) }.isSuccess
        if (!inviata) chiudi.run()
        esecutore.shutdown()
    }

    companion object {
        /** Le API dei link PDF sono disponibili da Android 15 e su dispositivi con S Extension 13+. */
        val collegamentiDisponibili: Boolean
            get() = Build.VERSION.SDK_INT >= 35 ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13)

        private const val SCADENZA_RICHIESTA_MS = 800L

        /** Un sesto della memoria dell'app (tra 32 e 192 MB): condiviso da tutti i PDF aperti. */
        private val BUDGET = (Runtime.getRuntime().maxMemory() / 6).coerceIn(32L shl 20, 192L shl 20).toInt()

        /** Larghezza massima di un'immagine: una pagina non deve occupare piu' di un terzo della cache. */
        private val LIMITE_PX = min(3000, sqrt(BUDGET / 3.0 / (4 * 1.42)).toInt()).coerceAtLeast(900)

        private val cache = object : LruCache<String, Bitmap>(BUDGET) {
            override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
        }

        private val GRADINI: List<Int> = ArrayList<Int>().also { l ->
            var g = 300
            while (true) {
                l += g
                if (g >= LIMITE_PX) break
                g = min((g * 1.5f).toInt(), LIMITE_PX)
            }
        }

        /** Larghezze a gradini (x1.5), limitate in base alla memoria disponibile. */
        fun gradino(px: Int): Int {
            var g = 300
            while (g < px && g < LIMITE_PX) g = (g * 1.5f).toInt()
            return g.coerceAtMost(LIMITE_PX)
        }

        /** Libera tutte le immagini di PDF in memoria (l'app e' in secondo piano e il sistema ha poca memoria). */
        fun liberaCache() = cache.evictAll()

        /** Dimensioni delle pagine (larghezza, altezza in punti) per creare la nota. */
        fun dimensioni(file: File): List<Pair<Float, Float>> =
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    (0 until r.pageCount).map { i -> r.openPage(i).use { it.width.toFloat() to it.height.toFloat() } }
                }
            }
    }
}
