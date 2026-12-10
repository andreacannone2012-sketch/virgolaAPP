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
            // La risoluzione è basata sulla pagina adattata, non sullo zoom corrente.
            // Così pinch e trascinamenti riusano la stessa bitmap senza rifare il PDF.
            val larghezzaBase = FoglioView.LARGHEZZA * superficie.scalaMin()
            val larghezza = larghezzaCache((larghezzaBase * FATTORE_OVERSAMPLING).roundToInt())
            val chiave = ChiaveBitmap(pdf, larghezza)
            val bitmap = bitmaps[chiave]
            if (bitmap != null && !bitmap.isRecycled) {
                canvas.drawBitmap(bitmap, null, rett, bitmapPaint)
            } else {
                canvas.drawCircle(rett.centerX(), rett.centerY(), 12f * densita, caricamento)
                richiedi(chiave)
            }
        }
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
        val sicura = richiesta.coerceIn(64, MAX_LARGHEZZA_RENDER)
        return (((sicura + 63) / 64) * 64).coerceAtMost(4096)
    }

    companion object {
        private const val MAX_BITMAP_LOCALI = 6
        private const val FATTORE_OVERSAMPLING = 1.25f
        private const val MAX_LARGHEZZA_RENDER = 2560
    }
}
