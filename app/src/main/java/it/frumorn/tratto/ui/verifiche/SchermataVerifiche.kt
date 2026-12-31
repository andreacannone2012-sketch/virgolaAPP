package it.frumorn.tratto.ui.verifiche

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.personaggi.Espressione
import it.frumorn.tratto.ui.personaggi.Punto
import it.frumorn.tratto.ui.theme.TitoloPrincipale
import it.frumorn.tratto.ui.theme.accentoTesto
import it.frumorn.tratto.verifiche.Verifica

/** Archivio delle verifiche: sezione della Libreria con ricerca per testo e per materia. */
@Composable
fun SchermataVerifiche(stato: StatoApp) {
    val verifiche by stato.verifiche.verifiche.collectAsState()
    var ricerca by rememberSaveable { mutableStateOf("") }
    var materia by rememberSaveable { mutableStateOf<String?>(null) }
    val materie = remember(verifiche) {
        verifiche.map { it.materia }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
    }
    val q = ricerca.trim().lowercase()
    val visibili = remember(verifiche, q, materia) {
        verifiche.filter { v ->
            (materia == null || v.materia == materia) &&
                (q.isEmpty() || v.titolo.lowercase().contains(q) || v.materia.lowercase().contains(q) ||
                    v.descrizione.lowercase().contains(q))
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Ricerca: una pillola piena di larghezza comoda anche sul tablet.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(340.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icona(R.drawable.ic_search, null, dimensione = 20.dp, tinta = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.weight(1f)) {
                            if (ricerca.isEmpty()) {
                                Text(
                                    "Cerca tra le verifiche",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            BasicTextField(
                                value = ricerca,
                                onValueChange = { ricerca = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.accentoTesto),
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Cerca tra le verifiche" },
                            )
                        }
                    }
                }
            }
            if (materie.isNotEmpty()) {
                LazyRow(
                    Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(selected = materia == null, onClick = { materia = null }, label = { Text("Tutte") })
                    }
                    items(materie) { m ->
                        FilterChip(selected = materia == m, onClick = { materia = if (materia == m) null else m }, label = { Text(m) })
                    }
                }
            }
            if (verifiche.isEmpty()) {
                VuotoVerifiche(onNuova = { stato.schermata = Schermata.VerificaModifica(null) })
            } else if (visibili.isEmpty()) {
                Column(
                    Modifier.fillMaxWidth().padding(top = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Punto(Modifier.size(104.dp), Espressione.DUBBIO, toccabile = true)
                    Spacer(Modifier.height(16.dp))
                    Text("Nessun risultato", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Prova con un'altra parola o togli il filtro della materia.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val fondo = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(300.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = fondo),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(visibili, key = { it.id }) { v ->
                        SchedaVerifica(v) { stato.schermata = Schermata.VerificaDettaglio(v.id) }
                    }
                }
            }
        }

        // Pulsante "Nuova verifica", nello stesso stile di "Nuova nota".
        Surface(
            onClick = { stato.schermata = Schermata.VerificaModifica(null) },
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = 10.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 28.dp, bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
                .semantics { role = Role.Button },
        ) {
            Row(
                Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icona(R.drawable.ic_add, null, dimensione = 24.dp)
                Spacer(Modifier.width(10.dp))
                Text("Nuova verifica", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun SchedaVerifica(v: Verifica, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        v.materia,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    dataLeggibile(v.data),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                v.titolo,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (v.descrizione.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    v.descrizione,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (v.allegati.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icona(R.drawable.ic_description, null, dimensione = 16.dp, tinta = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (v.allegati.size == 1) "1 allegato" else "${v.allegati.size} allegati",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun VuotoVerifiche(onNuova: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 56.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Punto(Modifier.size(120.dp), Espressione.RIPOSO, toccabile = true)
        Spacer(Modifier.height(20.dp))
        Text("Ancora nessuna verifica", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tocca «Nuova verifica» per annotare titolo, materia, data e allegare documenti o immagini.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Surface(
            onClick = onNuova,
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icona(R.drawable.ic_add, null, dimensione = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text("Crea la prima verifica", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
