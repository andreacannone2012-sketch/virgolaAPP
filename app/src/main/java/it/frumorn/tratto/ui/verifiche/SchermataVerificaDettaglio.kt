package it.frumorn.tratto.ui.verifiche

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import it.frumorn.tratto.verifiche.RuoloDocumento
import it.frumorn.tratto.verifiche.StatoTentativo
import it.frumorn.tratto.verifiche.Tentativo
import it.frumorn.tratto.verifiche.TipoAllegato
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Dettaglio di una verifica: i tre documenti, i tentativi sulla versione bianca, modifica ed eliminazione. */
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
    var scegliPer by remember { mutableStateOf<RuoloDocumento?>(null) }
    var importando by remember { mutableStateOf(false) }
    var avviando by remember { mutableStateOf(false) }

    // Verifica cancellata o non trovata: si torna all'archivio.
    LaunchedEffect(id, verifica) {
        if (verifica == null && !eliminando) stato.schermata = Schermata.Verifiche
    }
    val v = verifica ?: return

    fun apri(allegato: Allegato) {
        if (!stato.verifiche.esiste(allegato)) {
            Toast.makeText(context, "Il file di questo allegato non è più disponibile.", Toast.LENGTH_LONG).show()
        } else if (allegato.tipo == TipoAllegato.PDF) {
            pdfAperto = allegato
        } else {
            immagineAperta = allegato
        }
    }

    fun importaPer(ruolo: RuoloDocumento, uri: android.net.Uri) {
        scope.launch {
            importando = true
            val esito = withContext(Dispatchers.IO) {
                runCatching {
                    val nuovo = AllegatiAndroid.importa(context, stato.verifiche, uri)
                    val attuale = stato.verifiche.perId(v.id) ?: error("Verifica non trovata")
                    stato.verifiche.salva(attuale.copy(documenti = attuale.documenti + (ruolo to nuovo)))
                }
            }
            importando = false
            esito.onFailure {
                Toast.makeText(
                    context,
                    "Non riesco ad aggiungere il file: ${it.message ?: "controlla lo spazio libero e riprova."}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    val documentiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val ruolo = scegliPer
        scegliPer = null
        if (uri != null && ruolo != null) importaPer(ruolo, uri)
    }
    val immaginiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val ruolo = scegliPer
        scegliPer = null
        if (uri != null && ruolo != null) importaPer(ruolo, uri)
    }

    fun avvia() {
        if (avviando) return
        avviando = true
        scope.launch {
            val errore = stato.avviaTentativoVerifica(v.id)
            avviando = false
            if (errore != null) Toast.makeText(context, errore, Toast.LENGTH_LONG).show()
        }
    }

    fun apriTentativo(t: Tentativo) {
        if (t.nota.isEmpty()) {
            Toast.makeText(context, "Questo tentativo è stato creato con una versione precedente di Virgola e non ha un documento da aprire.", Toast.LENGTH_LONG).show()
            return
        }
        stato.apriTentativo(v.id, t.id, t.nota)
    }

    IndietroPredittivo(
        attivo = true,
        onIndietro = { stato.schermata = Schermata.Verifiche },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 1120.dp).fillMaxSize().verticalScroll(rememberScrollState())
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
                    Spacer(Modifier.width(8.dp))
                    // Azione di modifica esplicita, con testo: si trova subito.
                    Surface(
                        onClick = { stato.schermata = Schermata.VerificaModifica(v.id) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.semantics { role = Role.Button },
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icona(R.drawable.ic_edit, null, dimensione = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Modifica", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Spacer(Modifier.width(4.dp))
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

                Spacer(Modifier.height(20.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val larga = maxWidth >= 760.dp
                    val descrizione: @Composable () -> Unit = {
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth().comparsaVerifica(ritardoMs = 20),
                        ) {
                            Column(Modifier.padding(18.dp)) {
                                Text("Descrizione", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    if (v.descrizione.isBlank()) "Nessuna descrizione aggiunta." else v.descrizione,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (v.descrizione.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                if (v.modificata > 0L) {
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "Ultima modifica: ${oraLeggibile(v.modificata)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    val documenti: @Composable () -> Unit = {
                        Column(Modifier.fillMaxWidth()) {
                            Text("I tre documenti", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Ognuno ha il suo posto: puoi aprirlo, aggiungerlo o sostituirlo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                RuoloDocumento.entries.forEachIndexed { indice, ruolo ->
                                    val a = v.documento(ruolo)
                                    val esiste = a != null && stato.verifiche.esiste(a)
                                    SchedaRuolo(
                                        ruolo = ruolo,
                                        allegato = a,
                                        file = a?.let { stato.verifiche.file(it) },
                                        esiste = esiste,
                                        importando = importando,
                                        onApri = { a?.let { apri(it) } },
                                        onScegli = { scegliPer = ruolo },
                                        modifier = Modifier.comparsaVerifica(ritardoMs = 60 + indice * 70),
                                    )
                                    if (ruolo == RuoloDocumento.BIANCA) {
                                        EsercitazioneBianca(
                                            verifica = v,
                                            avviando = avviando,
                                            onAvvia = { avvia() },
                                            onRiprendi = {
                                                val t = v.tentativoInCorso() ?: return@EsercitazioneBianca
                                                apriTentativo(t)
                                            },
                                            modifier = Modifier.comparsaVerifica(ritardoMs = 60 + indice * 70 + 30),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (larga) {
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            Column(Modifier.weight(0.9f)) { descrizione() }
                            Column(Modifier.weight(1.1f)) {
                                documenti()
                                Spacer(Modifier.height(24.dp))
                                SezioneTentativi(v, onApriTentativo = { apriTentativo(it) }, modifier = Modifier.comparsaVerifica(ritardoMs = 260))
                                if (v.altri.isNotEmpty()) {
                                    Spacer(Modifier.height(24.dp))
                                    SezioneAltri(v, esiste = { stato.verifiche.esiste(it) }, onApri = { apri(it) }, modifier = Modifier.comparsaVerifica(ritardoMs = 300))
                                }
                            }
                        }
                    } else {
                        Column {
                            descrizione()
                            Spacer(Modifier.height(24.dp))
                            documenti()
                            Spacer(Modifier.height(24.dp))
                            SezioneTentativi(v, onApriTentativo = { apriTentativo(it) }, modifier = Modifier.comparsaVerifica(ritardoMs = 260))
                            if (v.altri.isNotEmpty()) {
                                Spacer(Modifier.height(24.dp))
                                SezioneAltri(v, esiste = { stato.verifiche.esiste(it) }, onApri = { apri(it) }, modifier = Modifier.comparsaVerifica(ritardoMs = 300))
                            }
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

    // Scelta del file da usare per un documento: PDF o immagine, sempre dentro Virgola.
    scegliPer?.let { ruolo ->
        AlertDialog(
            onDismissRequest = { if (!importando) scegliPer = null },
            title = { Text(if (v.documento(ruolo) == null) "Aggiungi ${nomeRuolo(ruolo).lowercase()}" else "Sostituisci ${nomeRuolo(ruolo).lowercase()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (v.documento(ruolo) == null) "Scegli il file da usare come ${nomeRuolo(ruolo).lowercase()}."
                        else "Il documento attuale resta finché non scegli un file nuovo.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    FilledTonalButton(
                        onClick = { documentiLauncher.launch(AllegatiAndroid.TIPI_DOCUMENTO) },
                        enabled = !importando,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icona(R.drawable.ic_description, null, dimensione = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Documento o PDF")
                    }
                    OutlinedButton(
                        onClick = { immaginiLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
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

    if (confermaElimina) {
        AlertDialog(
            onDismissRequest = { confermaElimina = false },
            title = { Text("Eliminare la verifica?") },
            text = {
                val allegatiTesto = when (v.allegati.size) {
                    0 -> ""
                    1 -> " e il suo documento verranno eliminati"
                    else -> " e i suoi ${v.allegati.size} documenti verranno eliminati"
                }
                val tentativiTesto = if (v.tentativi.isEmpty()) "" else " Anche la cronologia dei tentativi viene cancellata."
                Text("«${v.titolo}»$allegatiTesto.$tentativiTesto L'operazione non si può annullare.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confermaElimina = false
                    eliminando = true
                    scope.launch {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                stato.verifiche.elimina(v.id)
                                stato.archivio.eliminaNoteVerifica(v.id)
                            }
                        }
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

/** Scheda di un documento della verifica: ruolo, stato e azioni. */
@Composable
private fun SchedaRuolo(
    ruolo: RuoloDocumento,
    allegato: Allegato?,
    file: File?,
    esiste: Boolean,
    importando: Boolean,
    onApri: () -> Unit,
    onScegli: () -> Unit,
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
            Spacer(Modifier.height(12.dp))
            if (allegato == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Nessun documento",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = onScegli, enabled = !importando) {
                        Icona(R.drawable.ic_add, null, dimensione = 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Aggiungi")
                    }
                }
            } else {
                RigaAllegato(
                    allegato = allegato,
                    file = file ?: File(""),
                    esiste = esiste,
                    anteprima = true,
                    onClick = if (esiste) onApri else null,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = onApri, enabled = esiste) {
                        Icona(R.drawable.ic_open_in_new, null, dimensione = 18.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Apri")
                    }
                    OutlinedButton(onClick = onScegli, enabled = !importando) {
                        Text("Sostituisci")
                    }
                }
            }
        }
    }
}

/** Stato dell'esercitazione sulla versione bianca e pulsante per avviarla o riprenderla. */
@Composable
private fun EsercitazioneBianca(
    verifica: it.frumorn.tratto.verifiche.Verifica,
    avviando: Boolean,
    onAvvia: () -> Unit,
    onRiprendi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inCorso = verifica.tentativoInCorso()
    val stato = verifica.statoEsercitazione()
    val haBianca = verifica.documento(RuoloDocumento.BIANCA) != null
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icona(R.drawable.ic_play_arrow, null, dimensione = 18.dp, tinta = MaterialTheme.colorScheme.accentoTesto)
                Spacer(Modifier.width(8.dp))
                Text("Esercitazione sulla versione bianca", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when (stato) {
                    null -> "Non ancora iniziata. Rifai la versione bianca senza guardare le risposte."
                    StatoTentativo.IN_CORSO -> "Tentativo in corso da ${oraLeggibile(inCorso?.iniziato ?: 0L)}."
                    StatoTentativo.COMPLETATO -> "Ultimo tentativo completato. Puoi rifarla quando vuoi."
                    StatoTentativo.NON_VERIFICATO -> "Ultimo tentativo non verificato: è uscito prima di concludere. Resta nella cronologia."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            if (inCorso != null) {
                Button(onClick = onRiprendi, modifier = Modifier.fillMaxWidth()) {
                    Icona(R.drawable.ic_play_arrow, null, dimensione = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Riprendi il tentativo in corso")
                }
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = onAvvia,
                enabled = haBianca && !avviando,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
            ) {
                if (avviando) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icona(R.drawable.ic_edit_note_bianca, null, dimensione = 18.dp)
                }
                Spacer(Modifier.width(8.dp))
                Text("RIFAI LA VERIFICA", maxLines = 2)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (haBianca) "Apre l'editor delle Note con la versione bianca. Ogni volta nasce un nuovo tentativo."
                else "Aggiungi prima la versione bianca per poterti esercitare.",
                style = MaterialTheme.typography.bodySmall,
                color = if (haBianca) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** Cronologia dei tentativi: data, ora e stato di ognuno. */
@Composable
private fun SezioneTentativi(
    v: it.frumorn.tratto.verifiche.Verifica,
    onApriTentativo: (Tentativo) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Text("Tentativi", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "Ogni tentativo resta qui, anche se interrotto o non verificato.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        if (v.tentativi.isEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Nessun tentativo. Avvia l'esercitazione sulla versione bianca per cominciare.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                v.tentativi.reversed().forEachIndexed { indice, t ->
                    RigaTentativo(
                        t,
                        onApri = if (t.nota.isNotEmpty()) ({ onApriTentativo(t) }) else null,
                        modifier = Modifier.comparsaVerifica(ritardoMs = 280 + indice * 30, distanza = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RigaTentativo(t: Tentativo, onApri: (() -> Unit)?, modifier: Modifier = Modifier) {
    Surface(
        onClick = onApri ?: {},
        enabled = onApri != null,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icona(
                        when (t.stato) {
                            StatoTentativo.IN_CORSO -> R.drawable.ic_play_arrow
                            StatoTentativo.COMPLETATO -> R.drawable.ic_check
                            StatoTentativo.NON_VERIFICATO -> R.drawable.ic_pause
                        },
                        null,
                        dimensione = 18.dp,
                        tinta = MaterialTheme.colorScheme.accentoTesto,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when (t.stato) {
                        StatoTentativo.IN_CORSO -> "In corso"
                        StatoTentativo.COMPLETATO -> "Completato"
                        StatoTentativo.NON_VERIFICATO -> "Non verificato"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    "Iniziato ${oraLeggibile(t.iniziato)}" +
                        (t.concluso?.let { " · Concluso ${oraLeggibile(it)}" } ?: "") +
                        " · Tempo ${durataLeggibile(t.tempoTrascorso())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onApri != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (t.stato == StatoTentativo.IN_CORSO) "Riprendi" else "Apri",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.accentoTesto,
                )
            }
        }
    }
}

/** Allegati generici delle verifiche create prima dei tre ruoli: restano visibili. */
@Composable
private fun SezioneAltri(
    v: it.frumorn.tratto.verifiche.Verifica,
    esiste: (Allegato) -> Boolean,
    onApri: (Allegato) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        Text("Altri allegati", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(
            "Allegati aggiunti con una versione precedente di Virgola.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            v.altri.forEach { a ->
                val c = esiste(a)
                RigaAllegato(
                    allegato = a,
                    file = java.io.File(""),
                    esiste = c,
                    anteprima = false,
                    onClick = if (c) ({ onApri(a) }) else null,
                )
            }
        }
    }
}

/** Una riga di allegato: icona o miniatura, nome, tipo e dimensione. Usata anche nel dettaglio e in modifica. */
@Composable
fun RigaAllegato(
    allegato: Allegato,
    file: File,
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
                    Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)),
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
