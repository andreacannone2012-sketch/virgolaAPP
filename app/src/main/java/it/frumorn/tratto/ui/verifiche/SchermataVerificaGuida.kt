package it.frumorn.tratto.ui.verifiche

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.IndietroPredittivo
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.personaggi.Espressione
import it.frumorn.tratto.ui.personaggi.Punto
import it.frumorn.tratto.ui.theme.Eyebrow
import it.frumorn.tratto.ui.theme.accentoTesto

private class PassoGuida(
    val icona: Int,
    val titolo: String,
    val testo: String,
    val esempio: (@Composable () -> Unit)? = null,
)

private val PASSI = listOf(
    PassoGuida(
        R.drawable.ic_check, "A cosa serve Verifiche",
        "Raccoglie le verifiche scolastiche in un unico posto. Ogni verifica è un compito con tre documenti distinti: l'Originale svolto a scuola, la Correzione del professore e la Versione bianca da rifare.",
    ),
    PassoGuida(
        R.drawable.ic_add, "Creare una verifica",
        "Tocca «Nuova verifica» in basso a destra. Mentre compili, la bozza si salva da sola: se esci o chiudi l'app la ritrovi la volta dopo, con un avviso «Bozza recuperata».",
    ),
    PassoGuida(
        R.drawable.ic_title, "Materia, titolo e data",
        "Scrivi materia e titolo, poi scegli la data dal calendario. La descrizione è facoltativa.",
        esempio = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            "Matematica",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text(
                            "17 dicembre 2026",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
                Text("Insiemistica e prodotti notevoli", style = MaterialTheme.typography.titleMedium)
            }
        },
    ),
    PassoGuida(
        R.drawable.ic_description, "I tre documenti",
        "Nel dettaglio e in modifica ogni documento ha il suo posto: puoi aggiungerlo, sostituirlo e aprirlo dentro Virgola. La versione bianca è la copia senza risposte, quella su cui ti eserciti.",
        esempio = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                EtichettaRuolo("Originale", R.drawable.ic_description, true)
                EtichettaRuolo("Correzione", R.drawable.ic_edit, true)
                EtichettaRuolo("Bianca", R.drawable.ic_edit_note_bianca, true)
            }
        },
    ),
    PassoGuida(
        R.drawable.ic_play_arrow, "Avviare l'esercitazione",
        "Quando c'è la versione bianca, tocca «Avvia esercitazione»: si apre il documento e parte il tentativo, con il tempo trascorso. Puoi confrontarlo con Originale e Correzione.",
        esempio = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icona(R.drawable.ic_play_arrow, null, dimensione = 14.dp, tinta = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(5.dp))
                        Text("In corso", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Text("00:42", style = MaterialTheme.typography.labelLarge)
            }
        },
    ),
    PassoGuida(
        R.drawable.ic_pause, "Concludere o interrompere",
        "Premi «Concludi tentativo» quando hai finito: il tentativo risulta Completato. Se interrompi o esci dall'app, diventa Non verificato. In ogni caso non si cancella: resta nella cronologia.",
    ),
    PassoGuida(
        R.drawable.ic_history, "Cronologia dei tentativi",
        "Nel dettaglio trovi tutti i tentativi, con data, ora e stato: Completato, Non verificato o In corso. Puoi rifare la verifica tutte le volte che vuoi.",
        esempio = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RigaEsempioTentativo("Completato", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                RigaEsempioTentativo("Non verificato", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
            }
        },
    ),
    PassoGuida(
        R.drawable.ic_edit, "Modificare o eliminare",
        "Tocca «Modifica» per cambiare i campi e sostituire i documenti. I dati restano finché non li cambi. Per eliminare tocca il cestino e conferma.",
    ),
    PassoGuida(
        R.drawable.ic_lock, "Conservazione locale",
        "Verifiche, documenti e tentativi restano solo su questo dispositivo, nella cartella privata di Virgola. Senza backup non seguono il cambio di dispositivo.",
    ),
    PassoGuida(
        R.drawable.ic_backup, "Proteggere con il backup",
        "Il backup di Virgola include anche verifiche, documenti e cronologia dei tentativi. Attivalo o eseguilo da Impostazioni › Backup.",
    ),
)

@Composable
private fun EtichettaRuolo(testo: String, icona: Int, presente: Boolean) {
    val sfondo = if (presente) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val colore = if (presente) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = CircleShape, color = sfondo) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icona(icona, null, dimensione = 14.dp, tinta = colore)
            Spacer(Modifier.width(5.dp))
            Text(testo, style = MaterialTheme.typography.labelSmall, color = colore)
        }
    }
}

@Composable
private fun RigaEsempioTentativo(testo: String, sfondo: androidx.compose.ui.graphics.Color, colore: androidx.compose.ui.graphics.Color) {
    Surface(shape = RoundedCornerShape(10.dp), color = sfondo) {
        Text(
            testo,
            style = MaterialTheme.typography.labelSmall,
            color = colore,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Guida illustrata della sezione Verifiche: passi brevi, esempi e indicazioni concrete. */
@Composable
fun SchermataVerificaGuida(stato: StatoApp) {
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
                Modifier.widthIn(max = 1040.dp).fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BottoneIcona(R.drawable.ic_arrow_back, "Torna alle verifiche", onClick = { stato.schermata = Schermata.Verifiche })
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("GUIDA", style = Eyebrow, color = MaterialTheme.colorScheme.accentoTesto)
                        Text("Verifiche", style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Spacer(Modifier.height(16.dp))
                // La mascotte sta su un cerchio chiaro con bordo: il giallo non si confonde con lo sfondo.
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(
                            Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Punto(Modifier.size(54.dp), Espressione.FELICE, toccabile = false)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Verifiche in breve", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "I passi per creare, ritrovare, esercitarti e proteggere le tue verifiche.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val colonne = if (maxWidth >= 720.dp) 2 else 1
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        PASSI.chunked(colonne).forEachIndexed { riga, gruppo ->
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                gruppo.forEachIndexed { colonna, passo ->
                                    SchedaPasso(riga * colonne + colonna + 1, passo, Modifier.weight(1f))
                                }
                                if (gruppo.size < colonne) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun SchedaPasso(numero: Int, passo: PassoGuida, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 1.dp,
        modifier = modifier.comparsaVerifica(ritardoMs = (numero - 1).coerceAtMost(8) * 35),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icona(passo.icona, null, dimensione = 18.dp, tinta = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(6.dp))
                        Text("$numero", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Text(passo.titolo, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Text(passo.testo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            passo.esempio?.let {
                Spacer(Modifier.height(12.dp))
                it()
            }
        }
    }
}
