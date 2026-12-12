package it.frumorn.tratto.ui.lezione

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.net.URL
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.caverock.androidsvg.SVG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class StatoSvgLumen(val immagine: ImageBitmap? = null, val completato: Boolean = false)

/** Render SVG in bitmap fuori dal main thread: nessuna WebView e nessun HTML eseguito. */
@Composable
internal fun IllustrazioneSvgLumen(svg: String, modifier: Modifier = Modifier) {
    val stato = produceState(StatoSvgLumen(), svg) {
        val immagine = withContext(Dispatchers.Default) {
            runCatching {
                val picture = SVG.getFromString(svg).renderToPicture()
                val width = picture.width.coerceIn(1, 2048)
                val height = picture.height.coerceIn(1, 2048)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                AndroidCanvas(bitmap).drawPicture(picture)
                bitmap.asImageBitmap()
            }.getOrNull()
        }
        value = StatoSvgLumen(immagine, completato = true)
    }.value

    Box(
        modifier.fillMaxWidth().heightIn(min = 96.dp, max = 360.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            stato.immagine != null -> Image(
                bitmap = stato.immagine,
                contentDescription = "Illustrazione della lezione",
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                contentScale = ContentScale.Fit,
            )
            stato.completato -> Text(
                "Illustrazione non disponibile",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> CircularProgressIndicator()
        }
    }
}


/** Carica immagini raster restituite dal server con limiti di tempo e dimensione. */
@Composable
internal fun ImmagineRemotaLumen(url: String, modifier: Modifier = Modifier) {
    val stato = produceState(StatoSvgLumen(), url) {
        val immagine = withContext(Dispatchers.IO) {
            runCatching {
                val parsed = URL(url)
                require(parsed.protocol == "https" || parsed.protocol == "http") { "Protocollo immagine non valido" }
                val connection = parsed.openConnection().apply {
                    connectTimeout = 8_000
                    readTimeout = 15_000
                    useCaches = true
                }
                val bytes = connection.getInputStream().use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 12 * 1024 * 1024) { "Immagine troppo grande" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
                val bitmap = BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: error("Formato immagine non supportato")
                bitmap.asImageBitmap()
            }.getOrNull()
        }
        value = StatoSvgLumen(immagine, completato = true)
    }.value

    Box(modifier.fillMaxWidth().heightIn(min = 96.dp, max = 360.dp), contentAlignment = Alignment.Center) {
        when {
            stato.immagine != null -> Image(
                bitmap = stato.immagine,
                contentDescription = "Illustrazione della lezione",
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                contentScale = ContentScale.Fit,
            )
            stato.completato -> Text(
                "Immagine non disponibile",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> CircularProgressIndicator()
        }
    }
}
