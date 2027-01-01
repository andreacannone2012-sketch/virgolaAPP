package it.frumorn.tratto.ui.editor

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.lerp
import it.frumorn.tratto.ui.theme.accentoTesto
import android.graphics.RectF
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import it.frumorn.tratto.lezione.Lezioni
import it.frumorn.tratto.R
import it.frumorn.tratto.data.Penna
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.editor.Lavagna
import it.frumorn.tratto.editor.ModoGomma
import it.frumorn.tratto.editor.StatoStrumenti
import it.frumorn.tratto.editor.Strumento
import it.frumorn.tratto.ink.Pennelli
import it.frumorn.tratto.scrittura.Trascrittore
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.DialogoAncorato
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.PannelloAncorato
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.premibile
import it.frumorn.tratto.ui.theme.Eyebrow
import it.frumorn.tratto.ui.theme.LocalTrattoColors
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SharedTransitionScope.SchermataEditor(
    stato: StatoApp,
    destinazione: Schermata.Editor,
    sessione: SessioneEditor,
    animazione: AnimatedVisibilityScope,
) {
    val colori = LocalTrattoColors.current
    val scuro = MaterialTheme.colorScheme.background.luminanceBassa()
    LaunchedEffect(scuro) {
        sessione.applicaColori(scuro, colori.paper.toArgb(), colori.desk.toArgb(), colori.paperLine.toArgb())
    }

    // Indietro predittivo: la nota si rimpicciolisce seguendo il dito, poi torna nella sua scheda.
    val indietro = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // Contesto dell'esercitazione: la Nota aperta e' il lavoro di un tentativo di verifica.
    val contestoVerifica = stato.verificaInCorso?.takeIf { it.notaId == destinazione.id }
    val tentativoVerifica = contestoVerifica?.let { c ->
        stato.verifiche.verifiche.value.firstOrNull { it.id == c.verificaId }?.tentativi?.firstOrNull { it.id == c.tentativoId }
    }
    val esercitazioneInCorso = contestoVerifica != null && tentativoVerifica?.stato == it.frumorn.tratto.verifiche.StatoTentativo.IN_CORSO
    PredictiveBackHandler { eventi ->
        if (contestoVerifica != null) {
            try {
                eventi.collect { indietro.snapTo(0f) }
                if (esercitazioneInCorso) {
                    stato.confermaUscitaVerifica = true
                } else {
                    stato.verificaInCorso = null
                    stato.schermata = Schermata.VerificaDettaglio(contestoVerifica.verificaId)
                }
            } catch (e: CancellationException) {
                throw e
            }
            return@PredictiveBackHandler
        }
        try {
            eventi.collect { indietro.snapTo(it.progress) }
            // Gesto confermato: azzera la trasformazione prima di cambiare schermata.
            indietro.snapTo(0f)
            stato.indietroEditor()
        } catch (e: CancellationException) {
            scope.launch { indietro.animateTo(0f, tween(TrattoMotion.EXIT_MS)) }
            throw e
        }
    }

    // Parti dello schermo dove l'inchiostro non deve disegnare.
    val maschere = remember { mutableStateMapOf<String, RectF>() }
    LaunchedEffect(maschere.toMap(), sessione.libro) { sessione.impostaMascheraTutte(maschere.values.toList()) }
    fun Modifier.maschera(nome: String) = onGloballyPositioned { c ->
        val b = c.boundsInRoot()
        maschere[nome] = RectF(b.left, b.top, b.right, b.bottom)
    }

    val immersivo = sessione.libro && sessione.schermoInteroLibro
    var pannello by remember { mutableStateOf(false) }
    var miniMappaNascosta by remember { mutableStateOf(false) }
    var ancoraPannello by remember { mutableStateOf<Rect?>(null) }
    var coloriSelezione by remember { mutableStateOf(false) }
    var ancoraColoriSelezione by remember { mutableStateOf<Rect?>(null) }
    var ancoraTrascrizione by remember { mutableStateOf<Rect?>(null) }
    var ancoraAiuto by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(sessione.selezione) { if (!sessione.selezione) coloriSelezione = false }
    LaunchedEffect(immersivo) { if (immersivo) pannello = false }
    // Spazio coperto dalle barre in alto: in schermo intero va a zero con una transizione fluida.
    // Il foglio della pagina segue il valore senza ricomporre il lettore a ogni fotogramma.
    var altezzaBarreAlta by remember { mutableFloatStateOf(0f) }
    var primaMisuraBarre by remember { mutableStateOf(true) }
    val spazioBarre = remember { Animatable(0f) }
    LaunchedEffect(immersivo, altezzaBarreAlta) {
        if (altezzaBarreAlta <= 0f) return@LaunchedEffect
        val target = if (immersivo) 0f else altezzaBarreAlta
        if (primaMisuraBarre) {
            spazioBarre.snapTo(target)
            primaMisuraBarre = false
        } else {
            spazioBarre.animateTo(target, tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter))
        }
    }
    LaunchedEffect(sessione.libro) {
        if (sessione.libro) sessione.impostaSpazioSopra(spazioBarre.value)
    }
    LaunchedEffect(Unit) {
        snapshotFlow { spazioBarre.value }.collect { spazio ->
            if (sessione.libro) sessione.impostaSpazioSopra(spazio)
        }
    }
    // Indietro esce prima dai comandi a comparsa, poi dallo schermo intero: non lascia il libro.
    androidx.activity.compose.BackHandler(enabled = sessione.libro && sessione.schermoInteroLibro) {
        if (sessione.controlliLibroVisibili) sessione.impostaControlliLibroVisibili(false)
        else sessione.impostaSchermoInteroLibro(false)
    }
    val forma = MaterialTheme.shapes.extraLarge
    val scegliImmagine = rememberSceltaImmagine(sessione)

    // In modalita' libro Indietro chiude prima il pannello Appunti, se aperto.
    androidx.activity.compose.BackHandler(enabled = sessione.libro && sessione.pannelloAppuntiAperto) { sessione.chiudiPannelloAppunti() }
    // Indietro chiude prima la casella di testo in modifica, poi la selezione dell'oggetto, e solo dopo la nota.
    androidx.activity.compose.BackHandler(enabled = sessione.oggetto != null && sessione.campoTesto == null) { sessione.oggetti.chiudi() }
    androidx.activity.compose.BackHandler(enabled = sessione.campoTesto != null) { sessione.vista.chiudiTesto() }
    androidx.activity.compose.BackHandler(enabled = pannello) { pannello = false }
    androidx.activity.compose.BackHandler(enabled = coloriSelezione) { coloriSelezione = false }
    androidx.activity.compose.BackHandler(enabled = sessione.trascrizione != null) { sessione.chiudiTrascrizione() }
    androidx.activity.compose.BackHandler(enabled = sessione.bozzaSegnalibro != null) { sessione.annullaBozzaSegnalibro() }
    androidx.activity.compose.BackHandler(enabled = sessione.vaiPagina != null) { sessione.vaiPagina = null }
    androidx.activity.compose.BackHandler(enabled = sessione.aiuto != null) { sessione.chiudiAiuto() }

    Box(
        Modifier
            .fillMaxSize()
            .sharedBounds(
                rememberSharedContentState(destinazione.origine), animazione,
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop, Alignment.TopCenter),
                clipInOverlayDuringTransition = OverlayClip(MaterialTheme.shapes.medium),
            )
            .graphicsLayer {
                val p = indietro.value
                scaleX = 1f - 0.1f * p; scaleY = 1f - 0.1f * p
                shape = forma
                clip = p > 0f
                alpha = 1f - 0.2f * p
            }
            .background(colori.desk),
    ) {
        LibroUi(sessione, Modifier.fillMaxSize())
        EtichettaSuggerimento(sessione.suggerimento, sessione.vista) { sessione.scriviSuggerimento() }

        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.onGloballyPositioned {
                val altezza = it.size.height.toFloat()
                // Ricorda l'ultima altezza utile: in schermo intero le barre spariscono e tornano.
                if (!immersivo && altezza > 0f) altezzaBarreAlta = altezza
                // Fuori dal libro lo spazio segue subito il layout, come prima.
                if (!sessione.libro) sessione.impostaSpazioSopra(altezza)
            }) {
                AnimatedVisibility(
                    visible = !immersivo || sessione.controlliLibroVisibili,
                    enter = fadeIn(tween(TrattoMotion.ENTER_MS)) +
                        slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { -it / 8 },
                    exit = fadeOut(tween(TrattoMotion.EXIT_MS)) +
                        slideOutVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { -it / 8 },
                ) {
                    Column {
                        BarraSuperiore(stato, sessione, Modifier.maschera("barra"))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            Tavolozza(
                                sessione,
                                pannello,
                                onPannello = { aperto, ancora ->
                                    pannello = aperto
                                    if (ancora != null) ancoraPannello = ancora
                                },
                                scegliImmagine,
                                modifier = Modifier.padding(top = 12.dp, bottom = 12.dp).maschera("tavolozza"),
                            )
                        }
                    }
                }
            }
        }

        // Il pannello segue lo strumento che lo ha aperto, anche se la barra si sposta o cambia larghezza.
        androidx.compose.animation.AnimatedVisibility(
            visible = pannello && ancoraPannello != null,
            modifier = Modifier.fillMaxSize(),
            enter = scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 0f)) + fadeIn(tween(160)),
            exit = scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.97f, transformOrigin = TransformOrigin(0.5f, 0f)) + fadeOut(tween(TrattoMotion.EXIT_MS)),
        ) {
            DisposableEffect(Unit) { onDispose { maschere.remove("pannello") } }
            PannelloAncorato(ancoraPannello ?: Rect.Zero, larghezzaMassima = 420.dp, onChiudi = { pannello = false }) { pannelloModifier ->
                PannelloStrumento(
                    sessione,
                    onChiudi = { pannello = false },
                    modifier = pannelloModifier.maschera("pannello"),
                )
            }
        }

        // Barra delle azioni sulla selezione del lazo.
        AnimatedVisibility(
            visible = sessione.selezione,
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 28.dp),
            enter = slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { it } + fadeIn(),
            exit = slideOutVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { it } + fadeOut(),
        ) {
            DisposableEffect(Unit) { onDispose { maschere.remove("selezione") } }
            BarraSelezione(
                sessione,
                Modifier.maschera("selezione"),
                coloriAperti = coloriSelezione,
                onColori = { aperto, ancora ->
                    coloriSelezione = aperto
                    if (ancora != null) ancoraColoriSelezione = ancora
                },
                onTrascriviAnchor = { ancoraTrascrizione = it },
                onChiediAnchor = { ancoraAiuto = it },
            )
        }

        // La tavolozza del lazo si apre vicino al comando Colore, non al centro della barra.
        if (sessione.selezione) {
            ancoraColoriSelezione?.let { ancora ->
                androidx.compose.animation.AnimatedVisibility(
                    visible = coloriSelezione,
                    modifier = Modifier.fillMaxSize(),
                    enter = scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeIn(tween(140)),
                    exit = scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.97f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeOut(tween(TrattoMotion.EXIT_MS)),
                ) {
                    DisposableEffect(Unit) { onDispose { maschere.remove("coloriSelezione") } }
                    PannelloAncorato(ancora, larghezzaMassima = 310.dp, margine = 10.dp, onChiudi = { coloriSelezione = false }) { pannelloModifier ->
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                            shadowElevation = 8.dp,
                            modifier = pannelloModifier.maschera("coloriSelezione"),
                        ) {
                            Box(Modifier.padding(10.dp)) {
                                GrigliaColori(StatoStrumenti.TAVOLOZZA, 0) {
                                    sessione.vista.coloraSelezione(it)
                                    coloriSelezione = false
                                }
                            }
                        }
                    }
                }
            }
        }

        // Il pannello della trascrizione si apre vicino al comando che l'ha richiesto.
        if (sessione.trascrizione != null) {
            ancoraTrascrizione?.let { ancora ->
                androidx.compose.animation.AnimatedVisibility(
                    visible = true,
                    modifier = Modifier.fillMaxSize(),
                    enter = scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.96f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeIn(tween(160)),
                    exit = scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.98f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeOut(tween(TrattoMotion.EXIT_MS)),
                ) {
                    DisposableEffect(Unit) { onDispose { maschere.remove("trascrizione") } }
                    PannelloAncorato(ancora, larghezzaMassima = 560.dp, onChiudi = { sessione.chiudiTrascrizione() }) { pannelloModifier ->
                        PannelloTrascrizione(stato, sessione, pannelloModifier.maschera("trascrizione"))
                    }
                }
            }
        }

        // «Chiedi su questa selezione»: nasce dal comando Chiedi della barra del lazo.
        if (sessione.aiuto != null) {
            ancoraAiuto?.let { ancora ->
                androidx.compose.animation.AnimatedVisibility(
                    visible = true,
                    modifier = Modifier.fillMaxSize(),
                    enter = scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.96f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeIn(tween(160)),
                    exit = scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.98f, transformOrigin = TransformOrigin(0.5f, 1f)) + fadeOut(tween(TrattoMotion.EXIT_MS)),
                ) {
                    DisposableEffect(Unit) { onDispose { maschere.remove("aiuto") } }
                    PannelloAncorato(ancora, larghezzaMassima = 460.dp, onChiudi = { sessione.chiudiAiuto() }) { pannelloModifier ->
                        PannelloAiuto(sessione, pannelloModifier.maschera("aiuto"))
                    }
                }
            }
        }

        // "Incolla" quando c'e' qualcosa negli appunti e il lazo e' attivo.
        AnimatedVisibility(
            visible = !sessione.selezione && sessione.strumenti.strumento == Strumento.LAZO && sessione.haAppunti,
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 28.dp),
            enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f),
        ) {
            Surface(onClick = { sessione.incolla() }, shape = CircleShape, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 4.dp) {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icona(R.drawable.ic_content_copy, null, dimensione = 20.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Incolla", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Barra dell'immagine o della casella di testo selezionata.
        AnimatedVisibility(
            visible = sessione.oggetto != null && sessione.campoTesto == null,
            modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 28.dp),
            enter = slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { it } + fadeIn(),
            exit = slideOutVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { it } + fadeOut(),
        ) {
            DisposableEffect(Unit) { onDispose { maschere.remove("oggetto") } }
            BarraOggetto(sessione, Modifier.maschera("oggetto"))
        }

        IndicatorePagina(sessione, Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = if (immersivo) 72.dp else 20.dp, start = 20.dp, end = 20.dp, top = 20.dp))

        // Mini-mappa, zoom e «Vedi tutto»: solo sulla lavagna, quando non ci sono barre in basso che si sovrappongono.
        if (sessione.lavagna && !sessione.selezione && sessione.oggetto == null && sessione.campoTesto == null) {
            DisposableEffect(Unit) { onDispose { maschere.remove("minimappa") } }
            val posizione = Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 16.dp, bottom = 20.dp).maschera("minimappa")
            AnimatedContent(
                targetState = miniMappaNascosta,
                modifier = posizione,
                transitionSpec = {
                    (fadeIn(tween(TrattoMotion.ENTER_MS)) + scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.9f, transformOrigin = TransformOrigin(0f, 1f))) togetherWith
                        (fadeOut(tween(TrattoMotion.EXIT_MS)) + scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.94f, transformOrigin = TransformOrigin(0f, 1f)))
                },
                label = "minimappa",
            ) { nascosta ->
                if (nascosta) MiniMappaNascosta { miniMappaNascosta = false }
                else MiniMappa(sessione, onNascondi = { miniMappaNascosta = true })
            }
        }

        // Il nome del segnalibro si scrive vicino al punto toccato sulla lavagna.
        AnimatedContent(
            targetState = sessione.bozzaSegnalibro,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                (scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.94f) + fadeIn(tween(140))) togetherWith
                    (scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit), targetScale = 0.97f) + fadeOut(tween(TrattoMotion.EXIT_MS)))
            },
            label = "bozzaSegnalibro",
        ) { b ->
            if (b != null) {
                DisposableEffect(Unit) { onDispose { maschere.remove("segnalibro") } }
                PannelloAncorato(
                    ancora = Rect(b.schermoX - 1f, b.schermoY - 1f, b.schermoX + 1f, b.schermoY + 1f),
                    larghezzaMassima = 340.dp,
                    onChiudi = { sessione.annullaBozzaSegnalibro() },
                ) { pannelloModifier ->
                    PannelloNuovoSegnalibro(
                        segnaposto = if (b.libro) "Nome (vuoto = Segnalibro ${sessione.segnalibri.size + 1})"
                        else "Nome (vuoto = Segnalibro ${sessione.segnalibriLavagna.size + 1})",
                        onSalva = { sessione.confermaBozzaSegnalibro(it) },
                        onAnnulla = { sessione.annullaBozzaSegnalibro() },
                        modifier = pannelloModifier.maschera("segnalibro"),
                    )
                }
            }
        }

        // Barra di formato della casella di testo, sopra la tastiera.
        if (sessione.campoTesto != null) {
            DisposableEffect(Unit) { onDispose { maschere.remove("testo"); sessione.vista.spazioSotto = 0f } }
            BarraTesto(
                sessione,
                Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                    .maschera("testo")
                    .onGloballyPositioned { c -> sessione.vista.spazioSotto = (sessione.vista.height - c.boundsInRoot().top).coerceAtLeast(0f) },
            )
        }

        // I pannelli di collegamento e QR nascono dal punto toccato sulla pagina.
        fun ancoraPunto(): Rect {
            val p = sessione.puntoCollegamento ?: Offset.Zero
            return Rect(p.x - 1f, p.y - 1f, p.x + 1f, p.y + 1f)
        }
        sessione.linkInAttesa?.let { uri ->
            DialogoAncorato(ancoraPunto(), onChiudi = { sessione.annullaLinkEsterno() }) {
                Column(Modifier.padding(20.dp)) {
                    Text("Aprire il collegamento?", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(uri.host ?: uri.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { sessione.annullaLinkEsterno() }) { Text("Annulla") }
                        TextButton(onClick = { sessione.apriLinkEsterno() }) { Text("Apri") }
                    }
                }
            }
        }
        sessione.contenutoQrInAttesa?.let { contenuto ->
            DialogoAncorato(ancoraPunto(), onChiudi = { sessione.chiudiContenutoQr() }) {
                Column(Modifier.padding(20.dp)) {
                    Text("Contenuto del codice QR", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(contenuto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { sessione.chiudiContenutoQr() }) { Text("Chiudi") }
                        TextButton(onClick = { sessione.copiaContenutoQr() }) { Text("Copia") }
                    }
                }
            }
        }
        // «Vai a pagina» nasce dal numero di pagina toccato nella barra del libro.
        sessione.vaiPagina?.let { pg ->
            DialogVai(sessione, pg, sessione.ancoraVaiPagina) { sessione.vaiPagina = null }
        }
        MenuContestuale(sessione, scegliImmagine)
    }
}

private fun Color.luminanceBassa() = (red * 0.299f + green * 0.587f + blue * 0.114f) < 0.5f

@Composable
private fun BarraSuperiore(stato: StatoApp, s: SessioneEditor, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    // Se la nota e' nata da una lezione, il menu offre di rivederla.
    var lezioneId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(s.id) { lezioneId = if (Lezioni.DISPONIBILE) Lezioni.trovaPerNota(context, stato.archivio, s.id) else null }
    // Libro e appunti si rimandano l'uno all'altro: dal libro agli appunti e dagli appunti alla stessa pagina del libro.
    val tutteLeNote by stato.archivio.note.collectAsState()
    val questaNota = tutteLeNote.find { it.id == s.id }
    val appuntiInfo = questaNota?.appuntiId?.let { a -> tutteLeNote.find { it.id == a } }
    val libroInfo = questaNota?.libroId?.let { l -> tutteLeNote.find { it.id == l } }
    val creaPdfLibro = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> if (uri != null) s.esportaLibroPdf(uri) }
    // Il pulsante per riascoltare la lezione da cui e' nata la nota (solo versione completa).
    val riascolto = remember { Lezioni.riascolto(context, stato.archivio) }
    DisposableEffect(riascolto) { onDispose { riascolto.ferma() } }
    LaunchedEffect(riascolto.passo, riascolto.inCorso) {
        s.evidenziaPasso(if (riascolto.inCorso) riascolto.passo else null)
    }
    DisposableEffect(s) { onDispose { s.evidenziaPasso(null) } }
    LaunchedEffect(riascolto.avviso) {
        riascolto.avviso?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
    }
    var menu by remember { mutableStateOf(false) }
    var pannelloPagine by remember { mutableStateOf(false) }
    var sottomenu by remember { mutableIntStateOf(0) }
    // I pannelli e le conferme nascono dai pulsanti che li aprono.
    var ancoraAltro by remember { mutableStateOf(Rect.Zero) }
    var rettangoloElimina by remember { mutableStateOf(Rect.Zero) }
    var ancoraConferma by remember { mutableStateOf(Rect.Zero) }
    if (pannelloPagine) PannelloPagine(s, ancoraAltro) { pannelloPagine = false }
    var confermaEliminaPagina by remember { mutableStateOf(false) }
    if (confermaEliminaPagina) {
        DialogoAncorato(ancoraConferma, onChiudi = { confermaEliminaPagina = false }) {
            Column(Modifier.padding(20.dp)) {
                Text("Eliminare la pagina ${s.pagina + 1}?", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Se cambi idea puoi recuperarla con Annulla.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton({ confermaEliminaPagina = false }) { Text("Annulla") }
                    TextButton({ s.eliminaPagina(); confermaEliminaPagina = false }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    var inCorso by remember { mutableStateOf(false) }
    fun esporta(azione: suspend (it.frumorn.tratto.data.NotaInfo) -> Unit) {
        menu = false
        scope.launch {
            inCorso = true
            try {
                val info = s.salvaEAttendi() ?: return@launch
                azione(info)
            } catch (e: Exception) {
                android.widget.Toast.makeText(context, "Esportazione non riuscita: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
            } finally {
                inCorso = false
            }
        }
    }
    val salvaPdf = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri -> if (uri != null) esporta { info -> it.frumorn.tratto.ui.esporta.Esporta.salvaPdf(context, stato.archivio, info, uri) } }
    var titolo by remember(s.titolo) { mutableStateOf(s.titolo) }
    // Collegamento a Google Docs (solo versione completa): pallino accanto al titolo e voci del menu.
    val docs = rememberGoogleDocs(s)
    val notaTentativo = stato.verificaInCorso?.notaId == s.id
    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints {
        // Sugli schermi stretti le azioni secondarie passano nel menu «Altro»: il titolo resta leggibile.
        val barraCompatta = maxWidth < 720.dp
        Column {
            Row(
                Modifier.windowInsetsPadding(WindowInsets.statusBars).height(72.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GruppoBarra { BottoneIcona(R.drawable.ic_arrow_back, if (notaTentativo) "Torna alla verifica" else if (stato.libroDaRiprendere != null) "Torna al libro" else "Torna alle note") {
                    val c = stato.verificaInCorso
                    if (c != null && c.notaId == s.id) {
                        val t = stato.verifiche.verifiche.value.firstOrNull { it.id == c.verificaId }?.tentativi?.firstOrNull { it.id == c.tentativoId }
                        if (t?.stato == it.frumorn.tratto.verifiche.StatoTentativo.IN_CORSO) {
                            stato.confermaUscitaVerifica = true
                        } else {
                            stato.verificaInCorso = null
                            stato.schermata = Schermata.VerificaDettaglio(c.verificaId)
                        }
                    } else stato.indietroEditor()
                } }
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier.weight(1f).height(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = if (barraCompatta) 14.dp else 22.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (titolo.isEmpty()) Text("Senza titolo", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                    BasicTextField(
                        value = titolo,
                        onValueChange = { titolo = it; s.rinomina(it) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.accentoTesto),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.width(12.dp))
                if (!barraCompatta) ChipGoogleDocs(docs)
                if (!barraCompatta) lezioneId?.let { id ->
                    GruppoBarra {
                        BottoneIcona(
                            if (riascolto.inCorso && !riascolto.inPausa) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                            if (!riascolto.inCorso) "Riascolta la lezione" else if (riascolto.inPausa) "Riprendi" else "Pausa",
                        ) { if (!riascolto.inCorso) riascolto.avvia(id) else riascolto.alternaPausa() }
                        if (riascolto.inCorso) BottoneIcona(R.drawable.ic_close, "Ferma la lettura") { riascolto.ferma() }
                    }
                    Spacer(Modifier.width(8.dp))
                }
                val bersaglioCronologia = s.bersaglioCronologia
                GruppoBarra {
                    if (bersaglioCronologia != null) {
                        Text(
                            bersaglioCronologia,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                        )
                    }
                    val annulla = when (bersaglioCronologia) {
                        "Appunti" -> "Annulla negli appunti"
                        "Pagina" -> "Annulla nella pagina"
                        else -> "Annulla"
                    }
                    val ripeti = when (bersaglioCronologia) {
                        "Appunti" -> "Ripeti negli appunti"
                        "Pagina" -> "Ripeti nella pagina"
                        else -> "Ripeti"
                    }
                    BottoneIcona(R.drawable.ic_undo, annulla, attivo = s.puoAnnullare) { s.annulla() }
                    BottoneIcona(R.drawable.ic_redo, ripeti, attivo = s.puoRipetere) { s.ripeti() }
                }
                // In modalita' libro questi comandi agirebbero sulla nota nascosta, non sulla pagina del PDF:
                // si mostrano solo fuori dal libro.
                if (Lavagna.comandiPagina(s.libro, s.lavagna) && !barraCompatta) {
                    Spacer(Modifier.width(8.dp))
                    GruppoBarra {
                        BottoneIcona(R.drawable.ic_note_add, "Aggiungi pagina") { s.aggiungiPagina() }
                        BottoneIcona(R.drawable.ic_delete, "Elimina pagina", modifier = Modifier.onGloballyPositioned { rettangoloElimina = it.boundsInRoot() }, attivo = s.pagine > 1) {
                            // Una pagina vuota se ne va subito; se c'e' qualcosa si chiede (si puo' comunque annullare).
                            if (s.paginaVuota()) s.eliminaPagina() else { ancoraConferma = rettangoloElimina; confermaEliminaPagina = true }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                GruppoBarra { Box {
                    BottoneIcona(R.drawable.ic_more_vert, "Altro", modifier = Modifier.onGloballyPositioned { ancoraAltro = it.boundsInRoot() }) { sottomenu = 0; menu = true }
                    DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                        when (sottomenu) {
                            1 -> {
                                VoceIndietro { sottomenu = 0 }
                                DropdownMenuItem(text = { Text("Pagine…") }, leadingIcon = { Icona(R.drawable.ic_pages, null) }, onClick = { menu = false; pannelloPagine = true })
                                VoceSottomenu("Sfondo", R.drawable.ic_grid_view) { sottomenu = 3 }
                                VoceSottomenu("Colore", R.drawable.ic_palette) { sottomenu = 4 }
                            }
                            2 -> {
                                VoceIndietro { sottomenu = 0 }
                                DropdownMenuItem(text = { Text("Condividi come PDF") }, leadingIcon = { Icona(R.drawable.ic_ios_share, null) },
                            onClick = { esporta { info -> it.frumorn.tratto.ui.esporta.Esporta.condividiPdf(context, stato.archivio, info) } })
                        DropdownMenuItem(text = { Text("Salva PDF…") }, leadingIcon = { Icona(R.drawable.ic_picture_as_pdf, null) },
                            onClick = {
                                menu = false
                                val info = stato.archivio.note.value.find { it.id == s.id }
                                if (info != null) salvaPdf.launch(it.frumorn.tratto.ui.esporta.Esporta.nomePdf(info))
                            })
                        DropdownMenuItem(text = { Text("Condividi le caselle di testo (.txt)") }, leadingIcon = { Icona(R.drawable.ic_text_fields, null) },
                            onClick = { esporta { info -> it.frumorn.tratto.ui.esporta.Esporta.condividiTesto(context, stato.archivio, info) } })
                        if (!s.libro && !s.lavagna) DropdownMenuItem(text = { Text("Condividi pagina come immagine") }, leadingIcon = { Icona(R.drawable.ic_image, null) },
                            onClick = {
                                val numero = s.pagina + 1
                                esporta { info -> s.paginaCorrente()?.let { p -> it.frumorn.tratto.ui.esporta.Esporta.condividiPagina(context, stato.archivio, info, p, numero) } }
                            })
                        // Nella lavagna non esistono pagine: si condivide tutto il contenuto come un'immagine sola.
                        if (!s.libro && s.lavagna) DropdownMenuItem(text = { Text("Condividi come immagine") }, leadingIcon = { Icona(R.drawable.ic_image, null) },
                            onClick = {
                                esporta { info -> s.paginaCorrente()?.let { p -> it.frumorn.tratto.ui.esporta.Esporta.condividiPagina(context, stato.archivio, info, p, 1, etichetta = "lavagna") } }
                            })
                            }
                            3 -> {
                                VoceIndietro { sottomenu = 1 }
                                // Un solo tocco cambia lo stile di tutto il documento; per una pagina sola c'e' la voce in fondo.
                                // Nella lavagna valgono solo gli sfondi semplici: niente modelli di pagina.
                                listOf(Sfondo.BIANCO to "Bianca", Sfondo.RIGHE to "A righe", Sfondo.QUADRETTI to "A quadretti", Sfondo.PUNTINI to "A puntini", Sfondo.CORNELL to "Cornell", Sfondo.AGENDA to "Agenda", Sfondo.PLANNER to "Planner")
                                    .filter { !s.lavagna || it.first in Lavagna.SFONDI }
                                    .forEach { (sf, nome) ->
                                        DropdownMenuItem(text = { Text(nome) }, onClick = { s.cambiaSfondoTutte(sf); menu = false })
                                    }
                                if (!s.lavagna) {
                                    HorizontalDivider()
                                    VoceSottomenu("Solo questa pagina", R.drawable.ic_grid_view) { sottomenu = 5 }
                                }
                            }
                            5 -> {
                                VoceIndietro { sottomenu = 3 }
                                listOf(Sfondo.BIANCO to "Bianca", Sfondo.RIGHE to "A righe", Sfondo.QUADRETTI to "A quadretti", Sfondo.PUNTINI to "A puntini", Sfondo.CORNELL to "Cornell", Sfondo.AGENDA to "Agenda", Sfondo.PLANNER to "Planner").forEach { (sf, nome) ->
                                    DropdownMenuItem(text = { Text(nome) }, onClick = { s.cambiaSfondo(sf); menu = false })
                                }
                            }
                            4 -> {
                                VoceIndietro { sottomenu = 1 }
                                listOf(0 to "Bianca", 0xFFFFF3D6.toInt() to "Crema", 0xFFE3F2FD.toInt() to "Azzurra", 0xFFE8F5E9.toInt() to "Menta", 0xFFFCE4EC.toInt() to "Rosa", 0xFFEEEEEE.toInt() to "Grigia").forEach { (col, nome) ->
                                    DropdownMenuItem(text = { Text(nome) }, onClick = { s.cambiaColore(col); menu = false })
                                }
                            }
                            else -> {
                                if (barraCompatta && Lavagna.comandiPagina(s.libro, s.lavagna)) {
                                    DropdownMenuItem(text = { Text("Aggiungi pagina") }, leadingIcon = { Icona(R.drawable.ic_note_add, null) },
                                        onClick = { menu = false; s.aggiungiPagina() })
                                }
                                lezioneId?.let { id ->
                                    DropdownMenuItem(text = { Text("Rivedi la lezione") }, leadingIcon = { Icona(R.drawable.ic_auto_stories, null) },
                                        onClick = { menu = false; stato.lezioneDaAprire = id; stato.schermata = Schermata.Lezione })
                                }
                                if (barraCompatta) lezioneId?.let { id ->
                                    DropdownMenuItem(
                                        text = { Text(if (!riascolto.inCorso) "Riascolta la lezione" else if (riascolto.inPausa) "Riprendi la lettura" else "Pausa la lettura") },
                                        leadingIcon = { Icona(if (riascolto.inCorso && !riascolto.inPausa) R.drawable.ic_pause else R.drawable.ic_play_arrow, null) },
                                        onClick = {
                                            menu = false
                                            if (!riascolto.inCorso) riascolto.avvia(id) else riascolto.alternaPausa()
                                        },
                                    )
                                    if (riascolto.inCorso) DropdownMenuItem(text = { Text("Ferma la lettura") }, leadingIcon = { Icona(R.drawable.ic_close, null) },
                                        onClick = { menu = false; riascolto.ferma() })
                                }
                                if (s.haPdf && !notaTentativo) DropdownMenuItem(text = { Text(if (s.libro) "Esci dalla modalità libro" else "Leggi come libro") }, leadingIcon = { Icona(R.drawable.ic_pages, null) },
                                    onClick = { menu = false; s.alternaLibro() })
                                if (s.haPdf && !notaTentativo) DropdownMenuItem(text = { Text("Esporta con appunti a lato (PDF)") }, leadingIcon = { Icona(R.drawable.ic_picture_as_pdf, null) },
                                    onClick = { menu = false; creaPdfLibro.launch(s.titolo.ifBlank { "Libro" } + " con appunti.pdf") })
                                if (s.haPdf && !notaTentativo) {
                                    DropdownMenuItem(
                                        text = { Text(if (appuntiInfo == null) "Crea gli appunti" else "Apri gli appunti") },
                                        leadingIcon = { Icona(R.drawable.ic_edit_note, null) },
                                        onClick = { menu = false; s.apriOCreaAppunti { stato.apri(it) } },
                                    )
                                }
                                libroInfo?.let { l ->
                                    DropdownMenuItem(text = { Text("Vai al libro (pag. ${s.pagina + 1})") }, leadingIcon = { Icona(R.drawable.ic_pages, null) },
                                        onClick = { menu = false; stato.libroApriPagina = s.pagina; stato.apri(l) })
                                }
                                if (s.lavagna) DropdownMenuItem(
                                    text = { Text(if (s.riquadroA4) "Nascondi riquadro A4" else "Mostra riquadro A4") },
                                    leadingIcon = { Icona(R.drawable.ic_crop_square, null) },
                                    onClick = { menu = false; s.riquadroA4 = !s.riquadroA4 },
                                )
                                // In modalita' libro la struttura e lo sfondo della nota nascosta non si toccano.
                                // Nella lavagna infinita non ci sono pagine da aggiungere, togliere o cambiare.
                                if (Lavagna.comandiPagina(s.libro, s.lavagna)) VoceSottomenu("Pagina", R.drawable.ic_description) { sottomenu = 1 }
                                VoceSottomenu("Esporta e condividi", R.drawable.ic_ios_share) { sottomenu = 2 }
                                VociGoogleDocs(docs) { menu = false }
                                if (Lavagna.comandiPagina(s.libro, s.lavagna)) {
                                    HorizontalDivider()
                                    DropdownMenuItem(text = { Text("Elimina questa pagina") }, enabled = s.pagine > 1,
                                        leadingIcon = { Icona(R.drawable.ic_delete, null) }, onClick = {
                                            menu = false
                                            if (s.paginaVuota()) s.eliminaPagina() else { ancoraConferma = ancoraAltro; confermaEliminaPagina = true }
                                        })
                                }
                            }
                        }
                    }
                } }
            }
            // L'avanzamento dell'esportazione compare e sparisce con una dissolvenza, senza spostare la barra.
            Box(Modifier.fillMaxWidth().height(2.dp)) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = inCorso,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(TrattoMotion.EXIT_MS)),
                ) {
                    androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                }
            }
        }
        }
    }
}

/** Un gruppo di azioni su una pillola tonale: la barra si legge a blocchi invece che come una fila di icone. */
@Composable
private fun GruppoBarra(contenuto: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, content = contenuto)
    }
}

/** Un gruppo di strumenti nella tavolozza: pillola chiara dentro la pillola tonale. */
@Composable
private fun GruppoStrumenti(contenuto: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(shape = CircleShape, color = lerp(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.surface, 0.45f)) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp), content = contenuto)
    }
}

private fun iconaPenna(p: Penna) = when (p) {
    Penna.STILOGRAFICA -> R.drawable.ic_ink_pen
    Penna.PENNA -> R.drawable.ic_stylus
    Penna.MATITA -> R.drawable.ic_edit
    Penna.EVIDENZIATORE -> R.drawable.ic_ink_highlighter
    Penna.PENNELLO -> R.drawable.ic_brush
}

private fun nomePenna(p: Penna) = when (p) {
    Penna.STILOGRAFICA -> "Stilografica"
    Penna.PENNA -> "Penna"
    Penna.MATITA -> "Matita"
    Penna.EVIDENZIATORE -> "Evidenziatore"
    Penna.PENNELLO -> "Pennello"
}

/** La barra degli strumenti: penne, gomma, lazo, testo, immagini, dito e il colore corrente. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tavolozza(s: SessioneEditor, pannelloAperto: Boolean, onPannello: (Boolean, Rect?) -> Unit, scegliImmagine: (Offset?) -> Unit, modifier: Modifier) {
    val st = s.strumenti
    val ancore = remember { mutableStateMapOf<String, Rect>() }
    var ancoraAttiva by remember { mutableStateOf<String?>(null) }
    fun Modifier.ancora(id: String) = onGloballyPositioned { coordinate ->
        val rettangolo = coordinate.boundsInRoot()
        if (ancore[id] != rettangolo) ancore[id] = rettangolo
        if (pannelloAperto && ancoraAttiva == id) onPannello(true, rettangolo)
    }
    fun mostraPannello(id: String, aperto: Boolean) {
        ancoraAttiva = if (aperto) id else null
        onPannello(aperto, if (aperto) ancore[id] else null)
    }

    val penne: @Composable () -> Unit = {
        GruppoStrumenti { Penna.entries.forEach { p ->
            val sel = st.strumento == Strumento.PENNA && st.penna == p
            val idAncora = "penna-${p.name}"
            StrumentoPenna(p, sel, st.penne.getValue(p).colore, modifier = Modifier.ancora(idAncora)) {
                if (sel) mostraPannello(idAncora, !pannelloAperto)
                else {
                    s.cambiaStrumenti(st.copy(strumento = Strumento.PENNA, penna = p))
                    if (pannelloAperto) mostraPannello(idAncora, true)
                }
            }
        } }
    }
    val strumenti: @Composable () -> Unit = {
        GruppoStrumenti {
            BottoneIcona(R.drawable.ic_ink_eraser, "Gomma", modifier = Modifier.ancora("gomma"), selezionato = st.strumento == Strumento.GOMMA, intenso = true, annunciaSelezione = true) {
                if (st.strumento == Strumento.GOMMA) mostraPannello("gomma", !pannelloAperto)
                else {
                    s.cambiaStrumenti(st.copy(strumento = Strumento.GOMMA))
                    if (pannelloAperto) mostraPannello("gomma", true)
                }
            }
            BottoneIcona(R.drawable.ic_lasso_select, "Lazo", modifier = Modifier.ancora("lazo"), selezionato = st.strumento == Strumento.LAZO, intenso = true, annunciaSelezione = true) {
                if (st.strumento == Strumento.LAZO) mostraPannello("lazo", !pannelloAperto)
                else {
                    s.cambiaStrumenti(st.copy(strumento = Strumento.LAZO))
                    if (pannelloAperto) mostraPannello("lazo", true)
                }
            }
            BottoneIcona(R.drawable.ic_title, "Testo", modifier = Modifier.ancora("testo"), selezionato = st.strumento == Strumento.TESTO, intenso = true, annunciaSelezione = true) {
                if (st.strumento == Strumento.TESTO) mostraPannello("testo", !pannelloAperto)
                else {
                    s.cambiaStrumenti(st.copy(strumento = Strumento.TESTO))
                    if (pannelloAperto) mostraPannello("testo", true)
                }
            }
            // Sulla lavagna e nel lettore PDF il segnalibro e' uno strumento: si tocca il punto o la pagina e si scrive il nome.
            if (s.lavagna || (s.libro && s.haPdf)) BottoneIcona(R.drawable.ic_bookmark, "Segnalibro", modifier = Modifier.ancora("segnalibro"), selezionato = st.strumento == Strumento.SEGNALIBRO, intenso = true, annunciaSelezione = true) {
                if (st.strumento == Strumento.SEGNALIBRO) mostraPannello("segnalibro", !pannelloAperto)
                else {
                    s.cambiaStrumenti(st.copy(strumento = Strumento.SEGNALIBRO))
                    if (pannelloAperto) mostraPannello("segnalibro", true)
                }
            }
            // Serve anche alla lavagna: con la penna si sposta la tela senza scrivere.
            if (s.haPdf || s.lavagna) BottoneIcona(R.drawable.ic_pan_tool, if (s.haPdf) "Mano / Link" else "Mano", modifier = Modifier.ancora("mano"), selezionato = st.strumento == Strumento.MANO, intenso = true, annunciaSelezione = true) {
                if (st.strumento == Strumento.MANO) mostraPannello("mano", !pannelloAperto)
                else {
                    s.cambiaStrumenti(st.copy(strumento = Strumento.MANO))
                    if (pannelloAperto) mostraPannello("mano", true)
                }
            }
            // Si accende e si spegne come uno strumento; serve il riconoscimento della scrittura (non c'e' nella versione libera).
            if (it.frumorn.tratto.scrittura.Trascrittore.DISPONIBILE) {
                BottoneIcona(R.drawable.ic_text_fields, "Scrivi in testo", selezionato = st.autoTesto, intenso = true, annunciaSelezione = true) {
                    s.impostaAutoTesto(!st.autoTesto)
                }
            }
        }
    }
    val extra: @Composable () -> Unit = {
        GruppoStrumenti {
            BottoneIcona(R.drawable.ic_add_photo_alternate, "Inserisci immagine") { scegliImmagine(null) }
            BottoneIcona(
                R.drawable.ic_gesture,
                "Disegna con il dito",
                selezionato = s.disegnaConDita, intenso = true, annunciaSelezione = true,
            ) { s.alternaDita() }
        }
    }
    // Colore e spessore correnti: apre il pannello.
    val colore: @Composable () -> Unit = {
        val imp = st.corrente
        val coloreAnim by animateColorAsState(Color(imp.colore), tween(TrattoMotion.ENTER_MS), label = "colore")
        val interazione = remember { MutableInteractionSource() }
        Box(
            Modifier.size(52.dp).premibile(interazione).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
                .clickable(interazione, null, role = Role.Button) { mostraPannello("colore", !pannelloAperto) }
                .semantics { contentDescription = "Colore e spessore" }
                .ancora("colore"),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(coloreAnim).border(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (pannelloAperto) 1f else 0.25f), CircleShape))
        }
    }

    BoxWithConstraints(modifier) {
        // Su schermi stretti i gruppi vanno a capo invece di uscire dallo schermo. Il tablet li tiene su una riga.
        if (maxWidth < 720.dp) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            ) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    penne()
                    strumenti()
                    extra()
                    colore()
                }
            }
        } else {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 12.dp) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    penne()
                    strumenti()
                    extra()
                    colore()
                }
            }
        }
    }
}

@Composable
private fun StrumentoPenna(p: Penna, selezionato: Boolean, colore: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // La penna scelta "si alza" come se la si prendesse dall'astuccio.
    val alzata by animateDpAsState(if (selezionato) (-3).dp else 0.dp, spring(dampingRatio = 0.55f, stiffness = 500f), label = "alzata")
    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        // Offset letto in fase di layout: l'animazione non ricompone la penna a ogni fotogramma.
        BottoneIcona(iconaPenna(p), nomePenna(p), Modifier.offset { IntOffset(0, alzata.roundToPx()) }, selezionato = selezionato, annunciaSelezione = true, onClick = onClick)
        val larghezza by animateDpAsState(if (selezionato) 16.dp else 0.dp, tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), label = "tacca")
        Box(Modifier.padding(bottom = 3.dp).width(larghezza).height(3.dp).clip(CircleShape).background(Color(Pennelli.coloreEffettivo(p, colore) or (0xFF shl 24))))
    }
}

/** Pannello sotto la tavolozza: colore e spessore della penna, o le opzioni di gomma e lazo. */
@Composable
private fun PannelloStrumento(s: SessioneEditor, onChiudi: () -> Unit, modifier: Modifier) {
    val st = s.strumenti
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 16.dp,
        modifier = modifier.width(420.dp),
    ) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
            when (st.strumento) {
                Strumento.PENNA -> OpzioniPenna(s, st)
                Strumento.GOMMA -> OpzioniGomma(s, st)
                Strumento.LAZO -> {
                    Text("Lazo", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Circonda con la penna i tratti da spostare, ridimensionare, colorare o copiare: anche immagini e caselle di testo si spostano insieme. Il pallino in basso a destra ridimensiona. Un tocco su un'immagine o una casella la seleziona.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Strumento.TESTO -> {
                    Text("Testo", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Tocca la pagina, con la penna o con il dito, per scrivere in una casella di testo; tocca una casella per modificarla. Con la penna puoi anche tirare in orizzontale per scegliere quanto e' larga. I pulsanti sopra la tastiera cambiano stile, carattere, colori, allineamento ed elenchi, come in Documenti.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Strumento.MANO -> {
                    Text("Mano / Link", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text("Trascina per spostare la pagina. Tocca un collegamento incorporato nel PDF per seguirlo: i link esterni chiedono conferma prima di aprire il browser.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Strumento.SEGNALIBRO -> {
                    Text("Segnalibro", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (s.libro) "Tocca la pagina del libro da segnare e scrivi il nome. Per andare a un segnalibro tocca la scheda Segnalibri nel pulsante in basso."
                        else "Tocca la lavagna nel punto che vuoi ricordare e scrivi il nome. Per andare a un segnalibro tocca il pulsante Segnalibri accanto alla mini-mappa.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                androidx.compose.material3.FilledTonalButton(
                    onChiudi,
                    colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
                ) { Text("Fatto") }
            }
        }
    }
}

@Composable
private fun OpzioniPenna(s: SessioneEditor, st: StatoStrumenti) {
    val imp = st.corrente
    val evidenziatore = st.penna == Penna.EVIDENZIATORE
    val intervallo = if (evidenziatore) StatoStrumenti.SPESSORI_EVIDENZIATORE else StatoStrumenti.SPESSORI
    fun aggiorna(colore: Int = imp.colore, spessore: Float = imp.spessore) {
        val recenti = if (colore != imp.colore) (listOf(colore) + st.coloriRecenti.filter { it != colore }).take(6) else st.coloriRecenti
        s.cambiaStrumenti(st.copy(penne = st.penne + (st.penna to imp.copy(colore = colore, spessore = spessore)), coloriRecenti = recenti))
    }
    Text(nomePenna(st.penna), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(12.dp))
    AnteprimaTratto(st.penna, imp.colore, imp.spessore)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Spessore", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(84.dp))
        Slider(
            value = imp.spessore, onValueChange = { aggiorna(spessore = it) }, valueRange = intervallo,
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary, inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.weight(1f),
        )
    }
    Spacer(Modifier.height(8.dp))
    Text("COLORE", style = Eyebrow, color = MaterialTheme.colorScheme.accentoTesto)
    Spacer(Modifier.height(10.dp))
    GrigliaColori(StatoStrumenti.TAVOLOZZA, imp.colore) { aggiorna(colore = it) }
    if (st.coloriRecenti.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text("RECENTI", style = Eyebrow, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        GrigliaColori(st.coloriRecenti, imp.colore) { aggiorna(colore = it) }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GrigliaColori(colori: List<Int>, corrente: Int, onScelta: (Int) -> Unit) {
    // Sei per riga: tutti i colori restano dentro il pannello. L'area toccabile e' 48 dp,
    // il pallino resta 32 dp con lo stesso aspetto.
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(0.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        maxItemsInEachRow = 6,
    ) {
        colori.forEach { c ->
            val sel = c == corrente
            val bordo by animateDpAsState(if (sel) 3.dp else 1.dp, tween(160), label = "bordo")
            val interazione = remember { MutableInteractionSource() }
            Box(
                Modifier.size(48.dp).premibile(interazione).clip(CircleShape)
                    .selectable(selected = sel, interactionSource = interazione, indication = null, role = Role.RadioButton) { onScelta(c) }
                    .semantics { contentDescription = StatoStrumenti.nomeColore(c) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                        .border(bordo, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), CircleShape),
                )
            }
        }
    }
}

/** Un'onda d'esempio che mostra come verra' il tratto, con la pressione che cresce. */
@Composable
private fun AnteprimaTratto(penna: Penna, colore: Int, spessore: Float) {
    val c = Color(Pennelli.coloreEffettivo(penna, colore))
    val animato by animateFloatAsState(spessore, tween(120), label = "spessore")
    Canvas(Modifier.fillMaxWidth().height(56.dp).clip(MaterialTheme.shapes.small).background(LocalTrattoColors.current.paper)) {
        val n = 40
        val scala = size.width / 700f
        val variabile = penna != Penna.EVIDENZIATORE
        for (i in 0 until n) {
            val t0 = i / n.toFloat(); val t1 = (i + 1) / n.toFloat()
            val p0 = Offset(size.width * (0.06f + 0.88f * t0), size.height / 2 + size.height * 0.28f * kotlin.math.sin(t0 * 6.28f))
            val p1 = Offset(size.width * (0.06f + 0.88f * t1), size.height / 2 + size.height * 0.28f * kotlin.math.sin(t1 * 6.28f))
            val f = if (variabile) 0.35f + 1.1f * t0 else 1f
            drawLine(c, p0, p1, strokeWidth = (animato * scala * 1.4f * f).coerceAtLeast(1f), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun OpzioniGomma(s: SessioneEditor, st: StatoStrumenti) {
    Text("Gomma", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(12.dp))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(ModoGomma.TRATTO to "Tratto intero", ModoGomma.PARZIALE to "Solo dove passi").forEachIndexed { i, (m, nome) ->
            SegmentedButton(
                selected = st.modoGomma == m, onClick = { s.cambiaStrumenti(st.copy(modoGomma = m)) },
                shape = SegmentedButtonDefaults.itemShape(i, 2),
            ) { Text(nome) }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Dimensione", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(96.dp))
        Slider(st.raggioGomma, { s.cambiaStrumenti(st.copy(raggioGomma = it)) }, valueRange = 6f..48f, modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary, inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant))
    }
    Text("Suggerimento: tieni premuto il tasto della penna mentre scrivi per cancellare al volo.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BarraSelezione(
    s: SessioneEditor,
    modifier: Modifier,
    coloriAperti: Boolean,
    onColori: (Boolean, Rect?) -> Unit,
    onTrascriviAnchor: (Rect) -> Unit,
    onChiediAnchor: (Rect) -> Unit,
) {
    var ancoraColore by remember { mutableStateOf<Rect?>(null) }
    var condividiAperto by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val azioni: @Composable () -> Unit = {
        // Nella versione libera non c'e' il riconoscimento della scrittura.
        if (Trascrittore.DISPONIBILE) {
            AzioneSelezione(
                R.drawable.ic_text_fields,
                "Trascrivi",
                modifier = Modifier.onGloballyPositioned { onTrascriviAnchor(it.boundsInRoot()) },
            ) { s.trascrivi() }
        }
        if (Lezioni.DISPONIBILE) {
            // Nel libro la risposta resta a lato della pagina; fuori dal libro si apre la lezione.
            if (s.libro) AzioneSelezione(R.drawable.ic_auto_stories, "Chiedi", modifier = Modifier.onGloballyPositioned { onChiediAnchor(it.boundsInRoot()) }) { s.apriAiutoSelezione() }
            else AzioneSelezione(R.drawable.ic_auto_stories, "Spiega") { s.spiegaSelezione() }
        }
        // Nella lavagna si puo' condividere solo cio' che e' stato preso col lazo.
        if (s.lavagna) {
            Box {
                AzioneSelezione(R.drawable.ic_ios_share, "Condividi") { condividiAperto = true }
                DropdownMenu(condividiAperto, { condividiAperto = false }, shape = MaterialTheme.shapes.medium) {
                    DropdownMenuItem(text = { Text("Come immagine") }, leadingIcon = { Icona(R.drawable.ic_image, null) },
                        onClick = { condividiAperto = false; s.condividiSelezione(context, pdf = false) })
                    DropdownMenuItem(text = { Text("Come PDF") }, leadingIcon = { Icona(R.drawable.ic_picture_as_pdf, null) },
                        onClick = { condividiAperto = false; s.condividiSelezione(context, pdf = true) })
                }
            }
        }
        AzioneSelezione(
            R.drawable.ic_palette,
            "Colore",
            modifier = Modifier.onGloballyPositioned {
                val rettangolo = it.boundsInRoot()
                ancoraColore = rettangolo
                if (coloriAperti) onColori(true, rettangolo)
            },
        ) {
            onColori(!coloriAperti, if (!coloriAperti) ancoraColore else null)
        }
        AzioneSelezione(R.drawable.ic_content_copy, "Copia") { s.copia() }
        AzioneSelezione(R.drawable.ic_content_cut, "Taglia") { s.taglia() }
        AzioneSelezione(R.drawable.ic_delete, "Elimina") { s.vista.eliminaSelezione() }
        AzioneSelezione(R.drawable.ic_close, "Chiudi") { s.vista.chiudiSelezione() }
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface, shadowElevation = 6.dp, modifier = modifier) {
        BoxWithConstraints {
            // Con tutte le azioni (versione completa) la barra va a capo invece di uscire dallo schermo.
            val compatta = maxWidth < 520.dp
            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (compatta) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.Center,
                    ) { azioni() }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) { azioni() }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PannelloTrascrizione(stato: StatoApp, s: SessioneEditor, modifier: Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    // Tiene l'ultimo stato mentre il pannello si chiude, cosi' l'animazione d'uscita non resta vuota.
    var ultimo by remember { mutableStateOf<SessioneEditor.Trascrizione>(SessioneEditor.Trascrizione.InCorso) }
    s.trascrizione?.let { ultimo = it }
    Surface(
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 10.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.width(560.dp),
    ) {
        Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icona(R.drawable.ic_text_fields, null, tinta = MaterialTheme.colorScheme.accentoTesto)
                Spacer(Modifier.width(10.dp))
                Text("Trascrizione", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                BottoneIcona(R.drawable.ic_close, "Chiudi la trascrizione") { s.chiudiTrascrizione() }
            }
            Spacer(Modifier.height(10.dp))
            when (val t = ultimo) {
                SessioneEditor.Trascrizione.InCorso -> {
                    androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("Leggo la tua scrittura…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SessioneEditor.Trascrizione.ServeModello -> {
                    Text("Per trascrivere serve il riconoscimento della scrittura in italiano: circa 14 MB da scaricare una volta sola. Poi funziona anche senza internet.",
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.material3.Button(onClick = { s.scaricaModello() }) { Text("Scarica e trascrivi") }
                }
                is SessioneEditor.Trascrizione.Errore -> {
                    Text(t.messaggio, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { s.trascrivi() }) { Text("Riprova") }
                }
                is SessioneEditor.Trascrizione.Pronta -> {
                    var testo by remember(t.testo) { mutableStateOf(t.testo) }
                    androidx.compose.material3.OutlinedTextField(
                        testo, { testo = it }, modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyLarge, minLines = 2, maxLines = 6,
                        supportingText = { Text("Puoi correggere il testo prima di usarlo") },
                    )
                    // Le altre letture di ML Kit, riga per riga: toccarne una sostituisce quella riga.
                    val conAlternative = t.alternative.withIndex().filter { it.value.size > 1 }
                    if (conAlternative.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Se una parola non torna, scegli un'altra lettura:",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        for ((i, candidati) in conAlternative) {
                            Spacer(Modifier.height(4.dp))
                            if (conAlternative.size > 1) Text("Riga ${i + 1}", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (c in candidati.drop(1)) {
                                    androidx.compose.material3.OutlinedButton(
                                        onClick = {
                                            val righe = testo.split("\n").toMutableList()
                                            if (i in righe.indices) { righe[i] = c; testo = righe.joinToString("\n") }
                                        },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    ) { Text(c) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val predefinito = stato.preferenze.stileBellaScrittura
                    val altro = if (predefinito == it.frumorn.tratto.scrittura.Stile.CORSIVO) it.frumorn.tratto.scrittura.Stile.STAMPATELLO else it.frumorn.tratto.scrittura.Stile.CORSIVO
                    fun nome(st: it.frumorn.tratto.scrittura.Stile) = if (st == it.frumorn.tratto.scrittura.Stile.CORSIVO) "corsivo" else "stampatello"
                    // Con i caratteri ingranditi o lo schermo stretto i comandi vanno a capo invece di uscire dal pannello.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Button(onClick = { s.inserisciComeTesto(testo) }) { Text("Inserisci come testo") }
                        androidx.compose.material3.OutlinedButton(onClick = { s.riscrivi(testo, predefinito) }) { Text("Riscrivi in ${nome(predefinito)}") }
                        androidx.compose.material3.OutlinedButton(onClick = { s.riscrivi(testo, altro) }) { Text("In ${nome(altro)}") }
                        BottoneIcona(R.drawable.ic_content_copy, "Copia il testo") {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Trascrizione", testo))
                        }
                        BottoneIcona(R.drawable.ic_ios_share, "Condividi il testo") {
                            val invio = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, testo)
                            context.startActivity(android.content.Intent.createChooser(invio, "Condividi il testo"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AzioneSelezione(icona: Int, nome: String, attivo: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interazione = remember { MutableInteractionSource() }
    Column(
        modifier.premibile(interazione).clip(MaterialTheme.shapes.medium)
            .clickable(interazione, androidx.compose.material3.ripple(), enabled = attivo, role = Role.Button, onClick = onClick)
            .graphicsLayer { alpha = if (attivo) 1f else 0.38f }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icona(icona, null, dimensione = 22.dp)
        Spacer(Modifier.height(2.dp))
        Text(nome, style = MaterialTheme.typography.labelSmall)
    }
}

/** "3 / 7" in basso a destra: compare mentre si scorre e poi sparisce. */
/**
 * Mini-mappa della lavagna infinita: mostra il contenuto e il riquadro di cio' che si vede.
 * Un tocco o un trascinamento portano la vista in quel punto della tela; accanto ci sono lo zoom,
 * «Vedi tutto», il segnalibro rapido e il comando per nascondere la mini-mappa.
 */
@Composable
private fun MiniMappa(s: SessioneEditor, modifier: Modifier = Modifier, onNascondi: () -> Unit) {
    val quadro = s.quadroLavagna ?: return
    val superficie = MaterialTheme.colorScheme.surface
    val bordo = MaterialTheme.colorScheme.outlineVariant
    val colContenuto = MaterialTheme.colorScheme.surfaceVariant
    val colVista = MaterialTheme.colorScheme.primary
    val colSegnalibro = MaterialTheme.colorScheme.tertiary
    var menuSegnalibri by remember { mutableStateOf(false) }
    var modificaId by remember { mutableStateOf<String?>(null) }
    var modificaNome by remember { mutableStateOf("") }
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Box(
            Modifier
                .size(96.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(superficie.copy(alpha = 0.94f))
                .border(1.dp, bordo, MaterialTheme.shapes.medium)
                .semantics {
                    contentDescription = "Mini-mappa della lavagna: tocca o trascina per spostarti"
                    role = Role.Button
                    onClick(label = "Inquadra tutto il contenuto") { s.vediTutto(); true }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val margine = 6.dp.toPx()
                val m = Lavagna.miniMappa(
                    quadro.contenutoSinistra, quadro.contenutoAlto, quadro.contenutoDestra, quadro.contenutoBasso,
                    size.width, size.height, margine,
                )
                val scala = m[0]; val offX = m[1]; val offY = m[2]
                fun px(x: Float) = offX + (x - quadro.contenutoSinistra) * scala
                fun py(y: Float) = offY + (y - quadro.contenutoAlto) * scala
                drawRect(
                    colContenuto,
                    Offset(px(quadro.contenutoSinistra), py(quadro.contenutoAlto)),
                    Size((quadro.contenutoDestra - quadro.contenutoSinistra) * scala, (quadro.contenutoBasso - quadro.contenutoAlto) * scala),
                )
                // Riquadro della vista; se e' fuori dal contenuto resta un segno sul bordo della mini-mappa.
                val minima = 6.dp.toPx()
                fun fascia(da: Float, a: Float, inizio: Float, fine: Float): Pair<Float, Float> {
                    var x0 = da.coerceIn(inizio, fine); var x1 = a.coerceIn(inizio, fine)
                    if (x1 - x0 < minima) {
                        val centro = ((da + a) / 2f).coerceIn(inizio, fine)
                        x0 = (centro - minima / 2f).coerceIn(inizio, (fine - minima).coerceAtLeast(inizio))
                        x1 = x0 + minima
                    }
                    return x0 to x1
                }
                val (x0, x1) = fascia(px(quadro.vistaSinistra), px(quadro.vistaDestra), 0f, size.width)
                val (y0, y1) = fascia(py(quadro.vistaAlto), py(quadro.vistaBasso), 0f, size.height)
                drawRect(colVista, Offset(x0, y0), Size(x1 - x0, y1 - y0), style = Stroke(width = 1.5.dp.toPx()))
                // I segnalibri: un pallino nel punto della tela in cui sono stati messi (l'area li comprende sempre).
                val r = 2.5.dp.toPx()
                for (b in s.segnalibriLavagna) {
                    drawCircle(colSegnalibro, r, Offset(px(b.x).coerceIn(r, size.width - r), py(b.y).coerceIn(r, size.height - r)))
                }
            }
            Box(
                Modifier.fillMaxSize().pointerInput(s) {
                    val margine = 6.dp.toPx()
                    fun vai(pos: Offset) {
                        val q = s.quadroLavagna ?: return
                        val p = Lavagna.puntoMiniMappa(
                            pos.x, pos.y, q.contenutoSinistra, q.contenutoAlto, q.contenutoDestra, q.contenutoBasso,
                            size.width.toFloat(), size.height.toFloat(), margine,
                        )
                        s.vaiAlPunto(p[0], p[1])
                    }
                    // Un solo gesto: il dito si appoggia e la vista salta li', poi segue il trascinamento.
                    awaitEachGesture {
                        val giu = awaitFirstDown()
                        giu.consume()
                        vai(giu.position)
                        drag(giu.id) { change ->
                            change.consume()
                            vai(change.position)
                        }
                    }
                },
            )
        }
        Spacer(Modifier.width(6.dp))
        Column {
            Surface(
                shape = CircleShape,
                color = superficie.copy(alpha = 0.94f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, bordo),
                shadowElevation = 2.dp,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BottoneIcona(R.drawable.ic_zoom_out, "Riduci zoom") { s.zooma(0.8f) }
                    AnimatedContent(
                        targetState = (quadro.zoom * 100).roundToInt(),
                        transitionSpec = {
                            (slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically(tween(120)) { -it / 2 } + fadeOut(tween(120)))
                        },
                        label = "zoomPercent",
                        modifier = Modifier.width(46.dp),
                    ) { v ->
                        Text(
                            "$v%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    BottoneIcona(R.drawable.ic_zoom_in, "Aumenta zoom") { s.zooma(1.25f) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = { s.vediTutto() },
                    shape = CircleShape,
                    color = superficie.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, bordo),
                    shadowElevation = 2.dp,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icona(R.drawable.ic_fit_screen, null, dimensione = 18.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("Vedi tutto", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.width(4.dp))
                Box {
                    Surface(
                        onClick = { menuSegnalibri = true },
                        shape = CircleShape,
                        color = superficie.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, bordo),
                        shadowElevation = 2.dp,
                    ) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icona(if (s.segnalibriLavagna.isEmpty()) R.drawable.ic_bookmark else R.drawable.ic_bookmark_filled, "Segnalibri: vai a un segnalibro", dimensione = 20.dp)
                        }
                    }
                    // Il menu nasce dal pulsante: si sceglie il segnalibro dove andare.
                    DropdownMenu(
                        expanded = menuSegnalibri,
                        onDismissRequest = { menuSegnalibri = false; modificaId = null },
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (s.segnalibriLavagna.isEmpty()) {
                            SegnalibriVuoti(suggerimento = "Tocca la lavagna con lo strumento Segnalibro nel punto che vuoi")
                        } else {
                            s.segnalibriLavagna.forEach { b ->
                                RigaSegnalibro(
                                    nome = b.nome,
                                    sotto = null,
                                    inModifica = modificaId == b.id,
                                    nomeModifica = if (modificaId == b.id) modificaNome else "",
                                    onNomeModifica = { modificaNome = it },
                                    onIniziaModifica = { modificaId = b.id; modificaNome = b.nome },
                                    onSalvaModifica = {
                                        if (modificaNome.isNotBlank()) {
                                            s.rinominaSegnalibro(b.id, modificaNome)
                                            modificaId = null
                                        }
                                    },
                                    onElimina = { s.eliminaSegnalibro(b.id); if (modificaId == b.id) modificaId = null },
                                    onVai = { menuSegnalibri = false; s.vaiAlSegnalibro(b.id) },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
                Surface(
                    onClick = onNascondi,
                    shape = CircleShape,
                    color = superficie.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, bordo),
                    shadowElevation = 2.dp,
                ) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icona(R.drawable.ic_panel_hide, "Nascondi mini-mappa", dimensione = 20.dp)
                    }
                }
            }
        }
    }
}

/** Il pulsante rotondo che riapre la mini-mappa quando e' nascosta. */
@Composable
private fun MiniMappaNascosta(modifier: Modifier = Modifier, onMostra: () -> Unit) {
    Surface(
        onClick = onMostra,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
        modifier = modifier,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icona(R.drawable.ic_lavagna, "Mostra mini-mappa e zoom", dimensione = 22.dp)
        }
    }
}

@Composable
private fun IndicatorePagina(s: SessioneEditor, modifier: Modifier) {
    var visibile by remember { mutableStateOf(false) }
    LaunchedEffect(s.ultimoScorrimento, s.pagine) {
        if (s.pagine > 1 && s.ultimoScorrimento > 0) {
            visibile = true
            delay(1400)
            visibile = false
        }
    }
    AnimatedVisibility(visibile, modifier, enter = fadeIn(tween(160)), exit = fadeOut(tween(400))) {
        Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f)).padding(horizontal = 14.dp, vertical = 6.dp)) {
            Text("${s.pagina + 1} / ${s.pagine}", style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.inverseOnSurface)
        }
    }
}

@Composable
private fun VoceIndietro(onClick: () -> Unit) {
    DropdownMenuItem(text = { Text("Indietro") }, leadingIcon = { Icona(R.drawable.ic_arrow_back, null) }, onClick = onClick)
    HorizontalDivider()
}

@Composable
private fun VoceSottomenu(testo: String, icona: Int, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(testo) }, leadingIcon = { Icona(icona, null) }, trailingIcon = { Icona(R.drawable.ic_chevron_right, null) }, onClick = onClick)
}
