package it.frumorn.tratto.ui.lezione

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.lezione.Blocco
import it.frumorn.tratto.lezione.MappaDisegno
import kotlin.math.max

/**
 * La mappa concettuale a raggiera, disegnata una volta in un'immagine. Con due dita si ingrandisce e si
 * sposta; con un dito sulla mappa ingrandita la si muove, altrimenti scorre la pagina; doppio tocco la rimette a posto.
 */
@Composable
internal fun MappaZoom(b: Blocco, inchiostro: Color, accento: Color) {
    val contesto = LocalContext.current
    val immagine: ImageBitmap = remember(b, inchiostro, accento) {
        val mano = MappaDisegno.carattere(contesto, "Caveat.ttf", Typeface.create(Typeface.SERIF, Typeface.BOLD))
        val etichette = MappaDisegno.carattere(contesto, "PatrickHand-Regular.ttf", Typeface.SANS_SERIF)
        val d = MappaDisegno.prepara(b, mano, etichette, inchiostro.toArgb(), accento.toArgb(), MappaDisegno::apici)
        val s = minOf(1.6f, 3000f / max(d.larghezza, d.altezza))
        val bmp = Bitmap.createBitmap((d.larghezza * s).toInt().coerceAtLeast(1), (d.altezza * s).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        d.disegna(Canvas(bmp).apply { scale(s, s) })
        bmp.asImageBitmap()
    }
    var scala by remember { mutableFloatStateOf(1f) }
    var sposta by remember { mutableStateOf(Offset.Zero) }
    var misura by remember { mutableStateOf(IntSize.Zero) }
    val forma = RoundedCornerShape(16.dp)
    val rapporto = (immagine.width.toFloat() / immagine.height).coerceIn(0.8f, 2.4f)

    fun limita(o: Offset, s: Float): Offset {
        val mx = misura.width * (s - 1f) / 2f
        val my = misura.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Image(
            bitmap = immagine, contentDescription = "Mappa concettuale", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().aspectRatio(rapporto)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, forma)
                .clipToBounds()
                .onSizeChanged { misura = it }
                .pointerInput(Unit) { detectTapGestures(onDoubleTap = { scala = 1f; sposta = Offset.Zero }) }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val ev = awaitPointerEvent()
                            // Con un dito su una mappa a misura normale non si fa nulla: scorre la pagina.
                            if (ev.changes.size >= 2 || scala > 1.01f) {
                                val nuova = (scala * ev.calculateZoom()).coerceIn(1f, 5f)
                                scala = nuova
                                sposta = limita(sposta + ev.calculatePan(), nuova)
                                ev.changes.forEach { if (it.pressed) it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                    }
                }
                .graphicsLayer { scaleX = scala; scaleY = scala; translationX = sposta.x; translationY = sposta.y },
        )
        Text(
            "Pizzica per ingrandire · doppio tocco per tornare",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
