@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package it.frumorn.tratto.ui.impostazioni

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.lezione.ClienteLezioni
import it.frumorn.tratto.lezione.PreferenzeLezioni
import it.frumorn.tratto.lezione.VoceNeurale
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.StatoApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Preferenze delle lezioni: connessione al server e voce neurale, nello stesso linguaggio della UI. */
@Composable
fun SezioneLezioni(stato: StatoApp) {
    val contesto = LocalContext.current
    val prefs = remember { PreferenzeLezioni.di(contesto) }
    val scope = rememberCoroutineScope()
    var esito by remember { mutableStateOf<String?>(null) }
    var inProva by remember { mutableStateOf(false) }
    var progresso by remember { mutableStateOf<Float?>(null) }
    var vocePronta by remember { mutableStateOf(VoceNeurale.pronta(contesto)) }
    var erroreVoce by remember { mutableStateOf<String?>(null) }
    var inProvaVoce by remember { mutableStateOf(false) }
    var rapporto by remember { mutableStateOf(VoceNeurale.ultimoErrore?.let { "Ultimo errore durante una lezione: $it" }) }

    // Solo https: domande e immagini non devono mai viaggiare in chiaro.
    val indirizzoNonValido = prefs.indirizzo.isNotBlank() && !ClienteLezioni.indirizzoValido(prefs.indirizzo)

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icona(R.drawable.ic_auto_stories_filled, null, tinta = MaterialTheme.colorScheme.onPrimaryContainer, dimensione = 24.dp)
                Text(
                    "Le spiegazioni vengono generate dal server che imposti qui. Domande e immagini vengono inviate a quel server; la voce, quando scaricata, viene riprodotta sul tablet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        Text("Server delle lezioni", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = prefs.indirizzo,
            onValueChange = prefs::impostaIndirizzo,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Indirizzo del server") },
            placeholder = { Text("https://nas.esempio:8430") },
            singleLine = true,
            isError = indirizzoNonValido,
            supportingText = {
                Text(
                    if (indirizzoNonValido) {
                        "L'indirizzo deve usare https (es. https://nas.esempio:8430). Le domande e le immagini non vengono inviate in chiaro."
                    } else {
                        "Il server deve rispondere in https: le domande, le foto e le lezioni viaggiano su questa connessione."
                    },
                )
            },
            shape = MaterialTheme.shapes.large,
        )
        OutlinedButton(
            enabled = prefs.indirizzo.isNotBlank() && !inProva && !indirizzoNonValido,
            onClick = {
                inProva = true
                esito = null
                scope.launch {
                    esito = runCatching { ClienteLezioni.prova(prefs.indirizzo) }
                        .getOrElse { "Non raggiungibile: ${it.message ?: "controlla l'indirizzo"}" }
                    inProva = false
                }
            },
        ) {
            if (inProva) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.padding(end = 8.dp), strokeWidth = 2.dp)
            }
            Text(if (inProva) "Controllo in corso…" else "Prova la connessione")
        }
        esito?.let { risultato ->
            val ok = risultato.startsWith("Server raggiungibile")
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = if (ok) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
            ) {
                Text(
                    risultato,
                    Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }

        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
        Text("Voce italiana", style = MaterialTheme.typography.titleMedium)
        Surface(
            Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(shape = CircleShape, color = if (vocePronta) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                    Icona(
                        if (vocePronta) R.drawable.ic_volume_up_filled else R.drawable.ic_volume_off_filled,
                        null,
                        Modifier.padding(10.dp),
                        tinta = if (vocePronta) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        dimensione = 22.dp,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (vocePronta) "Voce Paola pronta" else "Voce neurale non installata", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (vocePronta) "Lettura italiana offline sul tablet."
                        else "Circa 64 MB. Internet serve solo per scaricarla; nel frattempo viene usata la voce di Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val p = progresso
        if (p != null) {
            LinearProgressIndicator(
                progress = { p.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text("Download della voce: ${(p * 100).toInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = {
                    progresso = 0f
                    erroreVoce = null
                    scope.launch {
                        try {
                            VoceNeurale.scarica(contesto) { progresso = it }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            erroreVoce = "Download non riuscito: ${e.message ?: "controlla la connessione"}"
                        } finally {
                            vocePronta = VoceNeurale.pronta(contesto)
                            progresso = null
                        }
                    }
                }) { Text(if (vocePronta) "Scarica di nuovo" else "Scarica la voce") }
                if (vocePronta) {
                    TextButton(onClick = {
                        scope.launch {
                            VoceNeurale.elimina(contesto)
                            vocePronta = false
                            rapporto = null
                        }
                    }) { Text("Elimina") }
                }
            }
        }
        erroreVoce?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }

        if (vocePronta && progresso == null) {
            OutlinedButton(
                enabled = !inProvaVoce,
                onClick = {
                    inProvaVoce = true
                    rapporto = null
                    scope.launch {
                        val voce = VoceNeurale(contesto)
                        rapporto = runCatching { voce.diagnostica() }.getOrElse { "Test della voce non riuscito: ${it.message}" }
                        voce.chiudi()
                        inProvaVoce = false
                    }
                },
            ) { Text(if (inProvaVoce) "Provo la voce…" else "Prova la voce") }
        }
        rapporto?.let { testo ->
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(testo, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text(
            "La voce usa sherpa-onnx (Apache-2.0), eSpeak NG (GPLv3) e il modello Piper italiano: si scaricano separatamente dall'app.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
