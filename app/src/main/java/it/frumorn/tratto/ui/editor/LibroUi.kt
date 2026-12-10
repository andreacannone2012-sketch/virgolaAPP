package it.frumorn.tratto.ui.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import it.frumorn.tratto.R
import it.frumorn.tratto.editor.EditorView
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.libri.model.LayoutLibro
import it.frumorn.tratto.ui.libri.model.ModalitaPagineLibro
import it.frumorn.tratto.ui.libri.model.PreferenzaLayoutLibro
import it.frumorn.tratto.ui.libri.reader.MotorePdfLibro
import it.frumorn.tratto.ui.libri.reader.SuperficiePaginaLibro
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val TUTTE = -100

/** La pagina di sinistra del doppio che contiene [p]: la copertina (pagina 0) sta da sola, poi 1-2, 3-4... (-1 = vuoto a sinistra). */
internal fun sinistraDi(p: Int, doppia: Boolean): Int = if (!doppia) p else if (p == 0) -1 else if (p % 2 == 1) p else p - 1

private fun Context.attivita(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** In modalita' libro le barre di sistema si nascondono (si riaffacciano con uno scorrimento dal bordo): piu' spazio alla pagina. */
@Composable
private fun SchermoIntero(attivo: Boolean) {
    val view = LocalView.current
    DisposableEffect(attivo) {
        val controllo = view.context.attivita()?.window?.let { WindowCompat.getInsetsController(it, view) }
        if (attivo && controllo != null) {
            controllo.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controllo.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (attivo && controllo != null) controllo.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/**
 * Il centro dell'editor. Fuori dalla modalita' libro mostra le pagine in colonna; in modalita' libro
 * mostra una o due pagine PDF a scelta, con la barra per sfogliare.
 * Sopra la pagina puo' stare il relativo foglio di appunti. La vista principale resta nello stesso
 * punto dell'albero Compose, cosi' non cambia mai "genitore".
 */
@Composable
fun LibroUi(s: SessioneEditor, modifier: Modifier = Modifier) {
    val libro = s.libro
    SchermoIntero(libro)
    BoxWithConstraints(modifier) {
        val pannelloAppuntiAperto = libro && s.pannelloAppuntiAperto
        val larghezzaPannelloTarget = if (pannelloAppuntiAperto) s.larghezzaAppuntiDp.dp else 0.dp
        val larghezzaPannello by animateDpAsState(
            targetValue = larghezzaPannelloTarget,
            animationSpec = tween(220),
            label = "larghezza-appunti",
        )
        val spazioManiglia = if (pannelloAppuntiAperto || larghezzaPannello > 0.dp) 12.dp else 0.dp
        val larghezzaLettore = (maxWidth - larghezzaPannelloTarget - spazioManiglia).coerceAtLeast(0.dp)
        val preferenza = when (s.preferenzaDoppiaPagina) {
            true -> PreferenzaLayoutLibro.DOPPIA_PAGINA
            false -> PreferenzaLayoutLibro.PAGINA_SINGOLA
            null -> PreferenzaLayoutLibro.AUTOMATICO
        }
        // La modalità automatica guarda lo spazio realmente rimasto dopo aver aperto il pannello Appunti.
        val modalita = LayoutLibro.risolvi(preferenza, larghezzaLettore.value)
        val doppiaRichiesta = libro && modalita == ModalitaPagineLibro.DOPPIA
        LaunchedEffect(libro, doppiaRichiesta) { if (libro) s.preparaLayoutLibro(doppiaRichiesta) }

        val doppia = doppiaRichiesta && s.vistaLibro != null
        val n = s.numeroPagine
        val p = s.paginaLibro.coerceIn(0, maxOf(0, n - 1))
        val sinistra = sinistraDi(p, doppia)

        LaunchedEffect(sinistra, doppia, libro) {
            if (libro && s.infoAppunti != null) {
                s.caricaPaginaAppunti(sinistra.coerceAtLeast(0))
                if (doppia) s.caricaPaginaAppunti(sinistra + 1)
            }
        }
        LaunchedEffect(p, libro, s.pannelloAppuntiAperto) {
            if (libro) {
                delay(700)
                s.ricordaPagina()
                if (s.pannelloAppuntiAperto) s.caricaPaginaAppunti(p)
            }
        }

        val avanti by rememberUpdatedState({ s.vaiALibro(if (doppia) sinistra + 2 else p + 1) })
        val indietro by rememberUpdatedState({ s.vaiALibro(if (doppia) sinistra - 2 else p - 1) })

        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.weight(1f).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).fillMaxHeight().zoomUnicoDoppia(s, doppia)
                        .girandoColDito(libro, s, { avanti() }, { indietro() }),
                ) {
                    PannelloLibro(
                        s, s.vista, if (libro) sinistra else TUTTE, n,
                        dorso = if (doppia) 1 else 0,
                        libro = libro,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    if (doppia) {
                        s.vistaLibro?.let { vista ->
                            PannelloLibro(
                                s, vista, sinistra + 1, n,
                                dorso = -1,
                                libro = true,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    } else if (libro) {
                        // La vista destra resta montata anche in pagina singola: passando a doppia
                        // non perde Documento, zoom, penna né cronologia per un detach intermedio.
                        s.vistaLibro?.let { vista ->
                            PannelloLibro(
                                s, vista, -1, n,
                                dorso = -1,
                                libro = true,
                                modifier = Modifier.width(0.dp).fillMaxHeight(),
                            )
                        }
                    }
                }

                if (pannelloAppuntiAperto || larghezzaPannello > 0.dp) {
                    Box(
                        Modifier.width(spazioManiglia).fillMaxHeight()
                            .pointerInput(s.larghezzaAppuntiDp) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    s.aggiornaLarghezzaAppuntiDp(
                                        s.larghezzaAppuntiDp - dragAmount.x / density,
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            Modifier.width(4.dp).fillMaxHeight(0.78f),
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        ) {}
                    }
                }

                // Il pannello resta nella composizione anche quando è chiuso (larghezza zero):
                // così l'EditorView degli Appunti non viene staccato e conserva la propria sessione.
                Box(
                    Modifier.width(larghezzaPannello).fillMaxHeight().clipToBounds(),
                ) {
                    val vistaAppunti = s.vistaAppuntiSx
                    if (vistaAppunti != null) {
                        Surface(
                            Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Appunti", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Pagina ${s.nomePagina(p)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    BottoneIcona(R.drawable.ic_close, "Chiudi Appunti") {
                                        s.chiudiPannelloAppunti()
                                    }
                                }
                                androidx.compose.material3.HorizontalDivider()
                                Pannello(
                                    vistaAppunti,
                                    p,
                                    s.pagineAppunti,
                                    0,
                                    Modifier.weight(1f).fillMaxWidth(),
                                )
                            }
                        }
                    } else if (pannelloAppuntiAperto) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }

            if (libro) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    BarraTornaDaSalto(s)
                    BarraLibro(s, doppia, sinistra, n, Modifier) {
                        s.impostaPreferenzaDoppiaPagina(it)
                    }
                }
            }
        }
    }
}
/**
 * Gira pagina con uno scorrimento orizzontale del dito, quando la pagina sta tutta nel pannello (zoom normale):
 * non toglie nulla alla penna ne' agli altri gesti, li guarda soltanto. Non vale se il dito serve per scrivere.
 */
private fun Modifier.girandoColDito(attivo: Boolean, s: SessioneEditor, avanti: () -> Unit, indietro: () -> Unit): Modifier =
    if (!attivo) this else pointerInput(s) {
        val soglia = 90.dp.toPx()
        awaitEachGesture {
            val giu = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (giu.type != PointerType.Touch || s.ditoScrive || !s.vista.foglio.paginaIntera()) return@awaitEachGesture
            var dx = 0f
            var dy = 0f
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                // Un secondo dito (pizzico) o un tocco gia' preso da altri: non e' uno scorrimento di pagina.
                if (ev.changes.size > 1 || ev.changes.any { it.type != PointerType.Touch }) return@awaitEachGesture
                val c = ev.changes.firstOrNull { it.id == giu.id } ?: return@awaitEachGesture
                dx = c.position.x - giu.position.x
                dy = c.position.y - giu.position.y
                if (!c.pressed) break
            }
            if (abs(dx) >= soglia && abs(dx) > 2.5f * abs(dy)) { if (dx < 0) avanti() else indietro() }
        }
    }

/**
 * Il pinch viene raccolto qui, sopra entrambe le pagine. In questo modo le due dita possono
 * stare anche su pannelli diversi e il centro del gesto appartiene all'intera doppia pagina.
 * Quando un dito si rialza e si riappoggia, il primo frame con due dita si usa solo per ricordare
 * centro e distanza: non si applica nessuno zoom con valori vecchi, altrimenti la pagina salta.
 */
private fun Modifier.zoomUnicoDoppia(s: SessioneEditor, attivo: Boolean): Modifier =
    if (!attivo) this else pointerInput(s, attivo) {
        awaitEachGesture {
            val primoTocco = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (primoTocco.type != PointerType.Touch) return@awaitEachGesture

            var zoomAttivo = false
            var dueDitiPrima = false
            var centroPrecedente = Offset.Zero
            var distanzaPrecedente = 0f
            try {
                while (true) {
                    val evento = awaitPointerEvent(PointerEventPass.Initial)
                    val tocchi = evento.changes.filter { it.pressed && it.type == PointerType.Touch }

                    if (tocchi.size >= 2) {
                        val centro = Offset(
                            tocchi.sumOf { it.position.x.toDouble() }.toFloat() / tocchi.size,
                            tocchi.sumOf { it.position.y.toDouble() }.toFloat() / tocchi.size,
                        )
                        val distanza = (tocchi.sumOf {
                            hypot(
                                (it.position.x - centro.x).toDouble(),
                                (it.position.y - centro.y).toDouble(),
                            )
                        }.toFloat() / tocchi.size * 2f).coerceAtLeast(1f)

                        if (!zoomAttivo) {
                            zoomAttivo = true
                            s.iniziaZoomLibroDoppia()
                        }
                        // Solo se nel frame precedente c'erano gia' due dita ha senso confrontare: altrimenti si parte da qui.
                        if (dueDitiPrima) {
                            val fattore = distanza / distanzaPrecedente.coerceAtLeast(1f)
                            val spostamento = centro - centroPrecedente
                            s.zoomLibroDoppia(
                                fattore = fattore,
                                // Il punto focale e' il centro PRIMA del movimento: il delta lo
                                // porta poi alla posizione nuova, mantenendo fermo il punto sotto le dita.
                                fuocoX = centroPrecedente.x,
                                fuocoY = centroPrecedente.y,
                                spostaX = spostamento.x,
                                spostaY = spostamento.y,
                                larghezzaPannello = size.width / 2f,
                            )
                        }
                        centroPrecedente = centro
                        distanzaPrecedente = distanza
                        dueDitiPrima = true
                        // Ferma lo stesso pinch nei due EditorView figli: non devono avviare
                        // un secondo ScaleGestureDetector locale.
                        evento.changes.forEach { it.consume() }
                    } else {
                        dueDitiPrima = false
                        if (zoomAttivo) {
                            // Dopo aver sollevato un dito, assorbi anche il dito rimasto: non deve
                            // riprendere a trascinare/zoomare il singolo pannello.
                            evento.changes.forEach { it.consume() }
                        }
                    }

                    if (evento.changes.none { it.pressed }) break
                }
            } finally {
                if (zoomAttivo) s.fineZoomLibroDoppia()
            }
        }
    }

/** Ombra delicata al centro tra le due pagine in modalità doppia pagina. */
@Composable
private fun OmbraDorso(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxHeight().width(18.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxHeight().width(18.dp).background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.02f), Color.Transparent))))
    }
}

/** Barra fluttuante per tornare alla pagina precedente dopo un salto tramite indice o vai a pagina. */
@Composable
private fun BarraTornaDaSalto(s: SessioneEditor) {
    val precedente = s.saltoPrecedenteLibro
    AnimatedVisibility(
        visible = precedente != null,
        enter = fadeIn(animationSpec = tween(300)) + scaleIn(initialScale = 0.8f, animationSpec = tween(300)),
        exit = fadeOut(animationSpec = tween(400)) + scaleOut(targetScale = 0.8f, animationSpec = tween(400)),
        modifier = Modifier.padding(bottom = 4.dp)
    ) {
        if (precedente != null) {
            Surface(
                onClick = { s.tornaDaSalto() },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
            ) {
                Row(
                    Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icona(R.drawable.ic_arrow_back, null, dimensione = 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Torna a pag. ${s.nomePagina(precedente)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 4.dp))
                    // Area di tocco di 32 dp (la X sola era di 16 dp, troppo piccola da centrare con il dito).
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable(onClick = { s.annullaSalto() }),
                        contentAlignment = Alignment.Center
                    ) {
                        Icona(R.drawable.ic_close, "Chiudi", dimensione = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PannelloLibro(
    s: SessioneEditor, vistaLibro: EditorView, vistaAppunti: EditorView?, pagina: Int, n: Int,
    lato: Int, angoloDestro: Boolean, libro: Boolean, dorso: Int, modifier: Modifier,
) {
    val aperto = if (lato == 0) s.appuntiSx else s.appuntiDx
    val valida = pagina in 0 until n
    Box(modifier) {
        Pannello(vistaLibro, pagina, n, dorso, Modifier.fillMaxSize())
        // Il foglio di appunti con transizione fluida e ombra
        androidx.compose.animation.AnimatedVisibility(
            visible = libro && valida && aperto && vistaAppunti != null,
            enter = fadeIn(animationSpec = tween(200)),
            exit = fadeOut(animationSpec = tween(200)),
            modifier = Modifier.fillMaxSize()
        ) {
            if (vistaAppunti != null) {
                Surface(
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Pannello(vistaAppunti, pagina, s.pagineAppunti, dorso, Modifier.fillMaxSize())
                }
            }
        }
        if (libro && valida && s.infoAppunti != null) {
            // Il numero sulla linguetta e' quello stampato, come nella barra: una sola fonte per il nome della pagina.
            Linguetta(
                testo = if (aperto) "Libro p. ${s.nomePagina(pagina)}" else "Appunti p. ${s.nomePagina(pagina)}",
                pallino = !aperto && s.haAppunti(pagina),
                aperta = aperto,
                onClick = { s.alternaAppunti(lato == 1) },
                // In alto e non in basso: li' si appoggiano le dita per lo zoom, e un tocco involontario apriva gli appunti.
                modifier = Modifier.align(if (angoloDestro) Alignment.TopEnd else Alignment.TopStart),
            )
        }
    }
}

/** L'etichetta sul bordo della pagina: «Appunti p. N» sul libro (col pallino se ci sono appunti), «Libro p. N» sugli appunti. */
@Composable
private fun Linguetta(testo: String, pallino: Boolean, aperta: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val containerColor by animateColorAsState(
        targetValue = if (aperta) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = tween(200),
        label = "linguaColore"
    )
    val contentColor by animateColorAsState(
        targetValue = if (aperta) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(200),
        label = "linguaTesto"
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
        modifier = modifier.padding(10.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icona(if (aperta) R.drawable.ic_arrow_back else R.drawable.ic_edit_note, null, dimensione = 18.dp)
            Spacer(Modifier.width(6.dp))
            Text(testo, style = MaterialTheme.typography.labelLarge)
            if (pallino) {
                Spacer(Modifier.width(6.dp))
                Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.tertiary, CircleShape))
            }
        }
    }
}

@Composable
private fun Pannello(vista: EditorView, pagina: Int, n: Int, dorso: Int, modifier: Modifier) {
    AndroidView(
        factory = { vista },
        modifier = modifier,
        update = { v ->
            val valida = pagina == TUTTE || pagina in 0 until n
            v.visibility = if (valida) View.VISIBLE else View.INVISIBLE
            // Prima il dorso, poi la pagina: cosi' la pagina si adatta una volta sola, gia' contro il dorso.
            v.foglio.dorso = if (pagina == TUTTE) 0 else dorso
            // Si confronta con quello che la vista mostra gia', non con un ricordo di composizione: quel ricordo si perdeva
            // quando il foglio di appunti usciva e rientrava, e lo zoom ripartiva da capo. Cosi' si rifa' l'adattamento solo quando la pagina cambia davvero.
            if (pagina == TUTTE) v.foglio.mostraTuttePagine()
            else if (valida && v.foglio.documento != null && v.foglio.soloPagina != pagina) v.foglio.mostraSoloPagina(pagina)
        },
    )
}

/** La barra per sfogliare: una pillola in basso al centro, sopra la barra di navigazione del telefono. */
@Composable
private fun BarraLibro(
    s: SessioneEditor, doppia: Boolean, sinistra: Int, n: Int, modifier: Modifier,
    onCambiaLayout: (Boolean) -> Unit,
) {
    var sfoglia by remember { mutableStateOf(false) }
    var vai by remember { mutableStateOf(false) }
    val scarto = s.scartoNumeri
    // Con i numeri stampati diversi da quelli del PDF si scrivono tutti e due: «Pag. 25-26 (PDF 26-27 di 323)».
    fun due(a: Int, b: Int) = if (b < 0) s.nomePagina(a) else "${s.nomePagina(a)}-${s.nomePagina(b)}"
    val etichetta = when {
        n == 0 -> ""
        !doppia -> if (scarto == 0) "Pag. ${s.paginaLibro + 1} di $n" else "Pag. ${s.nomePagina(s.paginaLibro)} (PDF ${s.paginaLibro + 1} di $n)"
        sinistra < 0 -> "Copertina"
        else -> {
            val b = if (sinistra + 1 < n) sinistra + 1 else -1
            if (scarto == 0) (if (b < 0) "Pag. ${sinistra + 1} di $n" else "Pag. ${sinistra + 1}-${sinistra + 2} di $n")
            else "Pag. ${due(sinistra, b)} (PDF ${if (b < 0) "${sinistra + 1}" else "${sinistra + 1}-${sinistra + 2}"} di $n)"
        }
    }
    val visibili = if (doppia) listOf(sinistra, sinistra + 1) else listOf(s.paginaLibro)
    val segnata = visibili.any { it in s.segnalibri }
    val passo = if (doppia) 2 else 1
    Surface(
        modifier = modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp).widthIn(max = 720.dp).fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BottoneIcona(R.drawable.ic_format_list_bulleted, "Pagine, indice e segnalibri") { sfoglia = true }
            BottoneIcona(if (segnata) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark, if (segnata) "Togli il segnalibro" else "Segna la pagina", selezionato = segnata) {
                s.alternaSegnalibro(visibili)
            }
            BottoneIcona(
                if (doppia) R.drawable.ic_view_agenda else R.drawable.ic_pages,
                if (doppia) "Passa a pagina singola" else "Passa a doppia pagina",
                selezionato = doppia,
            ) { onCambiaLayout(!doppia) }
            BottoneIcona(R.drawable.ic_chevron_left, "Pagina precedente", attivo = sinistra > (if (doppia) -1 else 0)) {
                s.vaiALibro(if (doppia) sinistra - passo else s.paginaLibro - 1)
            }
            if (n > 1) {
                Slider(
                    value = s.paginaLibro.toFloat(), onValueChange = { s.vaiALibro(it.roundToInt()) },
                    valueRange = 0f..(n - 1).toFloat(), modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            // Toccando l'etichetta si scrive il numero della pagina a cui andare.
            Text(etichetta, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable { vai = true }.padding(horizontal = 8.dp, vertical = 12.dp))
            BottoneIcona(R.drawable.ic_chevron_right, "Pagina successiva", attivo = (if (doppia) sinistra + passo else s.paginaLibro + 1) <= n - 1) {
                s.vaiALibro(if (doppia) sinistra + passo else s.paginaLibro + 1)
            }
        }
    }
    if (sfoglia) SfogliaLibro(s) { sfoglia = false }
    if (vai) DialogVai(s, if (doppia) maxOf(sinistra, 0) else s.paginaLibro) { vai = false }
}

/** «Vai a pagina»: il numero si intende quello stampato sulla carta; si puo' anche dire che numero ha la pagina che si sta guardando. */
@Composable
private fun DialogVai(s: SessioneEditor, pagina: Int, onChiudi: () -> Unit) {
    var numero by remember { mutableStateOf("") }
    var questa by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onChiudi,
        title = { Text("Vai a pagina") },
        text = {
            Column {
                OutlinedTextField(
                    numero, { numero = it.filter(Char::isDigit).take(5) }, singleLine = true,
                    label = { Text("Numero di pagina") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Spacer(Modifier.size(16.dp))
                Text(
                    "I numeri stampati non coincidono con quelli del PDF? Scrivi quello che c'è stampato sulla pagina che stai guardando.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    questa, { questa = it.filter(Char::isDigit).take(5) }, singleLine = true,
                    label = { Text("Numero stampato qui") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (s.scartoNumeri != 0) TextButton({ s.impostaScarto(0); onChiudi() }) { Text("Usa i numeri del PDF") }
            }
        },
        confirmButton = {
            TextButton({
                questa.toIntOrNull()?.let { s.impostaScarto(pagina + 1 - it) }
                numero.toIntOrNull()?.let { s.vaiAStampata(it) }
                onChiudi()
            }) { Text("Vai") }
        },
        dismissButton = { TextButton(onChiudi) { Text("Annulla") } },
    )
}
