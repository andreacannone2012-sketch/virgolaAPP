package it.frumorn.tratto.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import it.frumorn.tratto.data.Archivio
import java.io.File

/**
 * La copertina di un libro (PDF): la prima pagina, resa una sola volta in modo sincrono e salvata su disco.
 * Non dipende dal rendering asincrono di [PdfSfondo], che a volte restituiva null e lasciava la copertina bianca.
 */
object CopertinaPdf {
    private const val LARGHEZZA_PX = 640

    fun file(archivio: Archivio, id: String) = File(archivio.cartellaNota(id), "copertina-pdf.webp")

    fun esiste(archivio: Archivio, id: String): Boolean {
        val f = file(archivio, id)
        if (!f.exists() || f.length() == 0L) return false
        val bitmap = BitmapFactory.decodeFile(f.path) ?: return false
        bitmap.recycle()
        return true
    }

    /** Crea la copertina se manca o se il file precedente non e' piu' leggibile. */
    @Synchronized
    fun crea(archivio: Archivio, id: String): Boolean {
        if (esiste(archivio, id)) return true
        val pdf = archivio.filePdf(id)
        if (!pdf.exists()) return false
        val dest = file(archivio, id)
        val tmp = File(dest.parentFile, "copertina-pdf.tmp")
        tmp.delete()
        dest.delete()
        return runCatching {
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    if (r.pageCount == 0) return false
                    r.openPage(0).use { p ->
                        val h = (LARGHEZZA_PX.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(LARGHEZZA_PX, h, Bitmap.Config.ARGB_8888)
                        try {
                            bmp.eraseColor(Color.WHITE)
                            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val scritto = tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, it) }
                            check(scritto && tmp.exists() && tmp.length() > 0L) { "Copertina PDF non scritta" }
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            }
            // renameTo puo' fallire su alcuni filesystem: in quel caso copiamo il file completo.
            if (!tmp.renameTo(dest)) tmp.copyTo(dest, overwrite = true)
            tmp.delete()
            esiste(archivio, id)
        }.getOrElse { errore ->
            android.util.Log.e("CopertinaPdf", "Impossibile creare la copertina PDF per $id", errore)
            tmp.delete()
            dest.delete()
            false
        }
    }
}
