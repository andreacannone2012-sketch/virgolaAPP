package it.frumorn.tratto.ui.verifiche

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.IndietroPredittivo
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.theme.Eyebrow
import it.frumorn.tratto.ui.theme.accentoTesto
import it.frumorn.tratto.verifiche.AllegatiAndroid
import it.frumorn.tratto.verifiche.Allegato
import it.frumorn.tratto.verifiche.TipoAllegato
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dettaglio di una verifica: dati, allegati consultabili, modifica ed eliminazione con conferma. */
@Composable
fun SchermataVerificaDettaglio(stato: StatoApp, id: String) {
    val tutte by stato.verifiche.verifiche.collectAsState()
    val verifica = tutte.firstOrNull { it.id == id }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confermaElimina by remember { mutableStateOf(false) }
    var immagineAperta by remember { mutableStateOf<Allegato?>(null) }
    var pdfAperto by remember { mutableStateOf<Allegato?>(null) }
    var eliminando by remember { mutableStateOf(false) }

    // Verifica cancellata o non trovata: si torna all'archivio.
    LaunchedEffect(id, verifica) {
        if (verifica == null && !eliminando) stato.schermata = Schermata.Verifiche
    }
    val v = verifica ?: return

    IndietroPredittivo(
        attivo = true,
        onIndietro = { stato.schermata = Schermata.Verifiche },
        modifier = Modifier.fillMaxSize().let { it },
    ) {
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 820.dp).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BottoneIcona(R.drawable.ic_arrow_back, "Torna alle verifiche", onClick = { stato.schermata = Schermata.Verifiche })
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("VERIFICA", style = Eyebrow, color = MaterialTheme.colorScheme.accentoTesto)
                        Text(
                            v.titolo,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BottoneIcona(R.drawable.ic_edit, "Modifica la verifica", onClick = { stato.schermata = Schermata.VerificaModifica(v.id) })
                    BottoneIcona(R.drawable.ic_delete, "Elimina la verifica", onClick = { confermaElimina = true })
                }

                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            v.materia,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icona(R.drawable.ic_timeline, null, dimensione = 16.dp, tinta = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(6.dp))
                            Text(dataLeggibile(v.data), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                if (v.descrizione.isNotBlank()) {
                    Spacer(Modifier.height(20.dp))
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text("Descrizione", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Text(v.descrizione, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Text(
                    if (v.allegati.isEmpty()) "Allegati" else if (v.allegati.size == 1) "1 allegato" else "${v.allegati.size} allegati",
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(10.dp))
                if (v.allegati.isEmpty()) {
                    Text(
                        "Questa verifica non ha allegati.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        v.allegati.forEach { a ->
                            val file = stato.verifiche.file(a)
                            val esiste = stato.verifiche.esiste(a)
                            RigaAllegato(
                                allegato = a,
                                file = file,
                                esiste = esiste,
                                anteprima = true,
                                onClick = {
                                    if (!esiste) {
                                        Toast.makeText(context, "Il file di questo allegato non è più disponibile.", Toast.LENGTH_LONG).show()
                                    } else if (a.tipo == TipoAllegato.PDF) {
                                        pdfAperto = a
                                    } else {
                                        immagineAperta = a
                                    }
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }

    immagineAperta?.let { a ->
        if (stato.verifiche.esiste(a)) {
            DialogoImmagine(a, stato.verifiche.file(a), onChiudi = { immagineAperta = null })
        }
    }
    pdfAperto?.let { a ->
        if (stato.verifiche.esiste(a)) {
            DialogoPdf(a, stato.verifiche.file(a), onChiudi = { pdfAperto = null })
        }
    }

    if (confermaElimina) {
        AlertDialog(
            onDismissRequest = { confermaElimina = false },
            title = { Text("Eliminare la verifica?") },
            text = {
                Text("«${v.titolo}» e i suoi ${v.allegati.size} allegati verranno eliminati. L'operazione non si può annullare.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confermaElimina = false
                    eliminando = true
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { stato.verifiche.elimina(v.id) } }
                            .onSuccess { stato.schermata = Schermata.Verifiche }
                            .onFailure {
                                eliminando = false
                                Toast.makeText(context, "Non riesco a eliminare: controllo lo spazio libero e riprovo.", Toast.LENGTH_LONG).show()
                            }
                    }
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confermaElimina = false }) { Text("Annulla") } },
        )
    }
}

/** Una riga di allegato: icona o miniatura, nome, tipo e dimensione. Usata anche nel dettaglio e in modifica. */
@Composable
fun RigaAllegato(
    allegato: Allegato,
    file: java.io.File,
    esiste: Boolean,
    anteprima: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    azione: (@Composable () -> Unit)? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth().then(
            if (onClick != null && esiste) Modifier.clip(MaterialTheme.shapes.large).clickable(onClick = onClick) else Modifier,
        ),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (esiste && anteprima && allegato.tipo != TipoAllegato.PDF) {
                AnteprimaImmagine(file, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), maxPx = 256)
            } else {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).let { it },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(56.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icona(
                                if (esiste) iconaTipo(allegato.tipo) else R.drawable.ic_close,
                                null,
                                dimensione = 26.dp,
                                tinta = if (esiste) MaterialTheme.colorScheme.accentoTesto else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    allegato.nome,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (!esiste) "File non disponibile" else "${allegato.tipo.chiave.uppercase()} · ${dimensioneLeggibile(allegato.dimensione)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!esiste) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (azione != null) {
                Spacer(Modifier.width(8.dp))
                azione()
            } else if (esiste && onClick != null) {
                Icona(R.drawable.ic_open_in_new, "Apri", dimensione = 20.dp, tinta = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
