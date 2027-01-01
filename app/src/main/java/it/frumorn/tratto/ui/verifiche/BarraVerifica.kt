package it.frumorn.tratto.ui.verifiche

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.ContestoVerifica
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.editor.SessioneEditor
import it.frumorn.tratto.ui.theme.Eyebrow
import it.frumorn.tratto.ui.theme.accentoTesto
import it.frumorn.tratto.verifiche.StatoTentativo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Comandi dell'esercitazione sopra l'editor delle Note: cronometro del tentativo, Consegna
 * e uscita esplicita. Il foglio, gli strumenti e il salvataggio sono quelli normali delle Note.
 */
@Composable
fun BarraVerifica(
    stato: StatoApp,
    sessione: SessioneEditor,
    contesto: ContestoVerifica,
    modifier: Modifier = Modifier,
) {
    val tutte by stato.verifiche.verifiche.collectAsState()
    val verifica = tutte.firstOrNull { it.id == contesto.verificaId }
    val tentativo = verifica?.tentativi?.firstOrNull { it.id == contesto.tentativoId } ?: return
    val inCorso = tentativo.stato == StatoTentativo.IN_CORSO
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confermaConsegna by remember { mutableStateOf(false) }
    var chiudendo by remember { mutableStateOf(false) }

    LaunchedEffect(tentativo.id, inCorso) {
        if (!inCorso) return@LaunchedEffect
        while (true) {
            ora = System.currentTimeMillis()
            delay(1000)
        }
    }

    fun chiudi(esito: StatoTentativo) {
        if (chiudendo) return
        chiudendo = true
        scope.launch {
            val salvato = if (sessione.documento != null) {
                runCatching { sessione.salvaEAttendi() }.isSuccess
            } else true
            if (!salvato) {
                chiudendo = false
                Toast.makeText(context, "Non riesco a salvare il lavoro: controllo lo spazio libero e riprovo.", Toast.LENGTH_LONG).show()
                return@launch
            }
            val ok = stato.chiudiContestoVerifica(esito)
            if (!ok) chiudendo = false
        }
    }

    fun tornaAlDettaglio() {
        stato.verificaInCorso = null
        stato.confermaUscitaVerifica = false
        stato.schermata = Schermata.VerificaDettaglio(contesto.verificaId)
    }

    val trascorso = tentativo.tempoTrascorso(ora)
    val rimanente = if (inCorso) tentativo.tempoRimanente(ora) else null
    val scaduto = inCorso && rimanente != null && rimanente <= 0L

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 44.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (inCorso) "ESERCITAZIONE" else "TENTATIVO CONCLUSO · CONSULTAZIONE",
                        style = Eyebrow,
                        color = MaterialTheme.colorScheme.accentoTesto,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (inCorso) {
                            val tempo = if (rimanente != null) "Rimanente ${durataLeggibile(rimanente)}" else durataLeggibile(trascorso)
                            if (scaduto) "Tempo scaduto · ${durataLeggibile(trascorso)}" else tempo
                        } else {
                            "Tempo di svolgimento: ${durataLeggibile(tentativo.tempoTrascorso())}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (scaduto) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (inCorso) {
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = { stato.confermaUscitaVerifica = true },
                        enabled = !chiudendo,
                    ) { Text("Esci") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { confermaConsegna = true },
                        enabled = !chiudendo,
                    ) {
                        Icona(R.drawable.ic_check, null, dimensione = 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Consegna")
                    }
                } else {
                    Spacer(Modifier.width(10.dp))
                    Button(onClick = { tornaAlDettaglio() }) { Text("Torna alla verifica") }
                }
            }
        }
    }

    if (confermaConsegna) {
        AlertDialog(
            onDismissRequest = { confermaConsegna = false },
            title = { Text("Consegnare il tentativo?") },
            text = { Text("Il tentativo diventa «Completato». Il lavoro resta salvato e puoi consultarlo dalla verifica. La consegna non significa che il professore lo ha corretto.") },
            confirmButton = {
                TextButton(onClick = {
                    confermaConsegna = false
                    chiudi(StatoTentativo.COMPLETATO)
                }) { Text("Consegna") }
            },
            dismissButton = { TextButton(onClick = { confermaConsegna = false }) { Text("Continua la verifica") } },
        )
    }

    if (stato.confermaUscitaVerifica && inCorso) {
        AlertDialog(
            onDismissRequest = { stato.confermaUscitaVerifica = false },
            title = { Text("Uscire dall'esercitazione?") },
            text = { Text("Se esci, il tentativo diventa «Non verificato». Il lavoro resta salvato e lo ritrovi nella verifica. Per concluderla senza interromperla, usa «Consegna».") },
            confirmButton = {
                TextButton(onClick = {
                    stato.confermaUscitaVerifica = false
                    chiudi(StatoTentativo.NON_VERIFICATO)
                }) { Text("Esci e interrompi", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { stato.confermaUscitaVerifica = false }) { Text("Continua la verifica") } },
        )
    }
}

/** Durata in formato mm:ss (o h:mm:ss oltre l'ora). */
fun durataLeggibile(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.ITALIAN, "%d:%02d:%02d", h, m, sec)
    else String.format(Locale.ITALIAN, "%02d:%02d", m, sec)
}
