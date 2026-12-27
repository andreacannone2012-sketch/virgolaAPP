package it.frumorn.tratto.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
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
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Le pagine della nota in miniatura: si tocca per sceglierne una, poi si va a quella pagina, la si
 * duplica, la si sposta prima o dopo, la si elimina.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun PannelloPagine(s: SessioneEditor, onChiudi: () -> Unit) {
    var versione by remember { mutableIntStateOf(0) }
    var scelta by remember { mutableIntStateOf(s.vista.foglio.paginaCorrente()) }
    var confermaElimina by remember { mutableStateOf(false) }
    val numero = remember(versione) { s.numeroPagine }
    // Chiavi stabili per pagina: l'identificatore della pagina, non la sua posizione.
    // Spostare, duplicare o eliminare una pagina anima cosi' l'elemento giusto.
    val idPagine = remember(versione, s.id) {
        val visti = HashSet<String>()
        s.documento?.pagine?.mapIndexed { i, p ->
            val id = p.pagina.id
            if (id.isNotEmpty() && visti.add(id)) id else "posizione-$i"
        }.orEmpty()
    }
    // La selezione valida si ricava senza scrivere stato durante la composizione.
    val sceltaValida = scelta.coerceIn(0, (numero - 1).coerceAtLeast(0))

    if (confermaElimina) {
        AlertDialog(
            onDismissRequest = { confermaElimina = false },
            title = { Text("Eliminare la pagina ${sceltaValida + 1}?") },
            text = { Text("Se cambi idea puoi recuperarla con Annulla.") },
            confirmButton = {
                TextButton({
                    s.eliminaPaginaNumero(sceltaValida)
                    confermaElimina = false
                    versione++
                    scelta = sceltaValida.coerceAtMost((s.numeroPagine - 1).coerceAtLeast(0))
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ confermaElimina = false }) { Text("Annulla") } },
        )
    }

    // Apertura e chiusura animate: il Dialog resta montato finche' l'uscita non e' finita.
    // Solo allora si avvisa il chiamante, cosi' non restano finestre vuote ne' ritardi fissi.
    val visibilita = remember { MutableTransitionState(false).apply { targetState = true } }
    val chiudi: () -> Unit = { visibilita.targetState = false }
    LaunchedEffect(visibilita.currentState, visibilita.targetState) {
        if (!visibilita.currentState && !visibilita.targetState) onChiudi()
    }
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
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(0.96f).fillMaxHeight(0.9f),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Text("Pagine", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(120.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        count = numero,
                        key = { i -> idPagine.getOrElse(i) { "posizione-$i" } },
                        contentType = { "pagina" },
                    ) { i ->
                        val immagine by produceState<ImageBitmap?>(null, s.id, i, versione, s.versioneMiniature) {
                            // La miniatura legge file e disegna: meglio il pool di I/O che quello di calcolo.
                            value = withContext(Dispatchers.IO) { s.miniatura(i, 240)?.asImageBitmap() }
                        }
                        val attiva = i == sceltaValida
                        val spessoreBordo by animateDpAsState(if (attiva) 3.dp else 1.dp, tween(180), label = "bordoPagina")
                        val coloreBordo by animateColorAsState(
                            if (attiva) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            tween(180), label = "coloreBordoPagina",
                        )
                        Column(Modifier.animateItem(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().aspectRatio(0.707f)
                                    .selectable(selected = attiva, onClick = { scelta = i })
                                    .semantics { contentDescription = "Pagina ${i + 1}" },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(spessoreBordo, coloreBordo),
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    val img = immagine
                                    if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                    else CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                            }
                            Text("${i + 1}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                    verticalArrangement = Arrangement.Center,
                ) {
                    TextButton({ s.scorriA(sceltaValida); chiudi() }) { Text("Vai") }
                    TextButton({ s.duplicaPagina(sceltaValida); scelta = sceltaValida + 1; versione++ }) { Text("Duplica") }
                    TextButton(
                        onClick = { s.spostaPagina(sceltaValida, sceltaValida - 1); scelta = sceltaValida - 1; versione++ },
                        enabled = sceltaValida > 0,
                    ) { Text("Prima") }
                    TextButton(
                        onClick = { s.spostaPagina(sceltaValida, sceltaValida + 1); scelta = sceltaValida + 1; versione++ },
                        enabled = sceltaValida < numero - 1,
                    ) { Text("Dopo") }
                    TextButton(
                        onClick = { confermaElimina = true },
                        enabled = numero > 1,
                    ) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(chiudi, Modifier.align(Alignment.End)) { Text("Chiudi") }
            }
        }
        }
        }
    }
    }
}
