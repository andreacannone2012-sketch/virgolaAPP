@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package it.frumorn.tratto.ui.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.libri.ui.IconaAzioneLibro
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Per muoversi dentro un libro: tutte le pagine in miniatura, l'indice del PDF (se ne ha uno),
 * i segnalibri e le pagine su cui hai scritto o sottolineato. Toccando una pagina si va a quella.
 */
@Composable
fun SfogliaLibro(s: SessioneEditor, onChiudi: () -> Unit) {
    var scheda by remember { mutableIntStateOf(0) }
    val capitoli by produceState<List<SessioneEditor.Capitolo>?>(null) { value = s.capitoli() }
    // Apertura e chiusura animate: il Dialog resta montato finche' l'uscita non e' finita.
    // Solo allora si avvisa il chiamante, cosi' non restano finestre vuote ne' ritardi fissi.
    val visibilita = remember { MutableTransitionState(false).apply { targetState = true } }
    val chiudi: () -> Unit = { visibilita.targetState = false }
    LaunchedEffect(visibilita.currentState, visibilita.targetState) {
        if (!visibilita.currentState && !visibilita.targetState) onChiudi()
    }
    val vai = { p: Int -> s.vaiALibro(p); chiudi() }

    // Appena l'uscita e' finita il Dialog viene tolto: nessuna finestra vuota resta aperta.
    if (visibilita.currentState || visibilita.targetState) {
    Dialog(onDismissRequest = chiudi, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visibleState = visibilita,
            enter = fadeIn(tween(200)) + scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.94f),
            exit = fadeOut(tween(TrattoMotion.EXIT_MS)) + androidx.compose.animation.scaleOut(tween(TrattoMotion.EXIT_MS), targetScale = 0.97f),
        ) {
        Surface(
            // Su un tablet il pannello non si allarga per tutta la larghezza dello schermo.
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(0.96f).fillMaxHeight(0.9f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                // Le schede vanno a capo se lo spazio non basta (schermi stretti o caratteri ingranditi).
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 12.dp),
                ) {
                    val nomi = listOf("Pagine", "Indice", "Segnalibri (${s.segnalibri.size})", "Segni")
                    nomi.forEachIndexed { i, nome ->
                        FilterChip(selected = scheda == i, onClick = { scheda = i }, label = { Text(nome) })
                    }
                }
                AnimatedContent(
                    targetState = scheda,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        val avanti = targetState > initialState
                        (slideInHorizontally(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { if (avanti) it / 8 else -it / 8 } +
                            fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(TrattoMotion.EXIT_MS)) { if (avanti) -it / 8 else it / 8 } +
                                fadeOut(tween(140)))
                    },
                    label = "scheda-libro",
                ) { scelta ->
                    when (scelta) {
                        0 -> Pagine(s, vai)
                        1 -> Indice(s, capitoli, vai)
                        2 -> Segnalibri(s, vai)
                        else -> Segni(s, vai)
                    }
                }
            }
        }
        }
        }
    }
    }
}

private data class StatoMiniatura(
    val immagine: ImageBitmap? = null,
    val conclusa: Boolean = false,
)

@Composable
private fun miniatura(s: SessioneEditor, i: Int, larghezza: Int): StatoMiniatura {
    val stato by produceState(StatoMiniatura(), s.id, i, larghezza, s.versioneMiniature) {
        repeat(2) { tentativo ->
            val immagine = withContext(Dispatchers.IO) {
                s.miniatura(i, larghezza)?.asImageBitmap()
            }
            if (immagine != null) {
                value = StatoMiniatura(immagine, conclusa = true)
                return@produceState
            }
            // Un renderer PDF può essere momentaneamente occupato da una pagina del lettore.
            // Un solo nuovo tentativo evita miniature bloccate all'infinito senza creare una coda
            // di tentativi aggressiva quando il file è davvero illeggibile.
            if (tentativo == 0) delay(450)
        }
        value = StatoMiniatura(conclusa = true)
    }
    return stato
}

@Composable
private fun Pagine(s: SessioneEditor, vai: (Int) -> Unit) {
    val n = s.numeroPagine
    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items((0 until n).toList(), key = { it }, contentType = { "pagina" }) { i ->
            val segnata = i in s.segnalibri
            val attuale = i == s.paginaLibro
            val spessoreBordo by animateDpAsState(if (attuale) 3.dp else 1.dp, tween(180), label = "bordoPagina")
            val coloreBordo by animateColorAsState(
                if (attuale) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                tween(180), label = "coloreBordoPagina",
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    modifier = Modifier.fillMaxWidth().aspectRatio(0.707f)
                        .selectable(selected = attuale, onClick = { vai(i) })
                        .semantics { contentDescription = "Pagina ${s.nomePagina(i)}" + if (segnata) ", segnalibro" else "" },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(spessoreBordo, coloreBordo),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val anteprima = miniatura(s, i, 240)
                        when {
                            anteprima.immagine != null -> Image(anteprima.immagine, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            !anteprima.conclusa -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else -> Text("Anteprima\nnon disponibile", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text((if (segnata) "★ " else "") + s.nomePagina(i), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Indice(s: SessioneEditor, capitoli: List<SessioneEditor.Capitolo>?, vai: (Int) -> Unit) {
    when {
        capitoli == null -> Messaggio("Leggo l'indice del PDF...")
        capitoli.isEmpty() -> Messaggio("Questo PDF non ha un indice incorporato. Usa le pagine in miniatura o i segnalibri.")
        else -> LazyColumn(Modifier.fillMaxSize()) {
            items(capitoli.size, key = { it }, contentType = { "capitolo" }) { indice ->
                val c = capitoli[indice]
                Row(
                    Modifier.fillMaxWidth().clickable { vai(c.pagina) }.padding(start = (c.livello * 20).dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(c.titolo, style = if (c.livello == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(s.nomePagina(c.pagina), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Segnalibri(s: SessioneEditor, vai: (Int) -> Unit) {
    val pagine = s.segnalibri.sorted()
    if (pagine.isEmpty()) {
        Messaggio("Nessun segnalibro. Tocca l'icona del segnalibro nella barra in basso per segnare la pagina in cui sei.")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pagine, key = { it }) { p ->
            val etichetta = s.etichettaSegnalibro(p)
            var modifica by remember(p) { mutableStateOf(false) }
            var valore by remember(p, etichetta) { mutableStateOf(etichetta.orEmpty()) }
            RigaPagina(s, p, etichetta ?: "Pagina ${s.nomePagina(p)}", if (etichetta == null) "Nessun nome personalizzato" else "Pagina ${s.nomePagina(p)}", { vai(p) }, modifier = Modifier.animateItem()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        BottoneIcona(R.drawable.ic_edit, "Rinomina segnalibro") { modifica = true }
                        androidx.compose.material3.DropdownMenu(
                            expanded = modifica,
                            onDismissRequest = { modifica = false },
                        ) {
                            Column(Modifier.width(280.dp).padding(16.dp)) {
                                Text("Segnalibro · pagina ${s.nomePagina(p)}", style = MaterialTheme.typography.titleSmall)
                                OutlinedTextField(
                                    value = valore,
                                    onValueChange = { valore = it.take(60) },
                                    label = { Text("Nome del segnalibro") },
                                    placeholder = { Text("Es. Inizio capitolo 3") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                    if (etichetta != null) {
                                        TextButton(onClick = { s.impostaEtichettaSegnalibro(p, ""); modifica = false }) { Text("Rimuovi") }
                                    }
                                    TextButton(onClick = { modifica = false }) { Text("Annulla") }
                                    TextButton(onClick = { s.impostaEtichettaSegnalibro(p, valore); modifica = false }) { Text("Salva") }
                                }
                            }
                        }
                    }
                    BottoneIcona(IconaAzioneLibro.RIMUOVI_SEGNALIBRO.risorsa, "Togli il segnalibro") { s.togliSegnalibro(p) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Segni(s: SessioneEditor, vai: (Int) -> Unit) {
    // Si rilegge quando cambiano gli appunti (versioneAppunti) o le pagine in vista.
    val (elenco, tutte) = remember(s.versioneAppunti, s.paginaLibro) { s.pagineConSegni() }
    if (elenco.isEmpty()) {
        Messaggio(if (tutte) "Non hai ancora scritto né sottolineato nulla in questo libro." else "Sto ancora leggendo le pagine: riapri tra un momento.")
        return
    }
    Column(Modifier.fillMaxSize()) {
        if (!tutte) Text("Alcune pagine si stanno ancora caricando: l'elenco potrebbe essere incompleto.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(elenco, key = { it.pagina }) { r ->
                val parti = buildList {
                    if (r.evidenziatore > 0) add(if (r.evidenziatore == 1) "1 evidenziazione" else "${r.evidenziatore} evidenziazioni")
                    if (r.penna > 0) add(if (r.penna == 1) "1 tratto" else "${r.penna} tratti")
                    if (r.appunti) add("appunti")
                }
                RigaPagina(s, r.pagina, "Pagina ${s.nomePagina(r.pagina)}", parti.joinToString(" · "), { vai(r.pagina) }, Modifier.animateItem(), null)
            }
        }
    }
}

@Composable
private fun RigaPagina(s: SessioneEditor, pagina: Int, titolo: String, sotto: String?, onClick: () -> Unit, modifier: Modifier = Modifier, azione: (@Composable () -> Unit)?) {
    val segnata = s.segnalibri.contains(pagina)
    val attuale = s.paginaLibro == pagina
    val colore by animateColorAsState(
        if (attuale) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surfaceContainer,
        tween(200), label = "rigaPagina",
    )
    Surface(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = colore,
        border = if (attuale) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(72.dp).aspectRatio(0.707f)) {
                val anteprima = miniatura(s, pagina, 200)
                when {
                    anteprima.immagine != null -> Image(anteprima.immagine, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    !anteprima.conclusa -> CircularProgressIndicator(Modifier.align(Alignment.Center).size(18.dp), strokeWidth = 2.dp)
                    else -> Text("PDF", modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (segnata) {
                    Box(Modifier.padding(4.dp).align(Alignment.TopStart).size(12.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(titolo, style = MaterialTheme.typography.titleSmall)
                if (!sotto.isNullOrEmpty()) Text(sotto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            azione?.invoke()
        }
    }
}

@Composable
private fun Messaggio(testo: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(testo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
