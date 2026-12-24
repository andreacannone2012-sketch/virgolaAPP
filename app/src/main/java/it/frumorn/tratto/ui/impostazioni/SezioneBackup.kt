@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package it.frumorn.tratto.ui.impostazioni

import it.frumorn.tratto.ui.theme.accentoTesto
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.backup.BackupLocale
import it.frumorn.tratto.backup.ModoRipristino
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Backup su file e backup automatico: su Google Drive nella versione completa, in una cartella
 * nella libera ([SezioneCloud], diversa nei due flavor).
 */
@Composable
fun SezioneBackup(stato: StatoApp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var daRipristinare by remember { mutableStateOf<android.net.Uri?>(null) }
    var lavoro by remember { mutableStateOf<String?>(null) }

    fun avviso(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()

    val esporta = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupLocale.MIME)) { uri ->
        if (uri != null) scope.launch {
            lavoro = "Salvo il backup…"
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt")
                        ?: error("Impossibile scrivere il file scelto")
                    out.use { BackupLocale.esporta(stato.archivio, it) }
                }
            }.onSuccess { avviso("Backup salvato con ${stato.archivio.note.value.size} note") }
                .onFailure { avviso("Backup non riuscito: ${it.message ?: "controlla lo spazio libero"}") }
            lavoro = null
        }
    }
    val apri = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> daRipristinare = uri }

    Text("Salva tutte le note in un unico file di backup di Virgola (.tratto), da tenere dove vuoi (anche su Drive o sul PC).",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    // FlowRow: con i caratteri ingranditi i due pulsanti vanno a capo invece di uscire dallo schermo.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        Button(onClick = { esporta.launch(BackupLocale.nomeFile()) }, enabled = lavoro == null) {
            Icona(R.drawable.ic_backup, null, dimensione = 18.dp); Spacer(Modifier.width(8.dp)); Text("Esporta backup")
        }
        OutlinedButton(onClick = { apri.launch(arrayOf("*/*")) }, enabled = lavoro == null) {
            Icona(R.drawable.ic_history, null, dimensione = 18.dp); Spacer(Modifier.width(8.dp)); Text("Ripristina da file")
        }
    }
    // Operazione in corso: la rotellina e il testo dicono subito che Virgola sta lavorando.
    // Compaiono e spariscono in dissolvenza, senza far saltare il contenuto sotto.
    var ultimoLavoro by remember { mutableStateOf(lavoro) }
    lavoro?.let { ultimoLavoro = it }
    AnimatedVisibility(
        visible = lavoro != null,
        enter = expandVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) + fadeOut(tween(140)),
    ) {
        ultimoLavoro?.let {
            Row(
                Modifier.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.accentoTesto)
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    SezioneCloud(stato, lavoro) { lavoro = it }

    daRipristinare?.let { uri ->
        AlertDialog(
            onDismissRequest = { daRipristinare = null },
            title = { Text("Ripristinare il backup?") },
            text = {
                Text("«Unisci» aggiunge le note del backup a quelle che hai: se una nota esiste in entrambi, tiene la versione piu' recente e conserva l'altra come copia.\n\n«Sostituisci» cancella le note attuali e mette quelle del backup.")
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    listOf(ModoRipristino.UNISCI to "Unisci", ModoRipristino.SOSTITUISCI to "Sostituisci").forEach { (modo, nome) ->
                        TextButton(onClick = {
                            daRipristinare = null
                            scope.launch {
                                lavoro = "Ripristino…"
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        val input = context.contentResolver.openInputStream(uri)
                                            ?: error("Impossibile leggere il file scelto")
                                        input.use { BackupLocale.ripristina(stato.archivio, it, modo) }
                                    }
                                }.onSuccess { r ->
                                    avviso(
                                        "Ripristino completato: ${r.aggiunte} note aggiunte, ${r.aggiornate} aggiornate" +
                                            (if (r.copie > 0) ", ${r.copie} copie" else "") +
                                            (if (r.saltate > 0) ", ${r.saltate} non leggibili" else ""),
                                    )
                                    stato.invalidaAnteprime()
                                }.onFailure { avviso(it.message ?: "Ripristino non riuscito") }
                                lavoro = null
                            }
                        }) { Text(nome, color = if (modo == ModoRipristino.SOSTITUISCI) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.accentoTesto) }
                    }
                }
            },
            dismissButton = { TextButton({ daRipristinare = null }) { Text("Annulla") } },
        )
    }
}

/** Anche per [SezioneCloud] dei due flavor. Tutta la riga e' l'interruttore (area comoda e una sola voce TalkBack). */
@Composable
internal fun Interruttore(testo: String, valore: Boolean, onCambio: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).toggleable(value = valore, role = Role.Switch, onValueChange = onCambio),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(testo, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = valore, onCheckedChange = null)
    }
}
