package it.frumorn.tratto.ui.verifiche

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.verifiche.Allegato
import it.frumorn.tratto.verifiche.TipoAllegato
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val FORMATO_DATA = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)

fun dataLeggibile(data: LocalDate): String =
    data.format(FORMATO_DATA).replaceFirstChar { it.uppercase(Locale.ITALIAN) }

fun dimensioneLeggibile(byte: Long): String = when {
    byte < 1024 -> "$byte B"
    byte < 1024 * 1024 -> String.format(Locale.ITALIAN, "%.0f KB", byte / 1024.0)
    else -> String.format(Locale.ITALIAN, "%.1f MB", byte / (1024.0 * 1024.0))
}

@Composable
fun iconaTipo(tipo: TipoAllegato): Int = when (tipo) {
    TipoAllegato.PDF -> R.drawable.ic_picture_as_pdf
    else -> R.drawable.ic_image
}

/** Carica un'immagine ridimensionando durante la decodifica: nessuna bitmap enorme in memoria. */
@Composable
fun AnteprimaImmagine(file: File, modifier: Modifier, maxPx: Int = 1200, ritaglio: Boolean = true) {
    val bitmap by produceState<ImageBitmap?>(null, file.path, file.lastModified(), maxPx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) return@runCatching null
                var scala = 1
                while (opts.outWidth / scala > maxPx || opts.outHeight / scala > maxPx) scala *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = scala })
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = modifier,
            contentScale = if (ritaglio) ContentScale.Crop else ContentScale.Fit,
        )
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    }
}

/** Anteprima a tutto schermo di un'immagine allegata, senza uscire da Virgola. */
@Composable
fun DialogoImmagine(allegato: Allegato, file: File, onChiudi: () -> Unit) {
    Dialog(onDismissRequest = onChiudi) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(allegato.nome, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 2)
                    BottoneIcona(R.drawable.ic_close, "Chiudi", onClick = onChiudi)
                }
                AnteprimaImmagine(file, Modifier.fillMaxWidth().weight(1f).padding(12.dp), maxPx = 2000, ritaglio = false)
            }
        }
    }
}

/** Anteprima di un PDF allegato con il visualizzatore di sistema di Android (PdfRenderer). */
@Composable
fun DialogoPdf(allegato: Allegato, file: File, onChiudi: () -> Unit) {
    Dialog(onDismissRequest = onChiudi) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(allegato.nome, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 2)
                    BottoneIcona(R.drawable.ic_close, "Chiudi", onClick = onChiudi)
                }
                val pagine by produceState(0, file.path, file.lastModified()) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                                PdfRenderer(fd).use { pdf -> pdf.pageCount }
                            }
                        }.getOrDefault(0)
                    }
                }
                if (pagine <= 0) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "Non riesco a mostrare questo PDF: potrebbe essere danneggiato o protetto da password.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        items(pagine) { indice ->
                            PaginaPdf(file, indice, Modifier.fillMaxWidth().padding(vertical = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaginaPdf(file: File, indice: Int, modifier: Modifier) {
    val bitmap by produceState<ImageBitmap?>(null, file.path, file.lastModified(), indice) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { pdf ->
                        pdf.openPage(indice).use { pagina ->
                            val larghezza = 1000
                            val altezza = (larghezza.toFloat() * pagina.height / pagina.width.coerceAtLeast(1)).toInt()
                                .coerceIn(1, 4000)
                            val bmp = Bitmap.createBitmap(larghezza, altezza, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            pagina.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp.asImageBitmap()
                        }
                    }
                }
            }.getOrNull()
        }
    }
    val b = bitmap
    if (b != null) {
        Image(b, "Pagina ${indice + 1}", modifier, contentScale = ContentScale.Fit)
    } else {
        Box(modifier.height(220.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(Modifier.width(24.dp).height(24.dp), strokeWidth = 2.dp)
        }
    }
}

/** Data di oggi in millisecondi UTC a mezzanotte, come la vuole Material DatePicker. */
fun dataInUtcMillis(data: LocalDate): Long =
    data.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()

fun dataDaUtcMillis(ms: Long): LocalDate =
    java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.UTC).toLocalDate()

fun oraLeggibile(ms: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ITALIAN).format(Date(ms))
