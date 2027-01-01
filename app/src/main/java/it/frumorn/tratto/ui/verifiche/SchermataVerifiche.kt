@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package it.frumorn.tratto.ui.verifiche

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.frumorn.tratto.R
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.Icona
import it.frumorn.tratto.ui.Schermata
import it.frumorn.tratto.ui.StatoApp
import it.frumorn.tratto.ui.libreria.IngressoLibreria
import it.frumorn.tratto.ui.libreria.comparsaMolla
import it.frumorn.tratto.ui.personaggi.Espressione
import it.frumorn.tratto.ui.personaggi.Punto
import it.frumorn.tratto.ui.personaggi.ricordaMovimentoRidotto
import it.frumorn.tratto.ui.premibile
import it.frumorn.tratto.ui.theme.TrattoMotion
import it.frumorn.tratto.verifiche.RuoloDocumento
import it.frumorn.tratto.verifiche.StatoTentativo
import it.frumorn.tratto.verifiche.Verifica

/** Archivio delle verifiche: sezione della Libreria con ricerca per testo e per materia. */
@Composable
fun SchermataVerifiche(stato: StatoApp) {
    val verifiche by stato.verifiche.verifiche.collectAsState()
    val ricerca = stato.ricercaVerifiche
    var materia by rememberSaveable { mutableStateOf<String?>(null) }
    val materie = remember(verifiche) {
        verifiche.map { it.materia }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
    }
    val q = ricerca.trim().lowercase()
    val visibili = remember(verifiche, q, materia) {
        verifiche.filter { v ->
            (materia == null || v.materia == materia) &&
                (q.isEmpty() || v.titolo.lowercase().contains(q) || v.materia.lowercase().contains(q) ||
                    v.descrizione.lowercase().contains(q))
        }
    }
    // La cascata di ingresso si ripete a ogni visita della sezione, come in Libreria.
    val ingresso = remember { IngressoLibreria() }
    var fabVisibile by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { fabVisibile = true }

    Box(Modifier.fillMaxSize()) {
        if (verifiche.isEmpty()) {
            VuotoVerifiche()
        } else {
            Column(Modifier.fillMaxSize()) {
                if (materie.isNotEmpty()) {
                    LazyRow(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            FilterChip(selected = materia == null, onClick = { materia = null }, label = { Text("Tutte") })
                        }
                        items(materie) { m ->
                            FilterChip(selected = materia == m, onClick = { materia = if (materia == m) null else m }, label = { Text(m) })
                        }
                    }
                }
                if (visibili.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 80.dp, start = 24.dp, end = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Punto(Modifier.size(104.dp), Espressione.DUBBIO, toccabile = true)
                        Spacer(Modifier.height(16.dp))
                        Text("Nessun risultato", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Prova con un'altra parola o togli il filtro della materia.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    val fondo = 120.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 300.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = fondo),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (!stato.preferenze.suggerimentoVerificheChiuso) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "suggerimento") {
                                SuggerimentoVerifiche(
                                    onGuida = {
                                        stato.preferenze.chiudiSuggerimentoVerifiche()
                                        stato.schermata = Schermata.VerificaGuida
                                    },
                                    onChiudi = { stato.preferenze.chiudiSuggerimentoVerifiche() },
                                )
                            }
                        }
                        items(visibili, key = { it.id }) { v ->
                            SchedaVerifica(
                                v = v,
                                modifier = Modifier.animateItem().comparsaMolla(ingresso),
                                onClick = { stato.schermata = Schermata.VerificaDettaglio(v.id) },
                            )
                        }
                    }
                }
            }
        }

        // Pulsante "Nuova verifica", nello stesso stile di "Nuova nota": entra a molla.
        val interazione = remember { MutableInteractionSource() }
        AnimatedVisibility(
            visible = fabVisibile,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 28.dp, bottom = 28.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = 300f), initialScale = 0.2f) + fadeIn(),
            exit = scaleOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) + fadeOut(),
        ) {
            Surface(
                onClick = { stato.schermata = Schermata.VerificaModifica(null) },
                interactionSource = interazione,
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 10.dp,
                modifier = Modifier.premibile(interazione).semantics { role = Role.Button },
            ) {
                Row(
                    Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icona(R.drawable.ic_add, null, dimensione = 24.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Nuova verifica", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** Suggerimento iniziale non invadente: si chiude e non compare più. */
@Composable
private fun SuggerimentoVerifiche(onGuida: () -> Unit, onChiudi: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth().comparsaVerifica(ritardoMs = 40),
    ) {
        Row(
            Modifier.padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icona(R.drawable.ic_help, null, dimensione = 22.dp, tinta = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Verifiche", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Tieni qui titolo, materia, data e i tre documenti: Originale, Correzione e Versione bianca. Con la versione bianca puoi esercitarti e seguire i tentativi.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = onGuida) { Text("Guida") }
            BottoneIcona(R.drawable.ic_close, "Chiudi il suggerimento", dimensione = 40.dp, onClick = onChiudi)
        }
    }
}

@Composable
private fun SchedaVerifica(v: Verifica, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interazione = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interazione,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        tonalElevation = 1.dp,
        modifier = modifier.fillMaxWidth().premibile(interazione),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        v.materia,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    dataLeggibile(v.data),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                v.titolo,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (v.descrizione.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    v.descrizione,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RuoloDocumento.entries.forEach { ruolo ->
                    PillolaDocumento(nomeBreveRuolo(ruolo), v.documento(ruolo) != null)
                }
            }
            Spacer(Modifier.height(8.dp))
            PillolaStatoEsercitazione(v.statoEsercitazione())
        }
    }
}

private fun nomeBreveRuolo(ruolo: RuoloDocumento): String = when (ruolo) {
    RuoloDocumento.ORIGINALE -> "Originale"
    RuoloDocumento.CORREZIONE -> "Correzione"
    RuoloDocumento.BIANCA -> "Versione bianca"
}

@Composable
private fun PillolaDocumento(nome: String, presente: Boolean) {
    val sfondo = if (presente) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val colore = if (presente) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
    Surface(shape = CircleShape, color = sfondo) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (presente) {
                Icona(R.drawable.ic_check, null, dimensione = 12.dp, tinta = colore)
                Spacer(Modifier.width(3.dp))
            }
            Text(nome, style = MaterialTheme.typography.labelSmall, color = colore, maxLines = 1)
        }
    }
}

@Composable
private fun PillolaStatoEsercitazione(stato: StatoTentativo?) {
    val testo: String
    val sfondo: androidx.compose.ui.graphics.Color
    val colore: androidx.compose.ui.graphics.Color
    val icona: Int
    when (stato) {
        null -> {
            testo = "Esercitazione non iniziata"
            sfondo = MaterialTheme.colorScheme.surfaceContainerHigh
            colore = MaterialTheme.colorScheme.onSurfaceVariant
            icona = R.drawable.ic_play_arrow
        }
        StatoTentativo.IN_CORSO -> {
            testo = "Esercitazione in corso"
            sfondo = MaterialTheme.colorScheme.primaryContainer
            colore = MaterialTheme.colorScheme.onPrimaryContainer
            icona = R.drawable.ic_play_arrow
        }
        StatoTentativo.COMPLETATO -> {
            testo = "Esercitazione completata"
            sfondo = MaterialTheme.colorScheme.secondaryContainer
            colore = MaterialTheme.colorScheme.onSecondaryContainer
            icona = R.drawable.ic_check
        }
        StatoTentativo.NON_VERIFICATO -> {
            testo = "Esercitazione non verificata"
            sfondo = MaterialTheme.colorScheme.tertiaryContainer
            colore = MaterialTheme.colorScheme.onTertiaryContainer
            icona = R.drawable.ic_pause
        }
    }
    Surface(shape = CircleShape, color = sfondo) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icona(icona, null, dimensione = 13.dp, tinta = colore)
            Spacer(Modifier.width(4.dp))
            Text(testo, style = MaterialTheme.typography.labelSmall, color = colore, maxLines = 1)
        }
    }
}

@Composable
private fun VuotoVerifiche() {
    val ridotto = ricordaMovimentoRidotto()
    val comparsa = remember { Animatable(if (ridotto) 1f else 0f) }
    LaunchedEffect(Unit) { if (comparsa.value < 1f) comparsa.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 420f)) }
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = comparsa.value
                translationY = (1f - comparsa.value) * 32f
            }
            .padding(top = 56.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Punto(Modifier.size(120.dp), Espressione.RIPOSO, toccabile = true)
        Spacer(Modifier.height(20.dp))
        Text("Ancora nessuna verifica", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tocca «Nuova verifica» in basso a destra per annotare titolo, materia, data e i tre documenti: Originale, Correzione e Versione bianca.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 460.dp),
        )
    }
}
