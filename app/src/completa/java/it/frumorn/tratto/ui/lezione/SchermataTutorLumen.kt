package it.frumorn.tratto.ui.lezione

import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.lezione.PreferenzeLezioni
import it.frumorn.tratto.lezione.lumen.AzioneLumen
import it.frumorn.tratto.lezione.lumen.ClienteLumen
import it.frumorn.tratto.lezione.lumen.MessaggioLumen
import it.frumorn.tratto.lezione.lumen.PuntoAllineamento
import it.frumorn.tratto.lezione.lumen.SessioneLumen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

private data class CorsoLumenUi(val id: String, val titolo: String, val descrizione: String)
private data class SessioneLumenUi(val id: String, val titolo: String, val obiettivo: String)
private data class SchedaLumenUi(val stepId: Int, val titolo: String, val markdown: String, val gateStepId: Int? = null, val revealed: Boolean = true, val svg: String? = null, val imageUrl: String? = null)
private data class DomandaLumenUi(val stepId: Int, val testo: String, val opzioni: List<String>)

/**
 * Interfaccia nativa per Lumen Learn. Non incorpora il client web upstream:
 * lavagna, controlli, domande e player restano componenti Compose/Android.
 */
@Composable
fun SchermataTutorLumen(onEsci: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { PreferenzeLezioni.di(context) }
    val client = remember { ClienteLumen() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val scope = rememberCoroutineScope()

    var endpoint by remember { mutableStateOf(prefs.indirizzoLumen) }
    var corsi by remember { mutableStateOf<List<CorsoLumenUi>>(emptyList()) }
    var corsoSelezionato by remember { mutableStateOf<CorsoLumenUi?>(null) }
    var sessioni by remember { mutableStateOf<List<SessioneLumenUi>>(emptyList()) }
    var sessioneSelezionata by remember { mutableStateOf<SessioneLumenUi?>(null) }
    var sessioneLive by remember { mutableStateOf<SessioneLumen?>(null) }
    var stato by remember { mutableStateOf("Configura il server Lumen del NAS per iniziare.") }
    var errore by remember { mutableStateOf<String?>(null) }
    var caricamento by remember { mutableStateOf(false) }
    var titoloLezione by remember { mutableStateOf("Lezione") }
    var testoVoce by remember { mutableStateOf("") }
    var sottotitolo by remember { mutableStateOf("") }
    var velocita by remember { mutableStateOf(1f) }
    var domandaLibera by remember { mutableStateOf("") }
    var ultimoStepId by remember { mutableIntStateOf(-1) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var inRiproduzione by remember { mutableStateOf(false) }
    var posizione by remember { mutableIntStateOf(0) }
    var durata by remember { mutableIntStateOf(0) }
    var seekingAudio by remember { mutableStateOf(false) }
    var ackDaInviare by remember { mutableIntStateOf(-1) }
    var activeMarks by remember { mutableStateOf<List<PuntoAllineamento>>(emptyList()) }
    var domanda by remember { mutableStateOf<DomandaLumenUi?>(null) }
    var rispostaSelezionata by remember { mutableIntStateOf(-1) }
    val schede = remember { mutableStateListOf<SchedaLumenUi>() }
    val noteStato = remember { mutableStateListOf<String>() }

    fun rivelaSchede(stepId: Int) {
        schede.indices.forEach { index ->
            val scheda = schede[index]
            if (!scheda.revealed && scheda.gateStepId == stepId) {
                schede[index] = scheda.copy(revealed = true)
            }
        }
    }

    fun rilasciaPlayer() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        inRiproduzione = false
        posizione = 0
        durata = 0
    }

    fun caricaCorsi() {
        if (endpoint.isBlank()) return
        scope.launch {
            caricamento = true
            errore = null
            try {
                prefs.impostaIndirizzoLumen(endpoint)
                val json = client.elencoCorsi(endpoint)
                val array = json.optJSONArray("courses") ?: JSONArray()
                corsi = buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        add(CorsoLumenUi(
                            item.optString("course_id"),
                            item.optString("title", "Corso senza titolo"),
                            item.optString("overview"),
                        ))
                    }
                }
                stato = if (corsi.isEmpty()) "Nessun corso: importa un PDF o un file Markdown per crearne uno." else "Seleziona un corso e poi una lezione."
            } catch (e: Exception) {
                errore = e.message ?: "Server non raggiungibile"
                stato = "Connessione non riuscita."
            } finally { caricamento = false }
        }
    }

    val selettoreFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            caricamento = true
            errore = null
            try {
                prefs.impostaIndirizzoLumen(endpoint)
                val nome = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "materiale.pdf"
                val file = File(context.cacheDir, "lumen_${System.currentTimeMillis()}_${nome.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
                context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } }
                    ?: error("Impossibile leggere il file selezionato")
                stato = "Importo il materiale…"
                val ingest = client.importaFile(endpoint, file, nome.substringBeforeLast('.'))
                val docKey = ingest.optString("doc_key")
                check(docKey.isNotBlank()) { "Il server non ha restituito doc_key" }
                stato = "Analizzo il materiale e preparo il programma…"
                val planStart = client.pianifica(endpoint, docKey)
                val planJob = attendiJob(client, endpoint, planStart.optString("job_id"))
                check(planJob.optString("status") == "done") { planJob.optString("error", "Pianificazione non riuscita") }
                val plan = planJob.optJSONObject("plan") ?: error("Il server non ha restituito il piano")
                stato = "Creo le lezioni e preparo la voce…"
                val buildStart = client.costruisciCorso(endpoint, docKey, plan)
                val buildJob = attendiJob(client, endpoint, buildStart.optString("job_id"))
                check(buildJob.optString("status") == "done") { buildJob.optString("error", "Creazione del corso non riuscita") }
                stato = "Corso pronto."
                caricaCorsi()
            } catch (e: Exception) {
                errore = e.message ?: "Importazione non riuscita"
                stato = "Non sono riuscito a creare il corso."
            } finally { caricamento = false }
        }
    }

    LaunchedEffect(endpoint) {
        if (endpoint.isNotBlank()) {
            // Evita richieste a ogni carattere digitato: il caricamento parte dal pulsante.
        }
    }
    LaunchedEffect(player) {
        while (player != null) {
            val p = player
            if (p != null && inRiproduzione && !seekingAudio) {
                posizione = runCatching { p.currentPosition }.getOrDefault(posizione)
                val marks = activeMarks
                if (marks.isNotEmpty()) {
                    val mark = marks.lastOrNull { it.inizioMs <= posizione }
                    if (mark != null && testoVoce.isNotBlank()) {
                        val end = mark.indiceCarattere.coerceIn(0, testoVoce.length)
                        sottotitolo = testoVoce.take(end).ifBlank { testoVoce }
                    }
                }
            }
            delay(80)
        }
    }
    LaunchedEffect(ackDaInviare) {
        val step = ackDaInviare
        if (step >= 0) {
            withFrameNanos { }
            sessioneLive?.confermaAzione(step)
            ackDaInviare = -1
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            rilasciaPlayer()
            sessioneLive?.chiudi()
            sessioneLive = null
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Lezioni con Lumen", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Tutor interattivo · lavagna e voce sincronizzate", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = onEsci) { Text("Torna a Virgola") }
        }

        if (sessioneLive == null) {
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Indirizzo Lumen sul NAS") },
                placeholder = { Text("https://lumen.tuolan:8431 oppure 192.168.x.x:8431") },
                singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { caricaCorsi() }, enabled = endpoint.isNotBlank() && !caricamento) { Text("Collega e aggiorna") }
                OutlinedButton(onClick = { selettoreFile.launch(arrayOf("application/pdf", "text/markdown", "text/plain", "text/*")) }, enabled = endpoint.isNotBlank() && !caricamento) {
                    Text("Importa materiale")
                }
            }
            if (caricamento) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stato, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            errore?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            if (corsoSelezionato == null) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(corsi, key = { it.id }) { corso ->
                        Card(
                            onClick = {
                                corsoSelezionato = corso
                                sessioni = emptyList()
                                scope.launch {
                                    caricamento = true
                                    try {
                                        val detail = client.corso(endpoint, corso.id)
                                        val chapters = detail.optJSONArray("chapters") ?: JSONArray()
                                        sessioni = buildList {
                                            for (i in 0 until chapters.length()) {
                                                val chapter = chapters.optJSONObject(i) ?: continue
                                                val items = chapter.optJSONArray("sessions") ?: JSONArray()
                                                for (j in 0 until items.length()) {
                                                    val s = items.optJSONObject(j) ?: continue
                                                    add(SessioneLumenUi(s.optString("session_id"), s.optString("title"), s.optString("learning_goal")))
                                                }
                                            }
                                        }
                                    } catch (e: Exception) { errore = e.message }
                                    finally { caricamento = false }
                                }
                            },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(corso.titolo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (corso.descrizione.isNotBlank()) Text(corso.descrizione, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { corsoSelezionato = null; sessioni = emptyList(); sessioneSelezionata = null }) { Text("← Corsi") }
                    Text(corsoSelezionato?.titolo.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sessioni, key = { it.id }) { s ->
                        Card(
                            onClick = { sessioneSelezionata = s },
                            colors = CardDefaults.cardColors(
                                containerColor = if (sessioneSelezionata?.id == s.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                Text(s.titolo, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (s.obiettivo.isNotBlank()) Text(s.obiettivo, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        val c = corsoSelezionato
                        val s = sessioneSelezionata
                        if (c != null && s != null) {
                            schede.clear(); noteStato.clear(); domanda = null; testoVoce = ""; sottotitolo = ""
                            stato = "Connessione alla lezione…"
                            val live = SessioneLumen()
                            sessioneLive = live
                            live.avvia(
                                indirizzo = endpoint,
                                corsoId = c.id,
                                sessioneId = s.id,
                                learnerId = prefs.lumenLearnerId.ifBlank { null },
                                velocita = velocita,
                                ascoltatore = object : SessioneLumen.Ascoltatore {
                                    override fun messaggio(messaggio: MessaggioLumen) {
                                        main.post {
                                            when (messaggio) {
                                                is MessaggioLumen.Connessione -> {
                                                    prefs.impostaLumenLearnerId(messaggio.studenteId)
                                                    stato = if (messaggio.llmDisponibile) "Collegato · tutor pronto" else "Collegato · modello AI non configurato sul server"
                                                }
                                                is MessaggioLumen.SessionePronta -> { titoloLezione = messaggio.titolo; stato = messaggio.obiettivo }
                                                is MessaggioLumen.Stato -> { stato = messaggio.dettaglio.ifBlank { messaggio.stato } }
                                                is MessaggioLumen.Livello -> { noteStato.add("Percorso: ${messaggio.livello} · ${messaggio.motivo}") }
                                                is MessaggioLumen.Azione -> {
                                                    ultimoStepId = messaggio.valore.stepId
                                                    when (val a = messaggio.valore) {
                                                    is AzioneLumen.Narrazione -> { activeMarks = emptyList(); testoVoce = a.testo; sottotitolo = a.testo }
                                                    is AzioneLumen.SegmentoVoce -> {
                                                        activeMarks = a.allineamento.sortedBy { it.inizioMs }
                                                        if (a.url.isNullOrBlank() || a.saltato) {
                                                            rivelaSchede(a.stepId)
                                                            sottotitolo = testoVoce
                                                            scope.launch { delay(a.durataMs.coerceIn(250, 15000).toLong()); live.confermaAzione(a.stepId) }
                                                        } else {
                                                            rilasciaPlayer()
                                                            val media = MediaPlayer()
                                                            player = media
                                                            media.setOnPreparedListener {
                                                                durata = it.duration.takeIf { d -> d > 0 } ?: a.durataMs
                                                                rivelaSchede(a.stepId)
                                                                if (velocita != 1f) runCatching { it.setPlaybackParams(android.media.PlaybackParams().setSpeed(velocita)) }
                                                                inRiproduzione = true
                                                                it.start()
                                                            }
                                                            media.setOnCompletionListener {
                                                                inRiproduzione = false
                                                                live.confermaAzione(a.stepId)
                                                                runCatching { it.release() }
                                                                player = null
                                                            }
                                                            media.setOnErrorListener { mp, _, _ ->
                                                                inRiproduzione = false
                                                                errore = "Audio non riproducibile: controllo il collegamento al server."
                                                                rivelaSchede(a.stepId)
                                                                live.confermaAzione(a.stepId)
                                                                runCatching { mp.release() }
                                                                player = null
                                                                true
                                                            }
                                                            val url = ClienteLumen.urlAsset(endpoint, a.url)
                                                            runCatching { media.setDataSource(url); media.prepareAsync() }
                                                                 .onFailure {
                                                                    errore = it.message
                                                                    rivelaSchede(a.stepId)
                                                                    live.confermaAzione(a.stepId)
                                                                    rilasciaPlayer()
                                                                }
                                                        }
                                                    }
                                                    is AzioneLumen.Scheda -> {
                                                        schede.add(SchedaLumenUi(a.stepId, a.titolo, a.markdown, a.gate, a.gate == null))
                                                        if (a.richiedeConferma) ackDaInviare = a.stepId
                                                    }
                                                    is AzioneLumen.Grafico -> {
                                                        schede.add(SchedaLumenUi(a.stepId, a.titolo, "Diagramma\n${a.mermaid}", a.gate, a.gate == null))
                                                        if (a.richiedeConferma) ackDaInviare = a.stepId
                                                    }
                                                    is AzioneLumen.Domanda -> {
                                                        domanda = DomandaLumenUi(a.stepId, a.testo, a.opzioni.map { it.testo })
                                                        rispostaSelezionata = -1
                                                    }
                                                    is AzioneLumen.NuovaPagina -> { schede.add(SchedaLumenUi(a.stepId, a.titolo, "")); if (a.richiedeConferma) ackDaInviare = a.stepId }
                                                    is AzioneLumen.Illustrazione -> {
                                                        schede.add(SchedaLumenUi(a.stepId, a.didascalia.ifBlank { "Illustrazione" }, "", a.gate, a.gate == null, a.svg, a.urlImmagine?.let { ClienteLumen.urlAsset(endpoint, it) }))
                                                        if (a.richiedeConferma) ackDaInviare = a.stepId
                                                    }
                                                    is AzioneLumen.WidgetInPreparazione -> {
                                                        schede.add(SchedaLumenUi(a.stepId, "Attività interattiva in preparazione", a.anteprima))
                                                        if (a.richiedeConferma) ackDaInviare = a.stepId
                                                    }
                                                    is AzioneLumen.WidgetGenerato -> {
                                                        schede.add(SchedaLumenUi(a.stepId, a.titolo, "Contenuto interattivo ricevuto. Per sicurezza il codice HTML non viene eseguito nell'app."))
                                                        if (a.richiedeConferma) ackDaInviare = a.stepId
                                                    }
                                                    is AzioneLumen.Decorazione -> noteStato.add("Evidenziazione: ${a.frammento}")
                                                    is AzioneLumen.NuovaColonna -> if (a.richiedeConferma) ackDaInviare = a.stepId
                                                    is AzioneLumen.WidgetFallito -> { noteStato.add("Attività non disponibile: ${a.motivo}"); if (a.richiedeConferma) ackDaInviare = a.stepId }
                                                    is AzioneLumen.Riconoscimento -> { noteStato.add("${a.concetto}: ${a.descrizione}"); if (a.richiedeConferma) ackDaInviare = a.stepId }
                                                    is AzioneLumen.FinePasso -> if (a.richiedeConferma) ackDaInviare = a.stepId
                                                    is AzioneLumen.Sconosciuta -> { noteStato.add("Azione non ancora supportata: ${a.tipo}"); if (a.richiedeConferma) ackDaInviare = a.stepId }
                                                    }
                                                }
                                                is MessaggioLumen.Errore -> { errore = messaggio.messaggio; if (messaggio.fatale) stato = "La sessione si è fermata." }
                                                is MessaggioLumen.RispostaConclusa -> stato = "Lezione completata."
                                                is MessaggioLumen.TestoInterruzione -> sottotitolo += messaggio.delta
                                                is MessaggioLumen.AudioInterruzione -> {
                                                    sottotitolo = messaggio.testo
                                                    val url = messaggio.url
                                                    if (!url.isNullOrBlank()) {
                                                        rilasciaPlayer()
                                                        val media = MediaPlayer()
                                                        player = media
                                                        media.setOnPreparedListener { inRiproduzione = true; it.start() }
                                                        media.setOnCompletionListener { inRiproduzione = false; runCatching { it.release() }; player = null; live.riprendiDopoInterruzione() }
                                                        media.setOnErrorListener { mp, _, _ -> runCatching { mp.release() }; player = null; live.riprendiDopoInterruzione(); true }
                                                        runCatching { media.setDataSource(ClienteLumen.urlAsset(endpoint, url)); media.prepareAsync() }
                                                            .onFailure { live.riprendiDopoInterruzione(); rilasciaPlayer() }
                                                    } else live.riprendiDopoInterruzione()
                                                }
                                                is MessaggioLumen.InterruzioneConclusa -> live.riprendiDopoInterruzione()
                                                is MessaggioLumen.InterruzionePronta -> stato = "Puoi fare una domanda al tutor."
                                                is MessaggioLumen.Pong -> Unit
                                                is MessaggioLumen.NonSupportato -> noteStato.add("Evento non supportato: ${messaggio.tipo}")
                                            }
                                        }
                                    }
                                    override fun errore(erroreRicevuto: Throwable) { main.post { errore = erroreRicevuto.message; stato = "Connessione interrotta." } }
                                    override fun chiuso(codice: Int, motivo: String) { main.post { stato = "Connessione chiusa: $motivo" } }
                                },
                            )
                        }
                    },
                    enabled = sessioneSelezionata != null,
                ) { Text("Inizia questa lezione") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(titoloLezione, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stato, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = {
                    rilasciaPlayer()
                    sessioneLive?.chiudi()
                    sessioneLive = null
                    domanda = null
                }) { Text("Esci dalla lezione") }
            }
            if (inRiproduzione || durata > 0) {
                Slider(
                    value = if (durata > 0) (posizione.toFloat() / durata).coerceIn(0f, 1f) else 0f,
                    onValueChange = { frazione ->
                        seekingAudio = true
                        posizione = (frazione * durata).toInt().coerceIn(0, durata)
                    },
                    onValueChangeFinished = {
                        runCatching { player?.seekTo(posizione) }
                        seekingAudio = false
                    },
                    enabled = durata > 0 && player != null,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Voce · ${String.format(Locale.ITALY, "%d:%02d", posizione / 60000, (posizione / 1000) % 60)} / ${String.format(Locale.ITALY, "%d:%02d", durata / 60000, (durata / 1000) % 60)}", style = MaterialTheme.typography.labelSmall)
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val layoutTablet = maxWidth >= 840.dp
                if (layoutTablet) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LavagnaLumen(schede, Modifier.weight(1.7f).fillMaxHeight())
                        PannelloTutorLumen(
                            sottotitolo = sottotitolo.ifBlank { testoVoce },
                            domanda = domanda,
                            rispostaSelezionata = rispostaSelezionata,
                            onSelezionaRisposta = { rispostaSelezionata = it },
                            onConfermaRisposta = {
                                val qCorrente = domanda
                                if (qCorrente != null && rispostaSelezionata >= 0) {
                                    sessioneLive?.rispondi(qCorrente.stepId, indice = rispostaSelezionata)
                                    domanda = null
                                }
                            },
                            ultimaNota = noteStato.lastOrNull(),
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LavagnaLumen(schede, Modifier.weight(1f).fillMaxWidth())
                        PannelloTutorLumen(
                            sottotitolo = sottotitolo.ifBlank { testoVoce },
                            domanda = domanda,
                            rispostaSelezionata = rispostaSelezionata,
                            onSelezionaRisposta = { rispostaSelezionata = it },
                            onConfermaRisposta = {
                                val qCorrente = domanda
                                if (qCorrente != null && rispostaSelezionata >= 0) {
                                    sessioneLive?.rispondi(qCorrente.stepId, indice = rispostaSelezionata)
                                    domanda = null
                                }
                            },
                            ultimaNota = noteStato.lastOrNull(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    if (inRiproduzione) { runCatching { player?.pause() }; inRiproduzione = false; sessioneLive?.pausa() }
                    else { runCatching { player?.start() }; inRiproduzione = player != null; sessioneLive?.riprendi() }
                }) { Text(if (inRiproduzione) "Pausa" else "Riprendi") }
                OutlinedButton(onClick = {
                    velocita = when (velocita) { 0.8f -> 1f; 1f -> 1.2f; 1.2f -> 1.5f; else -> 0.8f }
                    runCatching { player?.setPlaybackParams(android.media.PlaybackParams().setSpeed(velocita)) }
                    sessioneLive?.impostaVelocita(velocita)
                }) { Text("${velocita}×") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = domandaLibera,
                    onValueChange = { domandaLibera = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Interrompi e chiedi qualcosa…") },
                    singleLine = true,
                )
                Button(
                    enabled = domandaLibera.isNotBlank() && ultimoStepId >= 0,
                    onClick = {
                        sessioneLive?.interrompi(ultimoStepId, posizione)
                        sessioneLive?.domandaInterruzione(domandaLibera.trim())
                        domandaLibera = ""
                        stato = "Il tutor sta rispondendo alla tua domanda…"
                    },
                ) { Text("Invia") }
            }
        }
    }
}


@Composable
private fun LavagnaLumen(schede: List<SchedaLumenUi>, modifier: Modifier = Modifier) {
    Surface(modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        LazyColumn(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (schede.isEmpty()) item {
                Text("La lavagna si sta preparando…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(schede, key = { it.stepId }) { scheda ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!scheda.revealed) {
                            Text("Il tutor mostrerà questo contenuto al momento giusto.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(scheda.titolo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            when {
                                !scheda.svg.isNullOrBlank() -> IllustrazioneSvgLumen(scheda.svg)
                                !scheda.imageUrl.isNullOrBlank() -> ImmagineRemotaLumen(scheda.imageUrl)
                                scheda.markdown.startsWith("Diagramma\n") -> DiagrammaMermaid(scheda.markdown.substringAfter("Diagramma\n"))
                                else -> Text(scheda.markdown, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PannelloTutorLumen(
    sottotitolo: String,
    domanda: DomandaLumenUi?,
    rispostaSelezionata: Int,
    onSelezionaRisposta: (Int) -> Unit,
    onConfermaRisposta: () -> Unit,
    ultimaNota: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Spiegazione del tutor", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(sottotitolo.ifBlank { "In attesa della spiegazione…" }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        domanda?.let { q ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(q.testo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    q.opzioni.forEachIndexed { index, opzione ->
                        OutlinedButton(onClick = { onSelezionaRisposta(index) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (rispostaSelezionata == index) "✓  $opzione" else opzione)
                        }
                    }
                    Button(onClick = onConfermaRisposta, enabled = rispostaSelezionata >= 0) { Text("Conferma risposta") }
                }
            }
        }
        ultimaNota?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private suspend fun attendiJob(client: ClienteLumen, endpoint: String, jobId: String): JSONObject {
    require(jobId.isNotBlank()) { "Il server non ha restituito job_id" }
    repeat(360) {
        val job = client.statoJob(endpoint, jobId)
        when (job.optString("status")) {
            "done", "error" -> return job
        }
        delay(1000)
    }
    error("Elaborazione troppo lunga: controlla lo stato del server e riprova.")
}
