package it.frumorn.tratto.pdf

import android.graphics.Bitmap
import android.graphics.Color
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

    fun esiste(archivio: Archivio, id: String): Boolean = file(archivio, id).let { it.exists() && it.length() > 0 }

    /** Crea la copertina se manca. Da chiamare fuori dal thread principale. Restituisce true se c'e' una copertina valida. */
    @Synchronized
    fun crea(archivio: Archivio, id: String): Boolean {
        if (esiste(archivio, id)) return true
        val pdf = archivio.filePdf(id)
        if (!pdf.exists()) return false
        return runCatching {
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    if (r.pageCount == 0) return false
                    r.openPage(0).use { p ->
                        val h = (LARGHEZZA_PX.toFloat() * p.height / p.width).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(LARGHEZZA_PX, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val dest = file(archivio, id)
                        val tmp = File(dest.parentFile, "copertina-pdf.tmp")
                        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, it) }
                        bmp.recycle()
                        tmp.renameTo(dest)
                    }
                }
            }
            true
        }.getOrDefault(false)
    }
}
