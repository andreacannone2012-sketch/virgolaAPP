package it.frumorn.tratto.ui.libri.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.util.Log
import android.view.View
import it.frumorn.tratto.editor.FoglioView
import java.util.LinkedHashMap
import kotlin.math.roundToInt

/**
 * Livello visivo dedicato al PDF. Non gestisce input né annotazioni: disegna solo le pagine originali.
 *
 * Riceve la trasformazione dal FoglioView dell'AnnotationLayer, così PDF e annotazioni usano la stessa
 * matrice pagina-schermo. Il renderer è condiviso dalle superfici sinistra/destra dello stesso libro.
 */
class LivelloPdfLibro(
    context: Context,
    private val motore: MotorePdfLibro,
    /** Avvisa chi mostra l'errore quando una pagina non si riesce a disegnare. */
    private val alFallirePagina: (Int) -> Unit = {},
) : View(context) {

    private data class ChiaveBitmap(val paginaPdf: Int, val larghezza: Int)

    private var foglio: FoglioView? = null
    private val bitmaps = LinkedHashMap<ChiaveBitmap, Bitmap>(8, 0.75f, true)
    private val richieste = HashSet<ChiaveBitmap>()
    private val fallite = HashSet<ChiaveBitmap>()
    private val matrice = Matrix()
    private val rett = RectF()
    private val densita = resources.displayMetrics.density

    private val carta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val caricamento = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55777777
        style = Paint.Style.STROKE
        strokeWidth = 2f * densita
    }

    fun collega(superficie: FoglioView) {
        foglio = superficie
        invalidate()
    }

    /** Riprova solo le pagine che hanno avuto un errore di rendering. */
    fun riprovaRendering() {
        fallite.clear()
        invalidate()
    }

    fun liberaRiferimenti() {
        foglio = null
        bitmaps.clear()
        richieste.clear()
        fallite.clear()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val principale = foglio ?: return
        canvas.drawColor(principale.coloreScrivania)
        disegnaPagine(canvas, principale)

        // Quando lo spread è ingrandito, una pagina può sconfinare nel pannello vicino.
        // Il PDF compagno viene disegnato con lo stesso offset già usato dal livello annotazioni.
        val compagna = principale.compagno
        if (compagna != null) {
            val entra = if (principale.dorso > 0) {
                compagna.tx < 0f
            } else {
                compagna.tx + FoglioView.LARGHEZZA * compagna.scala > width
            }
            if (entra) {
                val salvato = canvas.save()
                canvas.translate(
                    if (principale.dorso > 0) width.toFloat() else -width.toFloat(),
                    0f,
                )
                disegnaPagine(canvas, compagna)
                canvas.restoreToCount(salvato)
            }
        }
    }

    private fun disegnaPagine(canvas: Canvas, superficie: FoglioView) {
        val documento = superficie.documento ?: return
        for (indice in superficie.pagineVisibili()) {
            val pagina = documento.pagine.getOrNull(indice) ?: continue
            val pdf = pagina.pagina.pdfPagina
            superficie.paginaASchermo(indice, matrice)
            rett.set(0f, 0f, FoglioView.LARGHEZZA, pagina.pagina.altezza)
            matrice.mapRect(rett)
            if (rett.width() <= 1f || rett.height() <= 1f) continue

            carta.color = if (pagina.pagina.colore != 0) pagina.pagina.colore else superficie.colorePagina
            canvas.drawRect(rett, carta)

            if (pdf < 0) continue
            // La bitmap segue la dimensione effettiva sullo schermo: durante lo zoom si
            // richiede una rasterizzazione più grande, invece di ingrandire all'infinito
            // quella creata al fit iniziale.
            val larghezza = larghezzaCache((rett.width() * FATTORE_OVERSAMPLING).roundToInt())
            val chiave = ChiaveBitmap(pdf, larghezza)
            val bitmapEsatta = bitmaps[chiave]?.takeUnless { it.isRecycled }
            val bitmap = bitmapEsatta ?: bitmapDisponibile(pdf, larghezza)
            if (bitmap != null && !bitmap.isRecycled) {
                canvas.drawBitmap(bitmap, null, rett, bitmapPaint)
            } else {
                canvas.drawCircle(rett.centerX(), rett.centerY(), 12f * densita, caricamento)
            }
            // Durante il pinch non avviamo rasterizzazioni: PdfRenderer lavora su una
            // coda seriale e richieste a ogni variazione di scala si accumulerebbero,
            // facendo laggare proprio il gesto. La bitmap corrente viene scalata dalla GPU;
            // quando il gesto termina FoglioView invalida la vista e richiediamo la qualità finale.
            if (bitmapEsatta == null && !superficie.pizzicando) richiedi(chiave)
        }
    }

    /**
     * Riusa la bitmap più nitida già disponibile per la stessa pagina mentre prepara la
     * risoluzione richiesta. Una bitmap più grande viene preferita perché può essere ridotta
     * senza perdita visibile; se non esiste, si usa la più grande tra quelle inferiori.
     */
    private fun bitmapDisponibile(pagina: Int, larghezzaRichiesta: Int): Bitmap? {
        val candidate = bitmaps.entries
            .asSequence()
            .filter { it.key.paginaPdf == pagina && !it.value.isRecycled }
            .toList()
        return candidate
            .filter { it.key.larghezza >= larghezzaRichiesta }
            .minByOrNull { it.key.larghezza }
            ?.value
            ?: candidate.maxByOrNull { it.key.larghezza }?.value
    }

    private fun richiedi(chiave: ChiaveBitmap) {
        if (chiave in richieste || chiave in fallite) return
        richieste += chiave
        motore.richiediPagina(chiave.paginaPdf, chiave.larghezza) { risultato ->
            richieste -= chiave
            when (risultato) {
                is PaginaPdfRenderizzata.Pronta -> {
                    bitmaps[chiave] = risultato.bitmap
                    while (bitmaps.size > MAX_BITMAP_LOCALI) {
                        val prima = bitmaps.entries.iterator()
                        if (prima.hasNext()) {
                            prima.next()
                            prima.remove()
                        } else break
                    }
                }
                is PaginaPdfRenderizzata.Fallita -> {
                    fallite += chiave
                    Log.w("VirgolaLibro", "Rendering pagina PDF ${chiave.paginaPdf} non riuscito", risultato.errore)
                    alFallirePagina(chiave.paginaPdf)
                }
            }
            if (isAttachedToWindow) invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        // Il distacco temporaneo di AndroidView non deve svuotare la cache: il callback di
        // rendering può completarsi mentre la vista è staccata. Le risorse si liberano in
        // liberaRiferimenti() quando la sessione del libro termina davvero.
        super.onDetachedFromWindow()
    }

    private fun larghezzaCache(richiesta: Int): Int {
        // Gradini progressivi (x1,5): durante un pinch si evita di accodare decine di
        // rendering quasi identici. La quantizzazione finale coincide con quella del motore.
        var larghezza = 384
        val obiettivo = richiesta.coerceIn(384, MAX_LARGHEZZA_RENDER)
        while (larghezza < obiettivo && larghezza < MAX_LARGHEZZA_RENDER) {
            larghezza = (larghezza * 1.5f).roundToInt().coerceAtMost(MAX_LARGHEZZA_RENDER)
        }
        return (((larghezza + 63) / 64) * 64).coerceAtMost(MAX_LARGHEZZA_RENDER)
    }

    companion object {
        private const val MAX_BITMAP_LOCALI = 6
        private const val FATTORE_OVERSAMPLING = 1.25f
        // MotorePdfLibro accetta larghezze fino a 4096 px.
        private const val MAX_LARGHEZZA_RENDER = 4096
    }
}
