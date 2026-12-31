@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package it.frumorn.tratto.ui.verifiche

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.IndietroPredittivo
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.theme.Eyebrow
import it.frumorn.tratto.ui.theme.accentoTesto
import it.frumorn.tratto.verifiche.AllegatiAndroid
import it.frumorn.tratto.verifiche.Allegato
import it.frumorn.tratto.verifiche.Verifica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private data class Bozza(
    val titolo: String,
    val materia: String,
    val data: LocalDate?,
    val descrizione: String,
    val allegati: List<Allegato>,
)

@Composable
fun SchermataVerificaModifica(stato: StatoApp, id: String?) {
    val tutte by stato.verifiche.verifiche.collectAsState()
    val originale = remember(tutte, id) { id?.let { vid -> tutte.firstOrNull { it.id == vid } } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var inizializzato by remember(id) { mutableStateOf(false) }
    var titolo by remember(id) { mutableStateOf("") }
    var materia by remember(id) { mutableStateOf("") }
    var data by remember(id) { mutableStateOf<LocalDate?>(null) }
    var descrizione by remember(id) { mutableStateOf("") }
    var allegati by remember(id) { mutableStateOf<List<Allegato>>(emptyList()) }
    var iniziale by remember(id) { mutableStateOf(Bozza("", "", null, "", emptyList())) }

    var erroreTitolo by remember(id) { mutableStateOf<String?>(null) }
    var erroreMateria by remember(id) { mutableStateOf<String?>(null) }
    var erroreData by remember(id) { mutableStateOf<String?>(null) }
    var erroreGenerale by remember(id) { mutableStateOf<String?>(null) }
    var salvataggio by remember(id) { mutableStateOf(false) }
    var importando by remember(id) { mutableStateOf(false) }
    var mostraDataPicker by remember(id) { mutableStateOf(false) }
    var chiediUscita by remember(id) { mutableStateOf(false) }

    LaunchedEffect(id, originale) {
        if (inizializzato) return@LaunchedEffect
        if (id != null) {
            val v = originale ?: return@LaunchedEffect
            titolo = v.titolo
            materia = v.materia
            data = v.data
            descrizione = v.descrizione
            allegati = v.allegati
            iniziale = Bozza(v.titolo, v.materia, v.data, v.descrizione, v.allegati)
            inizializzato = true
        } else {
            val oggi = LocalDate.now()
            data = oggi
            iniziale = Bozza("", "", oggi, "", emptyList())
            inizializzato = true
        }
    }

    // Una verifica da modificare che non esiste piu' (per esempio cancellata): si torna all'archivio.
    LaunchedEffect(id, tutte, inizializzato) {
        if (id != null && tutte.isNotEmpty() && originale == null) stato.schermata = Schermata.Verifiche
    }

    val bozza = Bozza(titolo.trim(), materia.trim(), data, descrizione.trim(), allegati)
    val sporca = inizializzato && bozza != iniziale

    // Gli allegati della bozza non devono essere cancellati come orfani finche' la bozza e' aperta.
    DisposableEffect(allegati) {
        stato.verifiche.riserva(allegati.map { it.file })
        onDispose { stato.verifiche.riserva(emptyList()) }
    }

    fun importa(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            importando = true
            var falliti = 0
            var doppi = 0
            var ultimoErrore: String? = null
            val esistenti = allegati.map { it.file }.toMutableSet()
            for (uri in uris) {
                val esito = withContext(Dispatchers.IO) {
                    runCatching { AllegatiAndroid.importa(context, stato.verifiche, uri) }
                }
                esito.onSuccess { nuovo ->
                    if (!esistenti.add(nuovo.file)) {
                        doppi++
                    } else {
                        allegati = allegati + nuovo
                    }
                }.onFailure {
                    falliti++
                    ultimoErrore = it.message
                }
            }
            importando = false
            val messaggi = buildList {
                if (falliti > 0) add("$falliti ${if (falliti == 1) "file non importato" else "file non importati"}" + (ultimoErrore?.let { ": $it" } ?: ""))
                if (doppi > 0) add("$doppi ${if (doppi == 1) "file era già allegato" else "file erano già allegati"}")
            }
            if (messaggi.isNotEmpty()) Toast.makeText(context, messaggi.joinToString(" · "), Toast.LENGTH_LONG).show()
        }
    }

    val documenti = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> importa(uris) }
    val immagini = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> importa(uris) }

    fun esci(senzaSalvare: Boolean) {
        if (!senzaSalvare) {
            stato.schermata = if (id != null) Schermata.VerificaDettaglio(id) else Schermata.Verifiche
            return
        }
        // Chiude la bozza: gli allegati importati ma non salvati diventano orfani e si tolgono.
        stato.verifiche.riserva(emptyList())
        stato.scope.launch(Dispatchers.IO) { runCatching { stato.verifiche.pulisciOrfani() } }
        stato.schermata = if (id != null) Schermata.VerificaDettaglio(id) else Schermata.Verifiche
    }

    fun provaUscita() {
        if (sporca) chiediUscita = true else esci(false)
    }

    fun salva() {
        val okTitolo = titolo.trim().isNotEmpty()
        val okMateria = materia.trim().isNotEmpty()
        val okData = data != null
        erroreTitolo = if (okTitolo) null else "Scrivi un titolo per la verifica."
        erroreMateria = if (okMateria) null else "Indica la materia."
        erroreData = if (okData) null else "Scegli una data valida."
        erroreGenerale = null
        if (!okTitolo || !okMateria || !okData) return
        val d = data ?: return
        chiediUscita = false
        salvataggio = true
        scope.launch {
            val esito = runCatching {
                withContext(Dispatchers.IO) {
                    stato.verifiche.salva(
                        Verifica(
                            id = originale?.id ?: "",
                            titolo = titolo,
                            materia = materia,
                            data = d,
                            descrizione = descrizione,
                            allegati = allegati,
                            creata = originale?.creata ?: 0L,
                        ),
                    )
                }
            }
            salvataggio = false
            esito.onSuccess { salvata ->
                stato.schermata = Schermata.VerificaDettaglio(salvata.id)
            }.onFailure {
                erroreGenerale = "Non riesco a salvare: ${it.message ?: "controlla lo spazio libero e riprova."}"
            }
        }
    }

    IndietroPredittivo(
        attivo = true,
        onIndietro = { provaUscita() },
        modifier = Modifier.fillMaxSize(),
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
                    BottoneIcona(R.drawable.ic_arrow_back, "Indietro", onClick = { provaUscita() })
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (id == null) "NUOVA VERIFICA" else "MODIFICA", style = Eyebrow, color = MaterialTheme.colorScheme.accentoTesto)
                        Text(
                            if (id == null) "Nuova verifica" else "Modifica verifica",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                    }
                    Button(onClick = { salva() }, enabled = inizializzato && !salvataggio && !importando) {
                        Text(if (salvataggio) "Salvo…" else "Salva")
                    }
                }

                if (!inizializzato) {
                    Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    return@Column
                }

                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = titolo,
                    onValueChange = { titolo = it; erroreTitolo = null },
                    label = { Text("Titolo *") },
                    isError = erroreTitolo != null,
                    supportingText = erroreTitolo?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = materia,
                    onValueChange = { materia = it; erroreMateria = null },
                    label = { Text("Materia *") },
                    isError = erroreMateria != null,
                    supportingText = erroreMateria?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text("Data *", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = { mostraDataPicker = true }) {
                    Icona(R.drawable.ic_timeline, null, dimensione = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(data?.let { dataLeggibile(it) } ?: "Scegli una data")
                }
                erroreData?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = descrizione,
                    onValueChange = { descrizione = it },
                    label = { Text("Descrizione o informazioni (facoltativo)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (allegati.isEmpty()) "Allegati (facoltativi)" else if (allegati.size == 1) "1 allegato" else "${allegati.size} allegati",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (importando) CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { documenti.launch(AllegatiAndroid.TIPI_DOCUMENTO) }, enabled = !importando && !salvataggio) {
                        Icona(R.drawable.ic_description, null, dimensione = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Aggiungi documenti")
                    }
                    FilledTonalButton(
                        onClick = {
                            immagini.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !importando && !salvataggio,
                    ) {
                        Icona(R.drawable.ic_image, null, dimensione = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Aggiungi immagini")
                    }
                }
                if (allegati.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        allegati.forEach { a ->
                            val file = stato.verifiche.file(a)
                            val esiste = stato.verifiche.esiste(a)
                            RigaAllegato(
                                allegato = a,
                                file = file,
                                esiste = esiste,
                                anteprima = true,
                                onClick = null,
                                azione = {
                                    BottoneIcona(
                                        R.drawable.ic_close,
                                        "Rimuovi ${a.nome}",
                                        dimensione = 40.dp,
                                        onClick = { allegati = allegati - a },
                                    )
                                },
                            )
                        }
                    }
                }
                erroreGenerale?.let {
                    Spacer(Modifier.height(16.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }

    if (mostraDataPicker) {
        val statoPicker = rememberDatePickerState(
            initialSelectedDateMillis = data?.let { dataInUtcMillis(it) },
        )
        DatePickerDialog(
            onDismissRequest = { mostraDataPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    statoPicker.selectedDateMillis?.let {
                        data = dataDaUtcMillis(it)
                        erroreData = null
                    }
                    mostraDataPicker = false
                }) { Text("Conferma") }
            },
            dismissButton = { TextButton(onClick = { mostraDataPicker = false }) { Text("Annulla") } },
        ) {
            DatePicker(state = statoPicker)
        }
    }

    if (chiediUscita) {
        AlertDialog(
            onDismissRequest = { chiediUscita = false },
            title = { Text("Salvare le modifiche?") },
            text = { Text("Hai modificato questa verifica. Se esci senza salvare, le modifiche vanno perse.") },
            confirmButton = {
                Row {
                    TextButton(onClick = { esci(true) }) { Text("Esci senza salvare", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { salva() }) { Text("Salva") }
                }
            },
            dismissButton = { TextButton(onClick = { chiediUscita = false }) { Text("Continua a modificare") } },
        )
    }
}
