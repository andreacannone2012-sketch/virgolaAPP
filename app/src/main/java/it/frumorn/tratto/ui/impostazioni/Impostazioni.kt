@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package it.frumorn.tratto.ui.impostazioni

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.BuildConfig
import it.frumorn.tratto.R
import it.frumorn.tratto.data.DoppioClic
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.lezione.Lezioni
import it.frumorn.tratto.scrittura.Trascrittore
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.IndietroPredittivo
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.theme.Eyebrow
import it.frumorn.tratto.ui.theme.TrattoMotion
import it.frumorn.tratto.ui.theme.Tema
import it.frumorn.tratto.ui.theme.TitoloPrincipale
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.accentoTesto
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Impostazioni(stato: StatoApp, incorporata: Boolean = false) {
    val p = stato.preferenze
    // Incorporata = sezione della libreria: l'intestazione con le linguette e il tasto indietro sono quelli della libreria.
    val scroll = rememberScrollState()
    val ambito = rememberCoroutineScope()
    val richiesta = remember { mutableMapOf<String, BringIntoViewRequester>() }

    IndietroPredittivo(attivo = !incorporata, onIndietro = { stato.schermata = Schermata.Libreria }, modifier = Modifier.fillMaxSize()) {
    Column(
        (if (incorporata) Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 8.dp)
        else Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scroll)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 18.dp)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 820.dp).fillMaxWidth()) {
            if (!incorporata) Row(verticalAlignment = Alignment.CenterVertically) {
                BottoneIcona(R.drawable.ic_arrow_back, "Torna alla libreria", onClick = { stato.schermata = Schermata.Libreria })
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("IL TUO SPAZIO", style = Eyebrow, color = MaterialTheme.colorScheme.accentoTesto)
                    Text("Impostazioni", style = TitoloPrincipale)
                }
            }

            Surface(
                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 22.dp),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        // Il cerchio deve staccarsi dalla scheda gialla: prima aveva lo stesso colore del fondo.
                        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(13.dp),
                    ) {
                        Icona(R.drawable.ic_settings, null, tinta = MaterialTheme.colorScheme.onPrimaryContainer, dimensione = 26.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Virgola, come piace a te.", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(
                            "Regola la penna, prepara le pagine e scegli come usare i tuoi strumenti.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                        )
                    }
                }
            }

            // Indice delle sezioni: un tocco porta al gruppo, senza scorrere alla cieca.
            FlowRow(
                Modifier.fillMaxWidth().padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val sezioni = buildList {
                    add("Penna"); add("Nota rapida"); add("Pagine"); add("Aspetto"); add("Backup")
                    if (Lezioni.DISPONIBILE) add("Lezioni")
                    add("Scorciatoie"); add("Informazioni su Virgola")
                }
                sezioni.forEach { nome ->
                    FilterChip(
                        selected = false,
                        onClick = { richiesta[nome]?.let { r -> ambito.launch { r.bringIntoView() } } },
                        label = { Text(nome) },
                    )
                }
            }

            Gruppo("Penna", R.drawable.ic_ink_pen_filled, richiesta) {
                Voce("Sensibilità alla pressione", "Quanto cambia lo spessore premendo di più o di meno") {
                    Scelta(listOf(0.6f to "Leggera", 1f to "Media", 1.5f to "Forte"), p.sensibilita) { stato.impostaSensibilita(it) }
                }
                Voce("Doppio clic sul tasto della penna", "Con la penna vicina allo schermo, dentro Virgola") {
                    Scelta(listOf(DoppioClic.NUOVA_NOTA to "Nuova nota", DoppioClic.GOMMA to "Gomma", DoppioClic.NIENTE to "Niente"), p.doppioClic) { p.impostaDoppioClic(it) }
                }
                if (Trascrittore.DISPONIBILE) {
                    Voce("Bella scrittura", "Lo stile usato per riscrivere a mano il testo trascritto") {
                        Scelta(
                            listOf(
                                it.frumorn.tratto.scrittura.Stile.CORSIVO to "Corsivo",
                                it.frumorn.tratto.scrittura.Stile.STAMPATELLO to "Stampatello",
                            ),
                            p.stileBellaScrittura,
                        ) { p.impostaStileBellaScrittura(it) }
                    }
                    VoceInterruttore(
                        "Calcoli automatici",
                        "Scrivi un'espressione e poi «=»: Virgola aggiunge il risultato. Il riconoscimento si scarica al primo utilizzo.",
                        p.calcoliAutomatici,
                    ) { p.impostaCalcoliAutomatici(it) }
                }
                Voce("Carattere delle caselle di testo", "Per le nuove caselle e per il testo trascritto") {
                    var versioneFont by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
                    val contestoFont = LocalContext.current
                    val scegliFont = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(),
                    ) { uris ->
                        if (uris.isNotEmpty()) {
                            val nuovo = it.frumorn.tratto.editor.Caratteri.importa(contestoFont, uris)
                            if (nuovo != null) {
                                p.impostaCarattereTesto(nuovo)
                                versioneFont++
                            } else android.widget.Toast.makeText(
                                contestoFont,
                                "Non è un font valido (serve un file .ttf o .otf)",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                    val elenco = androidx.compose.runtime.remember(versioneFont) {
                        it.frumorn.tratto.data.Carattere.PREDEFINITI +
                            it.frumorn.tratto.editor.Caratteri.personali().map { f -> f.carattere }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            elenco.forEach { c ->
                                FilterChip(
                                    selected = c == p.carattereTesto,
                                    onClick = { p.impostaCarattereTesto(c) },
                                    label = { Text(c.nome, fontFamily = it.frumorn.tratto.ui.editor.famiglia(c)) },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { scegliFont.launch(arrayOf("*/*")) }) { Text("Aggiungi font") }
                            if (p.carattereTesto.personale) {
                                androidx.compose.material3.TextButton(onClick = {
                                    it.frumorn.tratto.editor.Caratteri.rimuovi(p.carattereTesto)
                                    p.impostaCarattereTesto(it.frumorn.tratto.data.Carattere.MANROPE)
                                    versioneFont++
                                }) { Text("Rimuovi «${p.carattereTesto.nome}»") }
                            }
                        }
                    }
                }
                VoceInterruttore(
                    "Cancella scarabocchiando",
                    "Uno scarabocchio fitto sopra tratti o caselle di testo li toglie. Si può annullare.",
                    p.cancellaScarabocchio,
                ) { p.impostaCancellaScarabocchio(it) }
                VoceInterruttore(
                    "Raddrizza le forme",
                    "Tieni la penna ferma un attimo a fine tratto per ottenere linee, cerchi e rettangoli precisi.",
                    p.raddrizzaForme,
                ) { p.impostaRaddrizzaForme(it) }
                if (Trascrittore.DISPONIBILE) {
                    Voce("Doppio tocco sul testo", "Cosa succede quando tocchi due volte una riga scritta a mano") {
                        Scelta(
                            listOf(
                                it.frumorn.tratto.data.DoppioTocco.MANO to "Mano",
                                it.frumorn.tratto.data.DoppioTocco.PENNA to "Penna",
                                it.frumorn.tratto.data.DoppioTocco.NESSUNO to "Spento",
                            ),
                            p.doppioTocco,
                        ) { p.impostaDoppioTocco(it) }
                    }
                }
                VoceInterruttore(
                    "La gomma si disattiva da sola",
                    "Finito un gesto con la gomma scelta nella barra, si torna alla penna.",
                    p.gommaUnaVolta,
                ) { p.impostaGommaUnaVolta(it) }
                VoceInterruttore("Scrivi anche con il dito", "Se spento, il dito serve solo a scorrere e zoomare.", p.disegnaConDita) { p.impostaDita(it) }
                VoceInterruttore(
                    "Luminosità ferma mentre scrivi",
                    "Riduce le variazioni causate dall'ombra della mano sul sensore di luminosità.",
                    p.luceStabile,
                ) { p.impostaLuceStabile(it) }
            }

            Gruppo("Nota rapida", R.drawable.ic_edit_note, richiesta) { SezioneNotaRapida() }

            Gruppo("Pagine", R.drawable.ic_view_agenda_filled, richiesta) {
                Voce("Pagina delle note nuove", "Scegli il foglio da usare quando crei una nota") {
                    Scelta(
                        listOf(
                            Sfondo.BIANCO to "Bianca",
                            Sfondo.RIGHE to "Righe",
                            Sfondo.QUADRETTI to "Quadretti",
                            Sfondo.PUNTINI to "Puntini",
                            Sfondo.CORNELL to "Cornell",
                            Sfondo.AGENDA to "Agenda",
                            Sfondo.PLANNER to "Planner",
                        ),
                        p.sfondoPredefinito,
                    ) { p.impostaSfondo(it) }
                }
            }

            Gruppo("Aspetto", R.drawable.ic_dark_mode_filled, richiesta) {
                Voce("Tema", "L'interfaccia segue il sistema oppure resta chiara o scura") {
                    Scelta(
                        listOf(Tema.SISTEMA to "Sistema", Tema.CHIARO to "Chiaro", Tema.SCURO to "Scuro"),
                        p.tema,
                    ) { p.impostaTema(it) }
                }
            }

            Gruppo("Backup", R.drawable.ic_backup_filled, richiesta) { SezioneBackup(stato) }

            if (Lezioni.DISPONIBILE) {
                Gruppo("Lezioni", R.drawable.ic_auto_stories_filled, richiesta) { SezioneLezioni(stato) }
            }

            Gruppo("Scorciatoie", R.drawable.ic_keyboard_filled, richiesta) {
                var aperte by rememberSaveable { mutableStateOf(false) }
                Row(
                    Modifier.fillMaxWidth().clickable { aperte = !aperte }.padding(vertical = 6.dp)
                        .semantics { role = Role.Button; stateDescription = if (aperte) "Aperta" else "Chiusa" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Come aprire una nota nuova da fuori Virgola", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    val rotazione by androidx.compose.animation.core.animateFloatAsState(
                        if (aperte) 180f else 0f,
                        androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 380f), label = "frecciaAiuto",
                    )
                    Icona(
                        R.drawable.ic_keyboard_arrow_down, null,
                        modifier = Modifier.graphicsLayer { rotationZ = rotazione },
                    )
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = aperte,
                    enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) + androidx.compose.animation.fadeOut(),
                ) {
                    Text(
                        "• aggiungi il riquadro «Nuova nota» alle impostazioni rapide;\n" +
                            "• tieni premuta l'icona di Virgola e trascina «Nuova nota» sulla Home;\n" +
                            "• per scrivere sopra qualsiasi app usa il riquadro «Nota rapida»;\n" +
                            "• in Lawnchair: Impostazioni Home › Gesti › Doppio tocco › App › Virgola (Nuova nota).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Gruppo("Informazioni su Virgola", R.drawable.ic_settings_filled, richiesta) {
                Voce("Versione", "Numero della build installata") {
                    Text(BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleMedium)
                }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(VirgolaGiallo))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Giallo Virgola", style = MaterialTheme.typography.titleSmall)
                            Text("Il colore di Virgola è unico: #FFCA26", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Gruppo(nome: String, icona: Int, richiesta: MutableMap<String, BringIntoViewRequester>? = null, contenuto: @Composable () -> Unit) {
    val r = remember { BringIntoViewRequester().also { richiesta?.put(nome, it) } }
    Surface(
        Modifier.fillMaxWidth().bringIntoViewRequester(r).padding(bottom = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(Modifier.padding(10.dp)) {
                        Icona(icona, null, tinta = MaterialTheme.colorScheme.onPrimaryContainer, dimensione = 22.dp)
                    }
                }
                Text(nome, style = MaterialTheme.typography.titleLarge)
            }
            contenuto()
        }
    }
}

@Composable
private fun Voce(titolo: String, sottotitolo: String?, controllo: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(titolo, style = MaterialTheme.typography.titleSmall)
        if (sottotitolo != null) Text(sottotitolo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        controllo()
    }
}

@Composable
private fun VoceInterruttore(titolo: String, sottotitolo: String, valore: Boolean, onCambio: (Boolean) -> Unit) {
    // Tutta la riga e' l'interruttore: area comoda anche con il dito e una sola voce per TalkBack.
    Row(
        Modifier.fillMaxWidth().toggleable(value = valore, role = Role.Switch, onValueChange = onCambio),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(titolo, style = MaterialTheme.typography.titleSmall)
            Text(sottotitolo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = valore, onCheckedChange = null)
    }
}

@Composable
private fun <T> Scelta(opzioni: List<Pair<T, String>>, corrente: T, onScelta: (T) -> Unit) {
    if (opzioni.size <= 3) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            opzioni.forEachIndexed { i, (v, nome) ->
                SegmentedButton(
                    selected = v == corrente,
                    onClick = { onScelta(v) },
                    shape = SegmentedButtonDefaults.itemShape(i, opzioni.size),
                ) { Text(nome, maxLines = 1) }
            }
        }
    } else {
        // Con molte scelte (i modelli di pagina) una fila sola non ci sta, soprattutto con i caratteri ingranditi:
        // le stesse opzioni vanno a capo come pillole selezionabili.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            opzioni.forEach { (v, nome) ->
                FilterChip(selected = v == corrente, onClick = { onScelta(v) }, label = { Text(nome) })
            }
        }
    }
}
