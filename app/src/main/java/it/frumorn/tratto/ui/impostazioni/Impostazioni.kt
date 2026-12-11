@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package it.frumorn.tratto.ui.impostazioni

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.data.DoppioClic
import it.frumorn.tratto.data.Sfondo
import it.frumorn.tratto.lezione.Lezioni
import it.frumorn.tratto.scrittura.Trascrittore
import it.frumorn.tratto.ui.theme.DimensioniVirgola
import it.frumorn.tratto.ui.theme.SpaziaturaVirgola
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.theme.Eyebrow
import it.frumorn.tratto.ui.theme.Tema
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.accentoTesto

@Composable
fun Impostazioni(stato: StatoApp, incorporata: Boolean = false) {
    val p = stato.preferenze
    // Incorporata = sezione della libreria: l'intestazione con le linguette e il tasto indietro sono quelli della libreria.
    BackHandler(enabled = !incorporata) { stato.schermata = Schermata.Libreria }

    Column(
        (if (incorporata) Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = SpaziaturaVirgola.xl, vertical = SpaziaturaVirgola.sm)
        else Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = SpaziaturaVirgola.xl, vertical = SpaziaturaVirgola.lg)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = DimensioniVirgola.larghezzaImpostazioni).fillMaxWidth()) {
            if (!incorporata) Row(verticalAlignment = Alignment.CenterVertically) {
                BottoneIcona(R.drawable.ic_arrow_back, "Torna alla libreria", onClick = { stato.schermata = Schermata.Libreria })
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("IL TUO SPAZIO", style = Eyebrow, color = MaterialTheme.colorScheme.accentoTesto)
                    Text("Impostazioni", style = MaterialTheme.typography.headlineLarge)
                }
            }

            Surface(
                Modifier.fillMaxWidth().padding(top = SpaziaturaVirgola.xl, bottom = SpaziaturaVirgola.xl),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    Modifier.padding(horizontal = SpaziaturaVirgola.xl, vertical = SpaziaturaVirgola.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.lg),
                ) {
                    Box(
                        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer).padding(13.dp),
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

            Gruppo("Penna", R.drawable.ic_ink_pen_filled) {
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.sm), verticalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.xs)) {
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

            Gruppo("Nota rapida", R.drawable.ic_edit_note) { SezioneNotaRapida() }

            Gruppo("Pagine", R.drawable.ic_view_agenda_filled) {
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

            Gruppo("Aspetto", R.drawable.ic_dark_mode_filled) {
                Voce("Tema", "L'interfaccia segue il sistema oppure resta chiara o scura") {
                    Scelta(
                        listOf(Tema.SISTEMA to "Sistema", Tema.CHIARO to "Chiaro", Tema.SCURO to "Scuro"),
                        p.tema,
                    ) { p.impostaTema(it) }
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

            Gruppo("Backup", R.drawable.ic_backup_filled) { SezioneBackup(stato) }

            if (Lezioni.DISPONIBILE) {
                Gruppo("Lezioni", R.drawable.ic_auto_stories_filled) { SezioneLezioni(stato) }
            }

            Gruppo("Scorciatoie", R.drawable.ic_keyboard_filled) {
                Text(
                    "Per aprire una nota nuova da fuori Virgola:\n" +
                        "• aggiungi il riquadro «Nuova nota» alle impostazioni rapide;\n" +
                        "• tieni premuta l'icona di Virgola e trascina «Nuova nota» sulla Home;\n" +
                        "• per scrivere sopra qualsiasi app usa il riquadro «Nota rapida»;\n" +
                        "• in Lawnchair: Impostazioni Home › Gesti › Doppio tocco › App › Virgola (Nuova nota).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun Gruppo(nome: String, icona: Int, contenuto: @Composable () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(bottom = SpaziaturaVirgola.lg),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.padding(horizontal = SpaziaturaVirgola.xl, vertical = SpaziaturaVirgola.lg), verticalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.md)) {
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
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.sm)) {
        Text(titolo, style = MaterialTheme.typography.titleSmall)
        if (sottotitolo != null) Text(sottotitolo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        controllo()
    }
}

@Composable
private fun VoceInterruttore(titolo: String, sottotitolo: String, valore: Boolean, onCambio: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(
            value = valore,
            onValueChange = onCambio,
            role = Role.Switch,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.lg),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.xs)) {
            Text(titolo, style = MaterialTheme.typography.titleSmall)
            Text(sottotitolo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = valore, onCheckedChange = null, enabled = true)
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
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.sm),
            verticalArrangement = Arrangement.spacedBy(SpaziaturaVirgola.xs),
        ) {
            opzioni.forEach { (v, nome) ->
                FilterChip(
                    selected = v == corrente,
                    onClick = { onScelta(v) },
                    label = { Text(nome) },
                )
            }
        }
    }
}
