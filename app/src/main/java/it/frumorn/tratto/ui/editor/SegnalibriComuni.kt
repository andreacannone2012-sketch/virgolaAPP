package it.frumorn.tratto.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.theme.accentoTesto
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

/**
 * Riga di segnalibro condivisa tra la Lavagna infinita e il lettore PDF: stessa icona, stessa
 * modifica del nome in linea, stessi comandi di rinomina ed eliminazione, stesso tocco per andare.
 * I dati restano quelli del singolo tipo di segnalibro.
 */
@Composable
internal fun RigaSegnalibro(
    nome: String,
    sotto: String?,
    inModifica: Boolean,
    nomeModifica: String,
    onNomeModifica: (String) -> Unit,
    onIniziaModifica: () -> Unit,
    onSalvaModifica: () -> Unit,
    onElimina: () -> Unit,
    onVai: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (inModifica) {
        Row(modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(190.dp).height(44.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = nomeModifica,
                    onValueChange = { onNomeModifica(it.replace("\n", "").take(80)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.accentoTesto),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSalvaModifica() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            TextButton(onClick = onSalvaModifica) { Text("Salva") }
        }
    } else {
        DropdownMenuItem(
            modifier = modifier,
            text = {
                Column {
                    Text(nome, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!sotto.isNullOrEmpty()) {
                        Text(sotto, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            leadingIcon = { Icona(R.drawable.ic_bookmark_filled, null) },
            trailingIcon = {
                Row {
                    BottoneIcona(R.drawable.ic_edit, "Rinomina il segnalibro $nome", dimensione = 36.dp) { onIniziaModifica() }
                    BottoneIcona(R.drawable.ic_delete, "Elimina il segnalibro $nome", dimensione = 36.dp) { onElimina() }
                }
            },
            onClick = onVai,
        )
    }
}

/**
 * Pannello per il nome del segnalibro appena posizionato: stessa grafica per la Lavagna infinita e
 * per il lettore PDF. Nasce vicino al punto toccato; il nome vuoto usa quello di serie.
 */
@Composable
internal fun PannelloNuovoSegnalibro(
    segnaposto: String,
    onSalva: (String) -> Unit,
    onAnnulla: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nome by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 10.dp,
        modifier = modifier.widthIn(min = 260.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Nuovo segnalibro", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (nome.isEmpty()) Text(segnaposto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    value = nome,
                    onValueChange = { nome = it.replace("\n", "").take(80) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.accentoTesto),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSalva(nome) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAnnulla) { Text("Annulla") }
                TextButton(onClick = { onSalva(nome) }) { Text("Salva") }
            }
        }
    }
}

/** Le due voci disattivate che spiegano il menu dei segnalibri vuoto (uguali in tutta l'app). */
@Composable
internal fun SegnalibriVuoti(testo: String? = null, suggerimento: String? = null) {
    DropdownMenuItem(
        text = { Text(testo ?: "Nessun segnalibro") },
        leadingIcon = { Icona(R.drawable.ic_bookmark, null) },
        enabled = false,
        onClick = {},
    )
    if (suggerimento != null) {
        DropdownMenuItem(text = { Text(suggerimento) }, enabled = false, onClick = {})
    }
}
