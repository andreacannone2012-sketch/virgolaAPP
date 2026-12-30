package it.frumorn.tratto.ui.editor

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import it.frumorn.tratto.pdf.RicercaTestoPdf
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.DialogoAncorato
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.libri.model.LayoutLibro
import it.frumorn.tratto.ui.libri.model.ModalitaPagineLibro
import it.frumorn.tratto.ui.libri.model.PreferenzaLayoutLibro
import it.frumorn.tratto.ui.libri.ui.IconaAzioneLibro
import it.frumorn.tratto.ui.libri.reader.MotorePdfLibro
import it.frumorn.tratto.ui.libri.reader.SuperficiePaginaLibro
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import it.frumorn.tratto.ui.theme.TrattoMotion
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val TUTTE = -100

/** La pagina di sinistra del doppio che contiene [p]: la copertina (pagina 0) sta da sola, poi 1-2, 3-4... (-1 = vuoto a sinistra). */
internal fun sinistraDi(p: Int, doppia: Boolean): Int = if (!doppia) p else if (p == 0) -1 else if (p % 2 == 1) p else p - 1

/** Vero se una pagina visibile (indice del documento) corrisponde a una pagina PDF che non si è potuta disegnare. */
internal fun pdfFallitoVisibile(pagineVisibili: List<Int>, pdfDellePagine: List<Int>, fallite: Set<Int>): Boolean =
    fallite.isNotEmpty() && pagineVisibili.any { i -> pdfDellePagine.getOrNull(i)?.let { it >= 0 && it in fallite } == true }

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
        val larghezzaPannelloEffettiva = LayoutLibro.larghezzaPannelloAppunti(
            larghezzaDisponibileDp = maxWidth.value,
            larghezzaPreferitaDp = s.larghezzaAppuntiDp,
        )
        val larghezzaMassimaPannello = LayoutLibro.massimaLarghezzaPannelloAppunti(maxWidth.value)
        val larghezzaPannelloTarget = if (pannelloAppuntiAperto) larghezzaPannelloEffettiva.dp else 0.dp
        val larghezzaPannello by animateDpAsState(
            targetValue = larghezzaPannelloTarget,
            animationSpec = tween(220),
            label = "larghezza-appunti",
        )
        val spazioManiglia = if (pannelloAppuntiAperto || larghezzaPannello > 0.dp) 12.dp else 0.dp
        // Usa la larghezza animata effettiva: il layout automatico non anticipa
        // la misura finale mentre il pannello si apre o si chiude.
        val larghezzaLettore = (maxWidth - larghezzaPannello - spazioManiglia).coerceAtLeast(0.dp)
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
        val tentativiPdf = s.tentativiRenderingPdf
        val pdfPagine = s.documento?.pagine?.map { it.pagina.pdfPagina }.orEmpty()
        val pagineVisibiliLibro = if (doppia && sinistra >= 0) listOf(sinistra, sinistra + 1).filter { it in 0 until n } else listOf(p)
        val errorePaginaVisibile = pdfFallitoVisibile(pagineVisibiliLibro, pdfPagine, s.pagineFallitePdfLibro) ||
            pdfFallitoVisibile(pagineVisibiliLibro, pdfPagine, setOfNotNull(s.errorePaginaPdfSfondo))
        val errorePdfVisibile = libro && (s.erroreDocumentoPdfLibro || errorePaginaVisibile)

        LaunchedEffect(sinistra, doppia, libro) {
            if (libro && s.infoAppunti != null) {
                s.caricaPaginaAppunti(sinistra.coerceAtLeast(0))
                if (doppia) s.caricaPaginaAppunti(sinistra + 1)
            }
        }
        LaunchedEffect(p, doppia, libro) {
            if (libro) s.ripristinaVistaLibro(p)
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
        // In schermo intero le pagine prendono tutto lo spazio e l'interfaccia fissa sparisce.
        val immersivo = libro && s.schermoInteroLibro

        // Spazio riservato alla barra in basso: va a zero in schermo intero con una transizione
        // fluida, cosi' la pagina si allarga progressivamente e non salta.
        var altezzaBarra by remember { mutableFloatStateOf(0f) }
        var primaMisuraBarra by remember { mutableStateOf(true) }
        val spazioBasso = remember { Animatable(0f) }
        LaunchedEffect(immersivo, altezzaBarra) {
            if (altezzaBarra <= 0f) return@LaunchedEffect
            val target = if (immersivo) 0f else altezzaBarra
            if (primaMisuraBarra) {
                spazioBasso.snapTo(target)
                primaMisuraBarra = false
            } else {
                spazioBasso.animateTo(target, tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter))
            }
        }

        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.weight(1f).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val spreadAttivo = doppia && sinistra >= 0
                Row(
                    Modifier.weight(1f).fillMaxHeight()
                        .zoomUnicoDoppia(s, spreadAttivo)
                        .girandoColDito(libro, s, { avanti() }, { indietro() }),
                ) {
                    // La prima superficie resta sempre il primo figlio AndroidView.
                    PannelloLibro(
                        s,
                        s.vista,
                        if (!libro) TUTTE else if (spreadAttivo) sinistra else p,
                        n,
                        dorso = if (spreadAttivo) 1 else 0,
                        libro = libro,
                        tentativiPdf = tentativiPdf,
                        alFallirePagina = s::segnalaErrorePaginaPdf,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )

                    // Anche la seconda superficie mantiene sempre la stessa posizione nell'albero.
                    // In pagina singola/coperina occupa zero dp ma non viene smontata.
                    s.vistaLibro?.let { vista ->
                        PannelloLibro(
                            s,
                            vista,
                            if (spreadAttivo) sinistra + 1 else -1,
                            n,
                            dorso = if (spreadAttivo) -1 else 0,
                            libro = spreadAttivo,
                            tentativiPdf = tentativiPdf,
                            alFallirePagina = s::segnalaErrorePaginaPdf,
                            modifier = if (spreadAttivo) {
                                Modifier.weight(1f).fillMaxHeight()
                            } else {
                                Modifier.width(0.dp).fillMaxHeight()
                            },
                        )
                    }
                }

                if (pannelloAppuntiAperto || larghezzaPannello > 0.dp) {
                    Box(
                        Modifier.width(spazioManiglia).fillMaxHeight()
                            .pointerInput(s) {
                                detectDragGestures(
                                    onDragEnd = { s.salvaLarghezzaAppuntiDp() },
                                    onDragCancel = { s.salvaLarghezzaAppuntiDp() },
                                ) { change, dragAmount ->
                                    change.consume()
                                    s.aggiornaLarghezzaAppuntiDp(
                                        s.larghezzaAppuntiDp - dragAmount.x / density,
                                        larghezzaMassimaPannello,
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
                            shape = RoundedCornerShape(0.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 0.dp,
                            tonalElevation = 0.dp,
                        ) {
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Appunti", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Pagina ${s.nomePagina(p)} · solo in questo libro",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    BottoneIcona(IconaAzioneLibro.CHIUDI_APPUNTI.risorsa, "Chiudi Appunti") {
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
                // Riserva in basso: durante la transizione cresce o cala senza cambiare pagina.
                Spacer(
                    Modifier.fillMaxWidth().layout { measurable, constraints ->
                        val h = spazioBasso.value.toInt().coerceIn(0, constraints.maxHeight)
                        val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                        layout(constraints.maxWidth, h) { placeable.place(0, 0) }
                    },
                )
            }
        }

        if (libro) {
            // La barra del libro e' sovrapposta: mostrarla o nasconderla non cambia il layout delle pagine.
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).onGloballyPositioned { coordinate ->
                    if (!immersivo) {
                        val h = coordinate.size.height.toFloat()
                        if (h > 0f) altezzaBarra = h
                    }
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BarraTornaDaSalto(s)
                AnimatedVisibility(
                    visible = !immersivo || s.controlliLibroVisibili,
                    enter = fadeIn(tween(TrattoMotion.ENTER_MS)) +
                        slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { it },
                    exit = fadeOut(tween(TrattoMotion.EXIT_MS)) +
                        slideOutVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { it },
                ) {
                    BarraLibro(
                        s, doppia, sinistra, n,
                        if (immersivo) Modifier.padding(bottom = 48.dp) else Modifier,
                    ) {
                        s.impostaPreferenzaDoppiaPagina(it)
                    }
                }
            }
        }

        // Pulsanti flottanti dello schermo intero: compaiono e spariscono con una dissolvenza breve.
        AnimatedVisibility(
            visible = immersivo,
            modifier = Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 12.dp, bottom = 12.dp),
            enter = fadeIn(tween(TrattoMotion.ENTER_MS)) + scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.9f),
            exit = fadeOut(tween(TrattoMotion.EXIT_MS)) + scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.9f),
        ) {
            // Piccolo pulsante di uscita, sempre visibile nell'angolo in basso a sinistra.
            Surface(
                onClick = { s.impostaSchermoInteroLibro(false) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Icona(R.drawable.ic_fullscreen_exit, "Esci dallo schermo intero", dimensione = 20.dp)
                }
            }
        }
        AnimatedVisibility(
            visible = immersivo,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 12.dp, bottom = 12.dp),
            enter = fadeIn(tween(TrattoMotion.ENTER_MS)) + scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.9f),
            exit = fadeOut(tween(TrattoMotion.EXIT_MS)) + scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.9f),
        ) {
            // I comandi non stanno fissi: questo pulsante apre e chiude barre e tavolozza.
            Surface(
                onClick = { s.impostaControlliLibroVisibili(!s.controlliLibroVisibili) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
            ) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                    Icona(
                        if (s.controlliLibroVisibili) R.drawable.ic_expand_more else R.drawable.ic_more_vert,
                        if (s.controlliLibroVisibili) "Nascondi i comandi di lettura" else "Mostra i comandi di lettura",
                        dimensione = 20.dp,
                    )
                }
            }
        }

        // Un solo messaggio per tutto il lettore: errore del documento o della pagina visibile.
        if (errorePdfVisibile) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.align(Alignment.Center).padding(24.dp).widthIn(max = 380.dp),
            ) {
                Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icona(R.drawable.ic_picture_as_pdf, null, tinta = MaterialTheme.colorScheme.onErrorContainer, dimensione = 26.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        if (s.erroreDocumentoPdfLibro) "Non riesco ad aprire il PDF" else "Non riesco a mostrare questa pagina",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (s.erroreDocumentoPdfLibro) {
                            "Il file non si apre con i lettori del dispositivo. Controlla che non sia danneggiato o protetto da password."
                        } else {
                            "Le altre pagine restano disponibili. Puoi riprovare a disegnare questa."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    androidx.compose.material3.Button(onClick = { s.riprovaRenderingPdf() }) { Text("Riprova") }
                }
            }
        }

    }
}

/**
 * «Chiedi su questa selezione»: pannello ancorato al comando Chiedi della barra del lazo.
 * Prima il suggerimento, poi, se serve, la soluzione.
 */
@Composable
internal fun PannelloAiuto(s: SessioneEditor, modifier: Modifier = Modifier) {
    val aiuto = s.aiuto ?: return
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icona(R.drawable.ic_auto_stories, null, tinta = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Chiedi su questa selezione", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                BottoneIcona(R.drawable.ic_close, "Chiudi") { s.chiudiAiuto() }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Prima un suggerimento; poi, se serve, la soluzione.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (aiuto.attesa) {
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (aiuto.suggerimento.isEmpty()) "Penso a un suggerimento…" else "Scrivo la soluzione…",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            aiuto.errore?.let { errore ->
                Text(errore, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp))
                TextButton(onClick = s::riprovaAiuto) { Text("Riprova") }
            }
            if (aiuto.suggerimento.isNotEmpty()) {
                Text("Suggerimento", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
                Spacer(Modifier.height(6.dp))
                Text(aiuto.suggerimento, style = MaterialTheme.typography.bodyLarge)
            }
            if (aiuto.soluzione.isNotEmpty()) {
                Text("Soluzione", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
                Spacer(Modifier.height(6.dp))
                Text(aiuto.soluzione, style = MaterialTheme.typography.bodyLarge)
            }
            if (aiuto.suggerimento.isNotEmpty() && aiuto.soluzione.isEmpty() && !aiuto.attesa) {
                Spacer(Modifier.height(16.dp))
                androidx.compose.material3.Button(onClick = s::mostraSoluzione, modifier = Modifier.fillMaxWidth()) { Text("Mostra la soluzione") }
            }
            if (aiuto.attesa) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = s::chiudiAiuto) { Text("Annulla") }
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
                    Modifier.padding(start = 16.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icona(R.drawable.ic_arrow_back, null, dimensione = 16.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Torna a pag. ${s.nomePagina(precedente)}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(end = 4.dp))
                    // Area di tocco di 48 dp: la X resta piccola, ma si centra comodamente con il dito.
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = { s.annullaSalto() }),
                        contentAlignment = Alignment.Center
                    ) {
                        Icona(IconaAzioneLibro.CHIUDI_SALTO.risorsa, "Nascondi avviso", dimensione = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PannelloLibro(
    s: SessioneEditor,
    vistaLibro: EditorView,
    pagina: Int,
    n: Int,
    dorso: Int,
    libro: Boolean,
    tentativiPdf: Int,
    alFallirePagina: (Int) -> Unit,
    modifier: Modifier,
) {
    Pannello(
        vista = vistaLibro,
        pagina = pagina,
        n = n,
        dorso = dorso,
        modifier = modifier,
        motorePdf = if (libro) s.motorePdfLibro else null,
        mostraPdf = libro,
        tentativo = tentativiPdf,
        alFallirePagina = alFallirePagina,
    )
}

/** L'etichetta sul bordo della pagina: «Appunti p. N» sul libro (col pallino se ci sono appunti), «Libro p. N» sugli appunti. */
@Composable
private fun Pannello(
    vista: EditorView,
    pagina: Int,
    n: Int,
    dorso: Int,
    modifier: Modifier,
    motorePdf: MotorePdfLibro? = null,
    mostraPdf: Boolean = false,
    tentativo: Int = 0,
    alFallirePagina: (Int) -> Unit = {},
) {
    AndroidView(
        factory = { context -> SuperficiePaginaLibro(context, vista) },
        modifier = modifier,
        update = { superficie ->
            superficie.configura(
                motorePdf = motorePdf,
                mostraPdf = mostraPdf,
                pagina = pagina,
                numeroPagine = n,
                dorso = dorso,
                tentativo = tentativo,
                alFallirePagina = alFallirePagina,
            )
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
    var cerca by remember { mutableStateOf(false) }
    // I pannelli nascono dai pulsanti che li aprono.
    var ancoraSfoglia by remember { mutableStateOf(Rect.Zero) }
    var ancoraCerca by remember { mutableStateOf(Rect.Zero) }
    var ancoraEtichetta by remember { mutableStateOf(Rect.Zero) }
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
    val indiceBtn: @Composable () -> Unit = { BottoneIcona(IconaAzioneLibro.INDICE.risorsa, "Pagine, indice e segnalibri", modifier = Modifier.onGloballyPositioned { ancoraSfoglia = it.boundsInRoot() }) { sfoglia = true } }
    val cercaBtn: @Composable () -> Unit = { BottoneIcona(IconaAzioneLibro.CERCA.risorsa, "Cerca nel PDF", modifier = Modifier.onGloballyPositioned { ancoraCerca = it.boundsInRoot() }) { cerca = true } }
    val segnalibroBtn: @Composable () -> Unit = {
        BottoneIcona(if (segnata) R.drawable.ic_bookmark_filled else IconaAzioneLibro.SEGNALIBRO.risorsa, if (segnata) "Togli il segnalibro" else "Segna la pagina", selezionato = segnata, annunciaSelezione = true) {
            s.alternaSegnalibro(visibili)
        }
    }
    val appuntiBtn: @Composable () -> Unit = {
        BottoneIcona(
            if (s.pannelloAppuntiAperto) IconaAzioneLibro.CHIUDI_APPUNTI.risorsa else IconaAzioneLibro.APPUNTI.risorsa,
            if (s.pannelloAppuntiAperto) "Chiudi Appunti" else "Apri Appunti",
            selezionato = s.pannelloAppuntiAperto,
            annunciaSelezione = true,
        ) { s.apriChiudiPannelloAppunti() }
    }
    val layoutBtn: @Composable () -> Unit = {
        BottoneIcona(
            if (doppia) IconaAzioneLibro.PAGINA_SINGOLA.risorsa else IconaAzioneLibro.DOPPIA_PAGINA.risorsa,
            if (doppia) "Passa a pagina singola" else "Passa a doppia pagina",
            selezionato = doppia,
            annunciaSelezione = true,
        ) { onCambiaLayout(!doppia) }
    }
    val precedenteBtn: @Composable () -> Unit = {
        BottoneIcona(IconaAzioneLibro.PRECEDENTE.risorsa, "Pagina precedente", attivo = sinistra > (if (doppia) -1 else 0)) {
            s.vaiALibro(if (doppia) sinistra - passo else s.paginaLibro - 1)
        }
    }
    val successivaBtn: @Composable () -> Unit = {
        BottoneIcona(IconaAzioneLibro.SUCCESSIVA.risorsa, "Pagina successiva", attivo = (if (doppia) sinistra + passo else s.paginaLibro + 1) <= n - 1) {
            s.vaiALibro(if (doppia) sinistra + passo else s.paginaLibro + 1)
        }
    }
    val schermoInteroBtn: @Composable () -> Unit = {
        BottoneIcona(IconaAzioneLibro.SCHERMO_INTERO.risorsa, "Schermo intero") {
            s.impostaSchermoInteroLibro(true)
        }
    }
    val sliderPagina: @Composable (Modifier) -> Unit = { m ->
        if (n > 1) {
            Slider(
                value = s.paginaLibro.toFloat(), onValueChange = { s.vaiALibro(it.roundToInt()) },
                valueRange = 0f..(n - 1).toFloat(), modifier = m,
            )
        } else {
            Spacer(m)
        }
    }
    // Toccando l'etichetta si scrive il numero della pagina a cui andare.
    val etichettaPagina: @Composable (Modifier) -> Unit = { m ->
        Text(
            etichetta, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = m.onGloballyPositioned { ancoraEtichetta = it.boundsInRoot() }
                .clickable { s.ancoraVaiPagina = ancoraEtichetta; s.vaiPagina = if (doppia) maxOf(sinistra, 0) else s.paginaLibro }.padding(horizontal = 8.dp, vertical = 12.dp),
        )
    }
    Surface(
        modifier = modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 20.dp).widthIn(max = 720.dp).fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        BoxWithConstraints {
            // Su schermi stretti i comandi si dividono in due righe: nessun pulsante o slider sparisce.
            if (maxWidth < 640.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        indiceBtn(); cercaBtn(); segnalibroBtn(); appuntiBtn(); layoutBtn()
                        if (!s.schermoInteroLibro) schermoInteroBtn()
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        precedenteBtn()
                        sliderPagina(Modifier.weight(1f).padding(horizontal = 4.dp))
                        etichettaPagina(Modifier.widthIn(max = 150.dp))
                        successivaBtn()
                    }
                }
            } else {
                Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    indiceBtn(); cercaBtn(); segnalibroBtn(); appuntiBtn(); layoutBtn()
                    if (!s.schermoInteroLibro) schermoInteroBtn()
                    precedenteBtn()
                    sliderPagina(Modifier.weight(1f).padding(horizontal = 8.dp))
                    etichettaPagina(Modifier)
                    successivaBtn()
                }
            }
        }
    }
    if (sfoglia) SfogliaLibro(s, ancoraSfoglia) { sfoglia = false }
    if (cerca) DialogCercaLibro(s, ancoraCerca) { cerca = false }
}

/** «Vai a pagina»: il numero si intende quello stampato sulla carta; si puo' anche dire che numero ha la pagina che si sta guardando. */
@Composable
internal fun DialogVai(s: SessioneEditor, pagina: Int, ancora: Rect, onChiudi: () -> Unit) {
    var numero by remember { mutableStateOf("") }
    var questa by remember { mutableStateOf("") }
    var corrispondenza by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }
    DialogoAncorato(ancora = ancora, onChiudi = onChiudi, larghezzaMassima = 480.dp) {
            Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState())) {
                Text("Vai a pagina", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(16.dp))
                // Un campo solo per il numero: la corrispondenza con il PDF si imposta una volta per libro.
                OutlinedTextField(
                    numero, { numero = it.filter(Char::isDigit).take(5); errore = null }, singleLine = true,
                    label = { Text(if (s.scartoNumeri == 0) "Numero di pagina" else "Numero stampato sulla pagina") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (s.scartoNumeri != 0) {
                    Text(
                        "Per questo libro la pagina stampata ${pagina + 1 - s.scartoNumeri} corrisponde alla pagina ${pagina + 1} del PDF.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    TextButton({ s.impostaScarto(0); onChiudi() }) { Text("Usa i numeri del PDF") }
                } else if (!corrispondenza) {
                    TextButton({ corrispondenza = true }) { Text("I numeri non corrispondono al PDF?") }
                }
                if (corrispondenza && s.scartoNumeri == 0) {
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "Si imposta una volta per questo libro: scrivi il numero stampato sulla pagina che stai guardando (la pagina ${pagina + 1} del PDF).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        questa, { questa = it.filter(Char::isDigit).take(5); errore = null }, singleLine = true,
                        label = { Text("Numero stampato qui") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
                    )
                }
                if (errore != null) Text(
                    errore!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onChiudi) { Text("Annulla") }
                    TextButton({
                        val num = numero.toIntOrNull()
                        val qui = questa.toIntOrNull()
                        val nuovoScarto = qui?.let { pagina + 1 - it }
                        val scartoEffettivo = nuovoScarto ?: s.scartoNumeri
                        val messaggio = when {
                            num == null && qui == null -> "Scrivi il numero di pagina."
                            (num != null && num <= 0) || (qui != null && qui <= 0) -> "I numeri di pagina devono essere maggiori di zero."
                            num != null -> {
                                val minimo = 1 - scartoEffettivo
                                val massimo = s.numeroPagine - scartoEffettivo
                                if (num !in minimo..massimo) "Pagina fuori intervallo. Scegli un numero tra $minimo e $massimo." else null
                            }
                            else -> null
                        }
                        if (messaggio != null) {
                            errore = messaggio
                        } else {
                            if (nuovoScarto != null) s.impostaScarto(nuovoScarto)
                            if (num != null) s.vaiAStampata(num)
                            onChiudi()
                        }
                    }) { Text("Vai") }
                }
            }
    }
}



/** Ricerca nel testo incorporato del PDF. I risultati restano locali e portano direttamente alla pagina. */
@Composable
private fun DialogCercaLibro(s: SessioneEditor, ancora: Rect, onChiudi: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var risultati by remember { mutableStateOf<List<RicercaTestoPdf.Risultato>>(emptyList()) }
    var messaggio by remember { mutableStateOf<String?>(null) }
    var caricamento by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var lavoro by remember { mutableStateOf<Job?>(null) }

    DialogoAncorato(
        ancora = ancora,
        onChiudi = { lavoro?.cancel(); onChiudi() },
        larghezzaMassima = 520.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text("Cerca in questa pagina", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; messaggio = null },
                singleLine = true,
                label = { Text("Parola o frase") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(),
            )
            messaggio?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
            if (caricamento) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("  Cerco in questa pagina…", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (risultati.isNotEmpty()) {
                Text("Risultato nella pagina ${s.nomePagina(s.paginaLibro)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(risultati, key = { it.pagina }) { risultato ->
                        Column(
                            Modifier.fillMaxWidth().clickable {
                                s.vaiALibro(risultato.pagina)
                                onChiudi()
                            }.padding(vertical = 9.dp),
                        ) {
                            Text(
                                "Pagina ${s.nomePagina(risultato.pagina)} · ${risultato.occorrenze} ${if (risultato.occorrenze == 1) "occorrenza" else "occorrenze"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(risultato.estratto, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                        }
                        androidx.compose.material3.HorizontalDivider()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton({ lavoro?.cancel(); onChiudi() }) { Text("Chiudi") }
                TextButton(
                    enabled = !caricamento && query.trim().length >= 2,
                    onClick = {
                        lavoro?.cancel()
                        caricamento = true
                        risultati = emptyList()
                        messaggio = null
                        val richiesta = query.trim()
                        lavoro = scope.launch {
                            try {
                                risultati = s.cercaNelLibro(richiesta, s.paginaLibro)
                                if (risultati.isEmpty()) messaggio = "Nessun risultato in questa pagina. Se è una scansione, il testo potrebbe non essere selezionabile."
                            } catch (annullata: CancellationException) {
                                throw annullata
                            } catch (errore: Exception) {
                                messaggio = errore.message ?: "Non riesco a leggere il testo di questo PDF."
                            } finally {
                                caricamento = false
                            }
                        }
                    },
                ) { Text("Cerca") }
            }
        }
    }
}
