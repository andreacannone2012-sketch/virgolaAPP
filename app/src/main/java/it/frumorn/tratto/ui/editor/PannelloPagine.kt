package it.frumorn.tratto.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Le pagine della nota in miniatura: si tocca per sceglierne una, poi si va a quella pagina, la si
 * duplica, la si sposta prima o dopo, la si elimina.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PannelloPagine(s: SessioneEditor, onChiudi: () -> Unit) {
    var versione by remember { mutableIntStateOf(0) }
    var scelta by remember { mutableIntStateOf(s.vista.foglio.paginaCorrente()) }
    var confermaElimina by remember { mutableStateOf(false) }
    val numero = remember(versione) { s.numeroPagine }
    if (scelta >= numero) scelta = numero - 1

    if (confermaElimina) {
        AlertDialog(
            onDismissRequest = { confermaElimina = false },
            title = { Text("Eliminare la pagina ${scelta + 1}?") },
            text = { Text("Se cambi idea puoi recuperarla con Annulla.") },
            confirmButton = {
                TextButton({
                    s.eliminaPaginaNumero(scelta)
                    confermaElimina = false
                    versione++
                    scelta = scelta.coerceAtMost((s.numeroPagine - 1).coerceAtLeast(0))
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ confermaElimina = false }) { Text("Annulla") } },
        )
    }

    Dialog(onDismissRequest = onChiudi, properties = DialogProperties(usePlatformDefaultWidth = false)) {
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
                    items((0 until numero).toList(), key = { it }) { i ->
                        val immagine by produceState<ImageBitmap?>(null, s.id, i, versione, s.versioneMiniature) {
                            value = withContext(Dispatchers.Default) { s.miniatura(i, 240)?.asImageBitmap() }
                        }
                        val attiva = i == scelta
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().aspectRatio(0.707f).clickable { scelta = i },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(if (attiva) 3.dp else 1.dp, if (attiva) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    if (immagine != null) Image(immagine!!, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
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
                    TextButton({ s.scorriA(scelta); onChiudi() }) { Text("Vai") }
                    TextButton({ s.duplicaPagina(scelta); scelta += 1; versione++ }) { Text("Duplica") }
                    TextButton(
                        onClick = { s.spostaPagina(scelta, scelta - 1); scelta -= 1; versione++ },
                        enabled = scelta > 0,
                    ) { Text("Prima") }
                    TextButton(
                        onClick = { s.spostaPagina(scelta, scelta + 1); scelta += 1; versione++ },
                        enabled = scelta < numero - 1,
                    ) { Text("Dopo") }
                    TextButton(
                        onClick = { confermaElimina = true },
                        enabled = numero > 1,
                    ) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onChiudi, Modifier.align(Alignment.End)) { Text("Chiudi") }
            }
        }
    }
}
