package it.frumorn.tratto.ui.lezione

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * La mappa concettuale della lezione, disegnata con gli stessi componenti del resto della lavagna:
 * un concetto centrale e i rami rientrati uno sotto l'altro, con linee a gomito. Niente immagini
 * scalate: il testo resta della misura giusta e i nodi non si sovrappongono. Si ingrandisce con lo
 * zoom della lavagna.
 */
@Composable
internal fun MappaLezione(
    centro: Parte,
    nodi: List<NodoVisibile>,
    inchiostro: Color,
    accento: Color,
    c: Caratteri,
) {
    val forma = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 520.dp)
                .background(accento.copy(alpha = 0.14f), forma)
                .border(2.dp, accento, forma)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                formatta(centro.testo), color = inchiostro, textAlign = TextAlign.Center,
                style = StiliLezione.mano(c, StiliLezione.MAPPA_CENTRO),
            )
        }
        val visibili = nodi.filter { it.mostra }
        if (visibili.isNotEmpty()) {
            Box(Modifier.width(2.dp).height(14.dp).background(inchiostro))
            Column(Modifier.fillMaxWidth()) {
                visibili.forEachIndexed { i, n -> RamoMappa(n, i == visibili.lastIndex, inchiostro, accento, c) }
            }
        }
    }
}

/** Un nodo con il suo legame: linea a gomito che scende dal padre, rientra nel ramo e arriva al concetto. */
@Composable
private fun RamoMappa(n: NodoVisibile, ultimo: Boolean, inchiostro: Color, accento: Color, c: Caratteri) {
    var hTesta by remember { mutableIntStateOf(0) }
    var hLegame by remember { mutableIntStateOf(0) }
    val forma = RoundedCornerShape(14.dp)
    Column(
        Modifier.fillMaxWidth()
            .drawBehind {
                val spessore = 2.dp.toPx()
                val x = spessore / 2
                val yTesta = 12.dp.toPx() + hLegame + hTesta / 2f
                val fine = if (ultimo || hTesta == 0) yTesta else size.height
                drawLine(inchiostro, Offset(x, 0f), Offset(x, fine), spessore, StrokeCap.Round)
                if (hTesta > 0) drawLine(inchiostro, Offset(x, yTesta), Offset(30.dp.toPx(), yTesta), spessore, StrokeCap.Round)
            }
            .padding(start = 30.dp, top = 12.dp),
    ) {
        if (n.legame.raggiunta) {
            Text(
                formatta(n.legame.testo), color = accento,
                style = StiliLezione.mano(c, StiliLezione.MAPPA_LEGAME),
                modifier = Modifier.onSizeChanged { hLegame = it.height },
            )
        }
        if (n.testo.raggiunta) {
            Column(
                Modifier.onSizeChanged { hTesta = it.height }
                    .background(MaterialTheme.colorScheme.surfaceContainerLow, forma)
                    .border(1.5.dp, inchiostro, forma)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(
                    formatta(n.testo.testo), color = inchiostro,
                    style = StiliLezione.etichetta(c, StiliLezione.MAPPA_NODO),
                )
            }
        }
        val figli = n.figli.filter { it.mostra }
        if (figli.isNotEmpty()) {
            Column(Modifier.fillMaxWidth()) {
                figli.forEachIndexed { i, f -> RamoMappa(f, i == figli.lastIndex, inchiostro, accento, c) }
            }
        }
    }
}
