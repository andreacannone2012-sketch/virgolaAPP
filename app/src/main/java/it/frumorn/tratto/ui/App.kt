package it.frumorn.tratto.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import it.frumorn.tratto.ui.editor.SchermataEditor
import it.frumorn.tratto.ui.editor.SessioneEditor
import it.frumorn.tratto.ui.impostazioni.Impostazioni
import it.frumorn.tratto.ui.lezione.SchermataLezione
import it.frumorn.tratto.ui.libreria.Libreria
import it.frumorn.tratto.ui.theme.TrattoMotion

/**
 * Radice dell'interfaccia. Il passaggio libreria <-> nota e' una "trasformazione del contenitore":
 * la scheda della nota (o il pulsante Nuova nota) si allarga fino a diventare l'editor e, chiudendo,
 * l'editor si restringe dentro la sua scheda.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun App(
    stato: StatoApp,
    alSessione: (SessioneEditor?) -> Unit,
    nascondiTitoloLibreria: Boolean = false,
    onTitoloLibreria: ((Rect) -> Unit)? = null,
) {
    val ospite = remember { OspitePannelli() }
    CompositionLocalProvider(LocalOspitePannelli provides ospite) {
    Box(Modifier.fillMaxSize()) {
    SharedTransitionLayout {
        AnimatedContent(
            targetState = stato.schermata,
            contentKey = {
                when (it) {
                    is Schermata.Editor -> "editor-${it.id}"
                    is Schermata.VerificaDettaglio -> "verifica-${it.id}"
                    is Schermata.VerificaModifica -> "verifica-mod-${it.id}"
                    is Schermata.VerificaGuida -> "verifica-guida"
                    else -> "libreria"
                }
            },
            transitionSpec = {
                val verso = targetState
                val da = initialState
                when {
                    verso is Schermata.Editor && da is Schermata.Editor ->
                        // Nota nuova aperta dalla penna mentre se ne scrive un'altra: sale dal basso.
                        (fadeIn(tween(TrattoMotion.ENTER_MS)) + scaleIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter), initialScale = 0.92f)) togetherWith
                            (fadeOut(tween(TrattoMotion.EXIT_MS)) + scaleOut(tween(TrattoMotion.EXIT_MS), targetScale = 1.04f))
                    // La schermata vecchia esce prima che la nuova entri: niente sovrapposizioni leggibili.
                    else -> fadeIn(tween(TrattoMotion.ENTER_MS, delayMillis = TrattoMotion.EXIT_MS, easing = TrattoMotion.Enter)) togetherWith fadeOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit))
                }
            },
            label = "schermata",
        ) { s ->
            when (s) {
                // Libreria, Lezioni e Impostazioni sono sezioni della stessa schermata: cambiano sotto l'intestazione.
                Schermata.Libreria, Schermata.Impostazioni, Schermata.Lezione, Schermata.Verifiche -> {
                    if (stato.indiceCaricato) Libreria(stato, this, nascondiTitoloLibreria, onTitoloLibreria) else CaricamentoLibreria()
                }
                is Schermata.VerificaDettaglio -> {
                    it.frumorn.tratto.ui.verifiche.SchermataVerificaDettaglio(stato, s.id)
                }
                is Schermata.VerificaModifica -> {
                    it.frumorn.tratto.ui.verifiche.SchermataVerificaModifica(stato, s.id)
                }
                is Schermata.VerificaGuida -> {
                    it.frumorn.tratto.ui.verifiche.SchermataVerificaGuida(stato)
                }
                is Schermata.Editor -> {
                    val animazioneEditor = this
                    val context = LocalContext.current
                    val sessione = remember(s.id) { SessioneEditor(stato, s.id, context).also { it.apri() } }
                    DisposableEffect(sessione) {
                        alSessione(sessione)
                        onDispose { sessione.chiudi(); alSessione(null) }
                    }
                    Box(Modifier.fillMaxSize()) {
                        SchermataEditor(stato, s, sessione, animazioneEditor)
                        // L'esercitazione usa l'editor delle Note; qui si aggiungono solo cronometro e comandi della verifica.
                        val contesto = stato.verificaInCorso?.takeIf { it.notaId == s.id }
                        if (contesto != null) {
                            it.frumorn.tratto.ui.verifiche.BarraVerifica(
                                stato, sessione, contesto,
                                Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) { if (!stato.indiceCaricato) stato.caricaIndice() }
    // L'avviso entra dal basso e non compare di scatto sopra il contenuto.
    AnimatedVisibility(
        visible = stato.erroreSalvataggio,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 16.dp, end = 16.dp, bottom = 92.dp),
        enter = fadeIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) +
            slideInVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) { it / 2 },
        exit = fadeOut(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) +
            slideOutVertically(tween(TrattoMotion.EXIT_MS, easing = TrattoMotion.Exit)) { it / 2 },
    ) {
        AvvisoSalvataggio(onRiprova = { stato.riprovaSalvataggio() })
    }
    // I pannelli ancorati stanno nella stessa finestra: nessun fondo scurito e nessuna finestra in piu'.
    OspitePannelliUi(ospite, Modifier.fillMaxSize())
    }
    }
}

/** Avviso non invadente quando un salvataggio non riesce: resta finche' non va a buon fine. */
@Composable
private fun AvvisoSalvataggio(onRiprova: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.widthIn(max = 520.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Non riesco a salvare: controllo lo spazio…",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f, fill = false),
            )
            TextButton(onClick = onRiprova) { Text("Riprova") }
        }
    }
}

/** Evita il falso stato vuoto durante la prima lettura dell'archivio locale. */
@Composable
private fun CaricamentoLibreria() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(14.dp))
            Text(
                "Apro la libreria…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
