package it.frumorn.tratto.ui.libreria

import it.frumorn.tratto.ui.lezione.SchermataLezione
import it.frumorn.tratto.ui.impostazioni.Impostazioni
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.composed
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.widthIn
import it.frumorn.tratto.ui.theme.accentoTesto
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.VirgolaInchiostro
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.lezione.Lezioni
import it.frumorn.tratto.R
import it.frumorn.tratto.data.Cartella
import it.frumorn.tratto.data.Cestino
import it.frumorn.tratto.data.OrdineNote
import it.frumorn.tratto.data.NotaInfo
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.DialogoAncorato
import it.frumorn.tratto.ui.IndietroPredittivo
import it.frumorn.tratto.editor.Anteprima
import it.frumorn.tratto.editor.Documento
import it.frumorn.tratto.pdf.CopertinaPdf
import it.frumorn.tratto.pdf.PdfSfondo
import it.frumorn.tratto.scrittura.Trascrittore
import it.frumorn.tratto.ui.Filtro
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.personaggi.Espressione
import it.frumorn.tratto.ui.personaggi.Punto
import it.frumorn.tratto.ui.personaggi.ricordaMovimentoRidotto
import it.frumorn.tratto.ui.premibile
import it.frumorn.tratto.ui.theme.LocalTrattoColors
import it.frumorn.tratto.ui.theme.TitoloPrincipale
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
fun SharedTransitionScope.Libreria(
    stato: StatoApp,
    animazione: AnimatedVisibilityScope,
    nascondiTitolo: Boolean = false,
    onTitoloLibreria: ((Rect) -> Unit)? = null,
) {
    val note by stato.archivio.note.collectAsState()
    val cestino by stato.archivio.cestino.collectAsState()
    val cartelle by stato.archivio.cartelle.collectAsState()
    val copertinePerCartella = remember(note) {
        note.asSequence().filter { it.copertina && it.cartellaId != null }.associateBy { it.cartellaId!! }
    }
    val conteggiPerCartella = remember(note) {
        // Il conteggio deve usare lo stesso criterio della schermata interna:
        // copertine e PDF messi nella sezione Libri non sono note del notebook.
        note.asSequence().filter { notaInLibreria(it) && !it.inLibri && it.cartellaId != null }
            .groupingBy { it.cartellaId!! }.eachCount()
    }
    val nPreferite = remember(note) { note.count { it.preferita && notaInLibreria(it) } }
    var selezionate by remember { mutableStateOf(emptySet<String>()) }
    var mostraNuovaCartella by remember { mutableStateOf(false) }
    var menuNuovo by remember { mutableStateOf(false) }
    // I pannelli nascono dal controllo che li apre.
    var ancoraCartella by remember { mutableStateOf(Rect.Zero) }
    var ancoraNuovoNotebook by remember { mutableStateOf(Rect.Zero) }
    var ancoraNuovaNota by remember { mutableStateOf(Rect.Zero) }
    val contestoLibreria = androidx.compose.ui.platform.LocalContext.current
    var rinominaCartella by remember { mutableStateOf<Cartella?>(null) }
    val importa = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) stato.importaPdf(uri) }

    val visibili = remember(note, cestino, stato.filtro, stato.ricerca, stato.preferenze.ordineNote, stato.versioneTestiRicerca, stato.schermata) {
        val q = stato.ricerca.trim().lowercase()
        if (stato.filtro == Filtro.Cestino) return@remember cestino.filter { q.isEmpty() || titoloDi(it).lowercase().contains(q) }
        val ordine = stato.preferenze.ordineNote
        note.sortedWith(when (ordine) {
            // Tra i libri contano la lettura piu' recente e gli appunti, non solo le modifiche.
            OrdineNote.RECENTI -> compareByDescending<NotaInfo> { if (stato.filtro == Filtro.Libri) maxOf(it.modificata, stato.preferenze.ultimaLetturaLibro(it.id)) else it.modificata }
            OrdineNote.CREAZIONE -> compareByDescending<NotaInfo> { it.creata }
            OrdineNote.TITOLO -> compareBy<NotaInfo, String>(String.CASE_INSENSITIVE_ORDER) { titoloDi(it) }
        }).filter { n ->
            notaInLibreria(n) && when (val f = stato.filtro) {
                // In home solo le note sciolte: quelle dei notebook si vedono aprendo il notebook (o cercando).
                Filtro.Tutte -> q.isNotEmpty() || (n.cartellaId == null && !n.inLibri)
                Filtro.Libri -> n.inLibri
                Filtro.Preferite -> n.preferita
                Filtro.Cestino -> false
                is Filtro.InCartella -> n.cartellaId == f.id && !n.inLibri
            } && (q.isEmpty() || titoloDi(n).lowercase().contains(q) || stato.testiRicerca[n.id]?.contains(q) == true)
        }
    }

    LaunchedEffect(note.map { it.id to it.modificata }) { stato.indicizza() }

    // 0 = note (con Preferite e Cestino), 1 = Lezioni, 2 = Impostazioni, 3 = Verifiche: stesse linguette, stessa intestazione.
    val sezione = when (stato.schermata) { Schermata.Lezione -> 1; Schermata.Impostazioni -> 2; Schermata.Verifiche -> 3; else -> 0 }
    // "Nuova nota" ha senso solo dove si crea una nota: nelle note sciolte e dentro un notebook.
    val puoCreare = sezione == 0 && (stato.filtro is Filtro.Tutte || stato.filtro is Filtro.InCartella)
    // Indietro predittivo: prima la selezione, poi la sezione, poi il filtro.
    val indietroAttivo = selezionate.isNotEmpty() || sezione != 0 || (sezione == 0 && stato.filtro !is Filtro.Tutte)
    val azioneIndietro: () -> Unit = {
        when {
            selezionate.isNotEmpty() -> selezionate = emptySet()
            sezione != 0 -> stato.schermata = Schermata.Libreria
            stato.filtro !is Filtro.Tutte -> stato.filtro = Filtro.Tutte
        }
    }
    // Il fondo della griglia lascia spazio sia al pulsante "Nuova nota" sia alla barra di navigazione di sistema.
    val fondoGriglia = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Ogni vista ha la sua chiave: cambiando sezione o filtro (Note, Preferite, Libri, Cestino, notebook) la vista scorre.
    val indiceFiltro = when (stato.filtro) {
        Filtro.Tutte -> 0
        Filtro.Preferite -> 1
        Filtro.Libri -> 2
        Filtro.Cestino -> 3
        is Filtro.InCartella -> 4
    }
    val chiaveVista = if (sezione == 0) indiceFiltro else sezione * 10
    // Vero solo per le viste che mostrano davvero la griglia delle note: Tutte, Preferite, Libri,
    // Cestino e i notebook (tutti con sezione == 0). Lezioni e Impostazioni non hanno una griglia,
    // quindi li' l'intestazione non deve mai compattarsi ne' mostrare l'ombra.
    val vistaGriglia = sezione == 0

    // L'elenco della griglia (con le intestazioni dei gruppi nella sezione Libri) si calcola una volta
    // per insieme di note visibili, non a ogni ricomposizione della griglia.
    val elenco: List<Any> = remember(visibili, stato.filtro, stato.ricerca, cartelle) {
        if (stato.filtro == Filtro.Libri && stato.ricerca.isBlank() && visibili.any { it.cartellaId != null }) {
            val gruppi = visibili.groupBy { it.cartellaId }
            buildList<Any> {
                for (cid in listOf<String?>(null) + cartelle.map { it.id }) {
                    val libri = gruppi[cid] ?: continue
                    add(IntestazioneGruppo(cid ?: "libero", (if (cid == null) "Senza notebook" else cartelle.first { it.id == cid }.nome) + " \u00b7 ${libri.size}"))
                    addAll(libri)
                }
                // Libri in un notebook che non esiste piu': non devono sparire.
                gruppi.filterKeys { it != null && cartelle.none { c -> c.id == it } }.values.forEach { addAll(it) }
            }
        } else visibili
    }

    // Ogni filtro (e ogni notebook) ha il suo stato di scorrimento, conservato anche ruotando lo schermo:
    // cambiando sezione, filtro o notebook la griglia riparte dall'alto invece di ereditare la posizione
    // di un'altra. La chiave include l'id del notebook: due notebook non condividono mai lo scorrimento.
    val chiaveGriglia = when (val f = stato.filtro) {
        is Filtro.InCartella -> "notebook-${f.id}"
        else -> "filtro-$indiceFiltro"
    }
    val statoGriglia = rememberSaveable(chiaveGriglia, sezione, saver = LazyGridState.Saver) { LazyGridState() }
    // L'intestazione e' fissa in alto: scorrendo si compatta (titolo piu' piccolo, meno spazio) e si solleva con un'ombra.
    // Lo stato compatto va ricalcolato sulla griglia attiva e azzerato dove la griglia non c'e':
    // senza queste chiavi restava legato alla LazyGridState precedente, quindi l'ombra poteva restare
    // visibile cambiando filtro, notebook o sezione.
    val compatta by remember(statoGriglia, vistaGriglia) {
        derivedStateOf {
            vistaGriglia && (statoGriglia.firstVisibleItemIndex > 0 || statoGriglia.firstVisibleItemScrollOffset > 24)
        }
    }
    val rialzo by animateDpAsState(if (compatta) 8.dp else 0.dp, spring(dampingRatio = 0.6f, stiffness = 380f), label = "rialzo")
    IndietroPredittivo(
        attivo = indietroAttivo,
        onIndietro = azioneIndietro,
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    ) {
      Column(Modifier.fillMaxSize()) {
        // Il quiz sta a tutto schermo: l'intestazione e le linguette spariscono, cosi' si capisce che e' una schermata a se'.
        if (!stato.quizAperto) Surface(
            color = MaterialTheme.colorScheme.background, shadowElevation = rialzo,
            shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp),
            modifier = Modifier.fillMaxWidth().zIndex(1f),
        ) {
            Intestazione(stato, cartelle, selezionate, nPreferite = nPreferite, nCestino = cestino.size, onChiudiSelezione = { selezionate = emptySet() }, sezione = sezione,
                    onPreferita = { val tutte = note.filter { it.id in selezionate }.all { it.preferita }; selezionate.forEach { stato.preferita(it, !tutte) }; selezionate = emptySet() },
                    onLibro = { val sel = note.filter { it.id in selezionate && it.conPdf }; stato.inLibri(sel.map { it.id }.toSet(), !sel.all { it.inLibri }); selezionate = emptySet() },
                    mostraLibro = note.any { it.id in selezionate && it.conPdf },
                    onSposta = { cartellaId -> stato.sposta(selezionate, cartellaId); selezionate = emptySet() },
                    onElimina = { if (stato.filtro == Filtro.Cestino) stato.eliminaPerSempre(selezionate) else stato.elimina(selezionate); selezionate = emptySet() },
                    onRipristina = { stato.ripristina(selezionate); selezionate = emptySet() },
                    onSvuota = { stato.svuotaCestino() },
                    onImporta = { importa.launch(arrayOf("application/pdf")) },
                    onModificaNotebook = (stato.filtro as? Filtro.InCartella)?.let { f -> cartelle.find { it.id == f.id }?.let { c -> { r: Rect -> ancoraCartella = r; rinominaCartella = c } } }, compatta = compatta,
                    nascondiTitolo = nascondiTitolo, onTitoloLibreria = onTitoloLibreria)
        }
        AnimatedContent(
            targetState = chiaveVista,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val avanti = targetState > initialState
                // Prima esce la schermata vecchia (90 ms), poi entra la nuova (210 ms): mai due schermate leggibili insieme.
                (slideInHorizontally(tween(TrattoMotion.ENTER_MS, delayMillis = TrattoMotion.EXIT_MS, easing = TrattoMotion.Enter)) { if (avanti) it / 6 else -it / 6 } +
                    fadeIn(tween(TrattoMotion.ENTER_MS, delayMillis = TrattoMotion.EXIT_MS, easing = TrattoMotion.Enter))) togetherWith
                    (slideOutHorizontally(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { if (avanti) -it / 10 else it / 10 } + fadeOut(tween(TrattoMotion.EXIT_MS)))
            },
            label = "sezione",
        ) { chiave ->
        // La cascata delle schede si fa una volta sola, al primo avvio: tornando su una vista la griglia e' gia' li'.
        val ingresso = remember(chiave) {
            IngressoLibreria().also {
                it.animare = !cascataFatta
                if (it.animare) cascataFatta = true
            }
        }
        when (chiave / 10) {
        1 -> SchermataLezione(stato, incorporata = true)
        2 -> Impostazioni(stato, incorporata = true)
        3 -> it.frumorn.tratto.ui.verifiche.SchermataVerifiche(stato)
        else -> LazyVerticalGrid(
            state = statoGriglia,
            columns = GridCells.Adaptive(172.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = fondoGriglia),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            if (stato.filtro is Filtro.Tutte && stato.ricerca.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "titolo-notebook", contentType = "titolo") { TitoloSezione("Notebook") }
                items(cartelle, key = { "nb-" + it.id }, contentType = { "notebook" }) { c ->
                    var rettangolo by remember(c.id) { mutableStateOf(Rect.Zero) }
                    SchedaNotebook(
                        stato, c, copertina = if (c.copertinaDisegnata) copertinePerCartella[c.id] else null,
                        quante = conteggiPerCartella[c.id] ?: 0, ingresso = ingresso,
                        onClick = { stato.filtro = Filtro.InCartella(c.id) },
                        onLungo = { ancoraCartella = rettangolo; rinominaCartella = c },
                        modifier = Modifier.animateItem().onGloballyPositioned { rettangolo = it.boundsInRoot() },
                    )
                }
                item(key = "nuovo-notebook", contentType = "nuovo-notebook") {
                    var rettangolo by remember { mutableStateOf(Rect.Zero) }
                    Box(Modifier.onGloballyPositioned { rettangolo = it.boundsInRoot() }) {
                        SchedaNuovoNotebook(ingresso, onClick = { ancoraNuovoNotebook = rettangolo; mostraNuovaCartella = true })
                    }
                }
            }
            // Il titolo della sezione sta gia' nell'intestazione: qui si ripete solo tra le note sciolte della home.
            if (stato.filtro is Filtro.Tutte && stato.ricerca.isBlank()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "titolo-note", contentType = "titolo") {
                    TitoloSezione("Note", Modifier.padding(top = 8.dp))
                }
            }
            if (stato.indiceCaricato && visibili.isEmpty() && (stato.filtro !is Filtro.Tutte || stato.ricerca.isNotBlank() || cartelle.isEmpty())) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "vuoto", contentType = "vuoto") { Vuoto(stato) }
            }
            items(
                elenco,
                key = { if (it is NotaInfo) it.id else "gruppo-" + (it as IntestazioneGruppo).chiave },
                contentType = { if (it is NotaInfo) "nota" else "gruppo" },
                span = { if (it is NotaInfo) GridItemSpan(1) else GridItemSpan(maxLineSpan) },
            ) { elemento ->
                if (elemento is IntestazioneGruppo) { TitoloSezione(elemento.testo, Modifier.animateItem()); return@items }
                val n = elemento as NotaInfo
                SchedaNota(
                    stato, n, selezionata = n.id in selezionate, inSelezione = selezionate.isNotEmpty(), animazione = animazione, ingresso = ingresso,
                    onClick = {
                        if (selezionate.isNotEmpty() || n.eliminata > 0) selezionate = if (n.id in selezionate) selezionate - n.id else selezionate + n.id
                        else stato.apri(n)
                    },
                    onLungo = { selezionate = selezionate + n.id },
                    modifier = Modifier.animateItem(),
                )
            }
        }

        }
        }
      }

        // Pulsante "nuova nota": l'editor si apre crescendo da qui.
        val interazione = remember { MutableInteractionSource() }
        AnimatedVisibility(
            visible = selezionate.isEmpty() && puoCreare,
            modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars).padding(28.dp),
            enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = 300f), initialScale = 0.2f) + fadeIn(),
            exit = scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) + fadeOut(),
        ) {
            Box(Modifier.onGloballyPositioned { ancoraNuovaNota = it.boundsInRoot() }) {
            Surface(
                onClick = { stato.nuovaNota(origine = "nuova") },
                interactionSource = interazione,
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .premibile(interazione)
                    .sharedBounds(rememberSharedContentState("nuova"), animazione, clipInOverlayDuringTransition = OverlayClip(MaterialTheme.shapes.extraLarge)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.padding(start = 28.dp, top = 20.dp, bottom = 20.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icona(R.drawable.ic_edit_note, null, dimensione = 26.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Nuova nota", style = MaterialTheme.typography.titleSmall)
                    }
                    Box(Modifier.width(1.dp).height(26.dp).background(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f)))
                    // La freccia apre le altre creazioni: nota rapida, PDF e notebook.
                    val interazioneMenu = remember { MutableInteractionSource() }
                    Box(
                        Modifier.size(48.dp).clickable(interazioneMenu, null, onClickLabel = "Altre creazioni") { menuNuovo = true },
                        contentAlignment = Alignment.Center,
                    ) { Icona(R.drawable.ic_expand_more, "Altre creazioni", dimensione = 22.dp) }
                }
            }
            androidx.compose.material3.DropdownMenu(menuNuovo, { menuNuovo = false }, shape = MaterialTheme.shapes.medium) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Nota rapida") }, leadingIcon = { Icona(R.drawable.ic_draw, null, dimensione = 20.dp) },
                    onClick = { menuNuovo = false; it.frumorn.tratto.notarapida.NotaRapidaActivity.apri(contestoLibreria) })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Lavagna infinita") }, leadingIcon = { Icona(R.drawable.ic_lavagna, null, dimensione = 20.dp) },
                    onClick = { menuNuovo = false; stato.nuovaLavagna() })
                androidx.compose.material3.DropdownMenuItem(text = { Text("PDF") }, leadingIcon = { Icona(R.drawable.ic_picture_as_pdf, null, dimensione = 20.dp) },
                    onClick = { menuNuovo = false; importa.launch(arrayOf("application/pdf")) })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Notebook") }, leadingIcon = { Icona(R.drawable.ic_folder, null, dimensione = 20.dp) },
                    onClick = { menuNuovo = false; ancoraNuovoNotebook = ancoraNuovaNota; mostraNuovaCartella = true })
            }
            }
        }
    }

    if (mostraNuovaCartella) SchermataNuovoNotebook(
        ancora = ancoraNuovoNotebook,
        suggerito = "Notebook-${cartelle.size + 1}", sfondoIniziale = stato.preferenze.sfondoPredefinito,
        onChiudi = { mostraNuovaCartella = false },
    ) { nome, sfondo -> stato.nuovaCartella(nome, sfondo) }
    rinominaCartella?.let { c ->
        DialogoCartella(c, ancora = ancoraCartella, onChiudi = { rinominaCartella = null }, onElimina = { stato.eliminaCartella(c.id) }, onCopertina = { stato.modificaCopertina(c.id) }, copertinaDisegnata = c.copertinaDisegnata, onCopertinaGenerata = { stato.inBackground { stato.archivio.usaCopertinaDisegnata(c.id, false) } }, onInAlto = { stato.inBackground { stato.archivio.cartellaInAlto(c.id) } }, onPdf = { stato.esportaNotebook(c) }) { nome -> stato.inBackground { stato.archivio.rinominaCartella(c.id, nome) } }
    }
}

@Composable
private fun Intestazione(
    stato: StatoApp,
    cartelle: List<Cartella>,
    selezionate: Set<String>,
    onChiudiSelezione: () -> Unit,
    onPreferita: () -> Unit,
    onLibro: () -> Unit = {},
    mostraLibro: Boolean = false,
    onSposta: (String?) -> Unit,
    onElimina: () -> Unit,
    onRipristina: () -> Unit,
    onSvuota: () -> Unit,
    onImporta: () -> Unit,
    onModificaNotebook: ((Rect) -> Unit)? = null,
    nPreferite: Int = 0,
    nCestino: Int = 0,
    compatta: Boolean = false,
    sezione: Int = 0,
    nascondiTitolo: Boolean = false,
    onTitoloLibreria: ((Rect) -> Unit)? = null,
) {
    var menuSposta by remember { mutableStateOf(false) }
    var confermaElimina by remember { mutableStateOf(false) }
    val su by animateDpAsState(if (compatta) 6.dp else 28.dp, spring(dampingRatio = 0.6f, stiffness = 380f), label = "su")
    val scalaTitolo by animateFloatAsState(if (compatta) 0.7f else 1f, spring(dampingRatio = 0.5f, stiffness = 360f), label = "scalaTitolo")
    val titolo = if (sezione == 1) "Lezioni" else if (sezione == 2) "Impostazioni" else if (sezione == 3) "Verifiche" else when (val f = stato.filtro) {
        Filtro.Tutte -> "virgola"
        Filtro.Preferite -> "Preferite"
        Filtro.Libri -> "Libri"
        Filtro.Cestino -> "Cestino"
        is Filtro.InCartella -> cartelle.find { it.id == f.id }?.nome ?: "Notebook"
    }
    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 24.dp, end = 24.dp, top = su, bottom = 8.dp)) {
        AnimatedContent(
            targetState = selezionate.isNotEmpty(),
            transitionSpec = {
                (fadeIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) + slideInVertically { -it / 3 }) togetherWith
                    (fadeOut(tween(TrattoMotion.EXIT_MS)) + slideOutVertically { it / 3 })
            },
            label = "intestazione",
        ) { inSelezione ->
            if (inSelezione) {
                Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(vertical = 10.dp)) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BottoneIcona(R.drawable.ic_close, "Annulla selezione", onClick = onChiudiSelezione)
                            Spacer(Modifier.width(8.dp))
                            Text(if (selezionate.size == 1) "1 selezionata" else "${selezionate.size} selezionate", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            if (stato.filtro == Filtro.Cestino) {
                                BottoneIcona(R.drawable.ic_history, "Ripristina", onClick = onRipristina)
                            } else {
                                BottoneIcona(R.drawable.ic_star, "Preferita", onClick = onPreferita)
                                if (mostraLibro) BottoneIcona(R.drawable.ic_menu_book, "Libro", onClick = onLibro)
                                Box {
                                    BottoneIcona(R.drawable.ic_drive_file_move, "Sposta") { menuSposta = true }
                                    DropdownMenu(menuSposta, { menuSposta = false }, shape = MaterialTheme.shapes.medium) {
                                        DropdownMenuItem(text = { Text("Nessun notebook") }, onClick = { menuSposta = false; onSposta(null) })
                                        if (cartelle.isNotEmpty()) Spacer(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                                        cartelle.forEach { cartella ->
                                            DropdownMenuItem(text = { Text(cartella.nome) }, onClick = { menuSposta = false; onSposta(cartella.id) })
                                        }
                                    }
                                }
                            }
                            Box {
                                BottoneIcona(R.drawable.ic_delete, "Elimina") { confermaElimina = true }
                                DropdownMenu(confermaElimina, { confermaElimina = false }, shape = MaterialTheme.shapes.medium) {
                                    Column(Modifier.width(280.dp).padding(12.dp)) {
                                        Text(if (stato.filtro == Filtro.Cestino) "Eliminare per sempre?" else if (selezionate.size == 1) "Eliminare la nota?" else "Eliminare ${selezionate.size} note?", style = MaterialTheme.typography.titleSmall)
                                        Text(if (stato.filtro == Filtro.Cestino) "Non potrai recuperarle senza un backup." else "Resteranno nel cestino per ${Cestino.GIORNI} giorni.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = { confermaElimina = false }) { Text("Annulla") }
                                            TextButton(onClick = { confermaElimina = false; onElimina() }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Su schermo stretto la fila delle linguette va sotto: tutte le sezioni restano visibili.
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stretto = maxWidth < 600.dp
                    if (stretto) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
                                TitoloTestata(stato, titolo, scalaTitolo, sezione, nascondiTitolo, onTitoloLibreria, Modifier.weight(1f))
                                PillolaRicerca(stato, sezione, onModificaNotebook, onImporta, onSvuota)
                            }
                            FilaLinguette(stato, sezione, nPreferite, nCestino, Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp))
                        }
                    } else {
                        Row(Modifier.fillMaxWidth().heightIn(min = 96.dp), verticalAlignment = Alignment.CenterVertically) {
                            TitoloTestata(stato, titolo, scalaTitolo, sezione, nascondiTitolo, onTitoloLibreria, Modifier)
                            FilaLinguette(stato, sezione, nPreferite, nCestino, Modifier.weight(1f).padding(horizontal = 8.dp))
                            PillolaRicerca(stato, sezione, onModificaNotebook, onImporta, onSvuota)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TitoloTestata(
    stato: StatoApp,
    titolo: String,
    scalaTitolo: Float,
    sezione: Int,
    nascondiTitolo: Boolean,
    onTitoloLibreria: ((Rect) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (sezione == 0 && stato.filtro is Filtro.InCartella) {
            BottoneIcona(R.drawable.ic_arrow_back, "Indietro") { stato.filtro = Filtro.Tutte }
            Spacer(Modifier.width(8.dp))
        }
        AnimatedContent(titolo, modifier = Modifier.graphicsLayer { scaleX = scalaTitolo; scaleY = scalaTitolo; transformOrigin = TransformOrigin(0f, 0.5f) }, transitionSpec = {
            (slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { it / 2 } + fadeIn(tween(220))) togetherWith
                (slideOutVertically(tween(150)) { -it / 2 } + fadeOut(tween(110)))
        }, label = "titolo") {
            // I sei titoli delle sezioni hanno il trattamento del logo; il nome di un notebook resta com'era.
            val stileTitolo = if (sezione == 0 && stato.filtro is Filtro.InCartella) MaterialTheme.typography.headlineLarge else TitoloPrincipale
            // All'apertura la scritta animata atterra qui: il titolo vero resta nascosto finché non arriva.
            val titoloIniziale = sezione == 0 && stato.filtro == Filtro.Tutte && it == "virgola"
            Text(
                it,
                style = stileTitolo,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (titoloIniziale) Modifier
                    .onGloballyPositioned { onTitoloLibreria?.invoke(it.boundsInRoot()) }
                    .graphicsLayer { alpha = if (nascondiTitolo) 0f else 1f }
                else Modifier,
            )
        }
    }
}

/** Le sezioni dell'app, come linguette: la scelta attiva e' la pillola piena, le altre compatte. Sfumatura ai bordi se la fila scorre. */
@Composable
private fun FilaLinguette(stato: StatoApp, sezione: Int, nPreferite: Int, nCestino: Int, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    // Altezza fissa: le sfumature di bordo usano fillMaxHeight e senza un tetto allargherebbero
    // l'intestazione a tutto lo schermo quando le linguette scorrono (Cestino, ricerca aperta).
    Box(modifier.height(48.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Linguetta("Note", R.drawable.ic_edit_note, sezione == 0 && (stato.filtro is Filtro.Tutte || stato.filtro is Filtro.InCartella)) { stato.schermata = Schermata.Libreria; stato.filtro = Filtro.Tutte }
            Linguetta("Preferite", R.drawable.ic_star, sezione == 0 && stato.filtro == Filtro.Preferite, nPreferite) { stato.schermata = Schermata.Libreria; stato.filtro = Filtro.Preferite }
            Linguetta("Libri", R.drawable.ic_menu_book, sezione == 0 && stato.filtro == Filtro.Libri) { stato.schermata = Schermata.Libreria; stato.filtro = Filtro.Libri }
            Linguetta("Cestino", R.drawable.ic_delete, sezione == 0 && stato.filtro == Filtro.Cestino, nCestino) { stato.schermata = Schermata.Libreria; stato.filtro = Filtro.Cestino }
            Linguetta("Verifiche", R.drawable.ic_check, sezione == 3) { stato.schermata = Schermata.Verifiche }
            if (Lezioni.DISPONIBILE) Linguetta("Lezioni", R.drawable.ic_auto_stories, sezione == 1) { stato.schermata = Schermata.Lezione }
            Linguetta("Impostazioni", R.drawable.ic_settings, sezione == 2) { stato.schermata = Schermata.Impostazioni }
        }
        // Sfumatura del bordo: dice che la fila si puo' scorrere.
        if (scroll.canScrollBackward) Box(
            Modifier.align(Alignment.CenterStart).fillMaxHeight().width(24.dp)
                .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.background, Color.Transparent))),
        )
        if (scroll.canScrollForward) Box(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(24.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.background))),
        )
    }
}

/** Cerca, ordina e importa servono alle note; in Verifiche la pillola offre ricerca e guida. Nelle altre sezioni si ritira. */
@Composable
private fun PillolaRicerca(stato: StatoApp, sezione: Int, onModificaNotebook: ((Rect) -> Unit)?, onImporta: () -> Unit, onSvuota: () -> Unit) {
    var confermaSvuota by remember { mutableStateOf(false) }
    var ancoraModifica by remember { mutableStateOf(Rect.Zero) }
    AnimatedVisibility(visible = sezione == 0 || sezione == 3, enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 380f)) + fadeIn(), exit = scaleOut(tween(120)) + fadeOut(tween(100))) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (sezione == 3) {
                    Ricerca(
                        valore = stato.ricercaVerifiche,
                        onCambia = { stato.ricercaVerifiche = it },
                        testo = "Cerca tra le verifiche",
                        descrizione = "Cerca tra le verifiche",
                        nota = null,
                    )
                    BottoneIcona(R.drawable.ic_help, "Guida alle verifiche") { stato.schermata = Schermata.VerificaGuida }
                } else {
                Ricerca(
                    valore = stato.ricerca,
                    onCambia = { stato.ricerca = it },
                    testo = "Cerca nelle note",
                    descrizione = if (notaRicerca(stato) == null) "Cerca nelle note" else "Cerca nelle note. ${notaRicerca(stato)}",
                    nota = notaRicerca(stato),
                )
                Box {
                    var menuOrdine by remember { mutableStateOf(false) }
                    BottoneIcona(R.drawable.ic_sort, "Ordina") { menuOrdine = true }
                    DropdownMenu(menuOrdine, { menuOrdine = false }, shape = MaterialTheme.shapes.medium) {
                        OrdineNote.entries.forEach { o ->
                            DropdownMenuItem(
                                text = { Text(o.nome, style = if (o == stato.preferenze.ordineNote) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge) },
                                onClick = { stato.preferenze.impostaOrdineNote(o); menuOrdine = false },
                            )
                        }
                    }
                }
                if (onModificaNotebook != null) BottoneIcona(R.drawable.ic_edit, "Modifica il notebook", modifier = Modifier.onGloballyPositioned { ancoraModifica = it.boundsInRoot() }, onClick = { onModificaNotebook(ancoraModifica) })
                // Nel cestino lo svuotamento e' una parola, non un'altra icona del cestino accanto alla linguetta.
                if (stato.filtro == Filtro.Cestino) Box {
                    TextButton(onClick = { confermaSvuota = true }) { Text("Svuota", color = MaterialTheme.colorScheme.error) }
                    DropdownMenu(confermaSvuota, { confermaSvuota = false }, shape = MaterialTheme.shapes.medium) {
                        Column(Modifier.width(280.dp).padding(12.dp)) {
                            Text("Svuotare il cestino?", style = MaterialTheme.typography.titleSmall)
                            Text("Le note dentro si cancellano per sempre, a meno di avere un backup.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { confermaSvuota = false }) { Text("Annulla") }
                                TextButton(onClick = { confermaSvuota = false; onSvuota() }) { Text("Svuota", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
                // L'importazione PDF sta solo nella sezione Libri; altrove resta nel menu di «Nuova nota».
                else if (stato.filtro == Filtro.Libri) BottoneIcona(R.drawable.ic_picture_as_pdf, "Importa un PDF", onClick = onImporta)
                }
            }
        }
    }
}

/** La ricerca include la scrittura a mano solo se il modello di lettura è pronto: se non lo è, lo si dice. */
@Composable
private fun notaRicerca(stato: StatoApp): String? = when {
    !Trascrittore.DISPONIBILE -> "La scrittura a mano non è inclusa nella ricerca"
    !stato.ocrPronto -> "La scrittura a mano non è ancora indicizzata"
    else -> null
}

/** Una sezione dell'app: la scelta attiva si espande in una pillola scura con l'etichetta (a molla), le altre restano compatte con la sola icona. */
@Composable
private fun Linguetta(testo: String, icona: Int, attiva: Boolean, conteggio: Int = 0, onClick: () -> Unit) {
    val interazione = remember { MutableInteractionSource() }
    val sfondo by androidx.compose.animation.animateColorAsState(
        if (attiva) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        spring(dampingRatio = 0.7f, stiffness = 320f), label = "linguetta",
    )
    // Anche testo e icona seguono la stessa curva dello sfondo: niente lampo a basso contrasto durante il passaggio.
    val colore by androidx.compose.animation.animateColorAsState(
        if (attiva) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        spring(dampingRatio = 0.7f, stiffness = 320f), label = "coloreLinguetta",
    )
    val orizzontale by animateDpAsState(if (attiva) 20.dp else 14.dp, spring(dampingRatio = 0.5f, stiffness = 380f), label = "orizzontale")
    val ombra by animateDpAsState(if (attiva) 4.dp else 1.dp, spring(dampingRatio = 0.7f, stiffness = 320f), label = "ombraLinguetta")
    // Nessun ingrandimento dell'icona: la pillola piena, il colore e l'etichetta bastano e il vettore resta nitido.
    Surface(
        onClick = onClick, interactionSource = interazione, shape = CircleShape, color = sfondo,
        shadowElevation = ombra,
        // Una sola etichetta per TalkBack: la text del nome c'e' solo quando la linguetta e' attiva.
        modifier = Modifier.premibile(interazione).semantics {
            role = Role.Tab
            selected = attiva
            if (!attiva) contentDescription = if (conteggio > 0) "$testo, $conteggio" else testo
        },
    ) {
        Row(Modifier.height(48.dp).padding(horizontal = orizzontale), verticalAlignment = Alignment.CenterVertically) {
            Icona(icona, null, dimensione = 22.dp, tinta = colore)
            AnimatedVisibility(
                visible = attiva,
                enter = expandHorizontally(spring(dampingRatio = 0.5f, stiffness = 380f)) + fadeIn(tween(220)),
                exit = shrinkHorizontally(spring(dampingRatio = 0.8f, stiffness = 500f)) + fadeOut(tween(100)),
            ) {
                Text(testo, style = MaterialTheme.typography.labelLarge, color = colore, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 10.dp))
            }
            if (conteggio > 0) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.height(22.dp).androidx_widthIn().clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("$conteggio", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer) }
            }
        }
    }
}

private fun Modifier.androidx_widthIn(): Modifier = this.then(Modifier.widthIn(min = 22.dp))

@Composable
private fun Ricerca(valore: String, onCambia: (String) -> Unit, testo: String, descrizione: String, nota: String?) {
    var aperta by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(aperta) {
        if (aperta) {
            // Aspetta che il campo sia composto durante l'apertura, poi gli da' il focus e apre la tastiera.
            delay(120)
            focusRequester.requestFocus()
        } else {
            focus.clearFocus()
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            visible = aperta,
            enter = expandHorizontally(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) + fadeIn(),
            exit = shrinkHorizontally(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) + fadeOut(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    // Stessa altezza dei pulsanti accanto: la pillola non cambia dimensione quando si apre la ricerca.
                    Modifier.widthIn(min = 160.dp, max = 260.dp).height(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (valore.isEmpty()) Text(testo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BasicTextField(
                        value = valore, onValueChange = onCambia, singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.accentoTesto),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                            .semantics { contentDescription = descrizione },
                    )
                }
                if (nota != null) Text(
                    nota,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.widthIn(min = 160.dp, max = 260.dp).padding(top = 2.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        BottoneIcona(if (aperta) R.drawable.ic_close else R.drawable.ic_search, if (aperta) "Chiudi la ricerca" else "Cerca") {
            aperta = !aperta
            if (!aperta) onCambia("")
        }
    }
}

@Composable
private fun Vuoto(stato: StatoApp) {
    val filtro = stato.filtro
    val titolo = when {
        stato.ricerca.isNotBlank() -> "Nessun risultato"
        filtro == Filtro.Cestino -> "Il cestino è vuoto"
        filtro == Filtro.Libri -> "Nessun libro"
        filtro == Filtro.Preferite -> "Nessuna nota preferita"
        else -> "Nessuna nota qui"
    }
    val messaggio = when {
        stato.ricerca.isNotBlank() -> "Prova con un'altra parola."
        filtro == Filtro.Cestino -> "Le note eliminate restano qui per ${it.frumorn.tratto.data.Cestino.GIORNI} giorni."
        filtro == Filtro.Libri -> "Tocca «Importa un PDF» in alto per aggiungere un libro."
        filtro == Filtro.Preferite -> "Tieni premuta una nota e tocca la stella per metterla qui."
        else -> "Tocca «Nuova nota» oppure premi due volte il tasto della penna\ntenendola vicina allo schermo."
    }
    // Lo stato vuoto entra con calma: fade e un piccolo salto verso l'alto, senza rimbalzi.
    val comparsa = remember { Animatable(0f) }
    LaunchedEffect(Unit) { comparsa.animateTo(1f, tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) }
    val distanza = with(LocalDensity.current) { 16.dp.toPx() }
    Column(
        Modifier.fillMaxWidth().padding(top = 80.dp).graphicsLayer {
            alpha = comparsa.value
            translationY = (1f - comparsa.value) * distanza
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // La guida prende il posto del cerchio con la matita: un punto fermo sulla riga.
        Punto(
            modifier = Modifier.size(124.dp),
            espressione = when {
                stato.ricerca.isNotBlank() -> Espressione.DUBBIO
                // Un cestino vuoto non è una brutta notizia.
                filtro == Filtro.Cestino -> Espressione.FELICE
                // «Importa un PDF» sta in alto a destra: Punto guarda da quella parte.
                filtro == Filtro.Libri -> Espressione.INDICA
                filtro == Filtro.Preferite -> Espressione.PENSA
                else -> Espressione.RIPOSO
            },
            toccabile = true,
        )
        Spacer(Modifier.height(24.dp))
        Text(titolo, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            messaggio,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
private fun SharedTransitionScope.SchedaNota(
    stato: StatoApp,
    n: NotaInfo,
    selezionata: Boolean,
    inSelezione: Boolean,
    animazione: AnimatedVisibilityScope,
    ingresso: IngressoLibreria,
    onClick: () -> Unit,
    onLungo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interazione = remember { MutableInteractionSource() }
    val colori = LocalTrattoColors.current
    val forma = MaterialTheme.shapes.large
    // La selezione si legge con calma: bordo, colore e ombra si assestano insieme.
    val spessore by animateDpAsState(if (selezionata) 4.dp else 1.dp, tween(180), label = "spessoreSelezione")
    val ombra by animateDpAsState(if (selezionata) 0.dp else 1.dp, tween(180), label = "ombraSelezione")
    val coloreBordo by androidx.compose.animation.animateColorAsState(
        if (selezionata) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        tween(180), label = "coloreSelezione",
    )
    Column(
        modifier
            .comparsaMolla(ingresso)
            .premibile(interazione)
            .combinedClickable(interactionSource = interazione, indication = null, onLongClickLabel = "Seleziona", onLongClick = onLungo, onClick = onClick)
            .semantics { role = Role.Button; if (inSelezione) selected = selezionata },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1000f / 1414f)
                .sharedBounds(rememberSharedContentState("nota-${n.id}"), animazione, clipInOverlayDuringTransition = OverlayClip(forma))
                .shadow(ombra, forma, spotColor = Color(0x1F26231B))
                .clip(forma)
                .background(colori.paper)
                .border(BorderStroke(spessore, coloreBordo), forma),
        ) {
            val img = anteprima(stato, n)
            val erroreAnteprima = stato.erroreAnteprima(n.id)
            if (img != null) {
                Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                // Durante la generazione mostra un segnaposto; se il file non si può creare,
                // offre un nuovo tentativo invece di lasciare una rotella infinita.
                Box(
                    Modifier.fillMaxSize().background(colori.paper.copy(alpha = 0.96f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icona(R.drawable.ic_draw, null, dimensione = 34.dp, tinta = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f))
                        Spacer(Modifier.height(10.dp))
                        if (erroreAnteprima == null) {
                            CircularProgressIndicator(
                                Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            )
                        } else {
                            Text(
                                "Anteprima non disponibile",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (erroreAnteprima != null) {
                Surface(
                    onClick = { stato.riprovaAnteprima(n) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    shadowElevation = 2.dp,
                ) {
                    Text("Riprova", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            val letta = if (n.inLibri && n.pagine > 1) stato.preferenze.paginaLibro(n.id).coerceIn(0, n.pagine - 1) else 0
            // Libro iniziato: a che punto sei (pagina), cosi' si vede subito cosa riprendere. Pillola del colore primario: si legge su qualunque copertina.
            if (letta > 0) Text(
                "p. ${letta + 1} di ${n.pagine}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
            if (n.inLibri && n.pagine > 1) {
                LinearProgressIndicator(
                    progress = { ((letta + 1f) / n.pagine).coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                )
            }
            if (n.preferita) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.94f)), contentAlignment = Alignment.Center) {
                Icona(R.drawable.ic_star_filled, "Preferita", tinta = VirgolaGiallo, dimensione = 18.dp)
            }
            // Contrassegno della lavagna infinita: si riconosce a colpo d'occhio tra le note.
            if (n.lavagna) Row(
                Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    .clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icona(R.drawable.ic_lavagna, null, dimensione = 14.dp, tinta = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text("Lavagna", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = inSelezione,
                modifier = Modifier.align(Alignment.TopStart),
                enter = scaleIn(initialScale = 0.6f, animationSpec = tween(160)) + fadeIn(tween(140)),
                exit = scaleOut(targetScale = 0.6f, animationSpec = tween(120)) + fadeOut(tween(100)),
            ) {
                val coloreCerchio by androidx.compose.animation.animateColorAsState(
                    if (selezionata) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.9f),
                    tween(160), label = "cerchioSelezione",
                )
                Box(
                    Modifier.padding(8.dp).size(24.dp).clip(CircleShape)
                        .background(coloreCerchio)
                        .border(1.5.dp, if (selezionata) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (selezionata) Icona(R.drawable.ic_check, null, tinta = MaterialTheme.colorScheme.onPrimary, dimensione = 16.dp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(titoloDi(n), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            (if (n.eliminata > 0) "Resta ${Cestino.giorniRimasti(n.eliminata, System.currentTimeMillis())} g" else quando(n.modificata)) + if (n.pagine > 1) " · ${n.pagine} pagine" else "",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
        )
    }
}

/**
 * Stato dell'animazione di ingresso di una vista della libreria: vive quanto la vista, non quanto
 * il processo. Cosi' l'ingresso a cascata c'e' a ogni visita o cambio di sezione, sempre uguale.
 */
internal class IngressoLibreria {
    var prossimo = 0
    var finito = false
    /** Falso se la cascata non deve partire: le schede sono subito visibili. */
    var animare = true
}

/** Vero dopo che la cascata e' partita una volta: non si ripete cambiando sezione, filtro o notebook. */
private var cascataFatta = false

/** Le schede entrano a cascata: salgono, si ingrandiscono, si raddrizzano e rimbalzano appena. */
internal fun Modifier.comparsaMolla(ingresso: IngressoLibreria): Modifier = composed {
    val ridotto = ricordaMovimentoRidotto()
    val comparsa = remember { Animatable(if (ridotto || ingresso.finito || !ingresso.animare) 1f else 0f) }
    LaunchedEffect(Unit) {
        // Solo le schede della prima schermata si animano; quelle che compaiono scorrendo sono gia' ferme
        // e non avviano un timer in piu' ciascuna. Da qui in poi la cascata e' partita: una scheda che
        // entra scorrendo mentre le altre stanno ancora entrando non deve partire trasparente.
        if (comparsa.value < 1f) {
            delay((ingresso.prossimo++).coerceAtMost(8) * 16L)
            ingresso.finito = true
            comparsa.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 700f))
        }
    }
    val dy = with(LocalDensity.current) { 28.dp.toPx() }
    graphicsLayer {
        val p = comparsa.value
        alpha = (p * 1.6f).coerceIn(0f, 1f)
        translationY = (1f - p) * dy
        scaleX = 0.8f + 0.2f * p
        scaleY = 0.8f + 0.2f * p
        rotationZ = (1f - p) * -3f
    }
}

/** Titolo di un gruppo di libri (un notebook) nella sezione Libri. */
private class IntestazioneGruppo(val chiave: String, val testo: String)

// Piu' di una schermata di copertine: tornando indietro con lo scorrimento le schede ritrovano
// subito la loro immagine, invece di mostrare per un attimo il segnaposto mentre la rileggono.
private val cacheAnteprime = object : LruCache<String, ImageBitmap>(
    (Runtime.getRuntime().maxMemory() / 8).coerceIn(48L * 1024 * 1024, 128L * 1024 * 1024).toInt()
) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

@Composable
private fun anteprima(stato: StatoApp, n: NotaInfo): ImageBitmap? {
    // La versione e' per singola nota: una copertina appena scritta forza la rilettura di quella
    // scheda senza invalidare inutilmente tutte le altre immagini della libreria.
    val chiave = chiaveAnteprima(n, stato.revisioneAnteprima(n.id))
    val img by produceState(cacheAnteprime.get(chiave), chiave) {
        if (value == null) {
            var copertinaCompletaMancante = false
            value = withContext(Dispatchers.IO) {
                // Una sola decodifica: se il WebP non si decodifica, la copertina e' rovinata o mancante.
                val decodificata = BitmapFactory.decodeFile(stato.archivio.fileAnteprima(n.id).path)
                val principale = if (decodificata != null && decodificata.width > 0 && decodificata.height > 0) decodificata else {
                    decodificata?.recycle()
                    null
                }
                copertinaCompletaMancante = principale == null

                val bitmap = principale ?: if (n.conPdf || n.inLibri) {
                    val filePdf = CopertinaPdf.file(stato.archivio, n.id)
                    if (CopertinaPdf.esiste(stato.archivio, n.id)) BitmapFactory.decodeFile(filePdf.path) else null
                } else null

                bitmap?.asImageBitmap()?.also { cacheAnteprime.put(chiave, it) }
            }
            // Il fallback PDF evita la scheda vuota, ma chiediamo comunque la copertina completa
            // con gli appunti. La generazione è deduplicata nel coordinatore.
            if (copertinaCompletaMancante) stato.richiediAnteprima(n)
        }
    }
    return img
}

/** Vero se la nota compare nelle sezioni normali della libreria: non e' una copertina ne' gli appunti di un libro. */
internal fun notaInLibreria(n: NotaInfo): Boolean = !n.copertina && n.libroId == null && n.verificaId == null

/** Chiave dell'anteprima di una nota: dipende solo da lei, non dalle altre schede. */
internal fun chiaveAnteprima(n: NotaInfo, revisione: Int): String = "${n.id}/${n.modificata}/$revisione"

private val FORMATO_GIORNO = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)
private val FORMATO_ANNO = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)
private val FORMATO_ORA = DateTimeFormatter.ofPattern("HH:mm")

fun titoloDi(n: NotaInfo): String = n.titolo.ifBlank { "Nota del " + FORMATO_GIORNO.format(Instant.ofEpochMilli(n.creata).atZone(ZoneId.systemDefault())) }

fun quando(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val oggi = LocalDate.now()
    val ora = FORMATO_ORA.format(t)
    return when (t.toLocalDate()) {
        oggi -> "Oggi, $ora"
        oggi.minusDays(1) -> "Ieri, $ora"
        else -> (if (t.year == oggi.year) FORMATO_GIORNO else FORMATO_ANNO).format(t)
    }
}

@Composable
private fun DialogoCartella(cartella: Cartella?, ancora: Rect, onChiudi: () -> Unit, onElimina: (() -> Unit)? = null, onCopertina: (() -> Unit)? = null, copertinaDisegnata: Boolean = false, onCopertinaGenerata: (() -> Unit)? = null, onInAlto: (() -> Unit)? = null, onPdf: (() -> Unit)? = null, onConferma: (String) -> Unit) {
    var nome by remember { mutableStateOf(cartella?.nome ?: "") }
    var confermaEliminazione by remember { mutableStateOf(false) }
    DialogoAncorato(
        ancora = ancora,
        onChiudi = { if (confermaEliminazione) confermaEliminazione = false else onChiudi() },
        larghezzaMassima = 420.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                when {
                    confermaEliminazione -> "Eliminare il notebook?"
                    cartella == null -> "Nuovo notebook"
                    else -> "Modifica notebook"
                },
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(10.dp))
            if (confermaEliminazione) {
                Text(
                    "Il notebook verrà rimosso. Le note contenute resteranno nella libreria principale; la copertina del notebook verrà spostata nel cestino.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                OutlinedTextField(nome, { nome = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (onCopertina != null) TextButton({ onCopertina(); onChiudi() }, Modifier.padding(top = 8.dp)) { Text(if (copertinaDisegnata) "Modifica la copertina disegnata" else "Disegna la tua copertina") }
                if (copertinaDisegnata && onCopertinaGenerata != null) TextButton({ onCopertinaGenerata(); onChiudi() }) { Text("Usa la copertina generata") }
                if (onInAlto != null) TextButton({ onInAlto(); onChiudi() }) { Text("Porta in alto") }
                if (onPdf != null) TextButton({ onPdf(); onChiudi() }) { Text("Esporta tutto in un PDF") }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (confermaEliminazione) {
                    TextButton(onClick = { confermaEliminazione = false }) { Text("Indietro") }
                    TextButton(onClick = { onElimina?.invoke(); onChiudi() }) { Text("Elimina notebook", color = MaterialTheme.colorScheme.error) }
                } else {
                    if (onElimina != null) TextButton({ confermaEliminazione = true }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                    TextButton(onChiudi) { Text("Annulla") }
                    TextButton(
                        onClick = { if (nome.isNotBlank()) { onConferma(nome.trim()); onChiudi() } },
                        enabled = nome.isNotBlank(),
                    ) { Text(if (cartella == null) "Crea" else "Salva") }
                }
            }
        }
    }
}

private fun nomeSfondo(s: it.frumorn.tratto.data.Sfondo) = when (s) {
    it.frumorn.tratto.data.Sfondo.BIANCO -> "Bianco"
    it.frumorn.tratto.data.Sfondo.RIGHE -> "Righe"
    it.frumorn.tratto.data.Sfondo.QUADRETTI -> "Quadretti"
    it.frumorn.tratto.data.Sfondo.PUNTINI -> "Puntini"
    it.frumorn.tratto.data.Sfondo.CORNELL -> "Cornell"
    it.frumorn.tratto.data.Sfondo.AGENDA -> "Agenda"
    it.frumorn.tratto.data.Sfondo.PLANNER -> "Planner"
}

/**
 * Schermata intera per creare un notebook: nome e modello di pagina. La griglia dei modelli
 * si adatta da sola: poche colonne in verticale, di piu' in orizzontale.
 */
@Composable
private fun SchermataNuovoNotebook(
    ancora: Rect,
    suggerito: String,
    sfondoIniziale: it.frumorn.tratto.data.Sfondo,
    onChiudi: () -> Unit,
    onCrea: (String, it.frumorn.tratto.data.Sfondo) -> Unit,
) {
    var nome by remember { mutableStateOf(suggerito) }
    var sfondo by remember { mutableStateOf(sfondoIniziale) }
    DialogoAncorato(
        ancora = ancora,
        onChiudi = onChiudi,
        larghezzaMassima = 640.dp,
        colore = MaterialTheme.colorScheme.surface,
    ) {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        nome, { nome = it }, singleLine = true, modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.large,
                        trailingIcon = { if (nome.isNotEmpty()) BottoneIcona(R.drawable.ic_close, "Cancella il nome") { nome = "" } },
                    )
                    androidx.compose.material3.Button(
                        onClick = { onCrea(nome.trim(), sfondo); onChiudi() },
                        enabled = nome.isNotBlank(),
                        modifier = Modifier.height(52.dp),
                    ) { Text("Crea") }
                }
                LazyVerticalGrid(
                    GridCells.Adaptive(112.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "intestazione-modelli", contentType = "intestazione") {
                        Column {
                            Text("Copertina Virgola", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(24.dp))
                            Text("Modello di pagina", style = MaterialTheme.typography.titleMedium)
                            Text(nomeSfondo(sfondo), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(it.frumorn.tratto.data.Sfondo.entries.toList(), key = { it.name }, contentType = { "sfondo" }) { s ->
                        val scelto = s == sfondo
                        Column(
                            Modifier.selectable(selected = scelto, role = Role.RadioButton, onClick = { sfondo = s }),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            androidx.compose.foundation.Canvas(
                                Modifier.fillMaxWidth().aspectRatio(1f / 1.414f).clip(MaterialTheme.shapes.medium).background(Color.White)
                                    .border(if (scelto) 3.dp else 1.dp, if (scelto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium),
                            ) {
                                val linea = Color(0xFFE0DDD2).copy(alpha = 0.85f)
                                val w = size.width; val h = size.height
                                when (s) {
                                    it.frumorn.tratto.data.Sfondo.BIANCO -> Unit
                                    it.frumorn.tratto.data.Sfondo.RIGHE -> {
                                        var y = h * 0.14f
                                        while (y < h) { drawLine(linea, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(w, y), 1.5f); y += h / 16f }
                                    }
                                    it.frumorn.tratto.data.Sfondo.QUADRETTI -> {
                                        val p = w / 10f
                                        var x = p; while (x < w) { drawLine(linea, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, h), 1.5f); x += p }
                                        var y = p; while (y < h) { drawLine(linea, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(w, y), 1.5f); y += p }
                                    }
                                    it.frumorn.tratto.data.Sfondo.PUNTINI -> {
                                        val p = w / 9f
                                        var y = p; while (y < h) { var x = p; while (x < w) { drawCircle(linea, 2.2f, androidx.compose.ui.geometry.Offset(x, y)); x += p }; y += p }
                                    }
                                    else -> {
                                        val l = it.frumorn.tratto.pdf.lineeSfondo(s, it.frumorn.tratto.data.Foglio.ALTEZZA)
                                        val k = w / it.frumorn.tratto.data.Foglio.LARGHEZZA
                                        var i = 0
                                        while (i < l.size) { drawLine(linea, androidx.compose.ui.geometry.Offset(l[i] * k, l[i + 1] * k), androidx.compose.ui.geometry.Offset(l[i + 2] * k, l[i + 3] * k), 1.5f); i += 4 }
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(nomeSfondo(s), style = MaterialTheme.typography.labelLarge, color = if (scelto) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
    }
}


@Composable
private fun TitoloSezione(testo: String, modifier: Modifier = Modifier, azione: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(testo, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        azione?.invoke()
    }
}

/** Un notebook in home: la sua copertina (una nota su cui hai scritto o disegnato) con il dorso del suo colore. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SchedaNotebook(
    stato: StatoApp,
    cartella: Cartella,
    copertina: NotaInfo?,
    quante: Int,
    ingresso: IngressoLibreria,
    onClick: () -> Unit,
    onLungo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interazione = remember { MutableInteractionSource() }
    val colori = LocalTrattoColors.current
    val forma = MaterialTheme.shapes.large
    val colore = VirgolaGiallo
    Column(
        modifier
            .comparsaMolla(ingresso)
            .premibile(interazione)
            .combinedClickable(interactionSource = interazione, indication = null, onLongClickLabel = "Modifica il notebook", onLongClick = onLungo, onClick = onClick)
            .semantics { role = Role.Button },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1000f / 1414f)
                .clip(forma)
                .background(colori.paper)
                .border(BorderStroke(1.dp, colore.copy(alpha = 0.35f)), forma),
        ) {
            val img = copertina?.let { anteprima(stato, it) }
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else CopertinaGenerata(cartella.nome, cartella.id, colore)
            // Il dorso del quaderno.
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(18.dp).background(lerp(colore, Color.Black, 0.2f)))
            // Quante note contiene, in alto a destra: lascia libero il nome in basso.
            Box(
                Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape).background(colore).padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text("$quante", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = VirgolaInchiostro)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(cartella.nome, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (quante == 1) "1 nota" else "$quante note",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
        )
        if (copertina != null && stato.erroreAnteprima(copertina.id) != null) {
            TextButton(
                onClick = { stato.riprovaAnteprima(copertina) },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            ) { Text("Riprova copertina") }
        }
    }
}

/** La copertina di default: gradiente del colore del notebook, un motivo geometrico (diverso per ogni notebook), l'iniziale gigante e il nome. */
@Composable
private fun CopertinaGenerata(nome: String, id: String, colore: Color) {
    val testo = VirgolaInchiostro
    val motivo = (id.hashCode() and 0x7fffffff) % 4
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(colore, Color.White, 0.28f), colore, lerp(colore, Color.Black, 0.3f))))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val segno = testo.copy(alpha = 0.15f)
            when (motivo) {
                0 -> for (i in 1..5) drawCircle(segno, radius = w * 0.22f * i, center = Offset(w, h * 0.16f), style = Stroke(width = w * 0.03f))
                1 -> {
                    val passo = w / 6f
                    var y = passo
                    while (y < h) {
                        var x = passo
                        while (x < w) { drawCircle(segno, radius = passo * 0.15f, center = Offset(x, y)); x += passo }
                        y += passo
                    }
                }
                2 -> {
                    var k = -h
                    while (k < w) { drawLine(segno, Offset(k, h), Offset(k + h, 0f), strokeWidth = w * 0.04f); k += w * 0.17f }
                }
                else -> {
                    drawCircle(segno, radius = w * 0.6f, center = Offset(w * 0.15f, h * 0.95f))
                    drawCircle(segno, radius = w * 0.3f, center = Offset(w * 0.95f, h * 0.3f))
                }
            }
        }
        Text(
            nome.trim().take(1).uppercase(),
            style = MaterialTheme.typography.displayLarge,
            color = testo.copy(alpha = 0.92f),
            modifier = Modifier.align(Alignment.TopStart).padding(start = 30.dp, top = 12.dp),
        )
        // Il nome ha tutta la larghezza della copertina: le parole non si spezzano.
        Text(
            nome, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = testo,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 28.dp, end = 20.dp, bottom = 16.dp),
        )
    }
}

@Composable
private fun SchedaNuovoNotebook(ingresso: IngressoLibreria, onClick: () -> Unit) {
    val forma = MaterialTheme.shapes.large
    val interazione = remember { MutableInteractionSource() }
    // Niente clip sulla colonna: l'etichetta sotto il riquadro non va tagliata dall'angolo arrotondato.
    // Stesso feedback delle altre schede: si abbassa al tocco, senza onda.
    Column(
        Modifier.comparsaMolla(ingresso).premibile(interazione)
            .clickable(interactionSource = interazione, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1000f / 1414f).clip(forma)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface), contentAlignment = Alignment.Center) {
                Icona(R.drawable.ic_add, null, dimensione = 32.dp, tinta = VirgolaGiallo)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Nuovo notebook", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.accentoTesto, maxLines = 1)
    }
}
