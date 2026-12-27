package it.frumorn.tratto.ui.personaggi

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Le figure sono decorative: TalkBack legge il testo accanto, non il disegno. */
internal fun Modifier.decorativo(): Modifier = this.clearAndSetSemantics {}

/**
 * Vero quando il sistema chiede di ridurre le animazioni (opzione "Rimuovi animazioni").
 * Si rilegge al ritorno in primo piano: la scelta dell'utente vale senza riavviare l'app.
 */
@Composable
internal fun ricordaMovimentoRidotto(): Boolean {
    val contesto = androidx.compose.ui.platform.LocalContext.current
    var ridotto by remember { mutableStateOf(animazioniSpente(contesto)) }
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo, contesto) {
        val osservatore = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) ridotto = animazioniSpente(contesto)
        }
        ciclo.lifecycle.addObserver(osservatore)
        onDispose { ciclo.lifecycle.removeObserver(osservatore) }
    }
    return ridotto
}

private fun animazioniSpente(contesto: Context): Boolean = runCatching {
    Settings.Global.getFloat(contesto.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}.getOrDefault(false)

/** Quello che serve al disegno. Si legge solo in fase di disegno: nessuna ricomposizione per fotogramma. */
internal class Vita(val posa: () -> Posa, val respiro: () -> Float, val tocca: () -> Unit)

/**
 * Anima un personaggio: passa a molla da un'espressione all'altra, respira, fa i suoi piccoli
 * gesti a intervalli irregolari, risponde al tocco e muove la bocca quando parla.
 * Con [muovi] falso resta la sola posa dell'espressione, ferma e leggibile. Con [vivace] falso
 * i cambi di espressione si animano ancora, ma respiro e gesti spontanei si fermano.
 */
@Composable
internal fun ricordaVita(
    chi: Chi,
    espressione: Espressione,
    muovi: Boolean,
    periodoRespiroMs: Int,
    vivace: Boolean = true,
): Vita {
    var da by remember { mutableStateOf(posaDi(chi, espressione)) }
    var a by remember { mutableStateOf(da) }
    val passaggio = remember { Animatable(1f) }
    LaunchedEffect(espressione, muovi) {
        val arrivo = posaDi(chi, espressione)
        da = if (muovi) mescola(da, a, passaggio.value) else arrivo
        a = arrivo
        if (muovi) {
            passaggio.snapTo(0f)
            passaggio.animateTo(1f, spring(dampingRatio = 0.58f, stiffness = 300f))
        } else {
            passaggio.snapTo(1f)
        }
    }

    var gesto by remember { mutableStateOf<Gesto?>(null) }
    val avanzamento = remember { Animatable(0f) }
    LaunchedEffect(espressione, muovi, vivace) {
        gesto = null
        if (!muovi || !vivace) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(1900, 4600))
            val prossimo = prossimoGesto(espressione, Random.nextFloat()) ?: continue
            avanzamento.snapTo(0f)
            gesto = prossimo
            avanzamento.animateTo(1f, tween(prossimo.durataMs, easing = LinearEasing))
            gesto = null
        }
    }

    // Il saltello al tocco ha il suo valore, così non interrompe il ciclo dei gesti spontanei.
    var tocchi by remember { mutableIntStateOf(0) }
    val salto = remember { Animatable(0f) }
    LaunchedEffect(tocchi, muovi) {
        salto.snapTo(0f)
        if (muovi && tocchi > 0) salto.animateTo(1f, tween(Gesto.SALTELLO.durataMs, easing = LinearEasing))
    }

    var respiro: () -> Float = { 0.5f }
    var voce: () -> Float = { 0f }
    if (muovi && vivace) {
        val transizione = rememberInfiniteTransition(label = "vita")
        val r by transizione.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(periodoRespiroMs / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "respiro",
        )
        respiro = { r }
        if (espressione == Espressione.PARLA) {
            val fase by transizione.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "voce")
            voce = { sillabe(fase) }
        }
    }

    return Vita(
        posa = {
            var p = mescola(da, a, passaggio.value)
            if (muovi && espressione == Espressione.PARLA) p = p.copy(aperta = voce())
            conGesto(conGesto(p, gesto, avanzamento.value), Gesto.SALTELLO, salto.value)
        },
        respiro = respiro,
        tocca = { tocchi++ },
    )
}

/**
 * Un saluto al tocco: un di più che non porta informazioni né comandi, perciò non ha semantica
 * e TalkBack non ci si ferma sopra.
 */
internal fun Modifier.salutaAlTocco(attivo: Boolean, vita: Vita): Modifier =
    if (!attivo) this else pointerInput(Unit) { detectTapGestures { vita.tocca() } }
