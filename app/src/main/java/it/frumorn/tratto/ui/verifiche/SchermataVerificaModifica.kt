@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package it.frumorn.tratto.ui.verifiche

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import it.frumorn.tratto.verifiche.BozzaVerifica
import it.frumorn.tratto.verifiche.RuoloDocumento
import it.frumorn.tratto.verifiche.Verifica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Valori del modulo usati per capire se qualcosa è cambiato rispetto all'inizio. */
private data class Valori(
    val titolo: String,
    val materia: String,
    val data: LocalDate?,
    val descrizione: String,
    val documenti: Map<RuoloDocumento, Allegato>,
    val altri: List<Allegato>,
    val durataMinuti: Int = 0,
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
    var durataMinuti by remember(id) { mutableStateOf(0) }
    var documenti by remember(id) { mutableStateOf<Map<RuoloDocumento, Allegato>>(emptyMap()) }
    var altri by remember(id) { mutableStateOf<List<Allegato>>(emptyList()) }
    var iniziale by remember(id) { mutableStateOf(Valori("", "", null, "", emptyMap(), emptyList())) }
    var bozzaRecuperata by remember(id) { mutableStateOf(false) }
    var concluso by remember(id) { mutableStateOf(false) }

    var erroreTitolo by remember(id) { mutableStateOf<String?>(null) }
    var erroreMateria by remember(id) { mutableStateOf<String?>(null) }
    var erroreData by remember(id) { mutableStateOf<String?>(null) }
    var erroreGenerale by remember(id) { mutableStateOf<String?>(null) }
    var salvataggio by remember(id) { mutableStateOf(false) }
    var importando by remember(id) { mutableStateOf(false) }
    var mostraDataPicker by remember(id) { mutableStateOf(false) }
    var chiediUscita by remember(id) { mutableStateOf(false) }
    var scegliPer by remember(id) { mutableStateOf<RuoloDocumento?>(null) }

    LaunchedEffect(id, originale) {
        if (inizializzato) return@LaunchedEffect
        val bozza = withContext(Dispatchers.IO) { runCatching { stato.verifiche.bozza() }.getOrNull() }
        if (id != null) {
            val v = originale ?: return@LaunchedEffect
            iniziale = Valori(v.titolo, v.materia, v.data, v.descrizione, v.documenti, v.altri, v.durataMinuti)
            if (bozza != null && bozza.perId == id) {
                titolo = bozza.titolo
                materia = bozza.materia
                data = bozza.data
                descrizione = bozza.descrizione
                durataMinuti = bozza.durataMinuti
                documenti = bozza.documenti
                altri = bozza.altri
                bozzaRecuperata = true
            } else {
                titolo = v.titolo
                materia = v.materia
                data = v.data
                descrizione = v.descrizione
                durataMinuti = v.durataMinuti
                documenti = v.documenti
                altri = v.altri
            }
            inizializzato = true
        } else {
            val oggi = LocalDate.now()
            iniziale = Valori("", "", oggi, "", emptyMap(), emptyList(), 0)
            if (bozza != null && bozza.perId == null) {
                titolo = bozza.titolo
                materia = bozza.materia
                data = bozza.data ?: oggi
                descrizione = bozza.descrizione
                durataMinuti = bozza.durataMinuti
                documenti = bozza.documenti
                altri = bozza.altri
                bozzaRecuperata = true
            } else {
                data = oggi
            }
            inizializzato = true
        }
    }

    // Una verifica da modificare che non esiste piu' (per esempio cancellata): si torna all'archivio.
    LaunchedEffect(id, tutte, inizializzato) {
        if (id != null && tutte.isNotEmpty() && originale == null) stato.schermata = Schermata.Verifiche
    }

    val valori = Valori(titolo.trim(), materia.trim(), data, descrizione.trim(), documenti, altri, durataMinuti)
    val sporca = inizializzato && valori != iniziale

    // Gli allegati della bozza non devono essere cancellati come orfani finche' la bozza e' aperta.
    DisposableEffect(documenti, altri) {
        stato.verifiche.riserva((documenti.values + altri).map { it.file })
        onDispose { stato.verifiche.riserva(emptyList()) }
    }

    suspend fun salvaBozzaOra() {
        withContext(Dispatchers.IO) {
            runCatching {
                stato.verifiche.salvaBozza(
                    BozzaVerifica(
                        perId = id,
                        titolo = valori.titolo,
                        materia = valori.materia,
                        data = valori.data,
                        descrizione = valori.descrizione,
                        documenti = valori.documenti,
                        altri = valori.altri,
                        durataMinuti = valori.durataMinuti,
                    ),
                )
            }
        }
    }

    // Salvataggio automatico della bozza: parte poco dopo l'ultima modifica.
    LaunchedEffect(id, inizializzato, sporca, titolo, materia, data, descrizione, durataMinuti, documenti, altri) {
        if (!inizializzato || !sporca || concluso) return@LaunchedEffect
        delay(700)
        salvaBozzaOra()
    }

    fun scartaBozza() {
        titolo = iniziale.titolo
        materia = iniziale.materia
        data = iniziale.data
        descrizione = iniziale.descrizione
        durataMinuti = iniziale.durataMinuti
        documenti = iniziale.documenti
        altri = iniziale.altri
        bozzaRecuperata = false
        erroreTitolo = null
        erroreMateria = null
        erroreData = null
        erroreGenerale = null
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { stato.verifiche.cancellaBozza() } }
        }
    }

    fun importaPerRuolo(ruolo: RuoloDocumento, uri: Uri) {
        scope.launch {
            importando = true
            val esito = withContext(Dispatchers.IO) { runCatching { AllegatiAndroid.importa(context, stato.verifiche, uri) } }
            esito.onSuccess { nuovo ->
                documenti = documenti + (ruolo to nuovo)
                stato.verifiche.riserva((documenti.values + altri).map { it.file })
            }.onFailure {
                Toast.makeText(
                    context,
                    "Non riesco ad aggiungere il file: ${it.message ?: "controlla lo spazio libero e riprova."}",
                    Toast.LENGTH_LONG,
                ).show()
            }
            importando = false
        }
    }

    fun importaAltri(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            importando = true
            var falliti = 0
            var doppi = 0
            var ultimoErrore: String? = null
            val esistenti = (documenti.values + altri).map { it.file }.toMutableSet()
            for (uri in uris) {
                val esito = withContext(Dispatchers.IO) {
                    runCatching { AllegatiAndroid.importa(context, stato.verifiche, uri) }
                }
                esito.onSuccess { nuovo ->
                    if (!esistenti.add(nuovo.file)) {
                        doppi++
                    } else {
                        altri = altri + nuovo
                    }
                }.onFailure {
                    falliti++
                    ultimoErrore = it.message
                }
            }
            stato.verifiche.riserva((documenti.values + altri).map { it.file })
            importando = false
            val messaggi = buildList {
                if (falliti > 0) add("$falliti ${if (falliti == 1) "file non importato" else "file non importati"}" + (ultimoErrore?.let { ": $it" } ?: ""))
                if (doppi > 0) add("$doppi ${if (doppi == 1) "file era già allegato" else "file erano già allegati"}")
            }
            if (messaggi.isNotEmpty()) Toast.makeText(context, messaggi.joinToString(" · "), Toast.LENGTH_LONG).show()
        }
    }

    val documentoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val ruolo = scegliPer
        scegliPer = null
        if (uri != null && ruolo != null) importaPerRuolo(ruolo, uri)
    }
    val immagineLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val ruolo = scegliPer
        scegliPer = null
        if (uri != null && ruolo != null) importaPerRuolo(ruolo, uri)
    }
    val documentiMulti = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> importaAltri(uris) }
    val immaginiMulti = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris -> importaAltri(uris) }

    fun esci(conservaBozza: Boolean) {
        concluso = true
        val destinazione = if (id != null) Schermata.VerificaDettaglio(id) else Schermata.Verifiche
        if (conservaBozza) {
            scope.launch {
                if (sporca) salvaBozzaOra()
                stato.verifiche.riserva(emptyList())
                stato.schermata = destinazione
            }
        } else {
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { stato.verifiche.cancellaBozza() } }
                stato.verifiche.riserva(emptyList())
                stato.schermata = destinazione
            }
        }
    }

    fun provaUscita() {
        if (sporca && !salvataggio) chiediUscita = true
        else if (!salvataggio) esci(false)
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
                            documenti = documenti,
                            altri = altri,
                            tentativi = originale?.tentativi ?: emptyList(),
                            creata = originale?.creata ?: 0L,
                            durataMinuti = durataMinuti,
                        ),
                    )
                }
            }
            salvataggio = false
            esito.onSuccess { salvata ->
                concluso = true
                withContext(Dispatchers.IO) { runCatching { stato.verifiche.cancellaBozza() } }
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

                if (bozzaRecuperata) {
                    Spacer(Modifier.height(16.dp))
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth().comparsaVerifica(ritardoMs = 20),
                    ) {
                        Row(
                            Modifier.padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icona(R.drawable.ic_history, null, dimensione = 20.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Bozza recuperata", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Abbiamo rimesso i dati che avevi scritto. Puoi continuare oppure scartarli.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            TextButton(onClick = { scartaBozza() }) { Text("Scarta bozza") }
                        }
                    }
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
                    modifier = Modifier.fillMaxWidth().comparsaVerifica(ritardoMs = 40),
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
                    modifier = Modifier.fillMaxWidth().comparsaVerifica(ritardoMs = 60),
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
                    modifier = Modifier.fillMaxWidth().comparsaVerifica(ritardoMs = 80),
                )
                Spacer(Modifier.height(16.dp))
                Text("Tempo massimo di un tentativo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Senza limite", 60 to "60 min", 90 to "90 min", 120 to "120 min").forEach { (minuti, nome) ->
                        FilterChip(
                            selected = durataMinuti == minuti,
                            onClick = { durataMinuti = minuti },
                            label = { Text(nome) },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = if (durataMinuti > 0) durataMinuti.toString() else "",
                    onValueChange = { v -> durataMinuti = v.filter { it.isDigit() }.take(4).toIntOrNull()?.coerceAtMost(600) ?: 0 },
                    label = { Text("Minuti (0 = senza limite)") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth().comparsaVerifica(ritardoMs = 90),
                )

                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("I tre documenti", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Ognuno ha il suo posto. Puoi aggiungerlo o sostituirlo quando vuoi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (importando) CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RuoloDocumento.entries.forEachIndexed { indice, ruolo ->
                        val a = documenti[ruolo]
                        SchedaRuoloModifica(
                            ruolo = ruolo,
                            allegato = a,
                            file = a?.let { stato.verifiche.file(it) },
                            esiste = a != null && stato.verifiche.esiste(a),
                            importando = importando || salvataggio,
                            onScegli = { scegliPer = ruolo },
                            onRimuovi = { documenti = documenti - ruolo },
                            modifier = Modifier.comparsaVerifica(ritardoMs = 100 + indice * 40),
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (altri.isEmpty()) "Altri allegati (facoltativi)" else if (altri.size == 1) "1 altro allegato" else "${altri.size} altri allegati",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (importando) CircularProgressIndicator(Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { documentiMulti.launch(AllegatiAndroid.TIPI_DOCUMENTO) }, enabled = !importando && !salvataggio) {
                        Icona(R.drawable.ic_description, null, dimensione = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Aggiungi documenti")
                    }
                    FilledTonalButton(
                        onClick = {
                            immaginiMulti.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        enabled = !importando && !salvataggio,
                    ) {
                        Icona(R.drawable.ic_image, null, dimensione = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Aggiungi immagini")
                    }
                }
                if (altri.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        altri.forEach { a ->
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
                                        onClick = { altri = altri - a },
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

    scegliPer?.let { ruolo ->
        val attuale = documenti[ruolo]
        AlertDialog(
            onDismissRequest = { if (!importando) scegliPer = null },
            title = { Text(if (attuale == null) "Aggiungi ${nomeRuolo(ruolo).lowercase()}" else "Sostituisci ${nomeRuolo(ruolo).lowercase()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (attuale == null) "Scegli il file da usare come ${nomeRuolo(ruolo).lowercase()}."
                        else "Il documento attuale resta finché non scegli un file nuovo.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FilledTonalButton(
                        onClick = { documentoLauncher.launch(AllegatiAndroid.TIPI_DOCUMENTO) },
                        enabled = !importando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icona(R.drawable.ic_description, null, dimensione = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Documento o PDF")
                    }
                    OutlinedButton(
                        onClick = { immagineLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !importando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icona(R.drawable.ic_image, null, dimensione = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Immagine dalla galleria")
                    }
                    if (importando) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Importo il file…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { scegliPer = null }, enabled = !importando) { Text("Annulla") } },
        )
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
            title = { Text("Salvare la verifica?") },
            text = { Text("Puoi salvare ora oppure uscire: la bozza resta salvata e la ritrovi riaprendo il modulo.") },
            confirmButton = {
                Row {
                    TextButton(onClick = { chiediUscita = false; esci(true) }) { Text("Esci, bozza salvata") }
                    TextButton(onClick = { salva() }) { Text("Salva") }
                }
            },
            dismissButton = { TextButton(onClick = { chiediUscita = false }) { Text("Continua a modificare") } },
        )
    }
}

/** Un documento del modulo: ruolo, file attuale e azioni di aggiunta, sostituzione o rimozione. */
@Composable
private fun SchedaRuoloModifica(
    ruolo: RuoloDocumento,
    allegato: Allegato?,
    file: java.io.File?,
    esiste: Boolean,
    importando: Boolean,
    onScegli: () -> Unit,
    onRimuovi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        Icona(iconaRuolo(ruolo), null, dimensione = 18.dp, tinta = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(nomeRuolo(ruolo), style = MaterialTheme.typography.titleMedium)
                    Text(
                        descrizioneRuolo(ruolo),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            if (allegato == null) {
                OutlinedButton(onClick = onScegli, enabled = !importando) {
                    Icona(R.drawable.ic_add, null, dimensione = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("Aggiungi")
                }
            } else {
                RigaAllegato(
                    allegato = allegato,
                    file = file ?: java.io.File(""),
                    esiste = esiste,
                    anteprima = true,
                    onClick = null,
                    azione = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = onScegli, enabled = !importando) { Text("Sostituisci") }
                            BottoneIcona(
                                R.drawable.ic_close,
                                "Rimuovi ${nomeRuolo(ruolo).lowercase()}",
                                dimensione = 40.dp,
                                onClick = onRimuovi,
                            )
                        }
                    },
                )
            }
        }
    }
}
