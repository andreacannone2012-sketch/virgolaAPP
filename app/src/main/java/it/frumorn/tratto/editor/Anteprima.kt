package it.frumorn.tratto.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import it.frumorn.tratto.data.Archivio
import it.frumorn.tratto.data.Oggetto
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.pdf.PdfSfondo
import it.frumorn.tratto.ui.libri.reader.MotorePdfLibro
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Crea la copertina di una nota (la prima pagina, rimpicciolita) per la libreria. */
object Anteprima {
    const val LARGHEZZA_PX = 420

    /**
     * Genera un'anteprima verificata. Il file temporaneo ha un nome univoco: la chiusura dell'editor,
     * la libreria e la rigenerazione iniziale non possono sovrascriversi a vicenda.
     */
    fun crea(archivio: Archivio, doc: Documento, pdf: PdfSfondo?): Boolean {
        val p = doc.pagine.firstOrNull() ?: return false

        // Per le copertine non dipendiamo dal renderer asincrono della schermata di lettura:
        // apriamo il PDF una volta, rasterizziamo la pagina corretta e poi sovrapponiamo gli appunti.
        val sfondoDiretto = if (p.pagina.pdfPagina >= 0) {
            renderPdfDiretto(archivio.filePdf(doc.info.id), p.pagina.pdfPagina, LARGHEZZA_PX)
        } else null

        if (p.pagina.pdfPagina >= 0 && sfondoDiretto == null) {
            val motore = pdf
            if (motore == null || motore.immagineAttesa(p.pagina.pdfPagina, LARGHEZZA_PX, timeoutMs = 8_000L) == null) {
                android.util.Log.w("Anteprima", "Rendering PDF non riuscito per ${doc.info.id}, pagina ${p.pagina.pdfPagina}")
                return false
            }
        }

        val bmp = try {
            runCatching { disegna(doc, p, pdf, LARGHEZZA_PX, sfondoDiretto) }.getOrNull()
        } finally {
            sfondoDiretto?.recycle()
        } ?: return false
        val file = archivio.fileAnteprima(doc.info.id)
        val cartella = file.parentFile
        if (cartella?.exists() != true && cartella?.mkdirs() != true) {
            bmp.recycle()
            return false
        }
        val tmp = File(cartella, "anteprima-${UUID.randomUUID()}.tmp")
        val riuscita = try {
            FileOutputStream(tmp).use { out ->
                check(bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 84, out)) { "Compressione anteprima non riuscita" }
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
            valida(file)
        } catch (e: Exception) {
            android.util.Log.e("Anteprima", "Impossibile salvare la copertina di ${doc.info.id}", e)
            false
        } finally {
            tmp.delete()
            bmp.recycle()
        }
        if (!riuscita) file.delete()
        return riuscita
    }

    /** Rasterizza una pagina PDF direttamente, senza passare dalla coda asincrona del lettore. */
    internal fun renderPdfDiretto(file: File, numeroPagina: Int, larghezza: Int): Bitmap? =
        MotorePdfLibro.renderizzaDiretta(file, numeroPagina, larghezza)


    /** Verifica che il WebP sia davvero decodificabile, non solo che abbia un'intestazione plausibile. */
    fun valida(file: File): Boolean {
        if (!file.isFile || file.length() <= 0L) return false
        return runCatching {
            val opzioni = BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                inSampleSize = 8
            }
            val prova = BitmapFactory.decodeFile(file.path, opzioni) ?: return false
            val valida = prova.width > 0 && prova.height > 0
            prova.recycle()
            valida
        }.getOrDefault(false)
    }

    /** Una pagina qualsiasi rimpicciolita a [larghezza] pixel: carta, sfondo, oggetti e tratti. */
    fun disegna(
        doc: Documento,
        p: PaginaViva,
        pdf: PdfSfondo?,
        larghezza: Int,
        sfondoPdfDiretto: Bitmap? = null,
    ): Bitmap {
        doc.caricaTratti(p)
        if (doc.info.lavagna) return disegnaLavagna(doc, p, larghezza)
        val s = larghezza / FoglioView.LARGHEZZA
        val w = larghezza
        val h = (p.pagina.altezza * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(if (p.pagina.colore != 0) p.pagina.colore else Color.WHITE)
        val sfondoPdf = sfondoPdfDiretto ?: if (p.pagina.pdfPagina >= 0) pdf?.immagine(p.pagina.pdfPagina, w) else null
        if (sfondoPdf != null) {
            c.drawBitmap(sfondoPdf, null, android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            disegnaModello(c, p.pagina.sfondo, s, p.pagina.altezza)
        }
        val m = Matrix().apply { setScale(s, s) }
        val renderer = CanvasStrokeRenderer.create()
        c.save()
        c.concat(m)
        // Immagini e caselle di testo sotto i tratti, come nell'editor.
        val oggetti = synchronized(p) { ArrayList(p.oggetti) }
        disegnaOggetti(c, oggetti, w.toFloat()) { doc.fileImmagine(it) }
        synchronized(p) {
            for (passata in 0..1) for (t in p.tratti) {
                if ((t.penna == it.frumorn.tratto.data.Penna.EVIDENZIATORE) != (passata == 0)) continue
                p.stroke(t)?.let { renderer.draw(c, it, m) }
            }
        }
        c.restore()
        return bmp
    }

    /**
     * La lavagna infinita: si inquadra tutto il contenuto (tratti e oggetti, anche fuori dalla
     * pagina), con le proporzioni di una pagina A4 e i puntini della tela sullo sfondo.
     */
    private fun disegnaLavagna(doc: Documento, p: PaginaViva, larghezza: Int): Bitmap {
        val tratti = synchronized(p) { ArrayList(p.tratti) }
        val oggetti = synchronized(p) { ArrayList(p.oggetti) }
        val area = Lavagna.areaContenuto(
            tratti.map(Lavagna::scatola),
            oggetti.map { o -> DisegnoOggetti.riquadro(o).let { floatArrayOf(it.left, it.top, it.right, it.bottom) } },
            proporzioni = true,
        )
        val s = larghezza / (area[2] - area[0])
        val w = larghezza
        val h = ((area[3] - area[1]) * s).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(if (p.pagina.colore != 0) p.pagina.colore else Color.WHITE)
        disegnaSfondoLavagna(c, p.pagina.sfondo, area, s)
        val m = Matrix().apply { setScale(s, s); postTranslate(-area[0] * s, -area[1] * s) }
        val renderer = CanvasStrokeRenderer.create()
        c.save()
        c.concat(m)
        disegnaOggetti(c, oggetti, w.toFloat()) { doc.fileImmagine(it) }
        synchronized(p) {
            for (passata in 0..1) for (t in p.tratti) {
                if ((t.penna == it.frumorn.tratto.data.Penna.EVIDENZIATORE) != (passata == 0)) continue
                p.stroke(t)?.let { renderer.draw(c, it, m) }
            }
        }
        c.restore()
        return bmp
    }

    /** Sfondo della lavagna nell'anteprima: [area] e' il riquadro di tela mostrato e [s] i pixel per unita'. */
    private fun disegnaSfondoLavagna(c: Canvas, sfondo: Sfondo, area: FloatArray, s: Float) {
        val tinta = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0DDD2.toInt() }
        val righe = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0DDD2.toInt(); strokeWidth = 1f }
        val w = c.width.toFloat(); val h = c.height.toFloat()
        when (Lavagna.sfondoValido(sfondo)) {
            Sfondo.PUNTINI -> {
                val passo = Lavagna.PASSO
                var y = kotlin.math.floor(area[1] / passo) * passo
                while (y <= area[3]) {
                    var x = kotlin.math.floor(area[0] / passo) * passo
                    while (x <= area[2]) {
                        c.drawCircle((x - area[0]) * s, (y - area[1]) * s, 1f, tinta)
                        x += passo
                    }
                    y += passo
                }
            }
            Sfondo.RIGHE -> if (Lavagna.PASSO_RIGHE * s >= 2f) {
                var y = kotlin.math.floor(area[1] / Lavagna.PASSO_RIGHE) * Lavagna.PASSO_RIGHE
                while (y <= area[3]) { val py = (y - area[1]) * s; c.drawLine(0f, py, w, py, righe); y += Lavagna.PASSO_RIGHE }
            }
            Sfondo.QUADRETTI -> if (Lavagna.PASSO_QUADRETTI * s >= 2f) {
                var x = kotlin.math.floor(area[0] / Lavagna.PASSO_QUADRETTI) * Lavagna.PASSO_QUADRETTI
                while (x <= area[2]) { val px = (x - area[0]) * s; c.drawLine(px, 0f, px, h, righe); x += Lavagna.PASSO_QUADRETTI }
                var y = kotlin.math.floor(area[1] / Lavagna.PASSO_QUADRETTI) * Lavagna.PASSO_QUADRETTI
                while (y <= area[3]) { val py = (y - area[1]) * s; c.drawLine(0f, py, w, py, righe); y += Lavagna.PASSO_QUADRETTI }
            }
            else -> Unit
        }
    }

    /**
     * Disegna gli oggetti su un canvas qualsiasi (anche senza GPU) gia' in unita' di pagina, per una
     * pagina larga [pxPagina] pixel: le immagini si decodificano adesso alla grandezza giusta e il
     * testo si impagina da capo, perche' si e' fuori dal thread principale.
     */
    fun disegnaOggetti(c: Canvas, oggetti: List<Oggetto>, pxPagina: Float, file: (String) -> File) {
        if (oggetti.isEmpty()) return
        val decodificate = ArrayList<Bitmap>()
        try {
            DisegnoOggetti.disegna(
                c, oggetti,
                immagine = { im ->
                    ImmaginiEditor.decodifica(file(im.file), DisegnoOggetti.pixelPer(im.larghezza, pxPagina), hardware = false)
                        ?.also { decodificate += it }
                },
                impaginato = { Impaginazione.impagina(it) },
            )
        } finally {
            // Su un canvas accelerato (RenderNode) la bitmap serve fino al disegno vero: la libera il GC.
            if (!c.isHardwareAccelerated) decodificate.forEach { it.recycle() }
        }
    }

    private fun disegnaModello(c: Canvas, sfondo: Sfondo, s: Float, altezza: Float) {
        // Stesso colore caldo delle righe nell'editor e nell'esportazione (paperLine).
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0DDD2.toInt(); strokeWidth = 1f }
        when (sfondo) {
            Sfondo.RIGHE -> {
                var y = FoglioView.RIGHE_INIZIO
                while (y < altezza - 40f) { c.drawLine(60f * s, y * s, (FoglioView.LARGHEZZA - 60f) * s, y * s, p); y += FoglioView.PASSO_RIGHE }
            }
            Sfondo.QUADRETTI -> {
                var x = FoglioView.PASSO_QUADRETTI
                while (x < FoglioView.LARGHEZZA) { c.drawLine(x * s, 0f, x * s, altezza * s, p); x += FoglioView.PASSO_QUADRETTI }
                var y = FoglioView.PASSO_QUADRETTI
                while (y < altezza) { c.drawLine(0f, y * s, FoglioView.LARGHEZZA * s, y * s, p); y += FoglioView.PASSO_QUADRETTI }
            }
            Sfondo.PUNTINI -> {
                var y = FoglioView.PASSO_QUADRETTI
                while (y < altezza) {
                    var x = FoglioView.PASSO_QUADRETTI
                    while (x < FoglioView.LARGHEZZA) { c.drawCircle(x * s, y * s, 1f, p); x += FoglioView.PASSO_QUADRETTI }
                    y += FoglioView.PASSO_QUADRETTI
                }
            }
            Sfondo.CORNELL, Sfondo.AGENDA, Sfondo.PLANNER -> {
                val l = it.frumorn.tratto.pdf.lineeSfondo(sfondo, altezza)
                var i = 0
                while (i < l.size) { c.drawLine(l[i] * s, l[i + 1] * s, l[i + 2] * s, l[i + 3] * s, p); i += 4 }
            }
            Sfondo.BIANCO -> Unit
        }
    }
}
