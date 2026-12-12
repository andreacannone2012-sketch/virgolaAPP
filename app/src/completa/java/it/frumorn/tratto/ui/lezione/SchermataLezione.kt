package it.frumorn.tratto.ui.lezione

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.frumorn.tratto.R
import it.frumorn.tratto.lezione.Blocco
import it.frumorn.tratto.lezione.Lezione
import it.frumorn.tratto.lezione.MessaggioTutor
import it.frumorn.tratto.lezione.ModalitaTutor
import it.frumorn.tratto.lezione.NodoMappa
import it.frumorn.tratto.lezione.RuoloMessaggio
import it.frumorn.tratto.lezione.SessioneTutor
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp

/** Esperienza Lezioni riprogettata come tutor interattivo con lavagna e dialogo affiancati. */
@Composable
fun SchermataLezione(stato: StatoApp, incorporata: Boolean = false) {
    val contesto = androidx.compose.ui.platform.LocalContext.current
    val tutor = remember { SessioneTutor(contesto, stato) }
    DisposableEffect(tutor) { onDispose { tutor.chiudi() } }

    var workspace by rememberSaveable { mutableStateOf(false) }
    var modalita by remember { mutableStateOf(ModalitaTutor.ARGOMENTO) }
    var foto by remember { mutableStateOf<Uri?>(null) }
    val scegliFoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { foto = it }
    val salvaPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) tutor.esportaPdf(uri)
    }

    LaunchedEffect(Unit) { tutor.ricaricaElenco() }
    LaunchedEffect(stato.lezioneDaAprire) {
        stato.lezioneDaAprire?.let { id ->
            stato.lezioneDaAprire = null
            tutor.apriPerId(id)
            workspace = true
        }
    }
    LaunchedEffect(stato.richiestaLezione) {
        stato.richiestaLezione?.let { richiesta ->
            stato.richiestaLezione = null
            tutor.iniziaConImmagine(ModalitaTutor.COMPITI, "Aiutami a capire e risolvere questo esercizio.", richiesta.immagine)
            workspace = true
        }
    }

    BackHandler(enabled = workspace || !incorporata) {
        if (workspace) {
            tutor.interrompi()
            workspace = false
        } else {
            stato.schermata = Schermata.Libreria
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (workspace) {
            WorkspaceTutor(
                tutor = tutor,
                incorporata = incorporata,
                foto = foto,
                onRimuoviFoto = { foto = null },
                onHome = { tutor.interrompi(); workspace = false },
                onBack = { if (!incorporata) stato.schermata = Schermata.Libreria else workspace = false },
                onFoto = { scegliFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onPdf = { titolo -> salvaPdf.launch(titolo + ".pdf") },
            )
        } else {
            HomeTutor(
                tutor = tutor,
                modalita = modalita,
                onModalita = { modalita = it },
                foto = foto,
                onFoto = { scegliFoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRimuoviFoto = { foto = null },
                onInizia = { domanda ->
                    tutor.inizia(modalita, domanda, foto)
                    foto = null
                    workspace = true
                },
                onApri = { lezione -> tutor.apri(lezione); workspace = true },
                onElimina = tutor::elimina,
                onImpostazioni = { stato.schermata = Schermata.Impostazioni },
            )
        }
    }

    tutor.quiz?.let { QuizTutorDialog(tutor, it) }
}

@Composable
private fun HomeTutor(
    tutor: SessioneTutor,
    modalita: ModalitaTutor,
    onModalita: (ModalitaTutor) -> Unit,
    foto: Uri?,
    onFoto: () -> Unit,
    onRimuoviFoto: () -> Unit,
    onInizia: (String) -> Unit,
    onApri: (Lezione) -> Unit,
    onElimina: (Lezione) -> Unit,
    onImpostazioni: () -> Unit,
) {
    var domanda by rememberSaveable { mutableStateOf("") }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val largo = maxWidth >= 760.dp && maxHeight >= 500.dp
        Column(
            Modifier.fillMaxSize().padding(horizontal = if (largo) 32.dp else 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VIRGOLA · LEZIONI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Cosa vuoi capire oggi?", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        "Parla con il tutor, segui i passaggi sulla lavagna e chiedi un'altra spiegazione quando serve.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onImpostazioni) {
                    Icona(R.drawable.ic_settings, "Impostazioni", dimensione = 24.dp)
                }
            }

            Spacer(Modifier.height(20.dp))
            if (largo) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.weight(1.25f).fillMaxHeight()) {
                        SelettoreModalita(modalita, onModalita)
                        Spacer(Modifier.height(14.dp))
                        ComposerInizio(
                            domanda = domanda,
                            onDomanda = { domanda = it },
                            foto = foto,
                            onFoto = onFoto,
                            onRimuoviFoto = onRimuoviFoto,
                            onInizia = { onInizia(domanda); domanda = "" },
                        )
                    }
                    Column(Modifier.weight(0.9f).fillMaxHeight()) {
                        RecentiTutor(tutor.salvate, onApri, onElimina)
                    }
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                    SelettoreModalita(modalita, onModalita)
                    Spacer(Modifier.height(14.dp))
                    ComposerInizio(
                        domanda = domanda,
                        onDomanda = { domanda = it },
                        foto = foto,
                        onFoto = onFoto,
                        onRimuoviFoto = onRimuoviFoto,
                        onInizia = { onInizia(domanda); domanda = "" },
                    )
                    Spacer(Modifier.height(22.dp))
                    RecentiTutor(tutor.salvate, onApri, onElimina, compatta = true)
                }
            }
        }
    }
}

@Composable
private fun SelettoreModalita(selezionata: ModalitaTutor, onSeleziona: (ModalitaTutor) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("SCEGLI IL PERCORSO", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModalitaTutor.values().forEach { modo ->
                val attiva = modo == selezionata
                Surface(
                    Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).clickable { onSeleziona(modo) },
                    shape = RoundedCornerShape(22.dp),
                    color = if (attiva) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (attiva) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(modo.titolo, style = MaterialTheme.typography.titleMedium, color = if (attiva) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                        Text(modo.descrizione, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerInizio(
    domanda: String,
    onDomanda: (String) -> Unit,
    foto: Uri?,
    onFoto: () -> Unit,
    onRimuoviFoto: () -> Unit,
    onInizia: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Da dove partiamo?", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = domanda,
                onValueChange = onDomanda,
                modifier = Modifier.fillMaxWidth().height(150.dp),
                placeholder = { Text("Scrivi una domanda, un argomento o il punto in cui ti blocchi…") },
                textStyle = MaterialTheme.typography.bodyLarge,
                minLines = 4,
                maxLines = 5,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onFoto) {
                    Icona(R.drawable.ic_add_photo_alternate, null, dimensione = 20.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Aggiungi una foto")
                }
                if (foto != null) {
                    Text("Foto pronta", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = onRimuoviFoto) { Text("Rimuovi") }
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = onInizia, enabled = domanda.isNotBlank() || foto != null) {
                    Text("Inizia la lezione")
                    Spacer(Modifier.width(8.dp))
                    Icona(R.drawable.ic_send, null, dimensione = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun RigaLezione(
    lezione: Lezione,
    onApri: (Lezione) -> Unit,
    onElimina: (Lezione) -> Unit,
) {
    Surface(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { onApri(lezione) },
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(lezione.titolo, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(lezione.domanda, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${lezione.passi.size} passaggi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = { onElimina(lezione) }) { Icona(R.drawable.ic_delete, "Elimina", dimensione = 20.dp) }
        }
    }
}

@Composable
private fun RecentiTutor(
    lezioni: List<Lezione>,
    onApri: (Lezione) -> Unit,
    onElimina: (Lezione) -> Unit,
    compatta: Boolean = false,
) {
    Column(
        Modifier.then(if (compatta) Modifier.fillMaxWidth() else Modifier.fillMaxSize()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Le tue lezioni", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(lezioni.size.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (lezioni.isEmpty()) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Qui ritroverai le tue spiegazioni", style = MaterialTheme.typography.titleMedium)
                    Text("Ogni lezione resta salvata sul dispositivo e potrai riprenderla quando vuoi.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (compatta) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lezioni.take(5).forEach { RigaLezione(it, onApri, onElimina) }
                if (lezioni.size > 5) {
                    Text("Mostro le 5 lezioni più recenti.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(lezioni, key = { it.id }) { RigaLezione(it, onApri, onElimina) }
            }
        }
    }
}

@Composable
private fun WorkspaceTutor(
    tutor: SessioneTutor,
    incorporata: Boolean,
    foto: Uri?,
    onRimuoviFoto: () -> Unit,
    onHome: () -> Unit,
    onBack: () -> Unit,
    onFoto: () -> Unit,
    onPdf: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
        val largo = maxWidth >= 760.dp && maxHeight >= 500.dp
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onHome) { Icona(R.drawable.ic_arrow_back, "Lezioni", dimensione = 22.dp) }
                    Column(Modifier.weight(1f)) {
                        Text(tutor.lezione?.titolo ?: "Nuova lezione", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(tutor.modalita.titolo, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (tutor.inCaricamento) {
                        FilledTonalButton(onClick = tutor::interrompi) { Text("Interrompi") }
                    } else {
                        IconButton(onClick = tutor::alternaAudio) {
                            Icona(if (tutor.audioAttivo) R.drawable.ic_volume_up else R.drawable.ic_volume_off, "Audio", dimensione = 22.dp)
                        }
                        FilledTonalButton(onClick = tutor::avviaQuiz, enabled = tutor.lezione != null && !tutor.quizInCaricamento) {
                            Text(if (tutor.quizInCaricamento) "Preparo il quiz…" else "Quiz")
                        }
                        OutlinedButton(onClick = tutor::creaNota, enabled = tutor.lezione != null && !tutor.inSalvataggioNota) {
                            Text(if (tutor.inSalvataggioNota) "Creo gli appunti…" else "Crea appunti")
                        }
                        IconButton(onClick = {
                            val titolo = tutor.lezione?.titolo.orEmpty().replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifEmpty { "Lezione" }
                            onPdf(titolo)
                        }) { Icona(R.drawable.ic_picture_as_pdf, "Esporta PDF", dimensione = 22.dp) }
                    }
                }
            }

            if (largo) {
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LavagnaTutor(tutor, Modifier.weight(1.55f).fillMaxHeight())
                    ConversazioneTutor(tutor, Modifier.weight(1f).fillMaxHeight(), onFoto, foto, onRimuoviFoto)
                }
            } else {
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LavagnaTutor(tutor, Modifier.weight(1f).fillMaxWidth())
                    ConversazioneTutor(tutor, Modifier.weight(1f).fillMaxWidth(), onFoto, foto, onRimuoviFoto)
                }
            }

            tutor.notaCreata?.let {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Appunti creati nella libreria", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = tutor::apriNotaCreata) { Text("Apri nota") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LavagnaTutor(tutor: SessioneTutor, modifier: Modifier = Modifier) {
    val lista = rememberLazyListState()
    // MaterialTheme è @Composable: risolviamo il colore prima di entrare nel DrawScope.
    val colorePuntini = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f)
    LaunchedEffect(tutor.lezione?.id, tutor.passi.size) {
        if (tutor.passi.isNotEmpty()) lista.animateScrollToItem(tutor.passi.lastIndex)
    }
    Surface(
        modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("LAVAGNA", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Segui il ragionamento", style = MaterialTheme.typography.titleLarge)
                }
                Text("${tutor.passi.size} passaggi", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .drawBehind {
                        val passo = 24.dp.toPx()
                        val r = 1.15.dp.toPx()
                        var y = passo / 2f
                        while (y < size.height) {
                            var x = passo / 2f
                            while (x < size.width) {
                                drawCircle(colorePuntini, r, Offset(x, y))
                                x += passo
                            }
                            y += passo
                        }
                    },
            ) {
                if (tutor.passi.isEmpty() && tutor.inCaricamento) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Il tutor sta preparando la lavagna…", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (tutor.passi.isEmpty()) {
                    Text("I passaggi della spiegazione appariranno qui.", Modifier.align(Alignment.Center).padding(24.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(
                        state = lista,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(tutor.passi) { indice, passo ->
                            PassoLavagna(indice + 1, passo)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PassoLavagna(numero: Int, passo: it.frumorn.tratto.lezione.Passo) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (passo.dire.isNotBlank()) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(numero.toString(), Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(passo.dire, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            }
        }
        passo.blocchi.forEach { BloccoLavagna(it) }
    }
}

@Composable
private fun BloccoLavagna(b: Blocco) {
    when (b.tipo) {
        "title" -> Text(b.testo, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 4.dp))
        "def" -> Card(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(b.testo, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                Text(b.corpo.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                b.esempio?.takeIf { it.isNotBlank() }?.let {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
                        Text("Esempio  $it", Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        "ex" -> Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Esempio", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(b.corpo.orEmpty(), style = MaterialTheme.typography.bodyLarge)
            }
        }
        "list" -> Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (b.testo.isNotBlank()) Text(b.testo, style = MaterialTheme.typography.titleMedium)
                b.voci.forEach { voce ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        Text("•", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                        Text(voce, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        "map" -> Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(b.testo, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                b.nodi.forEach { NodoLavagna(it, 0) }
            }
        }
        "box" -> Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) {
            Text(b.testo, Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
        }
        "hl" -> Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
            Text(b.testo, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
        }
        else -> Text(
            b.testo + (b.nota?.let { "  —  $it" } ?: ""),
            Modifier.fillMaxWidth().padding(vertical = 3.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun NodoLavagna(nodo: NodoMappa, livello: Int) {
    Column(
        Modifier.padding(start = (livello * 18).dp).fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(Modifier.size(8.dp).padding(top = 8.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) { }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (nodo.legame.isNotBlank()) Text(nodo.legame, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(nodo.testo, style = MaterialTheme.typography.bodyLarge)
            }
        }
        nodo.figli.forEach { NodoLavagna(it, livello + 1) }
    }
}

@Composable
private fun ConversazioneTutor(
    tutor: SessioneTutor,
    modifier: Modifier = Modifier,
    onFoto: () -> Unit,
    foto: Uri?,
    onRimuoviFoto: () -> Unit,
) {
    Surface(
        modifier,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("CON IL TUTOR", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Chiedi, interrompi, riprova", style = MaterialTheme.typography.titleMedium)
                }
                if (tutor.inCaricamento) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(tutor.messaggi, key = { it.id }) { messaggio -> BollaTutor(messaggio) }
                if (tutor.inCaricamento) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Text("Sto preparando il prossimo passaggio…", Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (tutor.errore != null) {
                Text(tutor.errore!!, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            AnimatedVisibility(tutor.spunti.isNotEmpty() && !tutor.inCaricamento) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tutor.spunti.forEach { spunto ->
                        FilledTonalButton(onClick = { tutor.invia(spunto) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) { Text(spunto, maxLines = 1) }
                    }
                }
            }
            ComposerDialogo(tutor, onFoto, foto, onRimuoviFoto)
        }
    }
}

@Composable
private fun BollaTutor(messaggio: MessaggioTutor) {
    val utente = messaggio.ruolo == RuoloMessaggio.UTENTE
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (utente) Arrangement.End else Arrangement.Start) {
        Surface(
            Modifier.widthIn(max = 440.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (utente) 18.dp else 5.dp,
                bottomEnd = if (utente) 5.dp else 18.dp,
            ),
            color = if (utente) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            border = if (utente) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                messaggio.testo,
                Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (utente) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ComposerDialogo(tutor: SessioneTutor, onFoto: () -> Unit, foto: Uri?, onRimuoviFoto: () -> Unit) {
    var testo by rememberSaveable { mutableStateOf("") }
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { tutor.invia("Rispiega l'ultimo passaggio in un altro modo, con parole più semplici.") }, enabled = tutor.lezione != null && !tutor.inCaricamento) {
                    Text("Un altro modo")
                }
                OutlinedButton(onClick = { tutor.invia("Fammi un esempio concreto di quello che hai appena spiegato.") }, enabled = tutor.lezione != null && !tutor.inCaricamento) {
                    Text("Un esempio")
                }
            }
            if (foto != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Foto allegata", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    TextButton(onClick = onRimuoviFoto) { Text("Rimuovi") }
                }
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onFoto, enabled = !tutor.inCaricamento) {
                    Icona(R.drawable.ic_add_photo_alternate, "Allega una foto", dimensione = 22.dp)
                }
                OutlinedTextField(
                    value = testo,
                    onValueChange = { testo = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Chiedi al tutor…") },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if ((testo.isNotBlank() || foto != null) && !tutor.inCaricamento) {
                            tutor.invia(testo, foto)
                            testo = ""
                            onRimuoviFoto()
                        }
                    }),
                )
                IconButton(
                    onClick = {
                        if (testo.isNotBlank() || foto != null) {
                            tutor.invia(testo, foto)
                            testo = ""
                            onRimuoviFoto()
                        }
                    },
                    enabled = (testo.isNotBlank() || foto != null) && !tutor.inCaricamento,
                ) {
                    Icona(R.drawable.ic_send, "Invia", dimensione = 24.dp)
                }
            }
        }
    }
}

@Composable
private fun QuizTutorDialog(tutor: SessioneTutor, quiz: it.frumorn.tratto.lezione.StatoQuiz) {
    AlertDialog(
        onDismissRequest = tutor::chiudiQuiz,
        title = { Text(if (quiz.finito) "Risultato del ripasso" else "Mettiti alla prova") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (quiz.finito) {
                    Text("Hai risposto bene a ${quiz.punti} domande su ${quiz.domande.size}.", style = MaterialTheme.typography.titleMedium)
                } else {
                    val domanda = quiz.domande[quiz.indice]
                    Text("${quiz.indice + 1} / ${quiz.domande.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(domanda.domanda, style = MaterialTheme.typography.titleMedium)
                    domanda.opzioni.forEachIndexed { index, opzione ->
                        val corretta = quiz.scelta != null && index == domanda.giusta
                        val sbagliata = quiz.scelta == index && index != domanda.giusta
                        val colore = when {
                            corretta -> MaterialTheme.colorScheme.primaryContainer
                            sbagliata -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        Surface(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = quiz.scelta == null) { tutor.rispondiQuiz(index) },
                            color = colore,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) { Text(opzione, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium) }
                    }
                    if (quiz.scelta != null && domanda.perche.isNotBlank()) {
                        Text(domanda.perche, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            if (quiz.finito) TextButton(onClick = tutor::chiudiQuiz) { Text("Chiudi") }
            else TextButton(onClick = tutor::avantiQuiz, enabled = quiz.scelta != null) {
                Text(if (quiz.indice == quiz.domande.lastIndex) "Risultato" else "Avanti")
            }
        },
        dismissButton = {
            if (!quiz.finito) TextButton(onClick = tutor::chiudiQuiz) { Text("Esci") }
        },
    )
}
