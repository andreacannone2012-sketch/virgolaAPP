@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package it.frumorn.tratto.ui.impostazioni

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.backup.BackupWorker
import it.frumorn.tratto.backup.DatiBackup
import it.frumorn.tratto.backup.DriveBackup
import it.frumorn.tratto.backup.ImpostazioniBackup
import it.frumorn.tratto.backup.ModoRipristino
import it.frumorn.tratto.backup.rememberAccessoDrive
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.libreria.quando
import kotlinx.coroutines.launch

/**
 * Backup su Google Drive, sotto il backup su file di [SezioneBackup]. Solo nella versione
 * completa: quella libera qui ha il backup automatico in una cartella. [lavoro] e' il messaggio
 * dell'operazione in corso, condiviso con il backup su file.
 */
@Composable
internal fun SezioneCloud(stato: StatoApp, lavoro: String?, impostaLavoro: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drive by remember { ImpostazioniBackup.stato(context) }.collectAsState()
    val noteLocali by stato.archivio.note.collectAsState()
    var datiBackup by remember { mutableStateOf<DatiBackup?>(null) }
    var fase by remember { mutableStateOf(FaseRipristino.SCELTA) }
    var ancoraRipristino by remember { mutableStateOf(Rect.Zero) }

    fun avviso(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()

    fun eseguiRipristino(modo: ModoRipristino) {
        datiBackup = null
        fase = FaseRipristino.SCELTA
        scope.launch {
            impostaLavoro(if (modo == ModoRipristino.SOSTITUISCI) "Sostituisco le note con il backup di Drive…" else "Scarico le note da Drive…")
            runCatching { DriveBackup(context).ripristinaDaDrive(stato.archivio, modo) }
                .onSuccess { r ->
                    avviso(
                        "Ripristino completato: ${r.aggiunte} note aggiunte, ${r.aggiornate} aggiornate" +
                            (if (r.copie > 0) ", ${r.copie} copie" else "") +
                            (if (r.saltate > 0) ", ${r.saltate} non leggibili" else ""),
                    )
                    stato.invalidaAnteprime()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { stato.verifiche.ricarica() }
                }
                .onFailure { avviso(it.message ?: "Ripristino non riuscito") }
            impostaLavoro(null)
        }
    }

    val collega = rememberAccessoDrive { r -> r.onSuccess { avviso("Google Drive collegato") }.onFailure { avviso(it.message ?: "Collegamento non riuscito") } }

    Text("Google Drive", style = MaterialTheme.typography.titleSmall)
    val descrizione = when {
        drive.account == null -> "Non collegato. Virgola vede solo i file che crea su Drive, nella cartella storica «Tratto» creata dalla vecchia app."
        drive.inCorso -> "Backup in corso…"
        drive.serveAccesso -> "Serve di nuovo l'accesso: tocca «Collega»."
        drive.errore != null -> "Ultimo tentativo non riuscito: ${drive.errore}"
        drive.ultimoBackup != null -> "Collegato a ${drive.account}. Ultimo backup: ${quando(drive.ultimoBackup!!)}"
        else -> "Collegato a ${drive.account}. Nessun backup ancora."
    }
    Text(descrizione, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
        if (drive.account == null || drive.serveAccesso) {
            Button(onClick = collega) {
                Icona(R.drawable.ic_cloud_upload, null, dimensione = 18.dp); Spacer(Modifier.width(8.dp)); Text("Collega Google Drive")
            }
        } else {
            Button(onClick = { BackupWorker.backupOra(context); avviso("Backup su Drive avviato") }, enabled = !drive.inCorso && lavoro == null) {
                Icona(R.drawable.ic_cloud_upload, null, dimensione = 18.dp); Spacer(Modifier.width(8.dp)); Text("Backup ora")
            }
            // Prima si guarda cosa c'e' su Drive, poi si chiede cosa fare e si conferma.
            OutlinedButton(onClick = {
                scope.launch {
                    impostaLavoro("Controllo il backup su Drive…")
                    runCatching { DriveBackup(context).ispezionaDrive() }
                        .onSuccess { d ->
                            datiBackup = d
                            fase = FaseRipristino.SCELTA
                        }
                        .onFailure { avviso(it.message ?: "Non riesco a leggere il backup su Drive") }
                    impostaLavoro(null)
                }
            }, enabled = !drive.inCorso && lavoro == null,
                modifier = Modifier.onGloballyPositioned { ancoraRipristino = it.boundsInRoot() },
            ) { Text("Ripristina da Drive") }
        }
    }
    if (drive.account != null) {
        Interruttore("Backup automatico ogni giorno", drive.automatico) { ImpostazioniBackup.impostaAutomatico(context, it) }
        Interruttore("Solo con il Wi-Fi", drive.soloWifi) { ImpostazioniBackup.impostaSoloWifi(context, it) }
        Interruttore("Solo con il tablet in carica", drive.soloInCarica) { ImpostazioniBackup.impostaSoloInCarica(context, it) }
        TextButton(onClick = {
            scope.launch {
                runCatching { DriveBackup(context).disconnetti() }
                    .onSuccess { avviso("Google Drive scollegato") }
                    .onFailure { avviso("Non riesco a scollegare: ${it.message ?: "riprova"}") }
            }
        }) {
            Text("Scollega Google Drive", color = MaterialTheme.colorScheme.error)
        }
    }
    DialoghiRipristino(
        info = datiBackup,
        ancora = ancoraRipristino,
        noteLocali = noteLocali.size,
        fase = fase,
        onFase = { fase = it },
        onChiudi = { datiBackup = null; fase = FaseRipristino.SCELTA },
        onUnisci = { eseguiRipristino(ModoRipristino.UNISCI) },
        onSostituisci = { eseguiRipristino(ModoRipristino.SOSTITUISCI) },
    )
}
