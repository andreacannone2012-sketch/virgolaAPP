package it.frumorn.tratto.ui.lezione

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.frumorn.tratto.R
import it.frumorn.tratto.lezione.Carta
import it.frumorn.tratto.lezione.Esito
import it.frumorn.tratto.lezione.Lezione
import it.frumorn.tratto.lezione.Ripasso
import it.frumorn.tratto.ui.BottoneIcona
import it.frumorn.tratto.ui.IndietroPredittivo
import it.frumorn.tratto.ui.theme.TrattoMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ripasso a carte: domanda in carattere a mano, «Mostra la risposta», poi tre scelte. Le carte sbagliate tornano
 * in fondo alla stessa sessione; quelle giuste ricompaiono dopo 1, 3, 7, 16 o 35 giorni.
 */
@Composable
fun SchermataRipasso(ripasso: Ripasso, lezioni: List<Lezione>, onChiudi: () -> Unit) {
    val c = rememberCaratteri()
    // Il salvataggio non si ferma se si chiude il ripasso: la risposta va scritta comunque.
    val scrittura = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    var coda by remember { mutableStateOf<List<Carta>?>(null) }
    var totale by remember { mutableIntStateOf(0) }
    var sapute by remember { mutableIntStateOf(0) }
    var svelata by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { val l = ripasso.daRivedere(lezioni).take(20); coda = l; totale = l.size }
    val mano = TextStyle(fontFamily = c.mano, fontWeight = FontWeight.SemiBold)
    val etichetta = TextStyle(fontFamily = c.etichette)

    IndietroPredittivo(attivo = true, onIndietro = onChiudi, modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BottoneIcona(R.drawable.ic_close, "Chiudi il ripasso", onClick = onChiudi)
                Text("Ripasso", style = mano.copy(fontSize = 32.sp), modifier = Modifier.padding(start = 8.dp).weight(1f))
                if (totale > 0) Text("$sapute / $totale", style = etichetta.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            errore?.let { Text(it, style = etichetta.copy(fontSize = 18.sp), color = MaterialTheme.colorScheme.error) }
            val q = coda
            val carta = q?.firstOrNull()
            when {
                q == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                carta == null -> Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text(
                        if (totale == 0) "Niente da ripassare per oggi." else "Ripasso finito: $sapute carte su $totale.",
                        style = mano.copy(fontSize = 36.sp), textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (totale == 0) "Le carte nascono da definizioni, elenchi e mappe delle lezioni salvate." else "Le altre tornano nei prossimi giorni.",
                        style = etichetta.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = onChiudi) { Text("Chiudi") }
                }
                else -> {
                    Surface(
                        Modifier.weight(1f).fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 1.dp,
                    ) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(carta.lezione, style = etichetta.copy(fontSize = 16.sp), color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(14.dp))
                            Text(formatta(carta.fronte), style = mano.copy(fontSize = 42.sp, lineHeight = 48.sp), textAlign = TextAlign.Center)
                            // La risposta si svela con un'apertura breve. La chiave sulla carta chiude subito
                            // l'animazione quando si passa alla domanda dopo: la risposta nuova non trapela.
                            key(carta) {
                                AnimatedVisibility(
                                    visible = svelata,
                                    enter = fadeIn(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)) +
                                        expandVertically(tween(TrattoMotion.ENTER_MS, easing = TrattoMotion.Enter)),
                                    exit = fadeOut(tween(TrattoMotion.EXIT_MS)) +
                                        shrinkVertically(tween(TrattoMotion.EXIT_MS)),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Spacer(Modifier.height(24.dp))
                                        Text(formatta(carta.retro), style = etichetta.copy(fontSize = 26.sp, lineHeight = 34.sp), textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                                        carta.esempio?.let {
                                            Spacer(Modifier.height(14.dp))
                                            val testoEsempio = if (it.trimStart().startsWith("Esempio", ignoreCase = true)) it else "Esempio:  $it"
                                            Text(formatta(testoEsempio), style = etichetta.copy(fontSize = 22.sp, lineHeight = 30.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!svelata) {
                        Button(onClick = { svelata = true }, Modifier.fillMaxWidth().height(52.dp)) { Text("Mostra la risposta") }
                    } else {
                        fun rispondi(e: Esito) {
                            errore = null
                            scrittura.launch {
                                try {
                                    ripasso.valuta(carta, e)
                                } catch (t: CancellationException) {
                                    throw t
                                } catch (t: Throwable) {
                                    errore = "Non riesco a salvare il ripasso: ${t.message ?: t.javaClass.simpleName}"
                                }
                            }
                            val resto = q.drop(1)
                            if (e == Esito.NON_LA_SO) coda = resto + carta else { coda = resto; sapute++ }
                            svelata = false
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(onClick = { rispondi(Esito.NON_LA_SO) }, Modifier.weight(1f).height(52.dp)) { Text("Non la so") }
                            FilledTonalButton(onClick = { rispondi(Esito.COSI_COSI) }, Modifier.weight(1f).height(52.dp)) { Text("Così così") }
                            Button(onClick = { rispondi(Esito.LA_SO) }, Modifier.weight(1f).height(52.dp)) { Text("La so") }
                        }
                    }
                }
            }
        }
    }
}
