package it.frumorn.tratto.ui.lezione

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.imePadding
import androidx.activity.compose.BackHandler
import java.io.File
import it.frumorn.tratto.lezione.Ripasso
import it.frumorn.tratto.lezione.Lezione
import it.frumorn.tratto.lezione.StatoQuiz
import androidx.core.content.FileProvider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.horizontalScroll
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import android.net.Uri
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import it.frumorn.tratto.lezione.Annotazione
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import it.frumorn.tratto.R
import it.frumorn.tratto.lezione.BloccoVisibile
import it.frumorn.tratto.lezione.SessioneLezione
import it.frumorn.tratto.lezione.sessioneLezione
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.DialogoAncorato
import it.frumorn.tratto.ui.IndietroPredittivo
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.personaggi.Espressione
import it.frumorn.tratto.ui.personaggi.Orecchia
import it.frumorn.tratto.ui.personaggi.Soglia
import it.frumorn.tratto.ui.theme.LocalTrattoColors
import it.frumorn.tratto.ui.theme.TrattoMotion
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.accentoTesto
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Dopo due settimane senza Lezioni, il passaggio sulla soglia torna una volta. */
private const val ASSENZA_LUNGA_MS = 14L * 24 * 60 * 60 * 1000

/**
 * La sezione Lezioni: in alto i controlli, al centro la lavagna dove il testo dell'AI si scrive
 * mentre la voce lo legge, in basso la domanda (a mano o con la tastiera).
 */
@Composable
fun SchermataLezione(stato: StatoApp, incorporata: Boolean = false) {
    val contesto = LocalContext.current
    // La sessione resta viva cambiando sezione o scheda: al ritorno la lezione riprende da dove era.
    val s = remember(stato) { sessioneLezione(contesto, stato) }
    // La voce si ferma appena la lezione non e' piu' a schermo (altra sezione, una nota,
    // l'app in secondo piano). Tornando, riprende solo se era stata fermata da sola.
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(s, ciclo) {
        val osservatore = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_PAUSE) s.mettiInPausa()
            if (evento == Lifecycle.Event.ON_RESUME) s.riprendiDopoPausa()
        }
        ciclo.lifecycle.addObserver(osservatore)
        onDispose { ciclo.lifecycle.removeObserver(osservatore); s.mettiInPausa() }
    }
    LaunchedEffect(s) { s.riprendiDopoPausa() }
    // Nella libreria la scheda Lezioni si apre sull'elenco delle lezioni, come le note.
    var elenco by remember(s) {
        mutableStateOf(s.mostraElenco ?: (incorporata && stato.lezioneDaAprire == null && stato.richiestaLezione == null))
    }
    LaunchedEffect(elenco) { s.mostraElenco = elenco }
    LaunchedEffect(Unit) { s.ricaricaElenco() }
    // Il quiz a tutto schermo: la libreria nasconde la sua intestazione mentre e' aperto.
    LaunchedEffect(s.quiz != null) { stato.quizAperto = s.quiz != null }
    DisposableEffect(Unit) { onDispose { stato.quizAperto = false } }
    // Passaggio sulla soglia: al primo ingresso in Lezioni o dopo una lunga assenza.
    var mostraSoglia by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!incorporata) return@LaunchedEffect
        val ora = System.currentTimeMillis()
        val primaVolta = !stato.preferenze.sogliaVista
        val assenzaLunga = ora - stato.preferenze.ultimaVisitaLezioni() > ASSENZA_LUNGA_MS
        stato.preferenze.segnaVisitaLezioni()
        // Si segna come vista solo se compare davvero: entrando con una richiesta già pronta si salta.
        if (elenco && (primaVolta || assenzaLunga)) {
            stato.preferenze.segnaSogliaVista()
            mostraSoglia = true
        }
    }
    // Ripasso a carte dalle lezioni salvate.
    val ripasso = remember { Ripasso(contesto, stato.archivio.radice) }
    var inRipasso by remember { mutableStateOf(false) }
    var nDaRivedere by remember { mutableStateOf(0) }
    LaunchedEffect(s.salvate, inRipasso) { nDaRivedere = ripasso.daRivedere(s.salvate).size }
    fun vaiAElenco() {
        if (s.inEsecuzione && !s.inPausa) s.alternaPausa()
        s.ricaricaElenco(); elenco = true
    }
    // «Chiedi» sta chiusa in una pillola: la lezione ha tutto lo spazio finché non serve scrivere.
    var chiediAperto by rememberSaveable { mutableStateOf(false) }
    var amano by rememberSaveable { mutableStateOf(true) }
    var testo by rememberSaveable { mutableStateOf("") }
    // A lezione vuota si parte dalla domanda; appena arriva una richiesta il pannello si fa da parte.
    LaunchedEffect(elenco, s.lezione == null) {
        if (!elenco && s.lezione == null && s.attesa == null && s.visibili.isEmpty()) chiediAperto = true
    }
    LaunchedEffect(s.attesa != null) { if (s.attesa != null) chiediAperto = false }
    LaunchedEffect(s.lezione?.id) { if (s.lezione != null) chiediAperto = false }

    val colori = LocalTrattoColors.current
    // Un esercizio scritto a mano in una nota, mandato qui con "Spiega" dalla selezione col lazo.
    LaunchedEffect(stato.richiestaLezione) {
        stato.richiestaLezione?.let { r -> stato.richiestaLezione = null; elenco = false; s.chiediConImmagine(r.immagine) }
    }
    // Dal menu di una nota nata da una lezione: «Rivedi la lezione».
    LaunchedEffect(stato.lezioneDaAprire) {
        stato.lezioneDaAprire?.let { id -> stato.lezioneDaAprire = null; elenco = false; s.apriPerId(id) }
    }
    val sfondoPannello = MaterialTheme.colorScheme.surfaceContainerHigh
    LaunchedEffect(colori, s.pad, sfondoPannello) { s.pad.applicaColori(colori.paper.toArgb(), sfondoPannello.toArgb(), colori.paperLine.toArgb()) }

    // Indietro predittivo: segue il dito, poi chiude Chiedi, l'elenco o la lezione.
    IndietroPredittivo(
        attivo = !incorporata || !elenco,
        onIndietro = {
            if (chiediAperto && !elenco) chiediAperto = false
            else if (elenco) elenco = false
            else if (incorporata) vaiAElenco()
            else stato.schermata = Schermata.Libreria
        },
        modifier = if (incorporata) Modifier.fillMaxSize() else Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
        BoxWithConstraints(
            if (incorporata) Modifier.fillMaxSize().imePadding().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)
            else Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
        ) {
            val barra: @Composable () -> Unit = {
                BarraLezione(s, onElenco = { vaiAElenco() }, onIndietro = { stato.schermata = Schermata.Libreria }, conIndietro = !incorporata)
            }
            val largo = maxWidth >= 680.dp && maxHeight >= 420.dp
            val larghezzaPannello = maxWidth * 0.4f
            val pannello: @Composable (Modifier) -> Unit = { m ->
                PannelloDomanda(
                    s, m, compatto = !largo,
                    amano = amano, onModo = { amano = it },
                    testo = testo, onTesto = { testo = it },
                    onChiudi = { chiediAperto = false },
                )
            }
            val lavagna: @Composable (Modifier) -> Unit = { m -> Lavagna(s, m, pillola = false) }
            // La pillola ha una fascia sua sotto la lavagna: non copre mai il testo della lezione.
            val fasciaPillola: @Composable () -> Unit = {
                if (!chiediAperto) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PillolaChiedi(s, onApri = { chiediAperto = true }, Modifier)
                }
            }
            if (largo) {
                // Tablet: la lezione a tutta larghezza; il pannello Chiedi compare sopra il lato destro
                // senza stringere la lavagna, cosi' il testo non si reimpagina e non si perde il punto.
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        barra()
                        lavagna(Modifier.weight(1f).fillMaxWidth())
                        fasciaPillola()
                    }
                    AnimatedVisibility(
                        visible = chiediAperto,
                        modifier = Modifier.align(Alignment.CenterEnd),
                        enter = slideInHorizontally(tween(280, easing = TrattoMotion.Enter)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutHorizontally(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { it / 2 } + fadeOut(tween(140)),
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.background,
                            shadowElevation = 8.dp,
                        ) { pannello(Modifier.padding(8.dp).width(larghezzaPannello).fillMaxHeight()) }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    barra()
                    lavagna(Modifier.weight(1f).fillMaxWidth())
                    AnimatedVisibility(
                        visible = chiediAperto,
                        enter = slideInVertically(tween(280, easing = TrattoMotion.Enter)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { it / 2 } + fadeOut(tween(140)),
                    ) { pannello(Modifier.fillMaxWidth().height(340.dp)) }
                    fasciaPillola()
                }
            }
        }
        AnimatedVisibility(
            visible = elenco,
            enter = fadeIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) + slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { it / 12 },
            exit = fadeOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)),
        ) {
            ElencoLezioni(s, incorporato = incorporata, nRipasso = nDaRivedere, onRipasso = { inRipasso = true }, onChiudi = { elenco = false }, onNuova = { s.svuota(); elenco = false })
        }
        Soglia(
            visibile = mostraSoglia,
            onFine = { mostraSoglia = false },
            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp, vertical = 10.dp),
        )
        AnimatedVisibility(
            visible = inRipasso,
            enter = fadeIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)),
            exit = fadeOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)),
        ) {
            SchermataRipasso(ripasso, s.salvate, onChiudi = { inRipasso = false })
        }
        if (s.chiediDove) DialogNotebook(s)
        s.quiz?.let { QuizUi(s, it) }
    }
}

private fun etichettaVelocita(v: Float): String {
    val t = if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString().trimEnd('0')
    return t.replace('.', ',') + "×"
}

@Composable
private fun BarraLezione(s: SessioneLezione, onElenco: () -> Unit, onIndietro: () -> Unit, conIndietro: Boolean = true) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (conIndietro) BottoneIcona(R.drawable.ic_arrow_back, "Indietro", onClick = onIndietro)
        Column(Modifier.weight(1f)) {
            Text(
                s.lezione?.titolo ?: "Nuova lezione",
                style = MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val stato = when {
                s.errore != null -> "Qualcosa non va"
                s.attesa != null -> "Ci sto pensando"
                s.inEsecuzione && s.inPausa -> "In pausa"
                s.inEsecuzione -> "Sto spiegando"
                s.lezione != null -> "Puoi chiedermi ancora"
                else -> "Di cosa parliamo?"
            }
            Text(stato, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 1.dp) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    onClick = s::cambiaVelocita,
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier.height(40.dp),
                ) { Text(etichettaVelocita(s.velocita)) }
                BottoneIcona(
                    if (s.muto) R.drawable.ic_volume_off else R.drawable.ic_volume_up,
                    if (s.muto) "Attiva la voce" else "Silenzia",
                    onClick = s::alternaMuto,
                )
                BottoneIcona(
                    if (!s.inEsecuzione || s.inPausa) R.drawable.ic_play_arrow else R.drawable.ic_pause,
                    if (!s.inEsecuzione) "Rileggi" else if (s.inPausa) "Riprendi" else "Pausa",
                    attivo = s.lezione != null,
                ) { if (!s.inEsecuzione) s.rileggi() else s.alternaPausa() }
                BottoneIcona(R.drawable.ic_history, "Tutte le lezioni", onClick = onElenco)
            }
        }
    }
}

@Composable
private fun Lavagna(s: SessioneLezione, modifier: Modifier, pillola: Boolean) {
    val c = rememberCaratteri()
    val lezioneId = s.lezione?.id
    val densita = LocalDensity.current
    var zoom by remember { mutableStateOf(1f) }
    // Spostamento in pixel della origine della lavagna rispetto allo schermo.
    var sposta by remember { mutableStateOf(Offset.Zero) }
    var vista by remember { mutableStateOf(Size.Zero) }
    var altezzaContenuto by remember { mutableStateOf(0f) } // in dp
    var segui by remember { mutableStateOf(true) }
    val punti = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)
    val ultimo = s.visibili.lastOrNull()
    // Dove sta ogni blocco (cima, altezza) in dp dello spazio della lavagna.
    val posti = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    var corrente by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val topPad = with(densita) { 24.dp.toPx() }
    val bottomPad = with(densita) { 24.dp.toPx() }
    val larghezzaLavagnaDp = 760f
    fun aSchermo(p: Offset): Offset = Offset(
        sposta.x + p.x * densita.density * zoom,
        sposta.y + p.y * densita.density * zoom,
    )
    fun centra() {
        val larg = larghezzaLavagnaDp * densita.density * zoom
        val x = ((vista.width - larg) / 2f).coerceAtLeast(topPad)
        sposta = Offset(x, topPad)
    }
    LaunchedEffect(lezioneId) { segui = true; posti.clear(); zoom = 1f; centra() }
    LaunchedEffect(vista) { if (vista != Size.Zero && sposta == Offset.Zero) centra() }
    LaunchedEffect(s.visibili.size, ultimo?.scritti, altezzaContenuto) {
        if (segui && s.inEsecuzione && vista != Size.Zero) {
            val alto = altezzaContenuto * densita.density * zoom
            val y = (vista.height - bottomPad - alto).coerceAtMost(topPad)
            sposta = sposta.copy(y = y)
        }
    }
    DisposableEffect(lezioneId) { onDispose { s.salvaPosizioneLavagna(lezioneId, sposta.y.roundToInt()) } }

    val trasforma = rememberTransformableState { cambioZoom, spostamento, _ ->
        segui = false
        val nuovo = (zoom * cambioZoom).coerceIn(0.35f, 3f)
        val k = nuovo / zoom
        // Lo zoom resta intorno al centro di quello che si guarda.
        val cx = vista.width / 2f
        val cy = vista.height / 2f
        sposta = Offset(cx + (sposta.x - cx) * k + spostamento.x, cy + (sposta.y - cy) * k + spostamento.y)
        zoom = nuovo
    }

    Box(
        modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surface)
            .onSizeChanged { vista = Size(it.width.toFloat(), it.height.toFloat()) }
            .drawWithCache {
                val passoBase = 26.dp.toPx()
                val raggioBase = 1.25.dp.toPx()
                onDrawBehind {
                    val passo = (passoBase * zoom).coerceAtLeast(8f)
                    val r = (raggioBase * zoom).coerceIn(0.8f, 2.2f)
                    val inizioX = ((sposta.x % passo) + passo) % passo
                    val inizioY = ((sposta.y % passo) + passo) % passo
                    val trama = Path()
                    var y = inizioY
                    while (y < size.height) {
                        var x = inizioX
                        while (x < size.width) {
                            trama.addOval(Rect(x - r, y - r, x + r, y + r))
                            x += passo
                        }
                        y += passo
                    }
                    drawPath(trama, punti)
                }
            }
            .then(if (s.penna) Modifier else Modifier.transformable(trasforma))
            .pointerInput(s.penna, s.disegnaConDita) {
                if (s.penna) {
                    awaitEachGesture {
                        val giu = awaitFirstDown(requireUnconsumed = false)
                        if (!(giu.type == PointerType.Stylus || giu.type == PointerType.Mouse || s.disegnaConDita)) return@awaitEachGesture
                        giu.consume()
                        val z = zoom; val sp = sposta
                        val d = densita.density
                        fun inTavola(p: Offset) = Offset((p.x - sp.x) / (d * z), (p.y - sp.y) / (d * z))
                        val pts = mutableListOf(inTavola(giu.position))
                        corrente = pts.toList()
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == giu.id } ?: break
                            if (!ch.pressed) break
                            ch.consume(); pts += inTavola(ch.position); corrente = pts.toList()
                        }
                        corrente = emptyList()
                        if (pts.size < 2) return@awaitEachGesture
                        val f = FloatArray(pts.size * 2)
                        pts.forEachIndexed { i, o -> f[2 * i] = o.x; f[2 * i + 1] = o.y }
                        s.aggiungiAnnotazione(Annotazione(-1, if (s.evidenziatore) 0xFFFFD54F.toInt() else s.colorePenna, s.evidenziatore, f))
                    }
                } else {
                    awaitEachGesture { awaitFirstDown(requireUnconsumed = false); segui = false }
                }
            },
    ) {
        // Il contenuto della lezione sta su una tela senza bordi: si sposta e si ingrandisce liberamente.
        Box(
            Modifier
                .width(larghezzaLavagnaDp.dp)
                .graphicsLayer {
                    translationX = sposta.x
                    translationY = sposta.y
                    scaleX = zoom
                    scaleY = zoom
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                // Il contenuto puo' essere piu' alto della lavagna: si misura senza il limite di altezza
                // del riquadro, cosi' i blocchi in fondo non vengono tagliati a zero.
                .wrapContentHeight(unbounded = true, align = Alignment.Top),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = 22.dp).padding(bottom = if (pillola) 76.dp else 0.dp)
                    .onSizeChanged { altezzaContenuto = it.height / densita.density },
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (s.visibili.isEmpty() && s.attesa == null) {
                    Text(
                        "Chiedi un argomento, per esempio «i monomi», a mano o con la tastiera.",
                        style = TextStyle(fontFamily = c.etichette, fontSize = 24.sp, lineHeight = 30.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                    if (!s.voceNeuraleInstallata) {
                        Text(
                            "La voce neurale non è ancora scaricata: per ora leggo con la voce di Android. Puoi scaricarla in Impostazioni › Lezioni.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                s.visibili.forEachIndexed { i, v ->
                    Box(Modifier.fillMaxWidth().onGloballyPositioned {
                        posti[i] = it.positionInParent().y / densita.density to it.size.height / densita.density
                    }) {
                        BloccoUi(v, c, attivo = s.inEsecuzione && i == s.visibili.lastIndex)
                    }
                }
                s.attesa?.let {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            it, style = TextStyle(fontFamily = c.etichette, fontSize = 22.sp),
                            modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = s::annullaAttesa) { Text("Annulla") }
                    }
                }
                s.errore?.let {
                    Text(it, Modifier.padding(horizontal = 8.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Assertive }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                s.avvisoVoce?.let {
                    Text(it, Modifier.padding(horizontal = 8.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Assertive }, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (!s.inEsecuzione && s.lezione != null && s.visibili.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    when {
                        s.inSalvataggio -> Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text("Metto la lezione nella nota…", style = TextStyle(fontFamily = c.etichette, fontSize = 22.sp))
                        }
                        s.collocata != null -> Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                s.collocataIn?.let { "Salvata in «$it»." } ?: "Salvata nella libreria.",
                                style = TextStyle(fontFamily = c.etichette, fontSize = 22.sp), modifier = Modifier.weight(1f, fill = false),
                            )
                            TextButton(onClick = s::apriCollocata) { Text("Apri la nota") }
                        }
                        else -> OutlinedButton(
                            onClick = { s.chiediNotebook() },
                            modifier = Modifier.padding(start = 8.dp).onGloballyPositioned { s.ancoraChiediDove = it.boundsInRoot() },
                        ) {
                            Icona(R.drawable.ic_folder, null, dimensione = 20.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Metti in una nota")
                        }
                    }
                }
            }
        }
        // I tratti di penna sono vettori: si disegnano sopra i blocchi, seguendo zoom e spostamento.
        Box(
            Modifier.fillMaxSize().drawBehind {
                val d = density
                fun schermo(p: Offset) = Offset(sposta.x + p.x * d * zoom, sposta.y + p.y * d * zoom)
                for (a in s.annotazioni) {
                    val n = a.punti.size / 2
                    if (n < 2) continue
                    val path = Path()
                    for (i in 0 until n) {
                        val px = a.punti[2 * i]
                        val py = a.punti[2 * i + 1]
                        val tavola = if (a.libera) {
                            Offset(px, py)
                        } else {
                            val (top, h) = posti[a.blocco] ?: continue
                            Offset(px * larghezzaLavagnaDp, top + py * h)
                        }
                        val q = schermo(tavola)
                        if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
                    }
                    drawPath(
                        path, Color(a.colore).copy(alpha = if (a.evidenziatore) 0.4f else 1f),
                        style = Stroke((if (a.evidenziatore) 14.dp.toPx() else 2.6.dp.toPx()) * zoom, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                    )
                }
                if (corrente.size > 1) {
                    val path = Path()
                    corrente.forEachIndexed { i, o ->
                        val q = aSchermo(o)
                        if (i == 0) path.moveTo(q.x, q.y) else path.lineTo(q.x, q.y)
                    }
                    drawPath(
                        path, Color(s.colorePenna).copy(alpha = if (s.evidenziatore) 0.4f else 1f),
                        style = Stroke((if (s.evidenziatore) 14.dp.toPx() else 2.6.dp.toPx()) * zoom, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                    )
                }
            },
        )
        val spiega = s.attesa != null || (s.inEsecuzione && !s.inPausa)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val stretta = maxWidth < 600.dp
            val grande = if (stretta) 88.dp else minOf(190.dp, maxHeight * 0.34f)
            val lato by animateDpAsState(
                if (spiega) grande else if (stretta) 56.dp else 100.dp,
                spring(dampingRatio = 0.75f, stiffness = 260f), label = "orecchia",
            )
            Orecchia(
                Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = if (stretta && pillola) 72.dp else 8.dp).size(lato),
                espressione = when {
                    s.errore != null -> Espressione.DISPIACIUTO
                    s.attesa != null -> Espressione.PENSA
                    s.inEsecuzione && s.inPausa -> Espressione.ASCOLTA
                    s.parlando -> Espressione.PARLA
                    !s.inEsecuzione && s.spunti.isNotEmpty() -> Espressione.FELICE
                    else -> Espressione.RIPOSO
                },
                entrata = false,
                vivace = s.inEsecuzione || s.attesa != null,
                toccabile = true,
            )
            AnimatedVisibility(
                visible = !segui && s.inEsecuzione,
                modifier = Modifier.align(Alignment.BottomEnd),
                enter = fadeIn(tween(200)) + slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { it / 2 },
                exit = fadeOut(tween(TrattoMotion.EXIT_MS)) + slideOutVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { it / 2 },
            ) {
                OutlinedButton(
                    onClick = { segui = true; centra() },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (pillola) 76.dp else 16.dp),
                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.background),
                ) {
                    Icona(R.drawable.ic_keyboard_arrow_down, null, dimensione = 20.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Segui")
                }
            }
        }
    }
}

/** Scrive esponenti e moltiplicazioni come su un quaderno (vedi [pezziFormula]). */
internal fun formatta(s: String): AnnotatedString = buildAnnotatedString {
    for (p in pezziFormula(s)) {
        if (p.apice) withStyle(SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.65.em)) { append(p.testo) }
        else append(p.testo)
    }
}

@Composable
private fun BloccoUi(v: BloccoVisibile, c: Caratteri, attivo: Boolean) {
    val b = v.blocco
    val n = v.scritti
    val inchiostro = MaterialTheme.colorScheme.onBackground
    val accento = VirgolaGiallo
    val accentoTesto = MaterialTheme.colorScheme.accentoTesto
    val colore = if (b.colore == "pu") accentoTesto else inchiostro
    val cursore = if (attivo && n < b.lunghezza) "\u258F" else ""
    val principale = b.testo.take(n)
    val finito = n >= b.testo.length
    val nota = b.nota?.take((n - b.testo.length).coerceAtLeast(0)).orEmpty()
    when (b.tipo) {
        "title" -> {
            val sotto by animateFloatAsState(if (finito) 1f else 0f, tween(500), label = "sottolineatura")
            Box(
                Modifier.padding(bottom = 6.dp)
                    .drawBehind {
                        if (sotto > 0f) {
                            val y = size.height - 3.dp.toPx()
                            drawLine(accento, Offset(0f, y), Offset(size.width * sotto, y), strokeWidth = 5.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
                    .padding(bottom = 10.dp),
            ) { Text(formatta(principale + cursore), color = inchiostro, style = StiliLezione.mano(c, StiliLezione.TITOLO)) }
        }
        "def", "ex", "list", "map" -> BloccoRicco(b, n, attivo, c)
        "box" -> Column(
            Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (b.freccia) Icona(R.drawable.ic_keyboard_arrow_down, null, tinta = inchiostro, dimensione = 28.dp)
            Box(
                Modifier.widthIn(min = 96.dp, max = 560.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(16.dp))
                    .border(2.dp, inchiostro, RoundedCornerShape(16.dp))
                    .padding(horizontal = 24.dp, vertical = 14.dp),
            ) {
                Text(
                    formatta(principale + cursore), color = inchiostro, textAlign = TextAlign.Center,
                    style = StiliLezione.etichetta(c, StiliLezione.BOX),
                )
            }
        }
        "hl" -> Text(
            formatta(principale + cursore), color = MaterialTheme.colorScheme.onPrimaryContainer,
            style = StiliLezione.mano(c, StiliLezione.EVIDENZIATO),
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                formatta(principale + if (n <= b.testo.length) cursore else ""), color = colore,
                style = StiliLezione.mano(c, if (b.tipo == "small") StiliLezione.TESTO_PICCOLO else StiliLezione.TESTO),
                modifier = Modifier.fillMaxWidth(),
            )
            if (b.nota != null && finito) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icona(R.drawable.ic_arrow_back, null, Modifier.padding(end = 6.dp), tinta = inchiostro.copy(alpha = 0.8f), dimensione = 22.dp)
                    Text(
                        nota + if (n > b.testo.length) cursore else "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = StiliLezione.etichetta(c, StiliLezione.NOTA),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** La domanda a portata di tocco, senza rubare spazio: apre il pannello e tiene i due comandi più usati. */
@Composable
private fun PillolaChiedi(s: SessioneLezione, onApri: () -> Unit, modifier: Modifier) {
    Surface(modifier, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 6.dp) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = onApri, shape = CircleShape, modifier = Modifier.height(48.dp)) {
                Icona(R.drawable.ic_draw, null, dimensione = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text("Chiedi", style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
            if (s.inEsecuzione) TextButton(
                onClick = s::saltaPasso,
                modifier = Modifier.height(48.dp).semantics { contentDescription = "Salta il passaggio" },
            ) {
                Icona(R.drawable.ic_chevron_right, null, dimensione = 18.dp)
                Spacer(Modifier.width(4.dp))
                Text("Salta", maxLines = 1)
            }
            if (s.lezione != null && s.visibili.isNotEmpty()) {
                TextButton(
                    onClick = s::nonHoCapito, enabled = s.attesa == null && !s.inEsecuzione, modifier = Modifier.height(48.dp),
                    // Disattivato resta leggibile: grigio pieno, non quasi trasparente.
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    ),
                ) {
                    Text("Non ho capito", maxLines = 1)
                }
            }
            if (s.penna) BottoneIcona(
                R.drawable.ic_ink_pen,
                "Spegni la penna",
                selezionato = true,
                annunciaSelezione = true,
                onClick = s::alternaPenna,
            )
        }
    }
}

/** Il pannello a destra: scegli come chiedere (a mano o con la tastiera), azioni rapide, suggerimenti, e la zona di scrittura che occupa tutto il resto. */
@Composable
private fun PannelloDomanda(
    s: SessioneLezione,
    modifier: Modifier,
    compatto: Boolean,
    amano: Boolean,
    onModo: (Boolean) -> Unit,
    testo: String,
    onTesto: (String) -> Unit,
    onChiudi: () -> Unit,
) {
    val invia = { s.chiedi(testo); onTesto("") }
    Surface(modifier, shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 2.dp) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        // Pannello stretto (tablet in verticale, telefono): titolo e scelta Mano/Tastiera non stanno
        // sulla stessa riga. Sui telefoni il titolo sparisce e resta la sola scelta, sulla stessa riga.
        val strettoPannello = maxWidth < 360.dp
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (compatto) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ModoIngresso(amano, onModo)
                    Spacer(Modifier.weight(1f))
                    BottoneIcona(R.drawable.ic_keyboard_arrow_down, "Chiudi Chiedi", onClick = onChiudi)
                }
            } else if (strettoPannello) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Chiedi", style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                    BottoneIcona(R.drawable.ic_keyboard_arrow_down, "Chiudi Chiedi", onClick = onChiudi)
                }
                ModoIngresso(amano, onModo)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Chiedi", style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                    ModoIngresso(amano, onModo)
                    BottoneIcona(R.drawable.ic_keyboard_arrow_down, "Chiudi Chiedi", onClick = onChiudi)
                }
            }
            AzioniLezione(s)
            if (amano) {
                // Nel pannello basso del telefono lo spazio va tutto al foglio su cui si scrive.
                if (!compatto) SpuntiLezione(s, Modifier.heightIn(max = 180.dp))
                // Niente ritaglio: l'inchiostro in corso resta visibile fino ai bordi del pad.
                Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large)) {
                    key(s.pad) { AndroidView(factory = { s.pad.vista.also { (it.parent as? android.view.ViewGroup)?.removeView(it) } }, modifier = Modifier.fillMaxSize()) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PulsanteFoto(s)
                    BottoneIcona(R.drawable.ic_delete, "Cancella quello che hai scritto", attivo = s.pad.haScritto, onClick = s::svuotaPad)
                    Spacer(Modifier.weight(1f))
                    PulsanteInvia(s.pad.haScritto && s.attesa == null, s::inviaScrittura)
                }
            } else {
                // Sopra le proposte, in fondo il campo: cresce con il testo invece di restare un riquadro vuoto.
                Box(Modifier.weight(1f).fillMaxWidth()) { SpuntiLezione(s, Modifier.fillMaxSize()) }
                OutlinedTextField(
                    value = testo, onValueChange = onTesto, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Chiedi qualcosa…") }, shape = MaterialTheme.shapes.large,
                    maxLines = if (compatto) 2 else 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { invia() }),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulsanteFoto(s)
                    Spacer(Modifier.weight(1f))
                    PulsanteInvia(testo.isNotBlank() && s.attesa == null) { invia() }
                }
            }
        }
        }
    }
}

@Composable
private fun PulsanteInvia(attivo: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = attivo, shape = CircleShape, contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)) {
        Icona(R.drawable.ic_send, null, dimensione = 20.dp)
        Spacer(Modifier.width(8.dp))
        Text("Invia", style = MaterialTheme.typography.labelLarge)
    }
}

/** Selettore Mano / Tastiera: la scelta attiva e' la pillola scura che scivola. */
@Composable
private fun ModoIngresso(amano: Boolean, onCambia: (Boolean) -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(3.dp)) {
            SegmentoIngresso("Mano", R.drawable.ic_draw, amano) { onCambia(true) }
            SegmentoIngresso("Tastiera", R.drawable.ic_keyboard, !amano) { onCambia(false) }
        }
    }
}

@Composable
private fun SegmentoIngresso(testo: String, icona: Int, attivo: Boolean, onClick: () -> Unit) {
    val sfondo by animateColorAsState(if (attivo) MaterialTheme.colorScheme.primary else Color.Transparent, spring(dampingRatio = 0.7f, stiffness = 320f), label = "segmento")
    // Stessa curva dello sfondo: icona e testo non lampeggiano mentre la pillola cambia colore.
    val colore by animateColorAsState(
        if (attivo) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        spring(dampingRatio = 0.7f, stiffness = 320f), label = "segmentoTesto",
    )
    Surface(onClick = onClick, shape = CircleShape, color = sfondo) {
        Row(Modifier.height(36.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icona(icona, null, dimensione = 18.dp, tinta = colore)
            Spacer(Modifier.width(6.dp))
            Text(testo, style = MaterialTheme.typography.labelLarge, color = colore, maxLines = 1)
        }
    }
}

/** Dopo la lezione: idee per continuare, come pillole su cui toccare. */
@Composable
private fun SpuntiLezione(s: SessioneLezione, modifier: Modifier = Modifier) {
    if (s.spunti.isEmpty() || s.inEsecuzione) return
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Vuoi continuare?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        s.spunti.forEach { spunto ->
            Surface(onClick = { s.chiedi(spunto) }, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                Text(spunto, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
    }
}

@Composable
private fun ElencoLezioni(s: SessioneLezione, incorporato: Boolean, nRipasso: Int, onRipasso: () -> Unit, onChiudi: () -> Unit, onNuova: () -> Unit) {
    val formato = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var lezioneDaEliminare by remember { mutableStateOf<Lezione?>(null) }
    var ancoraElimina by remember { mutableStateOf(Rect.Zero) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(if (incorporato) Modifier.fillMaxSize() else Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (incorporato) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Le tue lezioni", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    // Con l'elenco vuoto Orecchia sta già al centro: non se ne mostrano due.
                    if (s.salvate.isNotEmpty()) Orecchia(Modifier.padding(start = 8.dp, end = 8.dp).size(44.dp), entrata = false, toccabile = true)
                    if (s.salvate.isNotEmpty()) FilledTonalButton(onClick = onRipasso, modifier = Modifier.padding(end = 8.dp)) {
                        Text(if (nRipasso > 0) "Ripasso · $nRipasso" else "Ripasso")
                    }
                    Button(onClick = onNuova) { Text("Nuova lezione") }
                }
            } else {
                Surface(
                    Modifier.fillMaxWidth().padding(8.dp),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = 1.dp,
                ) {
                    Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BottoneIcona(R.drawable.ic_arrow_back, "Chiudi", onClick = onChiudi)
                        Text("Lezioni salvate", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 8.dp).weight(1f))
                        if (s.salvate.isNotEmpty()) FilledTonalButton(onClick = onRipasso, modifier = Modifier.padding(end = 6.dp)) {
                            Text(if (nRipasso > 0) "Ripasso · $nRipasso" else "Ripasso")
                        }
                        Button(onClick = onNuova, modifier = Modifier.padding(end = 6.dp)) { Text("Nuova") }
                    }
                }
            }
            if (s.salvate.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Orecchia(Modifier.size(104.dp), toccabile = true)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Nessuna lezione salvata ancora. Premi «Nuova lezione» e fai la tua prima domanda.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(320.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(s.salvate, key = { it.id }) { l ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { s.apri(l); onChiudi() }
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(l.titolo, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (l.domanda.isNotBlank()) {
                                Text(l.domanda, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                formato.format(Date(l.creata)) + if (l.note.isNotEmpty()) "  ·  in una nota" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        var rettangolo by remember(l.id) { mutableStateOf(Rect.Zero) }
                        BottoneIcona(R.drawable.ic_delete, "Elimina", modifier = Modifier.onGloballyPositioned { rettangolo = it.boundsInRoot() }) { ancoraElimina = rettangolo; lezioneDaEliminare = l }
                    }
                }
            }
            lezioneDaEliminare?.let { daEliminare ->
                DialogoAncorato(ancora = ancoraElimina, onChiudi = { lezioneDaEliminare = null }) {
                    Column(Modifier.padding(20.dp)) {
                        Text("Eliminare la lezione?", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text("«${daEliminare.titolo}» verrà rimossa dall'archivio. Le note già create da questa lezione resteranno nella libreria.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { lezioneDaEliminare = null }) { Text("Annulla") }
                            TextButton(onClick = { s.elimina(daEliminare); lezioneDaEliminare = null }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}

/** Finita la lezione chiede in quale nota metterla: una nuova lavagna o una gia' esistente. */
@Composable
private fun DialogNotebook(s: SessioneLezione) {
    val cartelle by s.cartelle.collectAsState()
    val lavagne = s.lavagne
    var nuovo by remember { mutableStateOf(false) }
    var nome by remember { mutableStateOf("") }
    val ancoraggio = if (s.ancoraChiediDove == Rect.Zero) Rect(240f, 120f, 241f, 121f) else s.ancoraChiediDove
    DialogoAncorato(ancora = ancoraggio, onChiudi = { if (nuovo) nuovo = false else s.annullaDove() }) {
        Column(Modifier.padding(20.dp)) {
            Text("In quale nota la metto?", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text("Diventa una lavagna infinita: testi modificabili e tratti di penna vettoriali.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (nuovo) {
                    OutlinedTextField(
                        value = nome, onValueChange = { nome = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nome del notebook") }, singleLine = true,
                    )
                } else {
                    if (lavagne.isNotEmpty()) {
                        Text("LAVAGNE INFINITE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp))
                        lavagne.forEach { n ->
                            TextButton(onClick = { s.mettiInLavagna(n) }, modifier = Modifier.fillMaxWidth()) {
                                Icona(R.drawable.ic_edit, null, dimensione = 20.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(n.titolo.ifBlank { "Senza titolo" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Text("NOTE NEI NOTEBOOK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 4.dp))
                    }
                    cartelle.forEach { c ->
                        TextButton(onClick = { s.mettiIn(c.id, c.nome) }, modifier = Modifier.fillMaxWidth()) {
                            Icona(R.drawable.ic_folder, null, dimensione = 20.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(c.nome, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = { s.mettiIn(null, null) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Senza notebook, nella libreria", Modifier.weight(1f))
                    }
                    TextButton(onClick = { nuovo = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Nuovo notebook…", Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { if (nuovo) nuovo = false else s.annullaDove() }) { Text(if (nuovo) "Indietro" else "Non adesso") }
                if (nuovo) TextButton(enabled = nome.isNotBlank(), onClick = { s.mettiInNuovo(nome) }) { Text("Crea e metti qui") }
            }
        }
    }
}

/** Sotto la lavagna: rispiega, ripasso, PDF. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AzioniLezione(s: SessioneLezione) {
    val l = s.lezione ?: return
    if (s.visibili.isEmpty()) return
    val creaPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> if (uri != null) s.esportaPdf(uri) }
    var altro by remember { mutableStateOf(false) }
    val libero = s.attesa == null
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.inEsecuzione) FilledTonalButton(onClick = s::saltaPasso, modifier = Modifier.semantics { contentDescription = "Salta il passaggio" }) {
            Icona(R.drawable.ic_chevron_right, null, dimensione = 18.dp)
            Spacer(Modifier.width(4.dp))
            Text("Salta")
        }
        FilledTonalButton(onClick = s::nonHoCapito, enabled = libero && !s.inEsecuzione) { Text("Non ho capito") }
        if (!s.inEsecuzione) {
            FilledTonalButton(onClick = { s.approfondisci("esempio") }, enabled = libero) { Text("Un esempio") }
            FilledTonalButton(onClick = { s.approfondisci("approfondisci") }, enabled = libero) { Text("Più a fondo") }
            FilledTonalButton(
                onClick = s::avviaQuiz, enabled = libero && !s.quizInCaricamento,
                colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
            ) {
                Text(if (s.quizInCaricamento) "Preparo il quiz…" else "Mettimi alla prova")
            }
            Box {
                OutlinedButton(onClick = { altro = true }) { Text("Altro") }
                DropdownMenu(expanded = altro, onDismissRequest = { altro = false }) {
                    fun chiudiE(azione: () -> Unit): () -> Unit = { altro = false; azione() }
                    DropdownMenuItem({ Text(if (s.penna) "Chiudi la penna" else "Scrivi sulla lavagna") }, chiudiE(s::alternaPenna), enabled = s.penna || (libero && !s.inEsecuzione))
                    DropdownMenuItem({ Text("Esercizio") }, chiudiE { s.approfondisci("esercizio") }, enabled = libero)
                    DropdownMenuItem({ Text("Riassumi") }, chiudiE { s.approfondisci("riassunto") }, enabled = libero)
                    DropdownMenuItem({ Text("Condividi") }, chiudiE(s::condividi))
                    DropdownMenuItem({ Text("Salva in PDF") }, chiudiE {
                        creaPdf.launch(l.titolo.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "Lezione" } + ".pdf")
                    })
                }
            }
        }
    }
    if (s.penna && !s.inEsecuzione) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) { BarraPenna(s) }
    }
    s.info?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** Colori, evidenziatore, annulla e cancella: gli strumenti della penna sulla lavagna. */
@Composable
private fun BarraPenna(s: SessioneLezione) {
    listOf(
        0xFF26231B to "Nero",
        0xFFD32F2F to "Rosso",
        0xFF1976D2 to "Blu",
        0xFF2E7D32 to "Verde",
    ).forEach { (c, nome) ->
        val col = c.toInt()
        val scelto = !s.evidenziatore && s.colorePenna == col
        // Area toccabile 48 dp attorno al pallino da 30 dp.
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .selectable(selected = scelto, role = Role.RadioButton, onClick = { s.scegliColore(col) })
                .semantics { contentDescription = "Colore $nome" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color(col))
                    .border(if (scelto) 3.dp else 1.dp, if (scelto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
    }
    FilledTonalButton(
        onClick = s::alternaEvidenziatore,
        modifier = Modifier.semantics { stateDescription = if (s.evidenziatore) "Attivo" else "Spento" },
    ) {
        if (s.evidenziatore) {
            Icona(R.drawable.ic_check, null, dimensione = 18.dp)
            Spacer(Modifier.width(4.dp))
        }
        Text("Evidenzia")
    }
    FilledTonalButton(onClick = s::annullaAnnotazione, enabled = s.annotazioni.isNotEmpty()) { Text("Annulla") }
    FilledTonalButton(onClick = s::cancellaAnnotazioni, enabled = s.annotazioni.isNotEmpty()) { Text("Cancella") }
}

/** Fotografa un esercizio o lo sceglie dalla galleria: la lezione lo spiega passo passo. */
@Composable
private fun PulsanteFoto(s: SessioneLezione) {
    val contesto = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var scatto by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) scatto?.let { s.chiediConFoto(it) } }
    val galleria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) s.chiediConFoto(uri) }
    Box {
        BottoneIcona(R.drawable.ic_add_photo_alternate, "Foto di un esercizio", attivo = s.attesa == null) { menu = true }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Scatta una foto") }, onClick = {
                menu = false
                val cartella = it.frumorn.tratto.ui.esporta.Esporta.cartellaCondivisi(contesto)
                val f = File(cartella, "esercizio-${System.nanoTime()}.jpg").apply { createNewFile() }
                val u = FileProvider.getUriForFile(contesto, contesto.packageName + ".file", f)
                scatto = u
                camera.launch(u)
            })
            DropdownMenuItem(text = { Text("Scegli dalla galleria") }, onClick = {
                menu = false
                galleria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            })
        }
    }
}

@Composable
private fun QuizUi(s: SessioneLezione, q: StatoQuiz) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Surface(
                Modifier.fillMaxWidth().padding(8.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 1.dp,
            ) {
                Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    BottoneIcona(R.drawable.ic_close, "Chiudi", onClick = s::chiudiQuiz)
                    Text("Mettiti alla prova", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    if (!q.finito) Text("${q.indice + 1} / ${q.domande.size}", Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
                    if (q.finito) {
                        Text("Hai risposto bene a ${q.punti} domande su ${q.domande.size}.", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { s.chiudiQuiz(); s.avviaQuiz() }, enabled = !s.quizInCaricamento) { Text("Altre domande") }
                            Button(onClick = s::chiudiQuiz) { Text("Chiudi") }
                        }
                    } else {
                        val d = q.domande[q.indice]
                        Text(formatta(d.domanda), style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(12.dp))
                        val verde = LocalTrattoColors.current.success
                        d.opzioni.forEachIndexed { i, o ->
                            val corretta = q.scelta != null && i == d.giusta
                            val sbagliata = q.scelta == i && i != d.giusta
                            val forma = MaterialTheme.shapes.large
                            val sfondo = when {
                                corretta -> verde.copy(alpha = 0.2f)
                                sbagliata -> MaterialTheme.colorScheme.errorContainer
                                else -> Color.Transparent
                            }
                            val bordo = when {
                                corretta -> verde
                                sbagliata -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.outline
                            }
                            val statoRisposta = when {
                                corretta -> "Risposta giusta"
                                sbagliata -> "Risposta sbagliata"
                                q.scelta == i -> "Selezionata"
                                else -> "Non selezionata"
                            }
                            Box(
                                Modifier.fillMaxWidth().padding(top = 10.dp).background(sfondo, forma).border(1.5.dp, bordo, forma)
                                    .clickable(enabled = q.scelta == null, role = Role.Button) { s.rispondi(i) }
                                    .semantics {
                                        stateDescription = statoRisposta
                                        liveRegion = LiveRegionMode.Polite
                                    }
                                    .padding(16.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    when {
                                        corretta -> Icona(R.drawable.ic_check, null, dimensione = 20.dp, tinta = verde)
                                        sbagliata -> Icona(R.drawable.ic_close, null, dimensione = 20.dp, tinta = MaterialTheme.colorScheme.error)
                                    }
                                    if (corretta || sbagliata) Spacer(Modifier.width(8.dp))
                                    Text(formatta(o), style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                        if (q.scelta != null) {
                            Spacer(Modifier.height(16.dp))
                            if (d.perche.isNotBlank()) Text(formatta(d.perche), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = s::avanti) { Text(if (q.indice == q.domande.size - 1) "Vedi il risultato" else "Avanti") }
                        }
                    }
                }
            }
        }
    }
}
