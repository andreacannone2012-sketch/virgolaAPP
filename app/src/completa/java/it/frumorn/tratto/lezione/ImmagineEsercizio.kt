package it.frumorn.tratto.lezione

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max

/** Prepara una foto (o un ritaglio) per il server: al massimo 1280 pixel per lato, JPEG, come data URL. */
object ImmagineEsercizio {
    private const val LATO_MAX = 1280

    /** Da eseguire fuori dal thread principale. */
    fun daUri(contesto: Context, uri: Uri): String {
        val limiti = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contesto.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, limiti) }
        var campione = 1
        while (max(limiti.outWidth, limiti.outHeight) / (campione * 2) >= LATO_MAX) campione *= 2
        val opzioni = BitmapFactory.Options().apply { inSampleSize = campione }
        val bmp = contesto.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opzioni) }
            ?: throw IllegalStateException("Non riesco a leggere la foto")
        return try { daBitmap(bmp) } finally { bmp.recycle() }
    }

    fun daBitmap(bmp: Bitmap): String {
        val k = minOf(1f, LATO_MAX.toFloat() / max(bmp.width, bmp.height))
        val piccola = if (k < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt().coerceAtLeast(1), (bmp.height * k).toInt().coerceAtLeast(1), true) else bmp
        val out = ByteArrayOutputStream()
        piccola.compress(Bitmap.CompressFormat.JPEG, 85, out)
        if (piccola !== bmp) piccola.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
