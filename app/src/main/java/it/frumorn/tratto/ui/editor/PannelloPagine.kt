package it.frumorn.tratto.ui.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.ui.DialogoAncorato
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Le pagine della nota in miniatura: si tocca per sceglierne una, poi si va a quella pagina, la si
 * duplica, la si sposta prima o dopo, la si elimina. Il pannello nasce dal pulsante che lo apre.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun PannelloPagine(s: SessioneEditor, ancora: Rect, onChiudi: () -> Unit) {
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

    DialogoAncorato(
        ancora = ancora,
        onChiudi = onChiudi,
        larghezzaMassima = 760.dp,
        forma = RoundedCornerShape(24.dp),
        colore = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(16.dp)) {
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
                TextButton({ s.scorriA(sceltaValida); onChiudi() }) { Text("Vai") }
                TextButton({ s.duplicaPagina(sceltaValida); scelta = sceltaValida + 1; versione++ }) { Text("Duplica") }
                TextButton(
                    onClick = { s.spostaPagina(sceltaValida, sceltaValida - 1); scelta = sceltaValida - 1; versione++ },
                    enabled = sceltaValida > 0,
                ) { Text("Prima") }
                TextButton(
                    onClick = { s.spostaPagina(sceltaValida, sceltaValida + 1); scelta = sceltaValida + 1; versione++ },
                    enabled = sceltaValida < numero - 1,
                ) { Text("Dopo") }
                // La conferma nasce dal pulsante Elimina, come gli altri menu dell'app.
                Box {
                    TextButton(
                        onClick = { confermaElimina = true },
                        enabled = numero > 1,
                    ) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                    DropdownMenu(confermaElimina, { confermaElimina = false }, shape = MaterialTheme.shapes.medium) {
                        Column(Modifier.width(280.dp).padding(12.dp)) {
                            Text("Eliminare la pagina ${sceltaValida + 1}?", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Se cambi idea puoi recuperarla con Annulla.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { confermaElimina = false }) { Text("Annulla") }
                                TextButton(onClick = {
                                    confermaElimina = false
                                    s.eliminaPaginaNumero(sceltaValida)
                                    versione++
                                    scelta = sceltaValida.coerceAtMost((s.numeroPagine - 1).coerceAtLeast(0))
                                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
            TextButton(onChiudi, Modifier.align(Alignment.End)) { Text("Chiudi") }
        }
    }
}
