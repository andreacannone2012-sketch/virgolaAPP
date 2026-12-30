package it.frumorn.tratto.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Indietro predittivo per una schermata: mentre il dito arriva dal bordo il contenuto si ritira
 * appena (scala e sfuma), poi parte [onIndietro]. Se il gesto si annulla torna com'era; se si
 * completa la trasformazione torna subito a zero, cosi' non resta appesa alla schermata.
 */
@Composable
fun IndietroPredittivo(
    attivo: Boolean,
    onIndietro: () -> Unit,
    modifier: Modifier = Modifier,
    contenuto: @Composable BoxScope.() -> Unit,
) {
    val arretramento = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // Ritorno animato in corso: un nuovo gesto lo annulla per non riportare indietro a meta' gesto.
    var ritorno by remember { mutableStateOf<Job?>(null) }
    PredictiveBackHandler(enabled = attivo) { eventi ->
        ritorno?.cancel()
        ritorno = null
        try {
            eventi.collect { arretramento.snapTo(it.progress) }
            // Gesto confermato: azzera la trasformazione prima di cambiare stato.
            arretramento.snapTo(0f)
            onIndietro()
        } catch (annullato: CancellationException) {
            ritorno = scope.launch {
                arretramento.animateTo(0f, tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit))
            }
            throw annullato
        }
    }
    Box(
        modifier.fillMaxSize().graphicsLayer {
            val p = arretramento.value
            scaleX = 1f - 0.08f * p
            scaleY = 1f - 0.08f * p
            alpha = 1f - 0.15f * p
        },
        content = contenuto,
    )
}
