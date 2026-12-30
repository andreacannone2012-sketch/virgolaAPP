package it.frumorn.tratto.ui.lezione

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.frumorn.tratto.ui.theme.VirgolaGiallo
import it.frumorn.tratto.ui.theme.accentoTesto
import it.frumorn.tratto.lezione.Blocco
import it.frumorn.tratto.lezione.NodoMappa

/**
 * I blocchi "ricchi" della lavagna: def (definizione con esempio), ex (esempio), list (riepilogo) e
 * map (mappa concettuale ad albero). Si scrivono a poco a poco come gli altri: [Taglio] distribuisce
 * i caratteri gia' scritti sui vari testi nello stesso ordine di [Blocco.segmenti].
 */
private class Parte(val testo: String, val raggiunta: Boolean)

private class Taglio(private var rimasti: Int, private val cursore: Boolean) {
    fun prossimo(s: String): Parte {
        val k = rimasti.coerceIn(0, s.length)
        val raggiunta = s.isNotEmpty() && rimasti > 0
        val incorso = cursore && raggiunta && k < s.length
        rimasti -= s.length
        return Parte(s.take(k) + if (incorso) "\u258F" else "", raggiunta)
    }
}

private class NodoVisibile(val legame: Parte, val testo: Parte, val figli: List<NodoVisibile>) {
    val mostra: Boolean get() = legame.raggiunta || testo.raggiunta
}

/** Stesso ordine di [NodoMappa.segmenti]: legame, testo, poi i figli. */
private fun costruisci(nodi: List<NodoMappa>, t: Taglio): List<NodoVisibile> =
    nodi.map { n ->
        val legame = t.prossimo(n.legame)
        val testo = t.prossimo(n.testo)
        NodoVisibile(legame, testo, costruisci(n.figli, t))
    }

private fun Modifier.tratteggiato(colore: Color, raggio: Dp, spessore: Dp = 2.dp): Modifier = drawBehind {
    val s = spessore.toPx()
    drawRoundRect(
        color = colore,
        topLeft = Offset(s / 2, s / 2),
        size = Size(size.width - s, size.height - s),
        cornerRadius = CornerRadius(raggio.toPx()),
        style = Stroke(s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 7.dp.toPx()))),
    )
}

@Composable
internal fun BloccoRicco(b: Blocco, scritti: Int, attivo: Boolean, c: Caratteri) {
    val inchiostro = MaterialTheme.colorScheme.onBackground
    val giallo = VirgolaGiallo
    val accento = MaterialTheme.colorScheme.accentoTesto
    val etichettaEsempio = MaterialTheme.colorScheme.onSurfaceVariant
    val t = Taglio(scritti, attivo && scritti < b.lunghezza)
    fun mano(dim: Int) = TextStyle(fontFamily = c.mano, fontWeight = FontWeight.SemiBold, fontSize = dim.sp, lineHeight = (dim * 1.15f).sp)
    fun etichetta(dim: Int) = TextStyle(fontFamily = c.etichette, fontSize = dim.sp, lineHeight = (dim * 1.3f).sp)
    val scheda = RoundedCornerShape(16.dp)

    @Composable
    fun Scheda(contenuto: @Composable () -> Unit) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp)
                .background(giallo.copy(alpha = 0.12f), scheda)
                .border(1.5.dp, giallo, scheda)
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) { contenuto() }
    }

    @Composable
    fun Esempio(testo: String, modifier: Modifier) {
        // L'etichetta si mette solo se il testo non la contiene gia' (evita «Esempio Esempio:»).
        val giaEtichettato = testo.trimStart().startsWith("Esempio", ignoreCase = true)
        Column(modifier.fillMaxWidth().tratteggiato(etichettaEsempio, 10.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(
                buildAnnotatedString {
                    if (!giaEtichettato) {
                        withStyle(SpanStyle(color = etichettaEsempio, fontFamily = c.mano, fontWeight = FontWeight.SemiBold, fontSize = 28.sp)) { append("Esempio  ") }
                    }
                    append(formatta(testo))
                },
                color = inchiostro, style = etichetta(22),
            )
        }
    }

    when (b.tipo) {
        "def" -> {
            val termine = t.prossimo(b.testo)
            val corpo = t.prossimo(b.corpo.orEmpty())
            val esempio = t.prossimo(b.esempio.orEmpty())
            Scheda {
                Text(formatta(termine.testo), color = accento, style = mano(38))
                if (corpo.raggiunta) Text(formatta(corpo.testo), Modifier.padding(top = 6.dp), color = inchiostro, style = etichetta(24))
                if (esempio.raggiunta) Esempio(esempio.testo, Modifier.padding(top = 10.dp))
            }
        }
        "ex" -> {
            val corpo = t.prossimo(b.corpo.orEmpty())
            Esempio(corpo.testo, Modifier.padding(vertical = 8.dp))
        }
        "list" -> {
            val titolo = t.prossimo(b.testo)
            val voci = b.voci.map { t.prossimo(it) }
            Scheda {
                if (titolo.raggiunta) Text(formatta(titolo.testo), color = accento, style = mano(38))
                voci.filter { it.raggiunta }.forEach { v ->
                    Row(Modifier.padding(top = 4.dp)) {
                        Text("•", Modifier.padding(end = 10.dp), color = accento, style = etichetta(23))
                        Text(formatta(v.testo), color = inchiostro, style = etichetta(23))
                    }
                }
            }
        }
        "map" -> if (scritti > 0) MappaZoom(b, inchiostro, accento)
    }
}

/** I figli di un nodo, uno sotto l'altro, con la linea a gomito che li lega al padre. */
@Composable
private fun RamoMappa(nodi: List<NodoVisibile>, inchiostro: Color, accento: Color, c: Caratteri) {
    val visibili = nodi.filter { it.mostra }
    Column(Modifier.fillMaxWidth()) {
        visibili.forEachIndexed { i, n -> NodoUi(n, i == visibili.lastIndex, inchiostro, accento, c) }
    }
}

@Composable
private fun NodoUi(n: NodoVisibile, ultimo: Boolean, inchiostro: Color, accento: Color, c: Caratteri) {
    var altezzaTesta by remember { mutableIntStateOf(0) }
    var altezzaLegame by remember { mutableIntStateOf(0) }
    val forma = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth()
            .drawBehind {
                val spessore = 2.5.dp.toPx()
                val x = spessore / 2
                // La linea entra nel riquadro del concetto, dopo la scritta della relazione.
                val yTesta = 14.dp.toPx() + altezzaLegame + altezzaTesta / 2f
                val fine = if (ultimo) yTesta else size.height
                drawLine(inchiostro, Offset(x, 0f), Offset(x, fine), spessore, StrokeCap.Round)
                drawLine(inchiostro, Offset(x, yTesta), Offset(30.dp.toPx(), yTesta), spessore, StrokeCap.Round)
            }
            .padding(start = 32.dp, top = 14.dp),
    ) {
        // La relazione sta sulla linea che porta al nodo, non dentro al concetto.
        if (n.legame.raggiunta) {
            Text(
                formatta(n.legame.testo), color = accento,
                style = TextStyle(fontFamily = c.mano, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 24.sp),
                modifier = Modifier.onSizeChanged { altezzaLegame = it.height },
            )
        }
        if (n.testo.raggiunta) {
            Column(
                Modifier.onSizeChanged { altezzaTesta = it.height }
                    .border(2.dp, inchiostro, forma)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    formatta(n.testo.testo), color = inchiostro,
                    style = TextStyle(fontFamily = c.etichette, fontSize = 21.sp, lineHeight = 26.sp),
                )
            }
        }
        if (n.figli.any { it.mostra }) RamoMappa(n.figli, inchiostro, accento, c)
    }
}
